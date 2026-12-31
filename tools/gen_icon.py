import math, struct, zlib, os

def rounded_alpha(x, y, size, r):
    # distance to rounded-rect edge; returns 0..1 coverage
    dx = abs(x - size / 2) - (size / 2 - r)
    dy = abs(y - size / 2) - (size / 2 - r)
    if dx <= 0 and dy <= 0:
        d = max(dx, dy)
    else:
        d = math.hypot(max(dx, 0), max(dy, 0))
    return max(0.0, min(1.0, (r - d) / 1.5 + 0.5))

def blend(bg, col, a):
    return tuple(int(round(bg[i] * (1 - a) + col[i] * a)) for i in range(3))

def pixel(u, v, size):
    # u,v in [0,1]; returns RGBA
    r = size * 0.235
    cov = rounded_alpha(u * size, v * size, size, r)
    if cov <= 0:
        return (0, 0, 0, 0)
    # vertical gradient #3B82F6 -> #1D4ED8
    t = v
    top = (59, 130, 246); bot = (29, 78, 216)
    bg = tuple(int(top[i] + (bot[i] - top[i]) * t) for i in range(3))
    # soft top-left highlight
    hl = max(0.0, 1 - math.hypot(u - 0.25, v - 0.18) / 0.75) * 0.18
    bg = blend(bg, (255, 255, 255), hl)

    cx, cy = 0.5, 0.70
    col = (255, 255, 255)
    alpha = 0.0
    # wifi arcs: annuli centred (cx,cy), upper half only
    d = math.hypot(u - cx, v - cy)
    for rad, th in ((0.19, 0.050), (0.33, 0.052), (0.47, 0.054)):
        if v <= cy + 0.01:
            if abs(d - rad) <= th / 2:
                alpha = 1.0
            elif abs(d - rad) <= th / 2 + 0.012:
                alpha = max(alpha, 0.55)
    # centre dot
    if math.hypot(u - cx, (v - cy) * 0.95) <= 0.075:
        alpha = 1.0
    else:
        # inner dot halo edge
        dd = math.hypot(u - cx, (v - cy) * 0.95)
        if dd <= 0.085:
            alpha = max(alpha, 0.5)
    rgb = blend(bg, col, alpha)
    return (rgb[0], rgb[1], rgb[2], int(255 * cov))

def render(size, ss=3):
    S = size * ss
    rows = []
    for y in range(S):
        row = bytearray()
        for x in range(S):
            r, g, b, a = pixel((x + 0.5) / S, (y + 0.5) / S, S)
            row += bytes((r, g, b, a))
        rows.append(row)
    # box downsample
    out = bytearray()
    for y in range(size):
        out.append(0)
        for x in range(size):
            R = G = B = A = 0
            for dy in range(ss):
                for dx in range(ss):
                    i = (x * ss + dx) * 4
                    px = rows[y * ss + dy]
                    R += px[i]; G += px[i+1]; B += px[i+2]; A += px[i+3]
            n = ss * ss
            out += bytes((R // n, G // n, B // n, A // n))
    return bytes(out)

def png(w, h, raw):
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

dens = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
for d, s in dens.items():
    os.makedirs('res/mipmap-' + d, exist_ok=True)
    raw = render(s)
    open('res/mipmap-%s/ic_launcher.png' % d, 'wb').write(png(s, s, raw))
    print(d, s)
