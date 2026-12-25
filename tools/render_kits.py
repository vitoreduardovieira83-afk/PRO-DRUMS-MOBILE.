#!/usr/bin/env python3
"""Renderiza as peças 3D de todos os kits em app/src/main/assets/art/<id>/<peça>.webp"""
import os, sys, time, zlib
from multiprocessing import Pool
sys.path.insert(0, os.path.dirname(__file__))
from parts import *
from kits_spec import KITS

OUT = os.path.join(os.path.dirname(__file__), "..", "app/src/main/assets/art")
EXTRA = ["bell", "pedal"]
PIECES = ["kick", "snare", "tom", "floor", "hat", "crash", "crash2", "ride"]

def make(spec, piece):
    s = dict(spec)
    s["tex_logo"] = text_tex("V-DRUMS", 150, FONT_I, italic=True)
    s["tex_series"] = text_tex(spec["series"], 64)
    s["tex_perf"] = text_tex("PERFORMANCE" if piece == "crash" else "CRASH SERIES", 70)
    s["tex_ride"] = text_tex("RIDE SERIES", 70)
    if piece == "kick": return kick(s, port=spec["id"] not in ("jazz", "vintage", "brushjazz"))
    if piece in ("snare", "tom", "floor"): return drum(s, piece, seed=zlib.crc32(spec["id"].encode()) % 50 + 3)
    if piece == "hat" or piece == "pedal": return cymbal(s, "hat", seed=41 if piece == "pedal" else 9)
    if piece == "bell": return cymbal(s, "splash", seed=53)
    if piece == "crash": return cymbal(s, "crash", tilt=-9, seed=11)
    if piece == "crash2": return cymbal(s, "crash", tilt=11, seed=23)
    return cymbal(s, "ride", seed=37)

def job(a):
    spec, piece = a
    d = os.path.join(OUT, spec["id"]); os.makedirs(d, exist_ok=True)
    f = os.path.join(d, piece + ".webp")
    if os.path.exists(f) and not os.environ.get("FORCE"): return f
    make(spec, piece).save(f, "WEBP", quality=86, method=4)
    return f

if __name__ == "__main__":
    only = sys.argv[1].split(",") if len(sys.argv) > 1 else None
    jobs = [(k, p) for k in KITS if not only or k["id"] in only for p in PIECES + (EXTRA if k.get("extras") else [])]
    t = time.time()
    with Pool(2) as pool:
        for i, f in enumerate(pool.imap_unordered(job, jobs)):
            if i % 16 == 0: print(i, len(jobs), round(time.time() - t), flush=True)
    print("pronto", round(time.time() - t), "s")
