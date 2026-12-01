# -*- coding: utf-8 -*-
"""生成 6 个 App 图标候选（使用官方蓝牙 logo 标准路径）。"""
import math
import os
import numpy as np
from PIL import Image, ImageDraw

OUT = r"D:\code\ai-dev\blens\docs\app-icons"
os.makedirs(OUT, exist_ok=True)
SIZE = 512

# 官方蓝牙 logo（Material Icons "bluetooth" 24x24 路径的顶点）
BT_PTS = [
    (17.71, 7.71), (12, 2), (11, 2), (11, 9.59), (6.41, 5), (5, 6.41),
    (10.59, 12), (5, 17.59), (6.41, 19), (11, 14.41), (11, 22), (12, 22),
    (17.71, 16.29), (13.41, 12),
]
BT_CX = 11.355
BT_CY = 12.0
BT_HALF = 10.0  # 24x24 viewBox 的半高（y: 2..22）


def gradient(size, top, bottom):
    t = np.linspace(0, 1, size).reshape(size, 1, 1)
    arr = (1 - t) * np.array(top, dtype=float) + t * np.array(bottom, dtype=float)
    arr = np.tile(arr, (1, size, 1))
    return Image.fromarray(arr.astype(np.uint8), "RGB")


def rounded(size, radius):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size - 1, size - 1], radius=radius, fill=255)
    return mask


def canvas(bg, radius=96):
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    img.paste(bg.convert("RGB"), (0, 0), rounded(SIZE, radius))
    return img


def draw_bluetooth(d, cx, cy, h, color):
    """官方蓝牙 logo（填充多边形）。h 为半高。"""
    s = h / BT_HALF
    pts = [(cx + (x - BT_CX) * s, cy + (y - BT_CY) * s) for (x, y) in BT_PTS]
    d.polygon(pts, fill=color)


def draw_lens(d, cx, cy, r, color, width):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=color, width=width)
    a = math.radians(45)
    x1 = cx + r * 0.85 * math.cos(a)
    y1 = cy + r * 0.85 * math.sin(a)
    x2 = cx + (r * 1.75) * math.cos(a)
    y2 = cy + (r * 1.75) * math.sin(a)
    d.line([x1, y1, x2, y2], fill=color, width=width)


def arcs(d, cx, cy, rmax, color, width, levels=2):
    for i in range(1, levels + 1):
        r = rmax * i / levels
        d.arc([cx - r, cy - r, cx + r, cy + r], start=-60, end=60,
              fill=color, width=width)
    d.ellipse([cx - width, cy - width, cx + width, cy + width], fill=color)


def save(img, name):
    img.save(os.path.join(OUT, name), "PNG")
    print("saved", name)


def make1():
    im = canvas(gradient(SIZE, (0x2E, 0x6F, 0xBF), (0x16, 0x32, 0x4F)))
    d = ImageDraw.Draw(im)
    draw_bluetooth(d, 256, 256, 150, (0xFF, 0xFF, 0xFF))
    save(im, "icon-1.png")


def make2():
    im = canvas(gradient(SIZE, (0x00, 0xB4, 0xD8), (0x00, 0x5F, 0x8A)))
    d = ImageDraw.Draw(im)
    draw_lens(d, 256, 256, 150, (0xFF, 0xFF, 0xFF), 34)
    draw_bluetooth(d, 256, 256, 80, (0xFF, 0xFF, 0xFF))
    save(im, "icon-2.png")


def make3():
    im = canvas(gradient(SIZE, (0x0B, 0x25, 0x45), (0x13, 0x31, 0x5C)))
    d = ImageDraw.Draw(im)
    arcs(d, 256, 256, 200, (0x4D, 0xC7, 0xF5), 22, levels=2)
    draw_bluetooth(d, 256, 256, 96, (0x4D, 0xC7, 0xF5))
    save(im, "icon-3.png")


def make4():
    im = canvas(Image.new("RGB", (SIZE, SIZE), (0xFF, 0xFF, 0xFF)))
    d = ImageDraw.Draw(im)
    draw_lens(d, 256, 256, 150, (0x1F, 0x4E, 0x79), 30)
    draw_bluetooth(d, 256, 256, 80, (0x1F, 0x4E, 0x79))
    save(im, "icon-4.png")


def make5():
    im = canvas(gradient(SIZE, (0x5B, 0x4B, 0x8A), (0x2E, 0x4A, 0x8A)))
    d = ImageDraw.Draw(im)
    draw_lens(d, 256, 256, 140, (0xFF, 0xFF, 0xFF), 30)
    draw_bluetooth(d, 256, 256, 76, (0xFF, 0xFF, 0xFF))
    save(im, "icon-5.png")


def make6():
    im = canvas(gradient(SIZE, (0x0F, 0x17, 0x2A), (0x1E, 0x29, 0x3B)))
    d = ImageDraw.Draw(im)
    arcs(d, 256, 256, 210, (0x22, 0xD3, 0xEE), 20, levels=3)
    draw_bluetooth(d, 256, 256, 78, (0x22, 0xD3, 0xEE))
    save(im, "icon-6.png")


for f in (make1, make2, make3, make4, make5, make6):
    f()
print("DONE")
