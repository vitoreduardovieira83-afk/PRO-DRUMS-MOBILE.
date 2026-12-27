#!/usr/bin/env python3
"""Monta os kits do app a partir de gravações reais de bateria (licença CC0).

Uso: python3 tools/build_kits.py --cache <pasta> --out app/src/main/assets/kits
Requer: git, ffmpeg, numpy. Baixa apenas os arquivos realmente usados.
"""
import argparse, os, re, subprocess, sys, wave
import numpy as np

SR = 48000
REPOS = {
    "studio": ("virtuosity_drums", "9f04cf9a734527edfbb0a4eee1f674e45bbf71bc"),
    "rock": ("karoryfer.big-rusty-drums", "f07ce00df34a46b6b08375be56fe116cf15782bc"),
    "modern": ("karoryfer.unruly-drums", "9bf75c2a1392f190cd1c264645653629f0b3a097"),
    "jazz": ("karoryfer.swirly-drums", "c40dafe0011cb2e54c0c220ff0fa308a11fc60f5"),
    "frank": ("karoryfer.frankensnare", "9151c2d79fcbb73c65d63f78918d4ba7abc91a81"),
}
# slot: (camadas de intensidade, repetições, duração máxima em s, pico alvo)
SLOTS = {
    "kick": (5, 2, 1.2, .95), "snare": (7, 2, 1.3, .90), "snare_rim": (4, 2, 1.4, .92),
    "snare_side": (3, 2, .8, .65), "tom1": (4, 2, 1.8, .82), "tom2": (4, 2, 2.0, .84),
    "floor": (4, 2, 2.4, .86), "hh_closed": (5, 2, .7, .55), "hh_half": (3, 2, 1.6, .55),
    "hh_open": (3, 2, 3.0, .60), "hh_pedal": (3, 2, .5, .45), "crash1": (3, 2, 5.0, .75),
    "crash2": (3, 2, 5.0, .75), "ride": (4, 2, 3.5, .60), "bell": (3, 2, 2.8, .65),
}

def studio():
    def v(name, *mics):
        out = []
        for mic, gain in mics:
            d = name.split("_")[0]
            out.append((f"Samples/{mic}/{d}/{mic}_{name}", "", gain))
        return ("studio", out)
    k, s, c = (("kickmic", 1.0), ("oh", .8)), (("snaremic", .8), ("oh", 1.0)), (("oh", 1.0),)
    t = (("oh", 1.0), ("room", .35))
    return {
        "kick": v("kick_snoff", *k), "snare": v("snare_center", *s),
        "snare_rim": v("snare_rimshot", *s), "snare_side": v("snare_crossstick", *s),
        "tom1": v("htom_center", *t), "tom2": v("ltom_offcenter", *t), "floor": v("ltom_center", *t),
        "hh_closed": v("hh_closed", *c), "hh_half": v("hh_half", *c), "hh_open": v("hh_open", *c),
        "hh_pedal": v("hh_pedal", *c), "crash1": v("crash_crash", *c), "crash2": v("crash_sizzle", *c),
        "ride": v("ride_ride", *c), "bell": v("ride_bell", *c),
    }

def rock():
    def v(folder, name, *mics):
        return ("rock", [(f"Samples/{folder}/{m}/{name}", "", g) for m, g in mics])
    d = (("cl", 1.0), ("oh", .8)); sn = (("top", .9), ("oh", 1.0))
    return {
        "kick": v("kick_24/kick", "k", ("kick", 1.0), ("oh", .7)),
        "snare": v("snare_14/center", "sn_center", *sn),
        "snare_rim": v("snare_14/rimshot", "sn_rims", *sn),
        "snare_side": v("snare_14/sidestick", "sn_ss", *sn),
        "tom1": v("tom_14/center", "t14", *d), "tom2": v("tom_15/center", "t15", *d),
        "floor": v("tom_18/center", "t18", *d),
        "hh_closed": v("hihat_14/cl", "ht_cl", *d), "hh_half": v("hihat_14/ho", "ht_ho", *d),
        "hh_open": v("hihat_14/open", "ht_open", *d), "hh_pedal": v("hihat_14/chik", "ht_chik", *d),
        "crash1": v("crash_17/cr", "cr", *d), "crash2": v("crash_sizzle_17/cr", "crs", *d),
        "ride": v("ride_22/rd", "rd", *d), "bell": v("ride_22/bl", "rd_bl", *d),
    }

def modern():
    def v(inst, name, *mics):
        return ("modern", [(f"Samples/{inst}/{m}/rr*/{name}", "", g) for m, g in mics])
    sn = (("top", .9), ("ohl", .6), ("ohr", .6)); c = (("cl", .8), ("oh", 1.0))
    h = (("cl", .8), ("ohl", .6), ("ohr", .6))
    return {
        "kick": v("k20", "kick_clean", ("in", 1.0), ("out", .6), ("oh", .5)),
        "snare": v("s14", "s14_center", *sn), "snare_rim": v("s14", "s14_rimshot", *sn),
        "snare_side": v("s14", "s14_sstick", *sn),
        "tom1": v("s13", "s13_tom_clean", *sn), "tom2": v("s14", "s14_tom_clean", *sn),
        "floor": v("s22", "s22_tom_clean", *sn),
        "hh_closed": v("h14", "hh_closed_tip", *h), "hh_half": v("h14", "hh_half_tip", *h),
        "hh_open": v("h14", "hh_open_tip", *h), "hh_pedal": v("h14", "hh_footchik", *h),
        "crash1": v("c16", "cr_edge", *c), "crash2": v("c16", "cr_bow", *c),
        "ride": v("r20", "ride_bow", *c), "bell": v("r20", "ride_bell", *c),
    }

def jazz():
    def v(folder, name, *suffixes):
        return ("jazz", [(f"Samples/{folder}/{name}", s, g) for s, g in suffixes])
    one = ("", 1.0); sn = (("_top", 1.0), ("_btm", .5))
    k = v("marching_kick", "marching_kick", ("_beater", 1.0), ("_reso", .7))
    return {
        "kick": k, "snare": v("snare_main", "snare_hit", *sn),
        "snare_rim": v("snare_edge", "snare_edge", *sn), "snare_side": studio()["snare_side"],
        "tom1": v("tom_mhi", "tom_mhi", one), "tom2": v("tom_mlow", "tom_mlow", one),
        "floor": v("tom_floor", "tom_floor", one),
        "hh_closed": v("hat_closed", "hh_closed", one), "hh_half": v("hat_half", "hh_half", one),
        "hh_open": v("hat_open", "hh_open", one), "hh_pedal": v("hat_foot", "hh_foot", one),
        "crash1": v("crash", "crash", one), "crash2": v("china", "china", one),
        "ride": v("ride", "ride", one), "bell": rock()["bell"],
    }

def bank(folder, name="sn", side=True):
    """Banco só de caixa (Frankensnare, CC0): caixas reais de tamanhos e timbres diferentes."""
    def build():
        mics = (("top", .9), ("oh", .8), ("btm", .35))
        out = {"snare": ("frank", [(f"Samples/{folder}/{m}/{name}", "", g) for m, g in mics])}
        if side:
            out["snare_side"] = ("frank", [(f"Samples/{folder}/{m}/ss", "", g) for m, g in mics[:2]])
        return out
    return build

BANKS = {"sn10": bank("10_basic"), "sn12": bank("12_basic"), "sn13": bank("13b_basic"),
         "sn14p": bank("14p_basic"), "sn14d": bank("14d_basic"), "sn16": bank("16_basic"),
         "sn22": bank("22_basic"), "snbrush": bank("10_brush", "sb", side=False)}
SETS = {"studio": studio, "rock": rock, "modern": modern, "jazz": jazz, **BANKS}
# Bancos de caixa são menores: menos camadas e repetições.
BANK_SLOTS = {"snare": (5, 2, 1.2, .90), "snare_side": (3, 1, .7, .65)}

def git(repo_dir, *args):
    return subprocess.run(["git", "-C", repo_dir, *args], check=True, capture_output=True, text=True).stdout

class Repo:
    def __init__(self, cache, key):
        name, rev = REPOS[key]
        self.dir = os.path.join(cache, name)
        if not os.path.isdir(self.dir):
            print("baixando índice de", name, flush=True)
            subprocess.run(["git", "clone", "-q", "--filter=blob:none", "--no-checkout",
                            f"https://github.com/sfzinstruments/{name}", self.dir], check=True)
        self.rev = rev
        self.files = git(self.dir, "ls-tree", "-r", "--name-only", rev).splitlines()

    def fetch(self, paths):
        missing = [p for p in paths if not os.path.exists(os.path.join(self.dir, p))]
        for i in range(0, len(missing), 200):
            git(self.dir, "checkout", "-q", self.rev, "--", *missing[i:i + 200])

    def find(self, prefix, suffix):
        """{camada: {repetição: caminho}}"""
        head, name = prefix.rsplit("/", 1)
        d = re.escape(head).replace(re.escape("rr*"), r"rr\d+")
        rx = re.compile(rf"^{d}/{re.escape(name)}(?:_(?:vl|dl)(\d+))?(?:_rr(\d+))?{re.escape(suffix)}\.(?:flac|wav)$")
        out = {}
        for f in self.files:
            m = rx.match(f)
            if m:
                out.setdefault(int(m[1] or 1), {})[int(m[2] or 1)] = f
        return out

def decode(path):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"],
                         check=True, capture_output=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, 2)

def spread(seq, n):
    if len(seq) <= n:
        return list(seq)
    return [seq[round(i * (len(seq) - 1) / (n - 1))] for i in range(n)]

def build(out, cache):
    repos = {}
    for set_name, factory in SETS.items():
        os.makedirs(os.path.join(out, set_name), exist_ok=True)
        for slot, (repo_key, mics) in factory().items():
            nl, nr, max_s, peak = (BANK_SLOTS if set_name in BANKS else SLOTS)[slot]
            repo = repos.get(repo_key) or repos.setdefault(repo_key, Repo(cache, repo_key))
            found = [(repo.find(p, s), g) for p, s, g in mics]
            found = [(f, g) for f, g in found if f]
            if not found:
                sys.exit(f"ERRO: nenhum arquivo para {set_name}/{slot}: {mics[0][0]}")
            main = found[0][0]
            # Amostra candidatas e ordena pela intensidade medida, não pelo nome.
            cands = spread(sorted(main), nl * 2)
            repo.fetch([main[v][min(main[v])] for v in cands])
            energy = {v: float(np.abs(decode(os.path.join(repo.dir, main[v][min(main[v])]))).max()) for v in cands}
            layers = spread(sorted(cands, key=energy.get), nl)
            takes = []
            for li, vl in enumerate(layers):
                for ri, rr in enumerate(sorted(main[vl])[:nr]):
                    paths = [(f.get(vl, {}).get(rr), g) for f, g in found]
                    paths = [(p, g) for p, g in paths if p]
                    repo.fetch([p for p, _ in paths])
                    parts = [decode(os.path.join(repo.dir, p)) * g for p, g in paths]
                    mix = np.zeros((max(map(len, parts)), 2), np.float32)
                    for a in parts:
                        mix[:len(a)] += a
                    # Remove o silêncio inicial: cada milissegundo aqui vira latência.
                    env = np.abs(mix).max(axis=1)
                    start = max(0, int(np.argmax(env > env.max() * .02)) - 24)
                    mix = mix[start:start + int(max_s * SR)].copy()
                    fade = min(len(mix), int(SR * min(.4, max_s * .15)))
                    mix[-fade:] *= np.linspace(1, 0, fade, dtype=np.float32)[:, None] ** 2
                    mix[:12] *= np.linspace(0, 1, 12, dtype=np.float32)[:len(mix[:12]), None]
                    takes.append((li, ri, mix))
            # Normaliza o instrumento inteiro (preserva a dinâmica entre camadas).
            scale = peak / max(float(np.abs(m).max()) for _, _, m in takes)
            for li, ri, mix in takes:
                with wave.open(os.path.join(out, set_name, f"{slot}-{li}-{ri}.wav"), "wb") as w:
                    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
                    w.writeframes((mix * scale * 32767).astype("<i2").tobytes())
            print(f"{set_name:7s} {slot:11s} {len(layers)} camadas, {len(takes)} amostras", flush=True)
        if set_name not in BANKS:
            make_splash(os.path.join(out, set_name))


def make_splash(d, pitch=1.7, seconds=1.5):
    """Splash de 10": o crash 1 do mesmo conjunto, uma oitava e meia acima, mais curto e seco (sem sample inventado)."""
    for f in sorted(os.listdir(d)):
        m = re.match(r"crash1-(\d+)-(\d+)\.wav$", f)
        if not m:
            continue
        with wave.open(os.path.join(d, f), "rb") as w:
            raw = np.frombuffer(w.readframes(w.getnframes()), "<i2").reshape(-1, 2).astype(np.float32) / 32768
        idx = np.arange(0, len(raw) - 1, pitch)
        lo = idx.astype(int)
        frac = (idx - lo)[:, None].astype(np.float32)
        out = raw[lo] * (1 - frac) + raw[lo + 1] * frac            # reamostra: mais agudo e mais curto
        out = out[:int(seconds * SR)]
        t = np.arange(len(out), dtype=np.float32) / SR
        out *= np.exp(-t / .55)[:, None]                              # corpo seco de splash
        out *= .8 / max(1e-6, float(np.abs(out).max())) * min(1.0, float(np.abs(raw).max()) / .75)
        with wave.open(os.path.join(d, f"bell-{m[1]}-{m[2]}.wav"), "wb") as w:
            w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((out * 32767).clip(-32767, 32767).astype("<i2").tobytes())

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="app/src/main/assets/kits")
    ap.add_argument("--cache", default=".sample-cache")
    a = ap.parse_args()
    os.makedirs(a.cache, exist_ok=True)
    build(a.out, a.cache)
