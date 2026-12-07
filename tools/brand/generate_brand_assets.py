"""Generate every 同桌 Deskmate brand asset from one geometry source.

Mark: two people sitting shoulder to shoulder behind one shared desk.
Run from the repo root (requires Pillow, dev-only):

    python tools/brand/generate_brand_assets.py

Outputs
  docs/brand/deskmate-icon.svg        app tile (rounded square), master vector
  docs/brand/deskmate-mark.svg        glyph only, for light backgrounds
  docs/brand/deskmate-mark-light.svg  glyph only, for dark backgrounds
  docs/brand/deskmate-icon-512.png    raster app tile
  docs/brand/banner.png               README hero (light)
  docs/brand/banner-dark.png          README hero (dark)
  docs/brand/social-preview.png       GitHub social preview 1280x640
  desktop/assets/deskmate.ico         Windows multi-size icon (16-48 DIB, 64-256 PNG)
  android/app/src/main/res/drawable/ic_launcher_fg.xml
  android/app/src/main/res/drawable/ic_launcher_mono.xml
  android/app/src/main/res/drawable/ic_launcher_bg.xml
  android/app/src/main/res/drawable/ic_deskmate_mark.xml
  android/app/src/main/res/drawable/ic_notification_deskmate.xml
"""
from __future__ import annotations

import io
import os
import struct
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
BRAND = ROOT / "docs" / "brand"
DRAWABLE = ROOT / "android" / "app" / "src" / "main" / "res" / "drawable"
ICO = ROOT / "desktop" / "assets" / "deskmate.ico"

PINE = "#2F6F5E"
CREAM = "#FAF7F2"
CORAL = "#E8836A"
INK = "#1F2A27"
MUTED = "#6B7A75"

GW, GH = 46.0, 40.0
TILE_RADIUS = 0.225  # fraction of tile size

# (kind, geometry, radius, part). Glyph-local units, box GW x GH.
SHAPES = [
    ("rrect", (0.0, 21.5, 46.0, 28.5), 3.5, "desk"),
    ("rrect_b", (4.5, 26.0, 10.0, 40.0), 2.75, "desk"),
    ("rrect_b", (36.0, 26.0, 41.5, 40.0), 2.75, "desk"),
    ("circle", (14.75, 5.9), 5.9, "left"),
    ("dome", (6.25, 13.6, 22.25, 20.0), 0.0, "left"),
    ("circle", (31.25, 5.9), 5.9, "right"),
    ("dome", (23.75, 13.6, 39.75, 20.0), 0.0, "right"),
]


def rgb(hex_color: str) -> tuple[int, int, int]:
    h = hex_color.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))  # type: ignore[return-value]


def f(v: float) -> str:
    s = f"{v:.3f}".rstrip("0").rstrip(".")
    return s if s not in ("-0", "") else "0"


# ---------------------------------------------------------------- vector paths
def shape_path(kind: str, g: tuple, r: float, ox: float, oy: float, s: float) -> str:
    if kind == "circle":
        cx, cy = ox + g[0] * s, oy + g[1] * s
        rr = r * s
        return (f"M{f(cx - rr)},{f(cy)}a{f(rr)},{f(rr)} 0 1,0 {f(2 * rr)},0"
                f"a{f(rr)},{f(rr)} 0 1,0 {f(-2 * rr)},0z")
    x0, y0, x1, y1 = (ox + g[0] * s, oy + g[1] * s, ox + g[2] * s, oy + g[3] * s)
    if kind == "dome":
        rx, ry = (x1 - x0) / 2, (y1 - y0)
        return f"M{f(x0)},{f(y1)}A{f(rx)},{f(ry)} 0 0,1 {f(x1)},{f(y1)}z"
    rr = r * s
    if kind == "rrect":
        return (f"M{f(x0 + rr)},{f(y0)}H{f(x1 - rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x1)},{f(y0 + rr)}"
                f"V{f(y1 - rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x1 - rr)},{f(y1)}"
                f"H{f(x0 + rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x0)},{f(y1 - rr)}"
                f"V{f(y0 + rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x0 + rr)},{f(y0)}z")
    if kind == "rrect_b":
        return (f"M{f(x0)},{f(y0)}H{f(x1)}V{f(y1 - rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x1 - rr)},{f(y1)}"
                f"H{f(x0 + rr)}A{f(rr)},{f(rr)} 0 0,1 {f(x0)},{f(y1 - rr)}z")
    raise ValueError(kind)


def glyph_paths(ox: float, oy: float, s: float) -> dict[str, str]:
    """Return {'cream': path, 'coral': path} for desk+left person and right person."""
    cream, coral = [], []
    for kind, g, r, part in SHAPES:
        (coral if part == "right" else cream).append(shape_path(kind, g, r, ox, oy, s))
    return {"cream": "".join(cream), "coral": "".join(coral)}


def glyph_origin(canvas: float, frac: float) -> tuple[float, float, float]:
    s = canvas * frac / GW
    return (canvas - GW * s) / 2, (canvas - GH * s) / 2, s


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")
    print("wrote", path.relative_to(ROOT))


def svg_assets() -> None:
    n = 512
    ox, oy, s = glyph_origin(n, 0.60)
    p = glyph_paths(ox, oy, s)
    write(BRAND / "deskmate-icon.svg", f"""<svg xmlns="http://www.w3.org/2000/svg" width="{n}" height="{n}" viewBox="0 0 {n} {n}">
  <title>同桌 Deskmate</title>
  <rect width="{n}" height="{n}" rx="{f(n * TILE_RADIUS)}" fill="{PINE}"/>
  <path fill="{CREAM}" d="{p['cream']}"/>
  <path fill="{CORAL}" d="{p['coral']}"/>
</svg>
""")
    ox, oy, s = glyph_origin(GW, 1.0)
    p = glyph_paths(0, 0, 1.0)
    for name, base in (("deskmate-mark.svg", PINE), ("deskmate-mark-light.svg", CREAM)):
        write(BRAND / name, f"""<svg xmlns="http://www.w3.org/2000/svg" width="{f(GW * 4)}" height="{f(GH * 4)}" viewBox="0 0 {f(GW)} {f(GH)}">
  <title>同桌 Deskmate</title>
  <path fill="{base}" d="{p['cream']}"/>
  <path fill="{CORAL}" d="{p['coral']}"/>
</svg>
""")


def android_assets() -> None:
    # Adaptive icon foreground: 108dp canvas, glyph kept well inside the 66dp safe circle.
    ox, oy, s = 54 - GW / 2, 54 - GH / 2, 1.0
    p = glyph_paths(ox, oy, s)
    write(DRAWABLE / "ic_launcher_fg.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/brand/generate_brand_assets.py. 同桌 Deskmate: two people at one desk. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="{CREAM}"
        android:pathData="{p['cream']}" />
    <path
        android:fillColor="{CORAL}"
        android:pathData="{p['coral']}" />
</vector>
""")
    write(DRAWABLE / "ic_launcher_mono.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/brand/generate_brand_assets.py. Android 13+ themed icon layer. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{p['cream']}{p['coral']}" />
</vector>
""")
    write(DRAWABLE / "ic_launcher_bg.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="{PINE}" />
</shape>
""")
    n = 96
    ox, oy, s = glyph_origin(n, 0.60)
    p = glyph_paths(ox, oy, s)
    write(DRAWABLE / "ic_deskmate_mark.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/brand/generate_brand_assets.py. In-app brand tile. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="96dp"
    android:height="96dp"
    android:viewportWidth="{n}"
    android:viewportHeight="{n}">
    <path
        android:fillColor="{PINE}"
        android:pathData="{shape_path('rrect', (0, 0, n, n), n * TILE_RADIUS, 0, 0, 1.0)}" />
    <path
        android:fillColor="{CREAM}"
        android:pathData="{p['cream']}" />
    <path
        android:fillColor="{CORAL}"
        android:pathData="{p['coral']}" />
</vector>
""")
    n = 24
    ox, oy, s = glyph_origin(n, 0.90)
    p = glyph_paths(ox, oy, s)
    write(DRAWABLE / "ic_notification_deskmate.xml", f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/brand/generate_brand_assets.py. Status bar silhouette. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="{p['cream']}{p['coral']}" />
</vector>
""")


# ---------------------------------------------------------------- rasters
def draw_glyph(d: ImageDraw.ImageDraw, ox: float, oy: float, s: float,
               cream=CREAM, coral=CORAL) -> None:
    for kind, g, r, part in SHAPES:
        col = rgb(coral if part == "right" else cream)
        if kind == "circle":
            cx, cy = g
            d.ellipse([ox + (cx - r) * s, oy + (cy - r) * s, ox + (cx + r) * s, oy + (cy + r) * s], fill=col)
            continue
        x0, y0, x1, y1 = g
        box = [ox + x0 * s, oy + y0 * s, ox + x1 * s, oy + y1 * s]
        if kind == "dome":
            h = y1 - y0
            d.chord([box[0], box[1], box[2], oy + (y0 + 2 * h) * s], 180, 360, fill=col)
        elif kind == "rrect":
            d.rounded_rectangle(box, radius=r * s, fill=col)
        elif kind == "rrect_b":
            d.rounded_rectangle(box, radius=r * s, fill=col, corners=(False, False, True, True))


def render_tile(size: int, ss: int = 8) -> Image.Image:
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, big - 1, big - 1], radius=big * TILE_RADIUS, fill=rgb(PINE))
    frac = 0.60 if size >= 48 else (0.68 if size >= 24 else 0.76)
    ox, oy, s = glyph_origin(big, frac)
    draw_glyph(d, ox, oy, s)
    return img.resize((size, size), Image.LANCZOS)


def dib_entry(img: Image.Image) -> bytes:
    w, h = img.size
    header = struct.pack("<IiiHHIIiiII", 40, w, h * 2, 1, 32, 0, w * h * 4, 0, 0, 0, 0)
    px = img.tobytes("raw", "BGRA")
    rows = [px[y * w * 4:(y + 1) * w * 4] for y in range(h)]
    xor = b"".join(reversed(rows))
    mask_stride = ((w + 31) // 32) * 4
    and_mask = b"\x00" * (mask_stride * h)
    return header + xor + and_mask


def write_ico() -> None:
    sizes = [16, 24, 32, 48, 64, 128, 256]
    blobs = []
    for sz in sizes:
        im = render_tile(sz)
        if sz >= 64:
            buf = io.BytesIO()
            im.save(buf, format="PNG", optimize=True)
            blobs.append(buf.getvalue())
        else:
            blobs.append(dib_entry(im))
    out = struct.pack("<HHH", 0, 1, len(sizes))
    offset = 6 + 16 * len(sizes)
    for sz, blob in zip(sizes, blobs):
        out += struct.pack("<BBBBHHII", sz % 256, sz % 256, 0, 0, 1, 32, len(blob), offset)
        offset += len(blob)
    out += b"".join(blobs)
    ICO.parent.mkdir(parents=True, exist_ok=True)
    ICO.write_bytes(out)
    print("wrote", ICO.relative_to(ROOT), len(out), "bytes")


FONT_DIR = Path(os.environ.get("WINDIR", r"C:\Windows")) / "Fonts"


def font(name: str, size: int, index: int = 0) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(FONT_DIR / name), size, index=index)


def banner(width: int, height: int, dark: bool, path: Path, compact: bool = False) -> None:
    ss = 2
    W, H = width * ss, height * ss
    bg = rgb("#141817") if dark else rgb(CREAM)
    title_col = rgb("#ECE8DF") if dark else rgb(INK)
    sub_col = rgb("#9AA8A2") if dark else rgb(MUTED)
    img = Image.new("RGBA", (W, H), bg + (255,))
    d = ImageDraw.Draw(img)

    # Soft desk-line motif behind the copy
    line_col = rgb("#1F2624") if dark else rgb("#EFE9DF")
    d.rounded_rectangle([0, int(H * 0.86), W, int(H * 0.86) + 6 * ss], radius=3 * ss, fill=line_col)

    icon_px = int(H * (0.44 if not compact else 0.40))
    tile = render_tile(icon_px // ss * ss if icon_px > 0 else 256, ss=4).resize((icon_px, icon_px), Image.LANCZOS)
    title_size = int(H * 0.17)
    t_font = font("msyhbd.ttc", title_size)
    e_font = font("seguisb.ttf", int(title_size * 0.62))
    tag_font = font("msyh.ttc", int(H * 0.062))
    feat_font = font("msyh.ttc", int(H * 0.044))

    gap = int(H * 0.07)
    title = "同桌"
    en = "Deskmate"
    tagline = "隔着屏幕，也做彼此的同桌。"
    features = "双人共学  ·  番茄专注  ·  待办清单  ·  Android & Windows"

    tw = d.textlength(title, font=t_font)
    ew = d.textlength(en, font=e_font)
    block_w = max(tw + int(H * 0.05) + ew, d.textlength(tagline, font=tag_font), d.textlength(features, font=feat_font))
    total_w = icon_px + gap + block_w
    x0 = int((W - total_w) / 2)
    cy = int(H * 0.47)
    img.alpha_composite(tile, (x0, cy - icon_px // 2))

    tx = x0 + icon_px + gap
    t_h = d.textbbox((0, 0), title, font=t_font)[3]
    tag_h = d.textbbox((0, 0), tagline, font=tag_font)[3]
    feat_h = d.textbbox((0, 0), features, font=feat_font)[3]
    gap1 = int(H * 0.045)
    gap2 = int(H * 0.035)
    text_block_h = t_h + gap1 + tag_h + gap2 + feat_h
    top = cy - text_block_h // 2 - int(H * 0.015)

    d.text((tx, top), title, font=t_font, fill=title_col)
    t_bbox = d.textbbox((tx, top), title, font=t_font)
    e_bbox = d.textbbox((0, 0), en, font=e_font)
    d.text((tx + tw + int(H * 0.045), t_bbox[3] - e_bbox[3] - int(H * 0.008)), en,
           font=e_font, fill=rgb(PINE) if not dark else rgb("#6EC4A7"))
    tag_y = t_bbox[3] + gap1
    d.text((tx, tag_y), tagline, font=tag_font, fill=title_col)
    tag_bbox = d.textbbox((tx, tag_y), tagline, font=tag_font)
    d.text((tx, tag_bbox[3] + gap2), features, font=feat_font, fill=sub_col)

    img = img.resize((width, height), Image.LANCZOS).convert("RGB")
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, optimize=True)
    print("wrote", path.relative_to(ROOT))


def raster_assets() -> None:
    BRAND.mkdir(parents=True, exist_ok=True)
    render_tile(512, ss=4).save(BRAND / "deskmate-icon-512.png", optimize=True)
    print("wrote", (BRAND / "deskmate-icon-512.png").relative_to(ROOT))
    banner(1280, 400, False, BRAND / "banner.png")
    banner(1280, 400, True, BRAND / "banner-dark.png")
    banner(1280, 640, False, BRAND / "social-preview.png", compact=True)
    write_ico()


if __name__ == "__main__":
    svg_assets()
    android_assets()
    raster_assets()
