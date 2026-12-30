# Рисует фон главного меню (6 сторон куба) с чёрными дырами.
import math, os, random, struct, zlib
N = 384
out = 'src/main/resources/assets/minecraft/textures/gui/title/background/'
os.makedirs(out, exist_ok=True)
random.seed(7)

def direction(face, a, b):
    return [(a, b, 1), (1, b, -a), (-a, b, -1), (-1, b, a), (a, -1, b), (a, 1, -b)][face]

def clamp(v):
    return max(0, min(255, int(v)))

def pixel(x, y, z):
    l = math.sqrt(x * x + y * y + z * z)
    x, y, z = x / l, y / l, z / l
    neb = max(0.0, math.sin(x * 3 + z * 2) * math.sin(y * 4 - x) )
    r, g, b = 4 + 20 * neb, 3 + 6 * neb, 12 + 38 * neb
    # дыра перед каждой из четырёх сторон
    for cx, cz in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        front = x * cx + z * cz
        if front < 0.6:
            continue
        u = (x * cz - z * cx) / front
        v = y / front - 0.05
        d = math.hypot(u, v)
        flat = math.hypot(u, v * 3.6)
        swirl = 0.75 + 0.25 * math.sin(flat * 70 + math.atan2(v * 3.6, u) * 3)
        disk = math.exp(-((flat - 0.34) / 0.11) ** 2) * swirl
        halo = math.exp(-((d - 0.17) / 0.035) ** 2)
        if d < 0.155:
            r, g, b = 0, 0, 0
        r += 255 * halo
        g += 190 * halo
        b += 130 * halo
        if d >= 0.155 or v > 0:  # передняя часть диска закрывает дыру
            r += 255 * disk
            g += 140 * disk
            b += 210 * disk * 0.8
    return clamp(r), clamp(g), clamp(b)

def chunk(t, d):
    return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))

for face in range(6):
    rows = []
    for j in range(N):
        row = bytearray(b'\0')
        for i in range(N):
            c = pixel(*direction(face, 2 * (i + 0.5) / N - 1, 1 - 2 * (j + 0.5) / N))
            if random.random() < 0.0025 and sum(c) < 200 and c != (0, 0, 0):
                s = random.randint(120, 255)
                c = (s, s, s)
            row += bytes(c)
        rows.append(bytes(row))
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', N, N, 8, 2, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b'')
    open(out + 'panorama_%d.png' % face, 'wb').write(png)
