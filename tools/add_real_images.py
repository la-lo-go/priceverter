"""Copy real shop photos into the debug test images (docs/REAL-IMAGES.md). Applies the EXIF rotation and scales the longest side to 2048 px, like a camera still.
Run: python tools/add_real_images.py <photo>... (in the order of REAL below)."""
import json, sys
from pathlib import Path
from PIL import Image, ImageOps

OUT = Path(__file__).resolve().parent.parent / "app/src/debug/assets/testimages"
# file, currency, prices that must be found, numbers that must not be prices, note
REAL = [
    ("16_real_jp_cameras.jpg", "JPY", [51700, 50600, 561000, 266200, 281600, 160600, 156200, 107800, 112750, 41800, 60500, 47300, 151800, 157850, 235400, 245850, 256300, 245300, 127600, 94600, 85800, 78100, 71500, 66000, 107800, 163900, 170500, 179300, 83800, 119350, 118800, 112200, 58300], [2430, 2610, 1830, 1230], "Camera case: about 45 small hanging tags, ¥ and 税込, megapixels (万画素), barcodes."),
    ("17_real_jp_omega.jpg", "JPY", [55000, 78000, 58000, 68000, 118000, 98800, 65000], [], "Watch tray at about 60 degrees: handwritten ¥68000-(込) tags and printed red ¥55,000 tags."),
    ("18_real_jp_rolex.jpg", "JPY", [2926000, 2387000, 2211000, 1976700, 1867800, 1841400, 2618000, 2266000, 1919500, 2000900, 1532300, 1523500, 1119800, 1150600, 1116500, 1090100, 1086800, 1057100, 1130800, 1075800, 1064800, 1145100, 991100, 988900, 1021900], [16233], "Electronic labels: ¥ 1,057,100 税込 and a smaller tax-free price under it. Model numbers (16233G)."),
    ("19_real_jp_fuji_lens.jpg", "JPY", [189200, 18920], [16, 55, 24, 84, 2.8, 30, 72, 410], "One big shelf tag: ¥189,200円, points ¥18,920円分, lens specs (16-55mm, F2.8, 30 cm, 72mm, 410g), barcode."),
    ("20_real_jp_seiko.jpg", "JPY", [52800, 35200, 34320, 41360, 32560], [], "Watches behind glass: reflections, red ¥52,800 tags, some cut or blurred."),
    ("21_real_jp_pokemon.jpg", "JPY", [10000, 8000, 6000, 7000, 11000, 2000, 4000, 1200, 300, 800, 900, 700, 2500, 3500, 500, 1000, 1500], [2025], "Buy-price poster: big ¥10,000 cells, a small table, the date 2025年10月号."),
]

def main(photos):
    real = []
    for (name, cur, must, noise, note), src in zip(REAL, photos):
        img = ImageOps.exif_transpose(Image.open(src)).convert("RGB")
        img.thumbnail((2048, 2048))
        img.save(OUT / name, "JPEG", quality=88)
        real.append({"file": name, "expectedCurrency": cur, "mustFind": must, "noise": noise, "note": note})
    (OUT / "real.json").write_text(json.dumps(real, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"wrote {len(real)} images")

if __name__ == "__main__":
    main(sys.argv[1:])
