"""Better UI/UX 모드 아이콘: 32x32 픽셀 격자 하나에서 SVG(원본)와 PNG(모드 메타데이터용)를 만든다.

마인크래프트 GUI 처럼 각진 픽셀 그림: 남색 바탕 위의 바닐라 회색 창, 파란 제목 줄, 버튼 두 개(아래 것은 마우스가 올라간 강조 테두리),
그리고 그 버튼을 가리키는 커서. 실행: python art/icon/make_icon.py  →  art/icon/icon.svg, 본 모드와 스크립트 런타임 묶음의 icon.png(128x128)
"""
import pathlib
import struct
import zlib

N = 32
PAL = {
    'B': (0x2B, 0x2F, 0x4A),  # 바탕(남색)
    'b': (0x3A, 0x40, 0x66),  # 바탕 밝은 테두리
    'K': (0x14, 0x14, 0x1C),  # 외곽선
    'G': (0xC6, 0xC6, 0xC6),  # 바닐라 GUI 회색
    'W': (0xFF, 0xFF, 0xFF),  # 밝은 모서리
    'D': (0x55, 0x55, 0x55),  # 어두운 모서리
    'T': (0x4F, 0x8E, 0xF7),  # 제목 줄
    't': (0x8D, 0xB8, 0xFF),  # 제목 줄 밝은 선
    'f': (0x7A, 0x7A, 0x7A),  # 버튼 면
    'h': (0xA8, 0xA8, 0xA8),  # 버튼 밝은 면
    's': (0x3C, 0x3C, 0x3C),  # 버튼 그림자
    'l': (0xE0, 0xE0, 0xE0),  # 버튼 글자 줄
}

grid = [['.'] * N for _ in range(N)]


def rect(x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            grid[y][x] = c


def put(x, y, c):
    if 0 <= x < N and 0 <= y < N:
        grid[y][x] = c


# 바탕: 둥근(모서리 3픽셀) 사각형과 밝은 안쪽 테두리
rect(0, 0, N - 1, N - 1, 'B')
for (x, y) in [(0, 0), (1, 0), (2, 0), (0, 1), (0, 2), (1, 1)]:
    for (cx, cy) in [(x, y), (N - 1 - x, y), (x, N - 1 - y), (N - 1 - x, N - 1 - y)]:
        grid[cy][cx] = '.'
for i in range(3, N - 3):                                           # 안쪽 테두리(네 변)
    put(i, 1, 'b'); put(1, i, 'b'); put(i, N - 2, 'b'); put(N - 2, i, 'b')

# 창: 외곽선, 밝은 위·왼쪽, 어두운 아래·오른쪽, 회색 면
X0, Y0, X1, Y1 = 4, 5, 26, 25
rect(X0, Y0, X1, Y1, 'K')
rect(X0 + 1, Y0 + 1, X1 - 1, Y1 - 1, 'G')
rect(X0 + 1, Y0 + 1, X1 - 1, Y0 + 1, 'W'); rect(X0 + 1, Y0 + 1, X0 + 1, Y1 - 1, 'W')
rect(X0 + 1, Y1 - 1, X1 - 1, Y1 - 1, 'D'); rect(X1 - 1, Y0 + 1, X1 - 1, Y1 - 1, 'D')
# 제목 줄
rect(X0 + 2, Y0 + 2, X1 - 2, Y0 + 4, 'T')
rect(X0 + 2, Y0 + 2, X1 - 2, Y0 + 2, 't')


def button(y, hovered):
    x0, x1 = X0 + 3, X1 - 3
    if hovered:
        rect(x0 - 1, y - 1, x1 + 1, y + 4, 'K')                     # 강조 버튼: 흰 테두리가 회색 창에서 보이게 바깥에 검은 줄
    rect(x0, y, x1, y + 3, 'K' if not hovered else 'W')            # 테두리(강조면 흰색)
    rect(x0 + 1, y + 1, x1 - 1, y + 2, 'f')
    rect(x0 + 1, y + 1, x1 - 1, y + 1, 'h')
    rect(x1 - 1, y + 1, x1 - 1, y + 2, 's')
    rect(x0 + 5, y + 2, x1 - 5, y + 2, 'l')                         # 글자 자리


button(Y0 + 7, False)
button(Y0 + 13, True)

# 커서: 끝이 강조된 버튼 안을 가리킨다
ARROW = [
    "K",
    "KK",
    "KWK",
    "KWWK",
    "KWWWK",
    "KWWWWK",
    "KWWWWWK",
    "KWWWKKKK",
    "KWKWWK",
    "KK.KWWK",
    "K...KWWK",
    ".....KK",
]
AX, AY = 18, 19
for dy, row in enumerate(ARROW):
    for dx, c in enumerate(row):
        if c != '.':
            put(AX + dx, AY + dy, c)


def svg():
    parts = []
    for y in range(N):
        x = 0
        while x < N:
            c = grid[y][x]
            if c == '.':
                x += 1
                continue
            run = 1
            while x + run < N and grid[y][x + run] == c:
                run += 1
            r, g, b = PAL[c]
            parts.append(f'<rect x="{x}" y="{y}" width="{run}" height="1" fill="#{r:02X}{g:02X}{b:02X}"/>')
            x += run
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 32 32" width="256" height="256" shape-rendering="crispEdges">\n'
            '<title>Better UI/UX</title>\n' + '\n'.join(parts) + '\n</svg>\n')


def png(scale):
    size = N * scale
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        for x in range(size):
            c = grid[y // scale][x // scale]
            if c == '.':
                raw += b'\x00\x00\x00\x00'
            else:
                raw += bytes(PAL[c]) + b'\xff'

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(bytes(raw), 9)) + chunk(b'IEND', b''))


here = pathlib.Path(__file__).resolve().parent
root = here.parent.parent
(here / 'icon.svg').write_text(svg(), encoding='utf-8')
(here / 'icon-preview.png').write_bytes(png(8))
# 모드 메타데이터가 가리키는 128x128 PNG: 본 모드(두 로더가 같이 쓰는 backend-mc26 리소스)와 스크립트 런타임 묶음
outputs = [root / 'backend-mc26/src/main/resources/assets/better_uiux/icon.png',
           root / 'script-graal/bundle-meta/assets/better_uiux_script/icon.png']
for out in outputs:
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(png(4))
print('wrote', here / 'icon.svg', here / 'icon-preview.png', *outputs)
