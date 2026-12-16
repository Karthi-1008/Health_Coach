"""Generate Android launcher, adaptive and notification icons from docs/assets brand art.

Run from anywhere:  python scripts/make_icons.py
Needs Pillow. Writes into android/app/src/main/res/.
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "docs" / "assets"
RES = ROOT / "android" / "app" / "src" / "main" / "res"
BG = (248, 246, 238)
SS = 4  # supersample factor for clean edges

DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}


def art_with_alpha(src: Image.Image) -> Image.Image:
    """Replace the cream backdrop with soft transparency, keep the art colours."""
    out = Image.new("RGBA", src.size)
    sp = src.load()
    op = out.load()
    br, bg, bb = BG
    for y in range(src.height):
        for x in range(src.width):
            r, g, b = sp[x, y]
            d = ((r - br) ** 2 + (g - bg) ** 2 + (b - bb) ** 2) ** 0.5
            a = max(0.0, min(1.0, (d - 14.0) / 40.0))
            op[x, y] = (r, g, b, int(a * 255))
    return out


def fit(img: Image.Image, max_w: float, max_h: float) -> Image.Image:
    scale = min(max_w / img.width, max_h / img.height)
    size = (max(1, round(img.width * scale)), max(1, round(img.height * scale)))
    return img.resize(size, Image.LANCZOS)


def legacy_icon(src: Image.Image, px: int, frac: float) -> Image.Image:
    big = px * SS
    canvas = Image.new("RGB", (big, big), BG)
    art = fit(src, big * frac, big * frac)
    canvas.paste(art, ((big - art.width) // 2, (big - art.height) // 2))
    return canvas.resize((px, px), Image.LANCZOS)


def round_icon(src: Image.Image, px: int, frac: float) -> Image.Image:
    big = px * SS
    canvas = Image.new("RGB", (big, big), BG)
    art = fit(src, big * frac, big * frac)
    canvas.paste(art, ((big - art.width) // 2, (big - art.height) // 2))
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, big - 1, big - 1), fill=255)
    out = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    out.paste(canvas, (0, 0), mask)
    return out.resize((px, px), Image.LANCZOS)


def adaptive_foreground(art: Image.Image, px: int, frac: float) -> Image.Image:
    big = px * SS
    canvas = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    scaled = fit(art, big * frac, big * frac)
    canvas.paste(scaled, ((big - scaled.width) // 2, (big - scaled.height) // 2), scaled)
    return canvas.resize((px, px), Image.LANCZOS)


def notification_icon(mono: Image.Image, px: int) -> Image.Image:
    gray = mono.convert("L")
    out = Image.new("RGBA", gray.size, (255, 255, 255, 0))
    gp = gray.load()
    op = out.load()
    for y in range(gray.height):
        for x in range(gray.width):
            a = 255 - gp[x, y]
            if a > 8:
                op[x, y] = (255, 255, 255, min(255, int(a * 1.15)))
    return out.resize((px * SS, px * SS), Image.LANCZOS).resize((px, px), Image.LANCZOS)


def main() -> None:
    src = Image.open(ASSETS / "app-icon.png").convert("RGB")
    mono = Image.open(ASSETS / "monochrome-icon.png").convert("RGB")
    art = art_with_alpha(src)

    for name, scale in DENSITIES.items():
        mip = RES / f"mipmap-{name}"
        mip.mkdir(parents=True, exist_ok=True)
        legacy_icon(src, round(48 * scale), 0.84).save(mip / "ic_launcher.png")
        round_icon(src, round(48 * scale), 0.66).save(mip / "ic_launcher_round.png")
        adaptive_foreground(art, round(108 * scale), 0.57).save(mip / "ic_launcher_foreground.png")

        drw = RES / f"drawable-{name}"
        drw.mkdir(parents=True, exist_ok=True)
        notification_icon(mono, round(24 * scale)).save(drw / "ic_stat_health.png")

    anydpi = RES / "mipmap-anydpi-v26"
    anydpi.mkdir(parents=True, exist_ok=True)
    xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"""
    (anydpi / "ic_launcher.xml").write_text(xml, encoding="utf-8")
    (anydpi / "ic_launcher_round.xml").write_text(xml, encoding="utf-8")

    colors = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#F8F6EE</color>
</resources>
"""
    (RES / "values" / "colors.xml").write_text(colors, encoding="utf-8")
    print("Icons written to", RES)


if __name__ == "__main__":
    main()
