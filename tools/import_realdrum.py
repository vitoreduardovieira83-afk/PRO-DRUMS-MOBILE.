#!/usr/bin/env python3
"""Converte um pacote .realdrum (zip com kit.xml, pad_N.png/mp3, fundo) para os assets do V-DRUMS.

uso: import_realdrum.py <pasta extraida> <id do kit>
saida: app/src/main/assets/photokits/<id>/ (bg.webp, thumb.webp, pad_N.webp, pad_N.wav, layout.txt)
O layout.txt tem uma linha por peca:
 arquivo|nome|slot|x|y|w|h|rot(graus)|ordem|volume|cx|cy|raio|tipo|bx0|by0|bx1|by1
x,y,w,h sao fracoes da tela de projeto (2:1); cx,cy,raio descrevem o centro da pele
(fracoes da imagem da peca); tipo: k = pedal de bumbo, p = pedal, c = prato, h = prato do chimbal, d = tambor; bx0..by1 = caixa que envolve a parte visivel da imagem.
"""
import math, os, subprocess, sys
import xml.etree.ElementTree as ET
import numpy as np
from PIL import Image

src, kid = sys.argv[1], sys.argv[2]
out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "photokits", kid)
os.makedirs(out, exist_ok=True)

NAMES = {1: "Bumbo 1 (pedal)", 2: "Bumbo 2 (pedal)", 3: "Tom RTT", 4: "Tom 2", 5: "Tom 1", 6: "Caixa", 7: "Tom 3",
         8: "Surdo", 9: "Splash", 10: "Caixa RVB", 11: "China", 12: "Chimbal aberto (pedal)",
         13: "Chimbal fechado (prato)", 14: "Prato"}
# Um slot de som do motor por peca. Os chimbais ficam nos slots de chimbal (o fechado corta o aberto);
# o segundo bumbo usa o slot do pedal de chimbal, que fica livre neste kit.
SLOTS = {1: 0, 6: 1, 10: 2, 5: 3, 3: 4, 4: 5, 8: 6, 13: 7, 12: 9, 2: 10, 9: 11, 11: 12, 14: 13, 7: 14}

root = ET.parse(os.path.join(src, "kit.xml")).getroot()
lines = []
pads = []
for p in root.findall("pad"):
    n = int(p.find("file").text.split("_")[1])
    g = lambda k: float(p.find(k).text)
    pads.append((n, p, g))
    im = Image.open(os.path.join(src, f"pad_{n}.png")).convert("RGBA")
    im.save(os.path.join(out, f"pad_{n}.webp"), quality=88, method=6)
    a = np.asarray(im)[:, :, 3] > 40
    ys, xs = np.nonzero(a)
    cx, cy = xs.mean() / im.width, ys.mean() / im.height
    radius = math.sqrt(a.sum() / math.pi) / im.width
    wav = os.path.join(out, f"pad_{n}.wav")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", os.path.join(src, f"pad_{n}.mp3"),
                    "-ar", "48000", "-ac", "2", "-c:a", "pcm_s16le", "-map_metadata", "-1",
                    "-flags", "+bitexact", "-fflags", "+bitexact", "-f", "wav", wav], check=True)
    with open(wav, "rb") as f:
        h = f.read(48)
    assert h[36:40] == b"data", f"cabecalho nao canonico em {wav}"
    rot = math.degrees(g("rotation"))  # o XML guarda em radianos
    bx0, bx1, by0, by1 = xs.min() / im.width, (xs.max() + 1) / im.width, ys.min() / im.height, (ys.max() + 1) / im.height
    # k = pedal de bumbo, p = outro pedal, c = prato (balança no pedestal), d = tambor
    kind = "k" if p.find("type").text.startswith("kick") else "p" if n == 12 else "h" if n == 13 else "c" if n in (9, 11, 14) else "d"
    lines.append((g("order"), f"pad_{n}|{NAMES[n]}|{SLOTS[n]}|{g('posX'):.5f}|{g('posY'):.5f}|{g('width'):.5f}|"
                              f"{g('height'):.5f}|{rot:.4f}|{g('order'):.0f}|{g('volume') / 90:.3f}|"
                              f"{cx:.4f}|{cy:.4f}|{radius:.4f}|{kind}|{bx0:.4f}|{by0:.4f}|{bx1:.4f}|{by1:.4f}"))
lines.sort()
with open(os.path.join(out, "layout.txt"), "w") as f:
    f.write("\n".join(l for _, l in lines) + "\n")

bg = Image.open(os.path.join(src, "fundo2x.jpg")).convert("RGB")
bg.save(os.path.join(out, "bg.webp"), quality=80, method=6)
# miniatura: o proprio kit montado
W, H = 320, 160
th = bg.resize((W, H))
for _, l in lines:
    f = l.split("|")
    im = Image.open(os.path.join(out, f[0] + ".webp")).convert("RGBA")
    w, h = max(1, int(float(f[5]) * W)), max(1, int(float(f[6]) * H))
    im = im.resize((w, h)).rotate(-float(f[7]), expand=True, resample=Image.BICUBIC)
    cxp, cyp = (float(f[3]) + float(f[5]) / 2) * W, (float(f[4]) + float(f[6]) / 2) * H
    th.paste(im, (int(cxp - im.width / 2), int(cyp - im.height / 2)), im)
th.save(os.path.join(out, "thumb.webp"), quality=82)
print("ok", len(lines), "pecas")
