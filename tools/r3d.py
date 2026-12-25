"""Renderizador 3D da bateria (numpy). Superfícies de revolução + cilindro deitado, marcha de raios
ortográfica, iluminação de estúdio com reflexos, texturas procedurais. Gera RGBA por peça."""
import math
import numpy as np
from scipy import ndimage as ndi
from PIL import Image, ImageDraw, ImageFont

F32 = np.float32
FONT_B = "/usr/share/fonts/truetype/google-fonts/Poppins-Bold.ttf"
FONT_I = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"

# ------------------------------------------------------------------ ruído
_lat = {}

def _lattice(seed):
    if seed not in _lat:
        g = np.random.default_rng(seed).random((384, 384)).astype(F32)
        g = ndi.gaussian_filter(g, 1.1, mode="wrap")
        g = (g - g.min()) / (g.max() - g.min())
        _lat[seed] = g
    return _lat[seed]

def vn(x, y, seed=1):
    """ruído de valor suave em [0,1]; x,y em células."""
    x, y = np.broadcast_arrays(np.asarray(x, F32), np.asarray(y, F32))
    return ndi.map_coordinates(_lattice(seed), [y % 384, x % 384],
                               order=1, mode="grid-wrap")

def fbm(x, y, seed=1, octs=4):
    s, a, f, tot = 0, 1.0, 1.0, 0
    for o in range(octs):
        s = s + a * vn(x * f + o * 17.3, y * f + o * 9.1, seed + o)
        tot += a; a *= .5; f *= 2.03
    return s / tot

def hash2(i, j, seed=0):
    h = (i.astype(np.int64) * 374761393 + j.astype(np.int64) * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF).astype(F32) / 65535

def worley(x, y, seed=0):
    """F1, F2 e id da célula mais próxima."""
    ix, iy = np.floor(x), np.floor(y)
    f1 = np.full(x.shape, 9, F32); f2 = f1.copy(); ident = np.zeros(x.shape, F32)
    for j in (-1, 0, 1):
        for i in (-1, 0, 1):
            cx, cy = ix + i, iy + j
            px = cx + hash2(cx, cy, seed); py = cy + hash2(cx, cy, seed + 7)
            d = np.hypot(x - px, y - py)
            lt = d < f1
            f2 = np.where(lt, f1, np.minimum(f2, d)); ident = np.where(lt, hash2(cx, cy, seed + 3), ident)
            f1 = np.where(lt, d, f1)
    return f1, f2, ident

def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)

def mixc(a, b, t):
    t = np.asarray(t, F32)[..., None] if np.ndim(t) else t
    return a + (b - a) * t

def rgb(h, scale=1.0):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], F32) / 255 * scale

def norm(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-6)

# ------------------------------------------------------------------ ambiente de estúdio
def softbox(az, el, caz, cel, w, h, soft):
    da = (az - caz + math.pi) % (2 * math.pi) - math.pi
    de = el - cel
    return smooth(w + soft, w - soft, np.abs(da)) * smooth(h + soft, h - soft, np.abs(de))

def env(d, rough, rim):
    """d: direções (n,3) mundo (x direita, y fundo, z cima). Retorna RGB."""
    az = np.arctan2(d[:, 0], -d[:, 1]); el = np.arcsin(np.clip(d[:, 2], -1, 1))
    s = .03 + rough * .9
    z = d[:, 2]
    base = np.where((z > 0)[:, None], mixc(rgb(0x0F1118), rgb(0x3C455C), np.clip(z, 0, 1) ** .6),
                    mixc(rgb(0x15161C), rgb(0x07080B), np.clip(-z * 2.5, 0, 1)))
    c = base
    c = c + softbox(az, el, math.radians(-38), math.radians(48), .30, .22, s)[:, None] * rgb(0xFFC890, 3.6)
    c = c + softbox(az, el, math.radians(62), math.radians(26), .10, .60, s)[:, None] * rgb(0x6FA8FF, 4.2)
    c = c + softbox(az, el, math.radians(-96), math.radians(12), .07, .50, s)[:, None] * (rim * 2.6 + .3)
    c = c + softbox(az, el, 0, math.radians(82), 3.2, .25, s)[:, None] * rgb(0xB8C8FF, .8)
    c = c + softbox(az, el, math.radians(180), math.radians(26), .55, .30, s)[:, None] * (rim * 3.6)
    c = c + softbox(az, el, math.radians(130), math.radians(8), .16, .18, s)[:, None] * (rim * 2.0)
    return c

KEY = norm(np.array([-.55, -.35, .76], F32))
FILL = norm(np.array([.7, -.3, .5], F32))
FILL2 = norm(np.array([-.9, .1, .3], F32))

def shade(n, view, alb, metal, rough, rim, ao=1.0, clear=0.0, f0=.045, emit=0):
    """modelo PBR simplificado. alb (n,3)."""
    ndv = np.clip((n * view).sum(-1), 0, 1)
    r = 2 * ndv[:, None] * n - view
    e = env(r, rough, rim)
    fres = f0 + (1 - f0) * (1 - ndv) ** 5
    kd = (((n * KEY).sum(-1) * .5 + .5) ** 2)[:, None] * rgb(0xFFEBD4, .72)
    kf = np.clip((n * FILL).sum(-1), 0, 1)[:, None] * rgb(0x6F9BFF, .75)
    amb = (.19 + .10 * np.clip(n[:, 2:3], 0, 1)) * rgb(0xB8C2DA)
    diff = alb * (kd + kf + amb) * ao[:, None] * (1 - metal)[:, None]
    spec_col = alb * metal[:, None] + (1 - metal[:, None])
    spec = e * spec_col * (fres * (1 - metal) + metal)[:, None] * (1 + 0 * clear)
    # brilho do filme (verniz sobre metal)
    return diff + spec * ao[:, None] ** .5 + emit

# ------------------------------------------------------------------ marcha de raios
class Ctx:
    def __init__(self, N, SS, phi_deg, unit_px, wc):
        self.N, self.SS = N, SS
        self.M = N * SS
        self.phi = math.radians(phi_deg)
        self.sin, self.cos = math.sin(self.phi), math.cos(self.phi)
        self.S = unit_px * SS      # pixels por unidade do mundo
        self.wc = wc               # w (altura na tela) do centro da imagem
        j, i = np.meshgrid(np.arange(self.M, dtype=F32), np.arange(self.M, dtype=F32))
        self.u = ((j + .5 - self.M / 2) / self.S).ravel()
        self.w = (self.wc - (i + .5 - self.M / 2) / self.S).ravel()
        self.view = np.array([0, -self.cos, self.sin], F32)

    def march(self, inside, zmax, steps=130):
        n = self.u.size
        hit = np.zeros(n, bool); zh = np.zeros(n, F32)
        idx = np.arange(n); zprev = np.full(n, zmax, F32)
        dz = zmax / steps
        for k in range(steps + 1):
            z = zmax - k * dz
            x = self.u[idx]; y = (self.w[idx] - z * self.cos) / self.sin
            ins = inside(x, y, np.full(idx.size, z, F32))
            if ins.any():
                sel = idx[ins]
                lo = np.full(sel.size, z, F32); hi = lo + dz
                xs = self.u[sel]
                for _ in range(8):
                    mid = (lo + hi) / 2
                    m_in = inside(xs, (self.w[sel] - mid * self.cos) / self.sin, mid)
                    lo = np.where(m_in, mid, lo)
                    hi = np.where(m_in, hi, mid)
                zh[sel] = lo
                hit[sel] = True
                idx = idx[~ins]
            if idx.size == 0:
                break
        x = self.u; y = (self.w - zh * self.cos) / self.sin
        return hit, x, y, zh


def text_tex(txt, size, font=FONT_B, color=(255, 255, 255), pad=8, italic=False):
    f = ImageFont.truetype(font, size)
    box = f.getbbox(txt)
    w, h = box[2] - box[0] + pad * 2, box[3] - box[1] + pad * 2
    im = Image.new("L", (w, h), 0)
    ImageDraw.Draw(im).text((pad - box[0], pad - box[1]), txt, font=f, fill=255)
    if italic:
        im = im.transform(im.size, Image.AFFINE, (1, .22, -h * .11, 0, 1, 0), Image.BICUBIC)
    return np.asarray(im, F32) / 255

def stamp(tex, x, y, cx, cy, w, ang=0.0):
    """amostra `tex` (alfa) centrada em (cx,cy) com largura w (unidades), rotação ang."""
    ca, sa = math.cos(ang), math.sin(ang)
    dx, dy = x - cx, y - cy
    lx = (dx * ca + dy * sa) / w + .5
    ly = .5 - (-dx * sa + dy * ca) / (w * tex.shape[0] / tex.shape[1])
    ok = (lx >= 0) & (lx < 1) & (ly >= 0) & (ly < 1)
    out = np.zeros(x.shape, F32)
    if ok.any():
        out[ok] = ndi.map_coordinates(tex, [ly[ok] * (tex.shape[0] - 1), lx[ok] * (tex.shape[1] - 1)], order=1)
    return out
