"""Peças 3D: tambor, bumbo, prato. Cada função devolve uma imagem RGBA PIL (N x N)."""
import math
import numpy as np
from scipy import ndimage as ndi
from PIL import Image
from r3d import *

PHI = 61.0
UNIT = 1.16 / .95   # bitmap meia-largura em unidades do raio do casco


def to_image(ctx, hit, col, shadow=True):
    M = ctx.M
    a = hit.reshape(M, M).astype(F32)
    c = np.clip(col, 0, 1.6).reshape(M, M, 3)
    c = (c / (1 + .18 * np.maximum(c - 1, 0))).clip(0, 1) ** (1 / 1.12)
    pm = np.dstack([c * a[..., None], a])
    if shadow:
        sh = ndi.shift(a, (M * .035, M * .02), order=1)
        sh = ndi.gaussian_filter(sh, M * .018) * .62
        under = np.dstack([np.zeros((M, M, 3), F32), sh])
        pm = pm + under * (1 - a[..., None])
    n = ctx.N
    img = np.asarray(Image.fromarray((pm * 255).astype(np.uint8), "RGBA").resize((n, n), Image.LANCZOS), F32) / 255
    # Lanczos sobre pré-multiplicado: o pré-multiplicado ficou nos canais RGB
    al = img[..., 3:4]
    rgb_ = np.where(al > 1e-3, img[..., :3] / np.maximum(al, 1e-3), 0).clip(0, 1)
    return Image.fromarray((np.dstack([rgb_, al]) * 255).astype(np.uint8), "RGBA")


def revolve(rg, top, low):
    top = np.asarray(top, F32); low = np.asarray(low, F32)
    dtop = np.gradient(top, rg)
    def inside(r, z):
        return (z <= np.interp(r, rg, top, right=-9)) & (z >= np.interp(r, rg, low, right=9))
    return inside, dtop


# ------------------------------------------------------------------ acabamentos do casco
def finish_color(f, a, b, seed):
    """a: coordenada em volta (0..1 dá a volta), b: altura 0..1. Retorna (alb, metal, rough, bump)."""
    p = f["kind"]; c1 = rgb(f.get("c1", 0x1A1A1E)); c2 = rgb(f.get("c2", f.get("c1", 0x1A1A1E)))
    n = a.size
    one = np.ones(n, F32)
    metal = one * f.get("metal", 0.0); rough = one * f.get("rough", .12); bump = np.zeros(n, F32)
    th = a * 2 * math.pi
    if p == "wood":
        g = fbm(a * 5, b * .8, seed, 3)
        rings = .5 + .5 * np.sin((a * 40 + g * 9) * 1.0 + b * 3)
        fine = vn(a * 160, b * 6, seed + 5)
        t = np.clip(.35 * rings + .45 * fine + .25 * g, 0, 1)
        alb = mixc(c1, c2, t); bump = (fine - .5) * .004
    elif p == "fade":
        t = smooth(.0, 1.0, 1 - b) ** .8
        alb = mixc(c1, c2, t) * (.92 + .16 * fbm(a * 30, b * 3, seed, 2))[:, None]
    elif p == "sparkle":
        base = mixc(c1, c2, smooth(0, 1, 1 - b) * f.get("fade", .6))
        cell = a * 520; cy = b * 260
        f1, _, idn = worley(cell, cy, seed)
        glit = (idn > .55) & (f1 < .55)
        alb = np.where(glit[:, None], mixc(base, rgb(0xFFFFFF), .30 + .55 * idn)[:, None][:, 0] if False else
                       mixc(base, rgb(0xFFFFFF), (.10 + .40 * idn)), base * .8)
        bump = np.where(glit, (idn - .7) * .05, 0)
    elif p == "pearl":
        g = fbm(a * 14, b * 7, seed, 4)
        alb = mixc(c1, c2, g) * (.9 + .12 * vn(a * 200, b * 100, seed))[:, None]
        sh = .5 + .5 * np.sin(a * 6 + g * 6)
        alb = alb + (sh[:, None] * rgb(0xDFF4FF, .10))
    elif p == "solid":
        alb = mixc(c1, c2, smooth(0, 1, 1 - b) * f.get("fade", 0)) * one[:, None]
    elif p == "carbon":
        u = a * 360; v = b * 120
        tw = ((np.floor(u) + np.floor(v)) % 2)
        diag = np.sin((u + v) * math.pi) * .5 + .5
        stripe = np.where(tw > 0, diag, 1 - diag)
        alb = mixc(rgb(0x050506), rgb(0x2E3036), stripe * .8 + .1 * vn(u * .3, v * .3, seed))
        rough = one * .18; bump = (stripe - .5) * .004
    elif p == "flames":
        base = rgb(f["c1"]) * one[:, None]
        w = fbm(a * 9, b * 3.5 - 0, seed, 5)
        flame = smooth(.0, 1.0, (1 - b) * 1.5 + (w - .5) * 1.5 - .45)
        core = smooth(.6, 1.0, flame)
        alb = mixc(base, rgb(f["c2"]), flame)
        alb = mixc(alb, rgb(0xFFE08A), core * .9)
    elif p == "galaxy":
        w1 = fbm(a * 5, b * 3, seed, 5); w2 = fbm(a * 9 + 4, b * 5, seed + 11, 4)
        alb = mixc(rgb(0x070516), c1, smooth(.35, .8, w1)); alb = mixc(alb, c2, smooth(.5, .9, w2) * .8)
        st = hash2(np.floor(a * 700), np.floor(b * 350), seed)
        alb = alb + (st > .993)[:, None] * rgb(0xFFFFFF, 1.0)
    elif p == "camo":
        w = fbm(a * 12, b * 6, seed, 3); w2 = fbm(a * 12 + 8, b * 6, seed + 5, 3)
        cols = [rgb(0x2B3320), rgb(0x4A5A32), rgb(0x1A1F14), rgb(0x6C6A48)]
        q = np.floor(w * 3.2).clip(0, 2).astype(int) + (w2 > .55)
        alb = np.stack([cols[i] for i in range(4)])[q.clip(0, 3)]; rough = one * .55
    elif p == "chrome":
        alb = mixc(c1, c2, vn(a * 6, b * 60, seed) * f.get("brush", 0)) ; metal = one * .96; rough = one * f.get("rough", .03)
        bump = (vn(a * 400, b * 8, seed) - .5) * f.get("brush", 0) * .006
    elif p == "lava":
        f1, f2, _ = worley(a * 14, b * 7, seed)
        crack = smooth(.10, .0, f2 - f1)
        alb = mixc(rgb(0x0B0A0A) * one[:, None], rgb(0x2A1F1C), fbm(a * 20, b * 10, seed))
        alb = mixc(alb, rgb(f["c1"]), crack) ; emit = crack
        alb = alb + crack[:, None] * rgb(0xFFB040, .5); rough = one * .35
    elif p == "holo":
        g = fbm(a * 4, b * 2.5, seed, 4)
        h = (g * 2.2 + b * .6) % 1.0
        alb = np.stack([.5 + .5 * np.cos(2 * math.pi * (h + o)) for o in (0, .33, .67)], -1).astype(F32) * .85 + .05
        metal = one * .8; rough = one * .08
    elif p == "hex":
        f1, f2, idn = worley(a * 60, b * 24, seed)
        edge = smooth(.0, .12, f2 - f1)
        alb = mixc(rgb(0x0A0A0A), mixc(c1, c2, idn), edge * .95 + .05)
        metal = one * .5; rough = one * .22; bump = (edge - .5) * .006
    elif p == "checker":
        q = (np.floor(a * 40) + np.floor(b * 14)) % 2
        alb = np.where(q[:, None] > 0, c1, c2) * one[:, None]
    elif p == "grid":
        gx = np.abs((a * 60) % 1 - .5); gy = np.abs((b * 18) % 1 - .5)
        line = np.maximum(smooth(.44, .5, gx), smooth(.44, .5, gy))
        col = mixc(c1, c2, a)
        alb = rgb(0x05070C) * one[:, None] + line[:, None] * col * 1.4 + .05 * rgb(0x0A1020)
    elif p == "stripes":
        q = np.abs((a * 24) % 1 - .5) < .07
        alb = np.where(q[:, None], c2, c1) * one[:, None]
    elif p == "burst":
        t = smooth(0, 1, np.abs(b - .5) * 2)
        g = fbm(a * 5, b * .8, seed, 3)
        alb = mixc(c1, c2, np.clip(t ** .9 + (g - .5) * .3, 0, 1)) * (.92 + .1 * vn(a * 150, b * 5, seed))[:, None]
        bump = (vn(a * 160, b * 6, seed + 3) - .5) * .003
    elif p == "marble":
        w = fbm(a * 6, b * 3, seed, 5)
        v = np.abs(np.sin((w * 9 + b * 2) * math.pi))
        alb = mixc(c1, c2, smooth(.0, .35, v) * .7 + .15)
    else:
        alb = c1 * one[:, None]
    emit = 0
    return alb.astype(F32), metal, rough, bump


# ------------------------------------------------------------------ materiais de aro/ferragem
HOOPS = {"chrome": (0xCDD3DC, .98, .035), "black": (0x24262B, .9, .12), "gold": (0xD9B35C, .97, .05),
         "copper": (0xC27A52, .96, .07), "red": (0xB01824, .9, .06), "brass": (0xB5944A, .96, .09),
         "blue": (0x2850C8, .9, .06), "nickel": (0x9AA0A8, .95, .12)}


def head_color(kind, x, y, r, seed, logo, inkc, shell_alb):
    n = x.size
    one = np.ones(n, F32)
    if kind == "black":
        alb = rgb(0x0E0F12) * one[:, None] * (1 + .5 * vn(x * 60, y * 60, seed + 2))[:, None]; rough = one * .25
    elif kind == "smoke":
        alb = rgb(0x24262C) * one[:, None]; rough = one * .1
    elif kind == "calf":
        g = fbm(x * 5, y * 5, seed, 4)
        alb = mixc(rgb(0xE9D8AE), rgb(0xBE9E62), smooth(.35, .8, g) * .8); rough = one * .45
    elif kind == "clear":
        alb = rgb(0xCFD3DE) * one[:, None]; rough = one * .05
    else:  # coated
        alb = rgb(0xE4E3DE) * one[:, None] * (.93 + .1 * fbm(x * 90, y * 90, seed, 2))[:, None]
        rough = one * .4
    return alb, rough


def drum(spec, kind, N=512, SS=2, seed=5):
    """kind: tom | snare | floor"""
    H = {"tom": .80, "snare": .62, "floor": .98}[kind]
    ctx = Ctx(N, SS, PHI, N / 2 / UNIT, (H * math.cos(math.radians(PHI))) - .12 * UNIT)
    rg = np.linspace(0, 1.2, 2400, dtype=F32)
    hooph = {"snare": .045, "tom": .05, "floor": .05}[kind]
    top = np.zeros_like(rg); low = np.zeros_like(rg)
    head = rg < .885
    top[head] = H - .012 + .02 * (rg[head] / .885) ** 4
    hz = (rg >= .885) & (rg < 1.06)
    q = np.clip((rg[hz] - .97) / .09, -1, 1)
    top[hz] = H + .012 + hooph * np.sqrt(1 - q ** 2) + .012 * (q < 0)
    top[(rg >= 1.0) & (rg < 1.06)] = top[(rg >= 1.0) & (rg < 1.06)] - .01
    top[rg >= 1.06] = -9
    shell = (rg >= .885) & (rg < 1.0)
    top[shell] = np.maximum(top[shell], H + .012)
    low[(rg >= 1.0) & (rg < 1.06)] = H - .05
    inside, dtop = revolve(rg, top, low)
    hit, x, y, z = ctx.march(lambda x, y, z: inside(np.hypot(x, y), z), H + .12, 140)
    h = np.flatnonzero(hit)
    x, y, z = x[h], y[h], z[h]
    r = np.hypot(x, y); th = np.arctan2(y, x)
    t_r = np.interp(r, rg, top)
    on_top = z >= t_r - .003
    sl = np.interp(r, rg, dtop)
    rhat = np.stack([x / np.maximum(r, 1e-5), y / np.maximum(r, 1e-5), np.zeros_like(r)], -1)
    n_top = norm(np.stack([-sl * rhat[:, 0], -sl * rhat[:, 1], np.ones_like(r)], -1))
    # parede: sinal pela presença de sólido à frente
    out_side = inside(np.maximum(r - .004, 0), z)
    n_wall = rhat * np.where(out_side, 1, -1)[:, None]
    nrm = np.where(on_top[:, None], n_top, n_wall)
    k = h.size
    alb = np.zeros((k, 3), F32); metal = np.zeros(k, F32); rough = np.full(k, .15, F32)
    ao = np.ones(k, F32)
    hoop_col, hoop_m, hoop_r = HOOPS[spec["hoop"]]
    hc = rgb(hoop_col)
    zone_head = on_top & (r < .885)
    zone_hoop = ~zone_head & (r >= .885) & (z > H - .06)
    zone_wall = ~zone_head & ~zone_hoop
    a_ = (th / (2 * math.pi)) % 1
    # parede
    wi = np.flatnonzero(zone_wall)
    if wi.size:
        b = np.clip(z[wi] / H, 0, 1)
        al, me, ro, bp = finish_color(spec["fin"], a_[wi], b, seed)
        alb[wi], metal[wi], rough[wi] = al, me, ro
        # ferragens: cantoneiras e parafusos de afinação
        nl = 6 if kind != "tom" else 5
        for li in range(nl):
            ang = 2 * math.pi * li / nl + math.pi / nl
            d = np.abs(((th[wi] - ang + math.pi) % (2 * math.pi)) - math.pi)
            lug = smooth(.075, .06, d) * smooth(.12, .16, b) * smooth(.88, .84, b)
            rod = smooth(.016, .010, d) * smooth(.5, .7, b)
            mk = np.maximum(lug, rod)
            alb[wi] = mixc(alb[wi], hc, mk); metal[wi] = np.maximum(metal[wi], mk * hoop_m)
            rough[wi] = np.where(mk > .5, hoop_r + .02, rough[wi])
            nrm[wi] = norm(nrm[wi] + (np.sign(th[wi] - ang)[:, None] * np.array([-np.sin(ang), np.cos(ang), 0], F32)) *
                           (lug * (1 - lug) * 3.0)[:, None] * 0 + lug[:, None] * 0)
            ao[wi] *= 1 - .45 * smooth(.14, .07, d) * (1 - lug)
        edge = smooth(.04, .0, b) + smooth(.93, 1.0, b)
        alb[wi] = mixc(alb[wi], hc, edge); metal[wi] = np.maximum(metal[wi], edge * hoop_m)
        ao[wi] *= .55 + .45 * smooth(0, .25, b)       # contato com o chão
    # aro
    hi_ = np.flatnonzero(zone_hoop)
    if hi_.size:
        alb[hi_] = hc; metal[hi_] = hoop_m; rough[hi_] = hoop_r
        # orelhas de fixação
        nl = 6 if kind != "tom" else 5
        for li in range(nl):
            ang = 2 * math.pi * li / nl + math.pi / nl
            d = np.abs(((th[hi_] - ang + math.pi) % (2 * math.pi)) - math.pi)
            ear = smooth(.05, .03, d) * smooth(.93, .96, r[hi_])
            alb[hi_] = mixc(alb[hi_], rgb(0x15171B), smooth(.02, .01, d) * smooth(.95, .97, r[hi_]) * .0 + ear * .0)
            bolt = smooth(.0085 * 3, .0085 * 1.2, np.hypot(r[hi_] * np.cos(th[hi_]) - .975 * np.cos(ang),
                                                          r[hi_] * np.sin(th[hi_]) - .975 * np.sin(ang)))
            alb[hi_] = mixc(alb[hi_], rgb(0x23262B), bolt)
    # pele
    pi_ = np.flatnonzero(zone_head)
    if pi_.size:
        al, ro = head_color(spec["head"], x[pi_], y[pi_], r[pi_], seed, None, None, None)
        if spec["head"] == "clear":
            al, ro = head_color("clear", x[pi_], y[pi_], r[pi_], seed, None, None, rgb(spec["fin"].get("c1", 0x2A2C33)) * np.ones((pi_.size, 1), F32))
            inner = rgb(spec["fin"].get("c1", 0x2A2C33)) * (.60 - .28 * smooth(.1, .86, r[pi_]))[:, None]
            ring = smooth(.80, .86, r[pi_]) * .6
            al = mixc(inner * 1.0 + .03, al, .50 + ring)
        alb[pi_] = al; rough[pi_] = ro; metal[pi_] = 0
        # marcas das baquetas e logotipo
        ink = rgb(0x15161A) if spec["head"] not in ("black", "smoke") else rgb(0xE9E9EE)
        lg = stamp(spec["tex_logo"], x[pi_], y[pi_], 0, .30, .62, 0)
        ser = stamp(spec["tex_series"], x[pi_], y[pi_], 0, -.58, .42, 0)
        mk = np.maximum(lg, ser) * (1 if spec["head"] != "clear" else .7)
        alb[pi_] = mixc(alb[pi_], ink, mk)
        # sombra do aro na pele
        ao[pi_] = .55 + .45 * smooth(.885, .70, r[pi_]) ** 0.5
        if spec["head"] in ("coated", "calf"):
            wear = smooth(.55, .05, r[pi_]) * (.4 + .6 * fbm(x[pi_] * 8, y[pi_] * 8, seed, 3))
            alb[pi_] = alb[pi_] * (1 - .30 * wear)[:, None]
            fleck = (vn(x[pi_] * 150, y[pi_] * 150, seed + 4) > .76) * smooth(.55, .1, r[pi_]) * .30
            alb[pi_] = alb[pi_] * (1 - fleck)[:, None]
            alb[pi_] = alb[pi_] * (.82 + .30 * smooth(1.0, 0.0, np.hypot(x[pi_] - .25, y[pi_] + .2)))[:, None]
    # normais do aro mais "granuladas" / tonalidade geral
    rim = rgb(spec["accent"])
    col = np.zeros((ctx.M * ctx.M, 3), F32)
    col[h] = shade(nrm, ctx.view, alb, metal, rough, rim, ao)
    return to_image(ctx, hit, col)


# ------------------------------------------------------------------ pratos
CYM = {  # base, metal, brilho, martelado, torno, patina
    "traditional": (0xC49A55, .78, .10, .55, .5, .15),
    "brilliant": (0xE2BE6E, .66, .05, .30, .25, .0),
    "raw": (0x9C7A48, .85, .20, .75, .8, .75),
    "black": (0x2A2A2E, .85, .12, .45, .5, .0),
    "brass": (0xE8C860, .60, .06, .40, .3, .0),
    "silver": (0xBFC5CE, .70, .06, .30, .4, .0),
    "copper": (0xCB7F5B, .72, .08, .45, .4, .25),
}


def cymbal(spec, kind, N=512, SS=2, seed=9, tilt=0.0):
    """kind: crash | ride | hat | splash"""
    style = spec["ride"] if kind == "ride" else spec["cym"]
    base, mtl, rough0, ham, lathe, pat = CYM[style]
    phi = 64.0
    ctx = Ctx(N, SS, phi, N / 2 / 1.16, 0.0)
    rg = np.linspace(0, 1.2, 2400, dtype=F32)
    def plate(z0, bell_h, flip=False):
        t = np.zeros_like(rg)
        dome = np.clip(rg / .20, 0, 1)
        bell = bell_h * np.sqrt(np.clip(1 - dome ** 2.4, 0, 1))
        bow = -.045 * np.clip((rg - .20) / .8, 0, 1) + .018 * np.clip((rg - .88) / .12, 0, 1) ** 2
        top = z0 + .075 + bell + bow
        top[rg > 1.0] = -9
        low = top - np.where(rg < .2, .075 + bell_h * .8, .014)
        low = np.maximum(low, z0)
        return top, low
    solids = []
    if kind == "hat":
        t1, l1 = plate(0.0, .07); solids.append((t1, l1))
        t2, l2 = plate(.065, .085); solids.append((t2, l2))
        # haste e porca
    else:
        t1, l1 = plate(0.0, .085 if kind != "splash" else .07); solids.append((t1, l1))
    ins_list = [revolve(rg, t, l) for t, l in solids]
    rod_h = .30 if kind == "hat" else .12
    def inside(x, y, z):
        r = np.hypot(x, y)
        m = np.zeros(x.shape, bool)
        for ins, _ in ins_list:
            m |= ins(r, z)
        # haste cromada no centro
        m |= (r < (.028 if kind == "hat" else .022)) & (z <= (.16 + rod_h if kind == "hat" else .22)) & (z >= .10)
        return m
    hit, x, y, z = ctx.march(inside, .62, 150)
    h = np.flatnonzero(hit); x, y, z = x[h], y[h], z[h]
    r = np.hypot(x, y); th = np.arctan2(y, x)
    k = h.size
    nrm = np.zeros((k, 3), F32); alb = np.zeros((k, 3), F32)
    metal = np.full(k, mtl, F32); rough = np.full(k, rough0, F32); ao = np.ones(k, F32)
    which = np.zeros(k, int)
    for i, (ins, dt) in enumerate(ins_list):
        t_i = solids[i][0]; l_i = solids[i][1]
        cand = ins(r, z - 1e-3) | ins(r, z + 1e-3)
        which = np.where(cand & (which == 0), i + 1, which)
    rhat = np.stack([x / np.maximum(r, 1e-5), y / np.maximum(r, 1e-5), np.zeros(k, F32)], -1)
    nrm[:] = [0, 0, 1]
    for i, (ins, dt) in enumerate(ins_list):
        sel = which == i + 1
        if not sel.any(): continue
        t_i = solids[i][0]
        sl = np.interp(r[sel], rg, dt)
        top_here = z[sel] >= np.interp(r[sel], rg, t_i) - .004
        nt = norm(np.stack([-sl * rhat[sel, 0], -sl * rhat[sel, 1], np.ones(sel.sum(), F32)], -1))
        nw = rhat[sel]
        nrm[sel] = np.where(top_here[:, None], nt, nw)
    # martelado + torno (perturbação da normal)
    f1, f2, idn = worley(x * 17, y * 17, seed)
    cup = (smooth(.55, .0, f1) - .5) * ham * (smooth(.20, .36, r))
    gx, gy = np.gradient(smooth(.55, .0, f1).reshape(-1)[:0]) if False else (None, None)
    ang = idn * 6.28
    dvx = np.cos(ang) * (smooth(.55, .0, f1) * (1 - smooth(.55, .0, f1))) * ham * 1.1
    dvy = np.sin(ang) * (smooth(.55, .0, f1) * (1 - smooth(.55, .0, f1))) * ham * 1.1
    groove = (vn(r * 210, th * 0 + 3, seed) - .5) * lathe * .55 + (vn(r * 520, 1, seed + 2) - .5) * lathe * .35
    mod = smooth(.0, .26, r)
    nrm = norm(nrm + np.stack([dvx * mod * .35 + groove * rhat[:, 0] * mod * 1.0,
                               dvy * mod * .35 + groove * rhat[:, 1] * mod * 1.0, np.zeros(k, F32)], -1))
    # cor: bronze com variação, patina, desgaste
    c0 = rgb(base)
    mott = fbm(x * 6, y * 6, seed, 4)
    alb = np.tile(c0, (k, 1)) * (.82 + .35 * fbm(r * 40, th * 2 + 5, seed + 4, 3))[:, None]
    alb = alb * (1 - pat * .55 * smooth(.45, .75, mott))[:, None]
    alb = mixc(alb, alb * .45, pat * smooth(.62, .85, fbm(x * 20, y * 20, seed + 9, 3)) * .8)
    rough = rough + pat * .25 * smooth(.5, .8, mott)
    bellz = r < .21
    alb[bellz] = alb[bellz] * 1.08
    ao = ao * (.78 + .22 * smooth(.0, .26, r))     # sombra suave ao redor do sino
    # borda espessa mais escura e arredondada
    edge = smooth(.975, 1.0, r)
    alb = mixc(alb, alb * .55, edge)
    # logotipos
    ink = rgb(0x0E0D0B) if style != "black" else rgb(0xEDE6D4)
    lg = stamp(spec["tex_logo"], x, y, 0, .60, 1.0 if kind != "hat" else .90, 0)
    se = stamp(spec["tex_series"], x, y, 0, .43, .56, 0)
    band = stamp(spec["tex_" + ("ride" if kind == "ride" else "perf")], x, y, 0, -.62, .62, 0)
    mk = np.maximum(np.maximum(lg, se), band) * .85
    alb = mixc(alb, ink, mk); rough = np.where(mk > .3, .5, rough)
    # haste / porca
    stem = (r < .032) & (z > .098)
    alb[stem] = rgb(0xC8CDD4); metal[stem] = .97; rough[stem] = .08
    if stem.any():
        nrm[stem] = norm(np.stack([rhat[stem, 0] * .9, rhat[stem, 1] * .9, np.full(stem.sum(), .25, F32)], -1))
    rim = rgb(spec["accent"])
    col = np.zeros((ctx.M * ctx.M, 3), F32)
    col[h] = shade(nrm, ctx.view, alb, metal, rough, rim, ao)
    # reflexo em leque (anisotropia dos sulcos do torno): faixas que giram com a luz
    Tn = np.stack([-y / np.maximum(r, 1e-5), x / np.maximum(r, 1e-5), np.zeros(k, F32)], -1)
    def kk(L, pw):
        tl = (Tn * L).sum(-1); tv = (Tn * ctx.view).sum(-1)
        return np.clip(np.sqrt(np.clip(1 - tl ** 2, 0, 1)) * np.sqrt(np.clip(1 - tv ** 2, 0, 1)) - tl * tv, 0, 1) ** pw
    fan = (kk(KEY, 36)[:, None] * rgb(0xFFD9A8, .8) + kk(FILL, 36)[:, None] * rgb(0x7FB0FF, 1.0)
           + kk(FILL2, 44)[:, None] * rim * .9) * (metal * smooth(.22, .34, r) * (1 - .6 * pat))[:, None]
    col[h] = col[h] + fan
    img = to_image(ctx, hit, col)
    if tilt:
        img = img.rotate(tilt, Image.BICUBIC, center=(N / 2, N / 2))
    return img


# ------------------------------------------------------------------ bumbo
def sd_capsule(x, y, z, ax, ay, az, bx, by, bz, r):
    pax, pay, paz = x - ax, y - ay, z - az
    bax, bay, baz = bx - ax, by - ay, bz - az
    h = np.clip((pax * bax + pay * bay + paz * baz) / (bax ** 2 + bay ** 2 + baz ** 2), 0, 1)
    return np.sqrt((pax - bax * h) ** 2 + (pay - bay * h) ** 2 + (paz - baz * h) ** 2) - r


def sd_pedal(x, y, z, y0):
    d = sd_capsule(x, y, z, 0, y0 - .30, .12, 0, y0 - .30, .52, .020)            # haste do batedor
    d = np.minimum(d, np.sqrt(x ** 2 + (y - (y0 - .30)) ** 2 + (z - .55) ** 2) - .075)  # cabeça
    for s in (-1, 1):                                                           # postes
        d = np.minimum(d, sd_capsule(x, y, z, s * .17, y0 - .30, .02, s * .17, y0 - .30, .40, .028))
    d = np.minimum(d, sd_capsule(x, y, z, -.17, y0 - .30, .40, .17, y0 - .30, .40, .020))  # barra superior
    # sapata inclinada
    yy = y - (y0 - .30); zz = z - (.03 + (yy + .55) * .10)
    box = np.maximum.reduce([np.abs(x) - .075, np.abs(yy + .20) - .36, np.abs(zz) - .014])
    d = np.minimum(d, box)
    d = np.minimum(d, np.maximum.reduce([np.abs(x) - .21, np.abs(yy - .26) - .09, np.abs(z - .02) - .02]))  # base
    return d


def kick(spec, N=512, SS=2, seed=21, port=True):
    Rk, L = .84, .72
    y0 = -.10
    ctx = Ctx(N, SS, PHI, N / 2 / 1.16, .30)
    zc = Rk + .08
    def inside(x, y, z):
        rr = np.hypot(x, z - zc)
        body = (y >= y0) & (y <= y0 + L) & (rr < Rk)
        ring = ((y >= y0 - .02) & (y <= y0 + .075) | (y >= y0 + L - .075) & (y <= y0 + L + .02)) & (rr < Rk + .045) & (rr > Rk - .05)
        return body | ring | (sd_pedal(x, y, z, y0) < 0) | (sd_capsule(x, y, z, -.62, y0 + .55, 0, -.9, y0 + .55, -.02, .0) < -9)
    hit, x, y, z = ctx.march(inside, zc + Rk + .08, 140)
    h = np.flatnonzero(hit); x, y, z = x[h], y[h], z[h]
    k = h.size
    rr = np.hypot(x, z - zc); ang = np.arctan2(z - zc, x)
    ped = sd_pedal(x, y, z, y0) < .004
    nrm = np.zeros((k, 3), F32)
    radial = norm(np.stack([x, np.zeros(k, F32), z - zc], -1))
    front = (np.abs(y - y0) < .006) & (rr < Rk - .004)
    hoopf = (y < y0 + .076) & (rr >= Rk - .003)
    hoopb = (y > y0 + L - .076) & (rr >= Rk - .003)
    nrm[:] = radial
    # pele frontal (levemente côncava) e aros
    ph = front & ~ped
    dish = np.stack([x * .10, np.zeros(k, F32), (z - zc) * .10], -1)
    nrm[ph] = norm(np.stack([x[ph] * .12, np.full(ph.sum(), -1, F32), (z[ph] - zc) * .12], -1))
    ringface = (np.abs(y - y0) < .026) & (rr >= Rk - .004) & ~ped & (y < y0 + .0)
    nrm[ringface] = norm(np.stack([0 * x[ringface], np.full(ringface.sum(), -1, F32), 0 * x[ringface]], -1) + radial[ringface] * .5)
    hc_c, hc_m, hc_r = HOOPS[spec["hoop"]]
    alb = np.zeros((k, 3), F32); metal = np.zeros(k, F32); rough = np.full(k, .16, F32); ao = np.ones(k, F32)
    th = (ang / (2 * math.pi)) % 1
    body = ~ped
    # casco: acabamento (usa y como "altura" ao longo do eixo)
    a_, b_ = th, np.clip((y - y0) / L, 0, 1)
    al, me, ro, bp = finish_color(spec["fin"], a_ * 1.0, np.clip(.5 + (z - zc) / (2 * Rk), 0, 1) * 0 + b_ * .6 + .2, seed)
    alb[:] = al; metal[:] = me; rough[:] = ro
    # aros de madeira/metal
    hmask = (hoopf | hoopb) & body
    if spec["hoop"] in ("chrome", "gold", "copper", "brass", "nickel", "black", "red", "blue"):
        wood = finish_color(spec["fin"], a_ * 1.0, np.full(k, .5, F32), seed + 1)
        alb[hmask] = wood[0][hmask] * .9; metal[hmask] = wood[1][hmask]; rough[hmask] = wood[2][hmask]
        thin = hmask & ((rr > Rk + .02) | (np.abs(y - y0) < .01))
        alb[thin] = rgb(hc_c); metal[thin] = hc_m; rough[thin] = hc_r
    # cantoneiras
    lugs = np.zeros(k, bool)
    for li in range(10):
        a0 = 2 * math.pi * li / 10 + .31
        d = np.abs(((ang - a0 + math.pi) % (2 * math.pi)) - math.pi)
        for yy0 in (y0 + .11, y0 + L - .11):
            lugs |= (d < .05) & (np.abs(y - yy0) < .05) & body & ~front
    alb[lugs] = rgb(hc_c); metal[lugs] = hc_m; rough[lugs] = hc_r + .03
    # pele frontal
    fm = ph
    if fm.any():
        xx, yy = x[fm], z[fm] - zc
        al2, ro2 = head_color(spec["head"], xx, yy, np.hypot(xx, yy), seed, None, None, None)
        if spec["head"] == "clear":
            inner = rgb(spec["fin"].get("c1", 0x2A2C33)) * (.55 - .25 * smooth(.1, .8, np.hypot(xx, yy)))[:, None]
            al2 = mixc(inner, rgb(0xB8BCC8), .25)
        alb[fm] = al2; rough[fm] = ro2; metal[fm] = 0
        ink = rgb(0x14151A) if spec["head"] not in ("black", "smoke", "clear") else rgb(0xF0F0F4)
        lg = stamp(spec["tex_logo"], xx, yy, 0, .10, 1.15, 0)
        se = stamp(spec["tex_series"], xx, yy, -.18, -.36, .62, 0)
        mk = np.maximum(lg, se)
        alb[fm] = mixc(alb[fm], ink, mk * .92)
        if port:
            pd = np.hypot(xx - .42, yy + .38)
            hole = smooth(.155, .14, pd); rimr = smooth(.18, .155, pd) * (1 - hole)
            alb[fm] = mixc(alb[fm], rgb(0x030304), hole)
            ao[fm] = 1 - .85 * hole
            ring = rimr[:, None] * rgb(hc_c, .9)
            alb[fm] = alb[fm] + ring * .4
        ao[fm] *= .62 + .38 * smooth(Rk - .02, Rk - .30, np.hypot(xx, yy)) ** .5
    # pedal em cromado/preto
    if ped.any():
        alb[ped] = rgb(0xC8CDD4); metal[ped] = .97; rough[ped] = .08
        zz = z[ped]; board = (np.abs(x[ped]) < .12) & (np.abs(zz - (.03 + (y[ped] - (y0 - .30) + .55) * .10)) < .02)
        sel = np.flatnonzero(ped)[board]
        alb[sel] = rgb(0x1A1C20); metal[sel] = .3; rough[sel] = .5
        head = (z[ped] > .47)
        sel2 = np.flatnonzero(ped)[head]
        alb[sel2] = rgb(0xEDE9DC); metal[sel2] = .0; rough[sel2] = .35
        # normal analítica do pedal: gradiente do SDF
        e = .004
        px, py, pz = x[ped], y[ped], z[ped]
        gx = sd_pedal(px + e, py, pz, y0) - sd_pedal(px - e, py, pz, y0)
        gy = sd_pedal(px, py + e, pz, y0) - sd_pedal(px, py - e, pz, y0)
        gz = sd_pedal(px, py, pz + e, y0) - sd_pedal(px, py, pz - e, y0)
        nrm[ped] = norm(np.stack([gx, gy, gz], -1))
        ao[ped] *= .85
    # sombra no contato embaixo do casco
    ao *= .55 + .45 * smooth(0, .5, z)
    rim = rgb(spec["accent"])
    col = np.zeros((ctx.M * ctx.M, 3), F32)
    col[h] = shade(nrm, ctx.view, alb, metal, rough, rim, ao)
    return to_image(ctx, hit, col)
