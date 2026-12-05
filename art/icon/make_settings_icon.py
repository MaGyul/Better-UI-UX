"""slide_menu 레일의 "Better UI/UX 설정" 아이콘: 창과 커서(모드 아이콘의 모양)를 흰 단색으로 그린다.

레일의 다른 아이콘(Remix Icon, 64x64 흰색, 24 격자에 선 굵기 2)과 같은 꼴로 맞추고, 팩이 tint 로 색을 입힌다.
실행: python art/icon/make_settings_icon.py  →  backend-mc26/src/main/resources/uiux/slide_menu/assets/img/uiux-settings.png
"""
import math
import pathlib
import struct
import zlib

SIZE = 64
SS = 4                      # 픽셀마다 4x4 표본(가장자리를 부드럽게)
U = SIZE / 24.0             # 24 격자 한 칸

# 창: 바깥 둥근 사각형(선 굵기 2), 안쪽에 제목 줄
OUT = (2.0, 3.0, 20.0, 17.0, 2.0)      # x0, y0, x1, y1, 반지름
IN = (4.0, 5.0, 18.0, 15.0, 0.5)
TITLE = (4.0, 5.0, 18.0, 8.0)
# 커서(화살표): 끝이 창 안쪽을 가리킨다
CURSOR = [(12.5, 10.0), (12.5, 22.0), (15.3, 19.4), (17.4, 23.4), (19.6, 22.3), (17.5, 18.4), (21.4, 18.4)]
GAP = 1.3                   # 커서 둘레를 비워 창 선과 떨어져 보이게


def in_round_rect(x, y, r):
    x0, y0, x1, y1, rad = r
    if x < x0 or x > x1 or y < y0 or y > y1:
        return False
    cx = min(max(x, x0 + rad), x1 - rad)
    cy = min(max(y, y0 + rad), y1 - rad)
    return (x - cx) ** 2 + (y - cy) ** 2 <= rad * rad


def in_poly(x, y, pts):
    inside = False
    j = len(pts) - 1
    for i in range(len(pts)):
        xi, yi = pts[i]
        xj, yj = pts[j]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
            inside = not inside
        j = i
    return inside


def seg_dist(px, py, a, b):
    ax, ay = a
    bx, by = b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def near_poly(x, y, pts, d):
    return in_poly(x, y, pts) or any(seg_dist(x, y, pts[i], pts[i - 1]) < d for i in range(len(pts)))


def covered(x, y):
    if in_poly(x, y, CURSOR):
        return True
    if near_poly(x, y, CURSOR, GAP):
        return False
    window = in_round_rect(x, y, OUT) and not in_round_rect(x, y, IN)
    title = TITLE[0] <= x <= TITLE[2] and TITLE[1] <= y <= TITLE[3]
    return window or title


def main():
    rows = []
    for py in range(SIZE):
        row = bytearray([0])
        for px in range(SIZE):
            hit = 0
            for sy in range(SS):
                for sx in range(SS):
                    x = (px + (sx + 0.5) / SS) / U
                    y = (py + (sy + 0.5) / SS) / U
                    hit += covered(x, y)
            row += bytes((255, 255, 255, round(255 * hit / (SS * SS))))
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    root = pathlib.Path(__file__).resolve().parents[2]
    out = root / "backend-mc26/src/main/resources/uiux/slide_menu/assets/img/uiux-settings.png"
    out.write_bytes(png)
    print(out, len(png), "bytes")


if __name__ == "__main__":
    main()
