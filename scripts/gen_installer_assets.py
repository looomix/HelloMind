#!/usr/bin/env python3
"""Generate modern Windows MSI wizard bitmaps for jpackage/WiX.

WiX v3 expects fixed-size BMP files:
  dialog.bmp  493 x 312  welcome/completion background
  banner.bmp  493 x 58   top banner for inner dialogs

The artwork is generated from the same brand master used by the app icons.
Only raster assets are written; the WiX templates stay text-only in Git.
"""

from __future__ import annotations

import os
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "scripts"))

from gen_icons import load_master, shaped_icon, winfont  # noqa: E402

INDIGO = (79, 70, 229)
VIOLET = (124, 58, 237)
CYAN = (6, 182, 212)
SURFACE = (248, 250, 252)
WHITE = (255, 255, 255)


def _vertical_gradient(size, top, bottom):
    w, h = size
    strip = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        strip.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    return strip.resize((w, h), Image.BICUBIC).convert("RGBA")


def _font(name: str, size: int):
    path = winfont(name)
    try:
        from PIL import ImageFont

        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    except Exception:
        pass
    return None


def _brand_mark(size: int) -> Image.Image:
    master = load_master()
    return shaped_icon(master, size)


def make_dialog(path: str) -> None:
    w, h = 493, 312
    img = Image.new("RGBA", (w, h), SURFACE + (255,))

    panel_w = 178
    panel = _vertical_gradient((panel_w, h), INDIGO, VIOLET)
    img.alpha_composite(panel, (0, 0))

    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-72, 188, 142, 402), fill=(34, 211, 238, 54))
    gd.ellipse((82, -76, 250, 92), fill=(255, 255, 255, 34))
    gd.rounded_rectangle((22, 238, 150, 240), radius=1, fill=(255, 255, 255, 42))
    gd.rounded_rectangle((22, 250, 112, 252), radius=1, fill=(255, 255, 255, 24))
    # Extremely quiet ambient color on the content side; avoid literal node
    # art here because welcome/completion copy length varies by language.
    gd.ellipse((360, 214, 512, 344), fill=(99, 102, 241, 20))
    gd.ellipse((430, -52, 548, 72), fill=(6, 182, 212, 16))
    glow = glow.filter(ImageFilter.GaussianBlur(22))
    img = Image.alpha_composite(img, glow)

    mark = _brand_mark(62)
    shadow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((30, 34, 92, 96), radius=17, fill=(15, 23, 42, 90))
    shadow = shadow.filter(ImageFilter.GaussianBlur(10))
    img = Image.alpha_composite(img, shadow)
    img.alpha_composite(mark, (30, 34))

    d = ImageDraw.Draw(img)
    title_font = _font("seguisb.ttf", 25) or _font("segoeui.ttf", 25)
    sub_font = _font("msyh.ttc", 11)
    version_font = _font("segoeui.ttf", 10)

    d.text((28, 116), "Hello", font=title_font, fill=WHITE + (255,))
    hello_w = d.textlength("Hello", font=title_font) if title_font else 62
    d.text((28 + hello_w - 1, 116), "Mind", font=title_font, fill=(199, 210, 254, 255))
    if sub_font:
        d.text((30, 153), "离线思维导图", font=sub_font, fill=(224, 231, 255, 235))

    pill = "v0.1.1"
    if version_font:
        tw = d.textlength(pill, font=version_font)
        overlay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        ImageDraw.Draw(overlay).rounded_rectangle(
            (28, 270, 28 + tw + 22, 290), radius=10, fill=(255, 255, 255, 34)
        )
        img = Image.alpha_composite(img, overlay)
        d = ImageDraw.Draw(img)
        d.text((39, 275), pill, font=version_font, fill=WHITE + (235,))

    img.convert("RGB").save(path, format="BMP")


def make_banner(path: str) -> None:
    w, h = 493, 58
    img = Image.new("RGBA", (w, h), WHITE + (255,))
    d = ImageDraw.Draw(img)

    # Quiet right-side brand decoration; left side remains clear for MSI title text.
    d.rounded_rectangle((392, 0, 493, 58), radius=0, fill=(248, 250, 252, 255))
    d.line((420, 18, 448, 10), fill=(99, 102, 241, 70), width=1)
    d.line((420, 18, 454, 29), fill=(6, 182, 212, 70), width=1)
    d.ellipse((414, 12, 426, 24), fill=INDIGO + (230,))
    d.ellipse((445, 7, 453, 15), fill=CYAN + (220,))
    d.ellipse((451, 26, 459, 34), fill=VIOLET + (190,))

    # Thin gradient accent line gives the old wizard chrome a crisp modern edge.
    gradient = _vertical_gradient((w, 3), INDIGO, CYAN)
    img.alpha_composite(gradient, (0, h - 3))

    img.convert("RGB").save(path, format="BMP")


def main() -> int:
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "installer", "wix")
    os.makedirs(out_dir, exist_ok=True)
    dialog = os.path.join(out_dir, "dialog.bmp")
    banner = os.path.join(out_dir, "banner.bmp")
    make_dialog(dialog)
    make_banner(banner)
    print(f"installer artwork generated: {dialog}, {banner}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
