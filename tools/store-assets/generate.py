# /// script
# requires-python = ">=3.11"
# dependencies = ["pillow"]
# ///
"""Makes the Google Play images from the E2E screenshots.

Usage:
    uv run tools/store-assets/generate.py [--run e2e-artifacts/<timestamp>]
With --run, it first copies the screenshots of that E2E run to docs/assets/screenshots.
The icon and the feature graphic use the colors and the path of the launcher icon.
"""

from __future__ import annotations

import argparse
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
SOURCES = ROOT / "docs" / "assets" / "screenshots"
IMAGES = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images"

BLACK = "#121212"
GOLD = "#FFC20E"
SCALE = 4  # Draw large, then reduce: smooth edges.

# E2E screenshot in listing order, with its headline. Only synthetic test images (docs/RELEASE-FAILURES.md 23).
CAPTIONS = (
    ("02_cn_yuan_word_live", "Prices in your currency"),
    ("shelf_live", "Many prices at once"),
    ("shelf_photo", "Take a photo to compare"),
    ("01_P1_hold_price_opens_calculator", "Bargain in two currencies"),
    ("02_W1_W4_show_to_seller", "Show your offer"),
    ("08_H1_H2_equals_saves_offers", "Follow each offer"),
)

CANVAS = (1080, 1920)
DEVICE_BOX = (60, 260, 1020, 1860)
BEZEL = 16
RADIUS = 64

FONTS = (
    "C:/Windows/Fonts/arialbd.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
)

# The two waves of ic_launcher_foreground.xml, in its 108 x 108 viewport: start point, then cubic curves.
WAVES = [
    [(39.5, y), ((44.25, y - 5), (49.25, y - 5), (54, y)), ((58.75, y + 5), (63.75, y + 5), (68.5, y))]
    for y in (47.5, 60.5)
]
STROKE = 7


def font(size: int) -> ImageFont.FreeTypeFont:
    path = next((p for p in FONTS if Path(p).is_file()), None)
    if not path:
        raise SystemExit("No bold font found. Add its path to FONTS.")
    return ImageFont.truetype(path, size)


def draw_mark(draw: ImageDraw.ImageDraw, color: str, scale: float, dx: float, dy: float) -> None:
    """Draws the "≈" of the launcher icon as many round dots along its curves."""
    radius = STROKE * scale / 2
    for start, *curves in WAVES:
        for a, b, end in curves:
            for t in (i / 200 for i in range(201)):
                x, y = (
                    (1 - t) ** 3 * p0 + 3 * (1 - t) ** 2 * t * p1 + 3 * (1 - t) * t**2 * p2 + t**3 * p3
                    for p0, p1, p2, p3 in zip(start, a, b, end)
                )
                cx, cy = x * scale + dx, y * scale + dy
                draw.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=color)
            start = end


def icon() -> Image.Image:
    side = 512 * SCALE
    image = Image.new("RGBA", (side, side), BLACK)
    # The launcher shows the center 72 of the 108 units. The store icon uses the same crop.
    scale = side / 72
    draw_mark(ImageDraw.Draw(image), GOLD, scale, -18 * scale, -18 * scale)
    return image.resize((512, 512), Image.LANCZOS)


def feature_graphic() -> Image.Image:
    image = Image.new("RGB", (1024 * SCALE, 500 * SCALE), GOLD)
    draw = ImageDraw.Draw(image)
    text, face = "Priceverter", font(104 * SCALE)
    mark_scale, gap = 6.2 * SCALE, 36 * SCALE
    mark_width = (29 + STROKE) * mark_scale
    left = (image.width - mark_width - gap - draw.textlength(text, font=face)) / 2
    middle = image.height / 2
    draw_mark(draw, BLACK, mark_scale, left - (39.5 - STROKE / 2) * mark_scale, middle - 54 * mark_scale)
    draw.text((left + mark_width + gap, middle), text, font=face, fill=BLACK, anchor="lm")
    return image.resize((1024, 500), Image.LANCZOS)


def framed(screenshot: Image.Image, headline: str) -> Image.Image:
    """The whole device screen on a gold background, with the headline above it."""
    canvas = Image.new("RGB", CANVAS, GOLD)
    draw = ImageDraw.Draw(canvas)
    draw.text((CANVAS[0] / 2, 140), headline, font=font(68), fill=BLACK, anchor="mm")
    left, top, right, bottom = DEVICE_BOX
    fit = min((right - left - 2 * BEZEL) / screenshot.width, (bottom - top - 2 * BEZEL) / screenshot.height)
    screen = screenshot.resize((round(screenshot.width * fit), round(screenshot.height * fit)), Image.LANCZOS)
    x = (CANVAS[0] - screen.width) // 2
    draw.rounded_rectangle((x - BEZEL, top, x + screen.width + BEZEL, top + screen.height + 2 * BEZEL), RADIUS, fill=BLACK)
    mask = Image.new("L", (screen.width * SCALE, screen.height * SCALE), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), (RADIUS - BEZEL) * SCALE, fill=255)
    canvas.paste(screen, (x, top + BEZEL), mask.resize(screen.size, Image.LANCZOS))
    return canvas


def require(folder: Path, suffix: str) -> list[Path]:
    files = [folder / f"{name}{suffix}" for name, _ in CAPTIONS]
    missing = [file.name for file in files if not file.is_file()]
    if missing:
        raise SystemExit(f"Missing in {folder}: {', '.join(missing)}")
    return files


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--run", type=Path, help="E2E run folder with new screenshots")
    args = parser.parse_args()

    if args.run:
        captures = require(args.run, ".png")
        SOURCES.mkdir(parents=True, exist_ok=True)
        for file in captures:
            Image.open(file).convert("RGB").save(SOURCES / f"{file.stem}.webp", quality=92, method=6)

    screenshots = IMAGES / "phoneScreenshots"
    screenshots.mkdir(parents=True, exist_ok=True)
    icon().save(IMAGES / "icon.png")
    feature_graphic().save(IMAGES / "featureGraphic.png")
    for index, (file, (_, headline)) in enumerate(zip(require(SOURCES, ".webp"), CAPTIONS), start=1):
        framed(Image.open(file).convert("RGB"), headline).save(screenshots / f"{index}.png")
    print(f"Wrote the icon, the feature graphic and {len(CAPTIONS)} screenshots to {IMAGES.relative_to(ROOT)}.")


if __name__ == "__main__":
    main()
