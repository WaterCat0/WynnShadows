#!/usr/bin/env python3
"""Generates the mod icon: a sun disc casting a shadow that fades out.

Pure stdlib so the repo keeps no build-time dependency. Writes a 128x128 PNG
next to the resources. Run only when the artwork needs to change; the PNG is
committed.

    python3 tools/make_icon.py
"""

import math
import struct
import zlib
from pathlib import Path

SIZE = 128


def blend(dst, src, alpha):
    return tuple(int(round(d + (s - d) * alpha)) for d, s in zip(dst, src))


def build_pixels():
    bg = (24, 26, 33)
    sun = (247, 203, 92)
    shade = (12, 13, 18)
    rows = []
    cx = cy = SIZE / 2.0
    radius = SIZE * 0.22
    # Its shadow: an ellipse offset down and slightly right, as if lit from the
    # upper left. Centred low enough that its darkest part clears the disc, or the
    # only visible part would be the faded edge.
    ex, ey = cx + radius * 0.12, cy + radius * 1.15
    srx, sry = radius * 1.15, radius * 0.45
    for y in range(SIZE):
        row = []
        for x in range(SIZE):
            px = bg
            # The shadow, fading with distance so the point of the mod
            # (diminishing returns past a range) is visible in the mark itself.
            e = ((x - ex) / srx) ** 2 + ((y - ey) / sry) ** 2
            if e < 1.0:
                px = blend(px, shade, 0.72 * (1.0 - e))
            # The caster: a filled disc, antialiased on its edge, painted over the shadow.
            d = math.hypot(x - cx, y - cy)
            a = max(0.0, min(1.0, radius + 0.5 - d))
            if a > 0:
                px = blend(px, sun, a)
            row.append(px)
        rows.append(row)
    return rows


def png(rows):
    raw = b"".join(b"\x00" + b"".join(struct.pack("3B", *p) for p in row) for row in rows)

    def chunk(tag, data):
        body = tag + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 2, 0, 0, 0))
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )


if __name__ == "__main__":
    out = Path(__file__).resolve().parent.parent / "src/main/resources/assets/wynnshadows/icon.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_bytes(png(build_pixels()))
    print(f"wrote {out} ({out.stat().st_size} bytes)")
