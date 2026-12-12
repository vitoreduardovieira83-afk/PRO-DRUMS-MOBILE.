// g++ -std=c++17 -O2 -pthread -I app/src/main/cpp tests/engine_test.cpp -o /tmp/t && /tmp/t
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include "engine.h"
using namespace pd;
#define CHECK(x) do { if (!(x)) { printf("FALHOU linha %d: %s\n", __LINE__, #x); exit(1); } } while (0)

static Bank* bank() {
    auto* b = new Bank();
    for (int s = 0; s < kSlots; ++s) {
        auto smp = std::make_shared<Sample>();
        smp->data.assign(2 * 96000, int16_t(3000));
        b->slot[s] = {{smp}};
    }
    return b;
}
static float peak(const std::vector<float>& v) { float p = 0; for (float x : v) p = std::max(p, std::fabs(x)); return p; }

int main() {
    std::vector<float> out(2 * 192);
    { Engine e; e.setBank(bank()); e.render(out.data(), 192); CHECK(peak(out) == 0);
      e.trigger(KICK, .8f); e.render(out.data(), 192);
      CHECK(out[0] != 0);  // soa no mesmo bloco, sem atraso extra
      for (int i = 0; i < 100; ++i) e.trigger(i % kSlots == HH_CLOSED ? SNARE : i % kSlots, 1);
      e.render(out.data(), 192); CHECK(e.activeVoices >= 90); CHECK(peak(out) <= 1.f); }
    { Engine e; e.setBank(bank()); e.trigger(HH_OPEN, 1); e.render(out.data(), 192);
      e.trigger(HH_PEDAL, .5f); for (int i = 0; i < 40; ++i) e.render(out.data(), 192);
      CHECK(e.activeVoices == 1); }  // o aberto foi abafado, resta o pedal
    { Engine e; e.setBank(bank()); e.startRecording(); e.render(out.data(), 192);
      e.render(out.data(), 192); e.trigger(SNARE, .5f); e.render(out.data(), 192); e.stopRecording();
      e.render(out.data(), 192);
      auto r = e.recorded(); CHECK(r.size() == 1 && r[0].time == 384 && r[0].slot == SNARE);
      CHECK(e.recordedLength() == 576);
      auto* q = new Sequence(); q->events = {{1000, TOM1, 1}}; q->length = 2000;
      Engine f; f.setBank(bank()); f.setSequence(q); f.play();
      std::vector<float> big(2 * 4096); f.render(big.data(), 4096);
      CHECK(big[2 * 999] == 0 && big[2 * 1000] != 0); CHECK(!f.playing); }
    { Engine e; e.metronome = true; e.bpm = 120; std::vector<float> a(2 * 48000); e.render(a.data(), 48000);
      int clicks = 0, quiet = 1000;
      for (int i = 0; i < 48000; ++i) { if (std::fabs(a[2 * i]) > .02f) { if (quiet >= 1000) ++clicks; quiet = 0; } else ++quiet; }
      CHECK(clicks == 2); }
    { Engine e; e.setBank(bank()); e.render(out.data(), 192); e.setBank(bank()); e.render(out.data(), 192);
      e.setBank(bank()); e.render(out.data(), 192); }
    { Engine e; e.setBank(bank()); for (int i = 0; i < kVoices; ++i) e.trigger(i % 7, 1);
      auto t0 = std::chrono::steady_clock::now();
      for (int i = 0; i < 200; ++i) e.render(out.data(), 192);
      double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - t0).count();
      printf("160 vozes: %.3f ms por bloco de 4 ms (neste PC)\n", ms / 200); }
    puts("todos os testes passaram");
}
