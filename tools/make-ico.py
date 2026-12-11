#!/usr/bin/env python3
"""把 icons/ico/ 下的 PNG 打成 Windows .ico（PNG 压缩条目，Vista+ 支持）。

用法: python3 tools/make-ico.py [源目录] [输出.ico]
默认: icons/ico -> resources/shoutan.ico
"""
import os
import struct
import sys

src = sys.argv[1] if len(sys.argv) > 1 else "icons/ico"
out = sys.argv[2] if len(sys.argv) > 2 else "resources/shoutan.ico"
SIZES = [16, 24, 32, 48, 64, 128, 256]

blobs = []
for sz in SIZES:
    with open(os.path.join(src, f"icon-{sz}.png"), "rb") as f:
        blobs.append((sz, f.read()))

n = len(blobs)
offset = 6 + 16 * n          # ICONDIR + 每个 ICONDIRENTRY 16 字节
header = struct.pack("<HHH", 0, 1, n)
entries = b""
body = b""
for sz, data in blobs:
    dim = 0 if sz >= 256 else sz   # 256 在 ICO 里记作 0
    entries += struct.pack("<BBBBHHII", dim, dim, 0, 0, 1, 32, len(data), offset)
    body += data
    offset += len(data)

os.makedirs(os.path.dirname(out) or ".", exist_ok=True)
with open(out, "wb") as f:
    f.write(header + entries + body)
print(f"{out}: {n} entries, {os.path.getsize(out)} bytes")