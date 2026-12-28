#!/usr/bin/env python3
"""Generate every HelloMind icon asset from the master icon.

Input (first that exists):
  design/icon_master.png   (1024x1024 RGBA master artwork)
  design/icon_master.b64   (optional base64 mirror of the same PNG)
  otherwise a procedural fallback brand mark is drawn with Pillow

Outputs:
  composeApp/src/androidMain/res/mipmap-*/ic_launcher.png (+ ic_launcher_round.png)
  composeApp/src/desktopMain/resources/icon.png, icon.ico
  docs/icon.png, docs/banner.png

Usage:  python scripts/gen_icons.py
"""
import base64
import io
import os
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def procedural_master() -> Image.Image:
    """Fallback brand mark drawn with Pillow, used only when no master PNG/b64 exists."""
    s = 1024
    top, bottom = (67, 56, 202), (124, 58, 237)
    grad = Image.new("RGB", (1, s))
    for y in range(s):
        t = y / (s - 1)
        grad.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    base = grad.resize((s, s), Image.BICUBIC).convert("RGBA")

    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-140, 520, 520, 1180), fill=(255, 122, 89, 70))
    gd.ellipse((560, -220, 1240, 460), fill=(255, 255, 255, 38))
    glow = glow.filter(ImageFilter.GaussianBlur(90))
    img = Image.alpha_composite(base, glow)
    d = ImageDraw.Draw(img)

    white = (255, 255, 255, 255)
    indigo = (91, 75, 232, 255)
    coral = (255, 122, 89, 255)
    # speech bubble + tail
    d.rounded_rectangle((176, 214, 848, 726), radius=168, fill=white)
    d.polygon([(286, 690), (286, 842), (438, 704)], fill=white)
    # "H" built from two nodes joined by a bar
    d.rounded_rectangle((352, 356, 420, 584), radius=34, fill=indigo)
    d.rounded_rectangle((604, 356, 672, 584), radius=34, fill=indigo)
    d.rounded_rectangle((352, 436, 672, 504), radius=34, fill=indigo)
    # coral accent dot
    d.ellipse((724, 214, 828, 318), fill=coral)

    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, s - 1, s - 1), radius=int(s * 0.235), fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def load_master() -> Image.Image:
    png = os.path.join(ROOT, "design", "icon_master.png")
    if os.path.exists(png):
        return Image.open(png).convert("RGBA")
    b64 = os.path.join(ROOT, "design", "icon_master.b64")
    if os.path.exists(b64):
        with open(b64, "r", encoding="ascii") as f:
            data = base64.b64decode("".join(f.read().split()))
        return Image.open(io.BytesIO(data)).convert("RGBA")
    print("master not found - drawing the procedural fallback brand mark")
    return procedural_master()


def shaped_icon(img: Image.Image, size: int, circle: bool = False) -> Image.Image:
    big = size * 4 if size < 160 else size
    im = img.resize((big, big), Image.LANCZOS)
    w, h = im.size
    mask = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(mask)
    if circle:
        d.ellipse((0, 0, w - 1, h - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, w - 1, h - 1), radius=int(w * 0.235), fill=255)
    im.putalpha(ImageChops.multiply(im.split()[3], mask))
    return im.resize((size, size), Image.LANCZOS)


def find_font(candidates, size: int):
    for path in candidates:
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size)
            except Exception:
                continue
    return None


def winfont(name: str):
    return os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", name)


def make_banner(master: Image.Image, out_path: str):
    W, H = 1400, 420
    bold = find_font([winfont("seguibl.ttf"), winfont("segoeuib.ttf"), "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"], 118)
    cjk = find_font([winfont("msyhbd.ttc"), winfont("msyh.ttc"), "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"], 34)
    small = find_font([winfont("segoeuib.ttf"), winfont("seguibl.ttf"), "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"], 23)
    if bold is None or cjk is None:
        print("skip banner: no usable TrueType fonts on this machine")
        return

    # vertical gradient
    grad = Image.new("RGB", (1, H))
    top, bottom = (67, 56, 202), (124, 58, 237)
    for y in range(H):
        t = y / (H - 1)
        grad.putpixel((0, y), tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    bg = grad.resize((W, H), Image.BICUBIC).convert("RGBA")

    # soft decorative glows
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((1020, -170, 1620, 430), fill=(255, 255, 255, 26))
    gd.ellipse((-130, 280, 250, 660), fill=(255, 122, 89, 70))
    gd.ellipse((830, 240, 1010, 420), fill=(139, 92, 246, 90))
    glow = glow.filter(ImageFilter.GaussianBlur(46))
    bg = Image.alpha_composite(bg, glow)

    # icon
    icon = shaped_icon(master, 264)
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((84, 92, 84 + 264, 92 + 264), radius=62, fill=(15, 10, 60, 120))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))
    bg = Image.alpha_composite(bg, shadow)
    bg.alpha_composite(icon, (84, 80))

    draw = ImageDraw.Draw(bg)
    x0, base_y = 396, 200
    draw.text((x0, base_y), "Hello", font=bold, fill=(255, 255, 255, 255), anchor="ls")
    hello_w = draw.textlength("Hello", font=bold)
    draw.text((x0 + hello_w + 2, base_y), "Mind", font=bold, fill=(199, 210, 254, 255), anchor="ls")

    draw.text((x0 + 4, 252), "开源 · 离线 · 跨平台思维导图", font=cjk, fill=(240, 242, 255, 255))
    if small is not None:
        draw.text((x0 + 4, 312), "Windows  ·  Android  ·  Kotlin Multiplatform  ·  Apache-2.0", font=small, fill=(222, 226, 255, 255))

    # translucent pill with repo path (alpha-blended so the gradient shows through)
    if small is not None:
        pill = "github.com/looomix/HelloMind"
        tw = draw.textlength(pill, font=small)
        overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(overlay).rounded_rectangle((x0, 352, x0 + tw + 36, 392), radius=20, fill=(255, 255, 255, 42))
        bg = Image.alpha_composite(bg, overlay)
        draw = ImageDraw.Draw(bg)
        draw.text((x0 + 18, 362), pill, font=small, fill=(255, 255, 255, 255))

    # rounded corners + save
    mask = Image.new("L", (W, H), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, W - 1, H - 1), radius=40, fill=255)
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)
    out.save(out_path)


def main():
    master = load_master()
    print("master:", master.size)

    # Android mipmaps
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    res = os.path.join(ROOT, "composeApp", "src", "androidMain", "res")
    for d, s in densities.items():
        od = os.path.join(res, f"mipmap-{d}")
        os.makedirs(od, exist_ok=True)
        shaped_icon(master, s).save(os.path.join(od, "ic_launcher.png"))
        shaped_icon(master, s, circle=True).save(os.path.join(od, "ic_launcher_round.png"))

    # Desktop window icon + Windows .ico
    rdir = os.path.join(ROOT, "composeApp", "src", "desktopMain", "resources")
    os.makedirs(rdir, exist_ok=True)
    shaped_icon(master, 256).save(os.path.join(rdir, "icon.png"))
    shaped_icon(master, 256).save(
        os.path.join(rdir, "icon.ico"),
        sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)],
    )

    # docs
    ddir = os.path.join(ROOT, "docs")
    os.makedirs(ddir, exist_ok=True)
    shaped_icon(master, 512).save(os.path.join(ddir, "icon.png"))
    make_banner(master, os.path.join(ddir, "banner.png"))
    print("icons generated OK")


if __name__ == "__main__":
    sys.exit(main())
