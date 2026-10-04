"""Generate price tag test images and manifest.json. Needs Python 3 and Pillow. Run: python tools/gen_testimages.py"""
import json, random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops

OUT = Path(__file__).resolve().parent.parent / "app/src/debug/assets/testimages"
F = "C:/Windows/Fonts/"
W, H = 1080, 1920
font = lambda name, size: ImageFont.truetype(F + name, size)

# (file, label bg, text color, lines[(text, font, size)], currency, amount, ambiguous, note)
# Each line is centered. The first line with a big size is the price.
CASES = [
    ("cn_yuan_128", "#d9232d", "#ffffff", [("现价", "msyhbd.ttc", 70), ("¥128.00", "arialbd.ttf", 230), ("保温杯 500ml", "msyh.ttc", 56)], "CNY", 128, True, "Symbol only. Chinese text, no currency word."),
    ("cn_yuan_word", "#ffd400", "#111111", [("特价", "msyhbd.ttc", 80), ("128元", "msyhbd.ttc", 260), ("每件", "msyh.ttc", 60)], "CNY", 128, False, "Word 元 in the label."),
    ("cn_fullwidth_1299", "#f4f4f0", "#b00020", [("新品上市", "msyhbd.ttc", 70), ("￥1,299", "msyhbd.ttc", 220), ("手机壳套装", "msyh.ttc", 56)], "CNY", 1299, True, "Full-width yen sign, thousands mark."),
    ("jp_yen_1980", "#ffd400", "#d00000", [("税込", "YuGothB.ttc", 70), ("¥1,980", "arialbd.ttf", 240), ("お買い得", "YuGothB.ttc", 60)], "JPY", 1980, True, "Symbol only. Japanese text, no currency word."),
    ("jp_en_1980", "#ffffff", "#111111", [("本体価格", "YuGothB.ttc", 64), ("1980円", "YuGothB.ttc", 250), ("(税込)", "YuGothR.ttc", 56)], "JPY", 1980, False, "Word 円 in the label."),
    ("jp_yen_12800", "#d9232d", "#ffffff", [("セール", "YuGothB.ttc", 80), ("¥12,800", "arialbd.ttf", 210), ("送料無料", "YuGothB.ttc", 60)], "JPY", 12800, True, "Symbol only, large amount."),
    ("eu_499", "#ffd400", "#111111", [("Angebot", "arialbd.ttf", 80), ("€4,99", "arialbd.ttf", 260), ("pro Stück", "arial.ttf", 60)], "EUR", 4.99, False, "Comma decimal mark."),
    ("eu_1250", "#ffffff", "#c00000", [("Prix", "georgiab.ttf", 80), ("12,50 €", "georgiab.ttf", 230), ("le kilo", "georgia.ttf", 60)], "EUR", 12.5, False, "Sign after the number."),
    ("eu_1299", "#d9232d", "#ffffff", [("Oferta", "trebucbd.ttf", 80), ("1.299,00 €", "trebucbd.ttf", 140), ("IVA incluido", "trebuc.ttf", 56)], "EUR", 1299, False, "Dot thousands mark, comma decimal mark."),
    ("amb_yen_500", "#f4f4f0", "#111111", [("¥500", "arialbd.ttf", 300)], None, 500, True, "Yen sign with no other hint."),
    ("neg_phone", "#ffffff", "#111111", [("Tel.", "arial.ttf", 70), ("+86 138 0013 8000", "arialbd.ttf", 100), ("Hotline", "arial.ttf", 60)], None, None, False, "Phone number."),
    ("neg_date", "#ffd400", "#111111", [("Best before", "arial.ttf", 70), ("2026-10-03", "courbd.ttf", 180), ("Lot 4471", "cour.ttf", 60)], None, None, False, "Date."),
    ("neg_barcode", "#ffffff", "#000000", [("BARCODE", "arialbd.ttf", 60), ("@BAR", "", 0), ("5901234123457", "cour.ttf", 80)], None, None, False, "Barcode and its digits only."),
    ("neg_weight", "#f4f4f0", "#111111", [("Net wt.", "arial.ttf", 70), ("500g", "arialbd.ttf", 300), ("17.6 oz", "arial.ttf", 60)], None, None, False, "Weight."),
]

def coeffs(src, dst):
    """Perspective coefficients (8 values) mapping dst points to src points."""
    rows, rhs = [], []
    for (x, y), (u, v) in zip(dst, src):
        rows += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
        rhs += [u, v]
    n = 8
    for i in range(n):  # Gauss elimination
        p = max(range(i, n), key=lambda r: abs(rows[r][i]))
        rows[i], rows[p], rhs[i], rhs[p] = rows[p], rows[i], rhs[p], rhs[i]
        for r in range(i + 1, n):
            k = rows[r][i] / rows[i][i]
            rows[r] = [a - k * b for a, b in zip(rows[r], rows[i])]
            rhs[r] -= k * rhs[i]
    x = [0.0] * n
    for i in reversed(range(n)):
        x[i] = (rhs[i] - sum(rows[i][j] * x[j] for j in range(i + 1, n))) / rows[i][i]
    return x


def barcode(d, cx, y, w, h):
    rnd = random.Random(7)
    x, end = cx - w // 2, cx + w // 2
    while x < end:
        bw = rnd.choice([4, 4, 8, 12])
        d.rectangle([x, y, x + bw - 1, y + h], fill="#000000")
        x += bw + rnd.choice([4, 8])


def make_label(bg, fg, lines, lw, lh):
    img = Image.new("RGB", (lw, lh), bg)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, lw - 1, lh - 1], outline="#00000030", width=6)
    sizes = [240 if t == "@BAR" else s + 30 for t, _, s in lines]
    y = (lh - sum(sizes)) // 2
    for (text, fname, size), step in zip(lines, sizes):
        if text == "@BAR":
            barcode(d, lw // 2, y + 10, lw - 200, 200)
        else:
            f = font(fname, size)
            while f.getlength(text) > lw - 120:  # fit in label
                size -= 6
                f = font(fname, size)
            d.text((lw // 2, y + step // 2), text, font=f, fill=fg, anchor="mm")
        y += step
    return img


def scene(seed, label):
    rnd = random.Random(seed)
    base = rnd.choice([(70, 70, 76), (120, 100, 80), (200, 205, 210), (50, 70, 60)])
    bg = Image.new("RGB", (W, H), base)
    d = ImageDraw.Draw(bg)
    for y in range(0, H, 6):  # vertical light gradient
        k = int(40 * (y / H) - 20)
        d.line([(0, y), (W, y)], fill=tuple(max(0, min(255, c + k)) for c in base), width=6)
    for _ in range(12):  # shelf stripes
        y = rnd.randrange(H)
        d.rectangle([0, y, W, y + rnd.randrange(4, 14)], fill=tuple(max(0, c - 30) for c in base))
    bg = bg.filter(ImageFilter.GaussianBlur(5))
    lw, lh = label.size
    pad = 160
    card = Image.new("RGB", (lw + 2 * pad, lh + 2 * pad), (0, 0, 0))
    card.paste(label, (pad, pad))
    mask = Image.new("L", card.size, 0)
    ImageDraw.Draw(mask).rectangle([pad, pad, pad + lw, pad + lh], fill=255)
    j = lambda: rnd.randint(-45, 45)
    cw, ch = card.size
    dst = [(j() + 30, j() + 30), (cw - 30 + j(), j() + 30), (cw - 30 + j(), ch - 30 + j()), (j() + 30, ch - 30 + j())]
    c = coeffs([(0, 0), (cw, 0), (cw, ch), (0, ch)], dst)
    card = card.transform(card.size, Image.PERSPECTIVE, c, Image.BICUBIC)
    mask = mask.transform(card.size, Image.PERSPECTIVE, c, Image.BICUBIC)
    a = rnd.uniform(-4, 4)
    card, mask = (m.rotate(a, Image.BICUBIC) for m in (card, mask))
    shadow = mask.filter(ImageFilter.GaussianBlur(20)).point(lambda v: v // 2)
    px, py = (W - cw) // 2, (H - ch) // 2
    bg.paste(Image.new("RGB", card.size, (0, 0, 0)), (px + 14, py + 22), shadow)
    bg.paste(card, (px, py), mask)
    bg = bg.filter(ImageFilter.GaussianBlur(0.8))
    noise = Image.effect_noise((W, H), 18).convert("RGB")  # gray noise around 128
    return ImageChops.add(bg, noise, scale=1, offset=-128)


SHELF = [("Milch", "1,29 €"), ("Brot", "2,49 €"), ("Äpfel", "0,99 €"), ("Käse", "3,75 €"), ("Wein", "12,90 €"), ("Kaffee", "5,49 €"), ("Honig", "7,99 €"), ("Tee", "4,25 €")]
SHELF_FILE = "15_eu_shelf_8.png"


def shelf(seed=15):
    """Eight small tags with different prices on one shelf (docs/SCAN-FAILURES.md L7-12)."""
    rnd = random.Random(seed)
    base = (120, 100, 80)
    bg = Image.new("RGB", (W, H), base)
    d = ImageDraw.Draw(bg)
    for y in range(0, H, 6):
        k = int(40 * (y / H) - 20)
        d.line([(0, y), (W, y)], fill=tuple(max(0, min(255, c + k)) for c in base), width=6)
    bg = bg.filter(ImageFilter.GaussianBlur(4))
    lw, lh = 440, 300
    for i, (item, price) in enumerate(SHELF):
        col, row = i % 2, i // 2
        label = make_label(["#ffd400", "#ffffff"][(i + row) % 2], "#111111", [(item, "arial.ttf", 48), (price, "arialbd.ttf", 120)], lw, lh)
        mask = Image.new("L", label.size, 255)
        a = rnd.uniform(-3, 3)
        label, mask = label.rotate(a, Image.BICUBIC, expand=True), mask.rotate(a, Image.BICUBIC, expand=True)
        x = 50 + col * 520 + rnd.randint(-10, 10)
        y = 200 + row * 400 + rnd.randint(-10, 10)
        bg.paste(label, (x, y), mask)
    bg = bg.filter(ImageFilter.GaussianBlur(0.8))
    noise = Image.effect_noise((W, H), 14).convert("RGB")
    return ImageChops.add(bg, noise, scale=1, offset=-128)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    manifest = []
    for i, (name, bg, fg, lines, cur, amt, amb, note) in enumerate(CASES, 1):
        file = f"{i:02d}_{name}.png"
        scene(i, make_label(bg, fg, lines, 900, 700)).save(OUT / file)
        manifest.append({"file": file, "expectedCurrency": cur, "expectedAmount": amt, "ambiguous": amb, "note": note})
    shelf().save(OUT / SHELF_FILE)
    manifest.append({"file": SHELF_FILE, "expectedCurrency": "EUR", "expectedAmounts": [float(p.split()[0].replace(",", ".")) for _, p in SHELF], "ambiguous": False, "note": "Eight tags with different prices."})
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"wrote {len(manifest)} images to {OUT}")


if __name__ == "__main__":
    main()
