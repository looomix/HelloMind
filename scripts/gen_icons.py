#!/usr/bin/env python3
"""Generate every HelloMind icon asset from the master icon.

Input (first that exists):
  design/icon_master.png   (1024x1024 RGBA master artwork)
  design/icon_master.b64   (optional base64 mirror of the same PNG)
  otherwise a procedural fallback brand mark is drawn with Pillow

Outputs:
  composeApp/src/androidMain/res/mipmap-*/ic_launcher.png (+ ic_launcher_round.png)
  composeApp/src/desktopMain/resources/icon.png, icon.ico
  setup/HelloMind.Setup/Assets/app.png, app.ico
  docs/icon.png, docs/banner.png

Usage:  python scripts/gen_icons.py
"""
import base64
import io
import os
import shutil
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# Brand palette shared with the in-app LogoMark and docs/logo.svg.
FLAME_TOP = (255, 145, 70)
FLAME_MID = (255, 94, 43)
FLAME_BOTTOM = (232, 55, 26)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def brand_gradient(size_w: int, size_h: int) -> Image.Image:
    """Warm orange-red gradient (XMind-like palette, HelloMind mark)."""
    grad = Image.new("RGB", (1, max(size_w, size_h)))
    n = grad.height
    for y in range(n):
        t = y / max(1, n - 1)
        if t <= 0.5:
            color = lerp(FLAME_TOP, FLAME_MID, t * 2)
        else:
            color = lerp(FLAME_MID, FLAME_BOTTOM, (t - 0.5) * 2)
        grad.putpixel((0, y), color)
    return grad.resize((size_w, size_h), Image.BICUBIC)


def stroke_round(draw: ImageDraw.ImageDraw, points, width: int, fill):
    """Polyline with round caps and round joins."""
    draw.line(points, fill=fill, width=width, joint="curve")
    r = width // 2
    for x, y in points:
        draw.ellipse((x - r, y - r, x + r, y + r), fill=fill)


def procedural_master() -> Image.Image:
    """Fallback brand mark drawn with Pillow, used only when no master PNG/b64 exists."""
    s = 1024
    img = brand_gradient(s, s).convert("RGBA")

    # Soft warm glows, matching the glassy top-left light of the master artwork.
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-260, -300, 760, 620), fill=(255, 255, 255, 48))
    gd.ellipse((560, 520, 1280, 1260), fill=(160, 20, 0, 42))
    glow = glow.filter(ImageFilter.GaussianBlur(110))
    img = Image.alpha_composite(img, glow)

    # Soft drop shadow under the white monogram.
    shadow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)

    def p(x, y):
        return (int(x * s), int(y * s))

    def line(draw, pts, width, fill):
        stroke_round(draw, [(int(x * s), int(y * s)) for x, y in pts], int(width * s), fill)

    lw = 0.082
    shadow_ink = (110, 18, 0, 70)
    line(sd, [(0.31, 0.36), (0.31, 0.74)], lw, shadow_ink)
    line(sd, [(0.31, 0.58), (0.47, 0.58)], lw, shadow_ink)
    line(sd, [(0.47, 0.74), (0.47, 0.37), (0.585, 0.57), (0.70, 0.37), (0.70, 0.74)], lw, shadow_ink)
    line(sd, [(0.31, 0.48), (0.21, 0.48)], lw * 0.72, shadow_ink)
    line(sd, [(0.70, 0.60), (0.80, 0.60)], lw * 0.72, shadow_ink)
    line(sd, [(0.47, 0.37), (0.40, 0.28)], lw * 0.72, shadow_ink)
    line(sd, [(0.70, 0.37), (0.76, 0.28)], lw * 0.72, shadow_ink)
    for cx, cy, r in [(0.195, 0.48, 0.040), (0.815, 0.60, 0.040), (0.385, 0.27, 0.040), (0.775, 0.27, 0.040)]:
        sd.ellipse((int((cx - r) * s), int((cy - r + 0.012) * s), int((cx + r) * s), int((cy + r + 0.012) * s)), fill=shadow_ink)
    shadow = shadow.filter(ImageFilter.GaussianBlur(12))
    img = Image.alpha_composite(img, shadow)
    d = ImageDraw.Draw(img)

    white = (255, 255, 255, 255)
    # "HM" monogram: H stem/crossbar on the left, M peaks on the right, with mind-map branch nodes.
    line(d, [(0.31, 0.36), (0.31, 0.74)], lw, white)
    line(d, [(0.31, 0.58), (0.47, 0.58)], lw, white)
    line(d, [(0.47, 0.74), (0.47, 0.37), (0.585, 0.57), (0.70, 0.37), (0.70, 0.74)], lw, white)
    branch_w = lw * 0.72
    line(d, [(0.31, 0.48), (0.21, 0.48)], branch_w, white)
    line(d, [(0.70, 0.60), (0.80, 0.60)], branch_w, white)
    line(d, [(0.47, 0.37), (0.40, 0.28)], branch_w, white)
    line(d, [(0.70, 0.37), (0.76, 0.28)], branch_w, white)
    node_r = 0.044
    for cx, cy in [(0.195, 0.48), (0.815, 0.60), (0.385, 0.27), (0.775, 0.27)]:
        d.ellipse((int((cx - node_r) * s), int((cy - node_r) * s), int((cx + node_r) * s), int((cy + node_r) * s)), fill=white)

    # Glossy top-left sheen.
    sheen = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    shd = ImageDraw.Draw(sheen)
    shd.ellipse((-260, -420, 900, 420), fill=(255, 255, 255, 46))
    sheen = sheen.filter(ImageFilter.GaussianBlur(55))
    img = Image.alpha_composite(img, sheen)

    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, s - 1, s - 1), radius=int(s * 0.235), fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def normalize_master(im: Image.Image) -> Image.Image:
    """Crop a padded render to the colored icon bounds and normalize to 1024px."""
    rgb = im.convert("RGB")
    w, h = rgb.size
    px = rgb.load()
    xs, ys = [], []
    step = max(1, min(w, h) // 512)
    for y in range(0, h, step):
        for x in range(0, w, step):
            r, g, b = px[x, y]
            if max(r, g, b) - min(r, g, b) > 55 and max(r, g, b) > 120:
                xs.append(x)
                ys.append(y)
    if not xs:
        return im.convert("RGBA").resize((1024, 1024), Image.LANCZOS)
    x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
    side = max(x1 - x0, y1 - y0) + 8
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
    box = (max(0, cx - side // 2), max(0, cy - side // 2), min(w, cx + side // 2), min(h, cy + side // 2))
    cropped = im.crop(box)
    if cropped.width != cropped.height:
        side = min(cropped.width, cropped.height)
        left = (cropped.width - side) // 2
        top = (cropped.height - side) // 2
        cropped = cropped.crop((left, top, left + side, top + side))
    return cropped.resize((1024, 1024), Image.LANCZOS).convert("RGBA")


def load_master() -> Image.Image:
    png = os.path.join(ROOT, "design", "icon_master.png")
    if os.path.exists(png):
        return normalize_master(Image.open(png).convert("RGBA"))
    b64 = os.path.join(ROOT, "design", "icon_master.b64")
    if os.path.exists(b64):
        with open(b64, "r", encoding="ascii") as f:
            data = base64.b64decode("".join(f.read().split()))
        return normalize_master(Image.open(io.BytesIO(data)).convert("RGBA"))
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

    bg = brand_gradient(W, H).convert("RGBA")

    # soft decorative glows
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((1020, -170, 1620, 430), fill=(255, 255, 255, 34))
    gd.ellipse((-130, 280, 250, 660), fill=(255, 190, 120, 70))
    gd.ellipse((830, 240, 1010, 420), fill=(255, 230, 200, 55))
    glow = glow.filter(ImageFilter.GaussianBlur(46))
    bg = Image.alpha_composite(bg, glow)

    # icon
    icon = shaped_icon(master, 264)
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((84, 92, 84 + 264, 92 + 264), radius=62, fill=(110, 20, 5, 110))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))
    bg = Image.alpha_composite(bg, shadow)
    bg.alpha_composite(icon, (84, 80))

    draw = ImageDraw.Draw(bg)
    x0, base_y = 396, 200
    draw.text((x0, base_y), "Hello", font=bold, fill=(255, 255, 255, 255), anchor="ls")
    hello_w = draw.textlength("Hello", font=bold)
    draw.text((x0 + hello_w + 2, base_y), "Mind", font=bold, fill=(255, 233, 204, 255), anchor="ls")

    draw.text((x0 + 4, 252), "开源 · 离线 · 跨平台思维导图", font=cjk, fill=(255, 246, 236, 255))
    if small is not None:
        draw.text((x0 + 4, 312), "Windows  ·  Android  ·  Kotlin Multiplatform  ·  Apache-2.0", font=small, fill=(255, 228, 204, 255))

    # translucent pill with repo path (alpha-blended so the gradient shows through)
    if small is not None:
        pill = "github.com/looomix/HelloMind"
        tw = draw.textlength(pill, font=small)
        overlay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(overlay).rounded_rectangle((x0, 352, x0 + tw + 36, 392), radius=20, fill=(255, 255, 255, 48))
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

    # Setup project mirrors the same brand icon so an installer build never uses a stale logo.
    sdir = os.path.join(ROOT, "setup", "HelloMind.Setup", "Assets")
    os.makedirs(sdir, exist_ok=True)
    shutil.copyfile(os.path.join(rdir, "icon.ico"), os.path.join(sdir, "app.ico"))
    shutil.copyfile(os.path.join(rdir, "icon.png"), os.path.join(sdir, "app.png"))

    # docs
    ddir = os.path.join(ROOT, "docs")
    os.makedirs(ddir, exist_ok=True)
    shaped_icon(master, 512).save(os.path.join(ddir, "icon.png"))
    make_banner(master, os.path.join(ddir, "banner.png"))
    print("icons generated OK")


if __name__ == "__main__":
    sys.exit(main())
