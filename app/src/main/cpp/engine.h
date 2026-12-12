// Motor de áudio portátil (sem dependências do Android), testável no PC.
// Regra do thread de áudio: sem alocação, sem locks, sem I/O.
#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace pd {

constexpr int kSlots = 15;
constexpr int kVoices = 160;
constexpr float kPi = 3.14159265f;

enum Slot { KICK, SNARE, SNARE_RIM, SNARE_SIDE, TOM1, TOM2, FLOOR_TOM, HH_CLOSED, HH_HALF,
            HH_OPEN, HH_PEDAL, CRASH1, CRASH2, RIDE, BELL };

struct Sample { std::vector<int16_t> data; int rate = 48000;  // estéreo intercalado
    int frames() const { return int(data.size() / 2); } };
using SamplePtr = std::shared_ptr<const Sample>;

// layers[slot][camada][repetição], camadas da mais fraca para a mais forte.
struct Bank { std::array<std::vector<std::vector<SamplePtr>>, kSlots> slot; };

struct Event { int64_t time; int slot; float vel; };
struct Sequence { std::vector<Event> events; int64_t length = 0; bool loop = false; };

struct Params { std::atomic<float> volume{1}, pan{0}, tune{0}, decay{1}; };

// Troca de objetos grandes sem bloquear o áudio: o thread de controle publica,
// o thread de áudio adota e devolve o antigo para ser destruído fora dele.
template <class T> struct Swap {
    std::atomic<T*> pending{nullptr}, retired{nullptr};
    T* current = nullptr;
    void publish(T* t) { delete pending.exchange(t); collect(); }
    void collect() { delete retired.exchange(nullptr); }
    bool adopt() {
        if (retired.load()) return false;  // o antigo ainda não foi coletado
        T* p = pending.exchange(nullptr);
        if (!p) return false;
        retired.store(current);
        current = p;
        return true;
    }
    ~Swap() { delete current; delete pending.load(); delete retired.load(); }
};

class Engine {
public:
    Params params[kSlots];
    std::atomic<float> master{.8f}, bass{0}, treble{0}, drive{0};
    std::atomic<float> bpm{100}, clickVolume{.5f}, backingVolume{.7f};
    std::atomic<int> beatsPerBar{4}, subdivision{1};
    std::atomic<bool> metronome{false}, recording{false}, playing{false};
    std::atomic<int64_t> frame{0};
    std::atomic<int> activeVoices{0}, latencyFrames{0};
    std::atomic<float> peak{0};  // nível de saída desde a última leitura

    void setSampleRate(int sr) { rate_ = sr; }
    int sampleRate() const { return rate_; }

    // ---- chamados por qualquer thread ----
    void trigger(int slot, float vel) { push({CMD_HIT, slot, vel}); }
    void chokeSlot(int slot) { push({CMD_CHOKE, slot, 0}); }
    void startRecording() { push({CMD_REC, 1, 0}); }
    void stopRecording() { push({CMD_REC, 0, 0}); }
    void play() { push({CMD_PLAY, 1, 0}); }
    void stop() { push({CMD_PLAY, 0, 0}); }
    void setBank(Bank* b) { std::lock_guard<std::mutex> l(control_); bank_.publish(b); }
    void setSequence(Sequence* s) { std::lock_guard<std::mutex> l(control_); seq_.publish(s); }
    void setBacking(Sample* s) { std::lock_guard<std::mutex> l(control_); backing_.publish(s); }

    // Eventos gravados (ler somente depois que a gravação parar).
    std::vector<Event> recorded() const {
        int n = recCount_.load(std::memory_order_acquire);
        return std::vector<Event>(rec_.begin(), rec_.begin() + n);
    }
    int64_t recordedLength() const { return recLength_.load(); }

    Engine() : rec_(30000) {}

    // ---- thread de áudio ----
    void render(float* out, int n) {
        if (bank_.adopt()) for (auto& v : voices_) v.sample = nullptr;
        if (seq_.adopt()) {  // troca durante a reprodução: não repete o que já tocou
            const auto& ev = seq_.current->events;
            seqIndex_ = size_t(std::lower_bound(ev.begin(), ev.end(), seqPos_,
                [](const Event& e, int64_t t) { return e.time < t; }) - ev.begin());
        }
        if (backing_.adopt()) backingPos_ = 0;
        std::fill(out, out + 2 * n, 0.f);
        drain();

        // Divide o bloco nos eventos de sequência/metrônomo (precisão de amostra).
        int done = 0;
        while (done < n) {
            int chunk = n - done;
            const Sequence* s = seq_.current;
            bool run = playing.load() && s && s->length > 0;
            if (run) {
                while (seqIndex_ < s->events.size() && s->events[seqIndex_].time <= seqPos_) {
                    const Event& e = s->events[seqIndex_++];
                    start(e.slot, e.vel);
                }
                int64_t next = seqIndex_ < s->events.size() ? s->events[seqIndex_].time : s->length;
                chunk = int(std::max<int64_t>(1, std::min<int64_t>(chunk, next - seqPos_)));
            }
            if (metronome.load()) {
                if (clickWait_ <= 0) click();
                chunk = std::min(chunk, std::max(1, int(std::ceil(clickWait_))));
            }
            mix(out + 2 * done, chunk);
            if (metronome.load()) clickWait_ -= chunk;
            else { clickWait_ = 0; beat_ = 0; }
            if (run) {
                seqPos_ += chunk;
                if (seqPos_ >= s->length) {
                    seqPos_ = 0;
                    seqIndex_ = 0;
                    backingPos_ = 0;
                    if (!s->loop) playing = false;
                }
            }
            if (recording.load()) recPos_ += chunk;
            done += chunk;
        }
        finish(out, n);
        frame.fetch_add(n);
    }

private:
    enum Cmd { CMD_HIT, CMD_CHOKE, CMD_REC, CMD_PLAY };
    struct Command { Cmd type; int a; float b; };
    struct Voice {
        const Sample* sample = nullptr;
        double pos = 0, step = 1;
        float l = 0, r = 0, env = 1, mul = 1;
        int slot = 0;
        uint64_t age = 0;
    };
    static constexpr int kQueue = 512;

    void push(Command c) {
        std::lock_guard<std::mutex> l(producer_);  // só entre produtores
        uint32_t w = write_.load(std::memory_order_relaxed);
        if (w - read_.load(std::memory_order_acquire) >= kQueue) return;
        queue_[w % kQueue] = c;
        write_.store(w + 1, std::memory_order_release);
    }

    void drain() {
        uint32_t r = read_.load(std::memory_order_relaxed);
        uint32_t w = write_.load(std::memory_order_acquire);
        for (; r != w; ++r) {
            Command c = queue_[r % kQueue];
            switch (c.type) {
                case CMD_HIT: start(c.a, c.b); record(c.a, c.b); break;
                case CMD_CHOKE: release(c.a, .03f); break;
                case CMD_REC:
                    if (c.a) { recCount_ = 0; recPos_ = 0; recording = true; }
                    else if (recording) { recLength_ = std::max<int64_t>(0, recPos_); recording = false; }
                    break;
                case CMD_PLAY:
                    playing = c.a != 0;
                    seqPos_ = 0; seqIndex_ = 0; backingPos_ = 0;
                    clickWait_ = 0; beat_ = 0;
                    break;
            }
        }
        read_.store(r, std::memory_order_release);
    }

    void record(int slot, float vel) {
        if (!recording.load()) return;
        int n = recCount_.load(std::memory_order_relaxed);
        if (n >= int(rec_.size())) return;
        // Compensa a latência de saída: o músico toca junto com o que ouve.
        rec_[n] = {std::max<int64_t>(0, recPos_ - latencyFrames.load()), slot, vel};
        recCount_.store(n + 1, std::memory_order_release);
    }

    static float fadeMul(float seconds, int rate) { return std::exp(std::log(.001f) / (seconds * rate)); }

    void release(int slot, float seconds) {
        for (auto& v : voices_)
            if (v.sample && v.slot == slot) v.mul = fadeMul(seconds, rate_);
    }

    Voice& freeVoice() {
        Voice* best = &voices_[0];
        float bestScore = 1e30f;
        for (auto& v : voices_) {
            if (!v.sample) return v;
            float score = v.env * (v.l + v.r) / (1.f + float(serial_ - v.age) * .05f);
            if (score < bestScore) { bestScore = score; best = &v; }
        }
        return *best;  // só acontece com mais de 160 sons simultâneos
    }

    void start(int slot, float vel) {
        const Bank* b = bank_.current;
        if (!b || slot < 0 || slot >= kSlots) return;
        vel = std::min(1.f, std::max(.01f, vel));
        // Hi-hat: fechar (ou pisar) abafa o som aberto.
        if (slot == HH_CLOSED || slot == HH_PEDAL) { release(HH_OPEN, .06f); release(HH_HALF, .06f); }
        if (slot == HH_OPEN || slot == HH_HALF) { release(HH_OPEN, .12f); release(HH_HALF, .12f); }
        const auto& layers = b->slot[slot];
        if (layers.empty()) return;
        int count = int(layers.size());
        int li = std::min(count - 1, int(vel * count));
        const auto& takes = layers[li];
        if (takes.empty()) return;
        const Sample* s = takes[roundRobin_[slot]++ % takes.size()].get();
        if (!s || s->frames() < 2) return;

        const Params& p = params[slot];
        float center = (li + .5f) / count;
        float gain = std::min(1.2f, std::max(.3f, std::sqrt(vel / center))) * p.volume.load();
        float angle = (std::min(1.f, std::max(-1.f, p.pan.load())) + 1) * kPi / 4;
        Voice& v = freeVoice();
        v.sample = s;
        v.slot = slot;
        v.pos = 0;
        v.step = double(s->rate) / rate_ * std::pow(2.0, p.tune.load() / 12.0);
        v.l = gain * std::cos(angle) * 1.41421f;
        v.r = gain * std::sin(angle) * 1.41421f;
        v.env = 1;
        float d = p.decay.load();
        v.mul = d >= .999f ? 1.f : fadeMul(.08f + d * d * 4.f, rate_);
        v.age = ++serial_;
    }

    void click() {
        int sub = std::max(1, subdivision.load());
        int total = std::max(1, beatsPerBar.load()) * sub;
        beat_ %= total;
        float freq = beat_ == 0 ? 1760.f : (beat_ % sub == 0 ? 1175.f : 880.f);
        clickAmp_ = beat_ % sub == 0 ? 1.f : .45f;
        clickStep_ = 2 * kPi * freq / rate_;
        clickPhase_ = 0;
        clickWait_ += rate_ * 60.0 / std::max(20.f, bpm.load()) / sub;
        ++beat_;
    }

    void mix(float* out, int n) {
        constexpr float k = 1.f / 32768.f;
        int active = 0;
        for (auto& v : voices_) {
            if (!v.sample) continue;
            ++active;
            const int16_t* d = v.sample->data.data();
            const int last = v.sample->frames() - 1;
            for (int i = 0; i < n; ++i) {
                int j = int(v.pos);
                if (j >= last || v.env < .001f) { v.sample = nullptr; break; }
                float f = float(v.pos - j);
                float a = d[2 * j], b = d[2 * j + 2], c = d[2 * j + 1], e = d[2 * j + 3];
                out[2 * i] += (a + (b - a) * f) * k * v.l * v.env;
                out[2 * i + 1] += (c + (e - c) * f) * k * v.r * v.env;
                v.env *= v.mul;
                v.pos += v.step;
            }
        }
        activeVoices = active;
        if (clickAmp_ > .001f) {
            float vol = clickVolume.load();
            float decay = fadeMul(.04f, rate_);
            for (int i = 0; i < n; ++i) {
                float s = std::sin(clickPhase_) * clickAmp_ * vol * .5f;
                out[2 * i] += s;
                out[2 * i + 1] += s;
                clickPhase_ += clickStep_;
                clickAmp_ *= decay;
            }
        }
        const Sample* bk = backing_.current;
        if (bk && playing.load()) {
            float vol = backingVolume.load() * k;
            double step = double(bk->rate) / rate_;
            for (int i = 0; i < n && int(backingPos_) < bk->frames(); ++i, backingPos_ += step) {
                int j = int(backingPos_);
                out[2 * i] += bk->data[2 * j] * vol;
                out[2 * i + 1] += bk->data[2 * j + 1] * vol;
            }
        }
    }

    // Equalização de 2 bandas, saturação opcional e limitador suave.
    void finish(float* out, int n) {
        float gl = std::pow(10.f, bass.load() / 20) - 1, gh = std::pow(10.f, treble.load() / 20) - 1;
        float al = 1 - std::exp(-2 * kPi * 180 / rate_), ah = 1 - std::exp(-2 * kPi * 4500 / rate_);
        float m = master.load(), dr = drive.load();
        float level = peak.load();
        for (int i = 0; i < 2 * n; ++i) {
            int c = i & 1;
            float x = out[i];
            lo_[c] += al * (x - lo_[c]);
            hi_[c] += ah * (x - hi_[c]);
            x += gl * lo_[c] + gh * (x - hi_[c]);
            if (dr > 0) x += dr * (std::tanh(x * 2.5f) / 1.6f - x);
            x *= m;
            float a = std::fabs(x);
            if (a > .8f) x = std::copysign(.8f + .2f * std::tanh((a - .8f) / .2f), x);
            out[i] = x;
            if (std::fabs(x) > level) level = std::fabs(x);
        }
        peak = level;
    }

    int rate_ = 48000;
    Swap<Bank> bank_;
    Swap<Sequence> seq_;
    Swap<Sample> backing_;
    std::mutex control_, producer_;
    std::array<Command, kQueue> queue_{};
    std::atomic<uint32_t> write_{0}, read_{0};
    std::array<Voice, kVoices> voices_{};
    std::array<unsigned, kSlots> roundRobin_{};
    uint64_t serial_ = 0;
    size_t seqIndex_ = 0;
    int64_t seqPos_ = 0, recPos_ = 0;
    double backingPos_ = 0, clickWait_ = 0;
    int beat_ = 0;
    float clickAmp_ = 0, clickPhase_ = 0, clickStep_ = 0;
    float lo_[2] = {0, 0}, hi_[2] = {0, 0};
    std::vector<Event> rec_;
    std::atomic<int> recCount_{0};
    std::atomic<int64_t> recLength_{0};
};

}  // namespace pd
