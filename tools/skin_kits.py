#!/usr/bin/env python3
"""Gera as pecas de todos os kits a partir das fotos reais do kit Forro (assets/photokits/forro):
cascos recoloridos no tom de cada kit (mantendo sombras e brilhos) e pratos em tons variados.
Saida: app/src/main/assets/art/<kit>/<peca>.webp (quadrado; geometria igual a PadArt.head)."""
import colorsys, math, os, re, sys
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
SRC = os.path.join(ROOT, "app/src/main/assets/photokits/forro")
OUT = os.path.join(ROOT, "app/src/main/assets/art")
S = 640          # lado do quadrado de saida
M = 1.8          # PadArt.MARGIN
R = S / (2 * M)  # raio da peca (pele/prato) dentro do quadrado
CYM = .82        # prato desenhado um pouco menor que a zona de toque, para nao cobrir os vizinhos


def load(n):
    return Image.open(os.path.join(SRC, f"pad_{n}.webp")).convert("RGBA")


def looks():
    txt = open(os.path.join(ROOT, "app/src/main/java/com/prodrums/mobile/Look.java"), encoding="utf-8").read()
    out = []
    for m in re.finditer(r'new Look\("(\w+)",[^\n]*?0x([0-9A-Fa-f]+),\s*0x([0-9A-Fa-f]+),\s*0x([0-9A-Fa-f]+),\s*0x([0-9A-Fa-f]+)', txt):
        out.append((m.group(1), int(m.group(3), 16) & 0xFFFFFF, int(m.group(4), 16) & 0xFFFFFF))
    return out


def lum(c):
    return .299 * (c >> 16 & 255) + .587 * (c >> 8 & 255) + .114 * (c & 255)


def rgb(c):
    return np.array([c >> 16 & 255, c >> 8 & 255, c & 255], np.float32)


_CACHE = {}


def shell_masks(im):
    if id(im) not in _CACHE:
        hsv = np.asarray(im.convert("RGB").convert("HSV")).astype(np.float32)
        h, s, v = hsv[..., 0] / 255 * 360, hsv[..., 1] / 255, hsv[..., 2] / 255
        w = np.clip((s - .30) / .20, 0, 1) * np.clip((v - .15) / .15, 0, 1)
        w *= np.clip(1 - np.abs(h - 110) / 55, 0, 1) ** .5            # so tons verdes
        _CACHE[id(im)] = (w, v)
    return _CACHE[id(im)]


def recolor_shell(im, c1, c2):
    """Troca o verde do casco por um degradê entre duas cores, preservando a luz da foto."""
    dark, light = (c1, c2) if lum(c1) < lum(c2) else (c2, c1)
    a = np.asarray(im).astype(np.float32)
    w, v = shell_masks(im)
    t = np.clip(v / .62, 0, 1)[..., None]
    ramp = rgb(dark) * (1 - t) + rgb(light) * t
    hi = np.clip((v - .62) / .38, 0, 1)[..., None] * .65           # realces vao para o branco
    ramp = ramp * (1 - hi) + 255 * hi
    a[..., :3] = a[..., :3] * (1 - w[..., None]) + ramp * w[..., None]
    return Image.fromarray(a.clip(0, 255).astype(np.uint8), "RGBA")


# tons de prato: multiplicador RGB, saturacao, brilho
TONES = [(1, 1, 1, 1, 1), (1.07, 1.0, .84, 1.05, 1), (.97, 1.0, 1.06, .22, 1.02), (1.0, .92, .85, 1.1, .64),
         (1.12, .84, .72, 1.1, 1), (.9, .95, 1.05, .3, .42), (1.0, 1.0, 1.0, 1.0, .8)]


def tone_cymbal(im, k):
    r, g, b, sat, val = TONES[k % len(TONES)]
    a = np.asarray(im).astype(np.float32)
    gray = a[..., :3].mean(-1, keepdims=True)
    a[..., :3] = gray + (a[..., :3] - gray) * sat
    a[..., :3] *= np.array([r, g, b], np.float32) * val
    return Image.fromarray(a.clip(0, 255).astype(np.uint8), "RGBA")


def place(src, cx, cy, k, tx, ty, rot=0):
    """Cola src (escala k) com o ponto (cx,cy) da foto em (tx,ty) do quadrado de saida."""
    w, h = max(1, round(src.width * k)), max(1, round(src.height * k))
    im = src.resize((w, h), Image.BICUBIC)
    canvas = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    canvas.alpha_composite(im, (round(tx - cx * k), round(ty - cy * k)))
    return canvas


def drum(src, hx, hy, rx):
    """Tambor: pele com centro (hx,hy) e raio horizontal rx na foto -> geometria de PadArt.head (-.12; .95)."""
    k = .95 * R / rx
    return place(src, hx, hy, k, S / 2, S / 2 - .12 * R)


def cymbal(src, rot=0):
    """Prato com a cupula (o ponto do pedestal) exatamente no centro da peca."""
    if rot:
        src = src.rotate(rot, resample=Image.BICUBIC, expand=True)
    arr = np.asarray(src)
    a = arr[..., 3] > 40
    ys, xs = np.nonzero(a)
    cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
    rad = (xs.max() - xs.min()) / 2
    red = (arr[..., 0] > 140) & (arr[..., 1] < 70) & (arr[..., 2] < 70) & a   # porca vermelha no topo da cupula
    if red.sum() > 20:
        ry, rx = np.nonzero(red)
        cx, cy = rx.mean(), ry.mean() + .05 * rad
    return place(src, cx, cy, R * CYM / rad, S / 2, S / 2)


def fit(src, size):
    a = np.asarray(src)[..., 3] > 40
    ys, xs = np.nonzero(a)
    cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
    return place(src, cx, cy, size / max(xs.max() - xs.min(), ys.max() - ys.min()), S / 2, S / 2)


SRC5, SRC6, SRC8 = load(5), load(6), load(8)


def anchored(src, k, ax, ay, tx, ty):
    """Cola src (escala k) com o ponto (ax,ay) da foto em (tx,ty)."""
    return place(src, ax, ay, k, tx, ty)


def kick_drum(kid):
    """Bumbo (render do proprio kit, sem o pedal antigo), de frente, com a pele no raio da peca."""
    im = Image.open(os.path.join(ROOT, "tools/kick_src", kid + ".webp")).convert("RGBA")
    a = np.asarray(im).copy()
    a[345:, :, 3] = 0                       # tira o pedalzinho do render
    im = Image.fromarray(a, "RGBA")
    return anchored(im, 1.15 * R / 188, 257, 250, S / 2, S / 2 - .32 * R)


def pedals():
    """Pedal duplo (foto), na frente do bumbo; metade esquerda e direita animam separadas."""
    src = load(1).crop((225, 0, 372, 512))
    a = np.asarray(src)[..., 3] > 40
    ys, xs = np.nonzero(a)
    k = 1.35 * R / (ys.max() - ys.min())
    full = anchored(src, k, (xs.min() + xs.max()) / 2, ys.max(), S / 2, S / 2 + 1.22 * R)
    arr = np.asarray(full).copy()
    left, right = arr.copy(), arr.copy()
    left[:, S // 2:, 3] = 0
    right[:, :S // 2, 3] = 0
    return Image.fromarray(left, "RGBA"), Image.fromarray(right, "RGBA")


def main():
    for idx, (kid, c1, c2) in enumerate(looks()):
        if kid == "forro":
            continue
        d = os.path.join(OUT, kid)
        os.makedirs(d, exist_ok=True)
        tom = recolor_shell(SRC5, c1, c2)
        snare = recolor_shell(SRC6, c1, c2)
        floor = recolor_shell(SRC8, c1, c2)
        pedL, pedR = pedals()
        pieces = {
            "tom": drum(tom, 235, 228, 200),
            "snare": drum(snare, 255, 248, 204),
            "floor": drum(floor, 256, 192, 232),
            "kick": kick_drum(kid),
            "kickpedL": pedL, "kickpedR": pedR,
            "pedal": fit(load(12), 2.0 * R),
            "hat": cymbal(tone_cymbal(load(13), idx * 3 + 3)),
            "crash": cymbal(tone_cymbal(load(13), idx * 3), -6),
            "crash2": cymbal(tone_cymbal(load(13), idx * 3 + 2), 12),
            "ride": cymbal(tone_cymbal(load(13), idx * 3 + 1), 8),
            "bell": cymbal(tone_cymbal(load(9), idx * 3 + 4)),
        }
        for name, im in pieces.items():
            im.save(os.path.join(d, name + ".webp"), quality=86, method=4)
        print(kid, "ok")


main()
