# Store art: icon 512, feature graphic 1024x500, captioned screenshots 1080x1920.
# Usage: python tools/make_store_art.py   (captures in store/raw/<lang>/NN.png)
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "store")
INDIGO = (79, 70, 229)
DEEP = (49, 40, 170)
AMBER = (255, 201, 77)
FB = "C:/Windows/Fonts/segoeuib.ttf"
F = "C:/Windows/Fonts/segoeui.ttf"

CAPTIONS = {
    "en": ["Cut the silence out of long recordings", "Light, Normal or Aggressive",
           "Keeps going with the screen off", "A 30-minute meeting in 15 minutes",
           "Listen, save or share"],
    "tr": ["Uzun kayıtlardaki sessizliği kes", "Hafif, Normal veya Agresif",
           "Ekran kapalıyken de sürer", "30 dakikalık toplantı 15 dakikada",
           "Dinle, kaydet ya da paylaş"],
}

# Same geometry as res/drawable/ic_launcher_foreground.xml (108 dp canvas)
BARS = [(26, 6), (32, 12), (38, 18), (44, 9), (64, 9), (70, 18), (76, 12), (82, 6)]
CHEVRONS = [[(49.5, 49), (53, 54), (49.5, 59)], [(58.5, 49), (55, 54), (58.5, 59)]]


def icon(size, bg=INDIGO):
    k = 4  # supersample for smooth round caps
    S = size * k
    s = S / 108.0
    img = Image.new("RGB", (S, S), bg)
    d = ImageDraw.Draw(img)
    w = 4.5 * s
    for x, h in BARS:
        d.line([(x * s, (54 - h) * s), (x * s, (54 + h) * s)], fill="white", width=int(w))
        for y in (54 - h, 54 + h):
            d.ellipse([x * s - w / 2, y * s - w / 2, x * s + w / 2, y * s + w / 2], fill="white")
    cw = 3.2 * s
    for pts in CHEVRONS:
        P = [(x * s, y * s) for x, y in pts]
        d.line(P, fill=AMBER, width=int(cw), joint="curve")
        for x, y in P:
            d.ellipse([x - cw / 2, y - cw / 2, x + cw / 2, y + cw / 2], fill=AMBER)
    return img.resize((size, size), Image.LANCZOS)


def gradient(w, h):
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        d.line([(0, y), (w, y)], fill=tuple(int(INDIGO[i] * (1 - t) + DEEP[i] * t) for i in range(3)))
    return img


def feature():
    img = gradient(1024, 500)
    d = ImageDraw.Draw(img)
    ic = icon(300)
    mask = Image.new("L", (300, 300), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, 299, 299], 66, fill=255)
    img.paste(ic, (70, 100), mask)
    d.text((420, 140), "SilenceCut", font=ImageFont.truetype(FB, 84), fill="white")
    d.text((424, 255), "Remove the silence from recordings", font=ImageFont.truetype(F, 36), fill=(226, 223, 255))
    d.text((424, 315), "1:45:00 → 0:52:10", font=ImageFont.truetype(FB, 44), fill=AMBER)
    d.text((424, 378), "Offline · Lectures · Meetings · Voice notes", font=ImageFont.truetype(F, 28), fill=(226, 223, 255))
    return img


def framed(capture, caption):
    W, H = 1080, 1920
    img = gradient(W, H)
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(FB, 72)
    while d.textlength(caption, font=f) > W - 100:
        f = ImageFont.truetype(FB, f.size - 4)
    d.text(((W - d.textlength(caption, font=f)) / 2, 90), caption, font=f, fill="white")
    shot = Image.open(capture).convert("RGB")
    h = H - 300
    w = int(shot.width * h / shot.height)
    shot = shot.resize((w, h), Image.LANCZOS)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], 40, fill=255)
    img.paste(shot, ((W - w) // 2, 260), mask)
    return img


def main():
    icon(512).save(os.path.join(ROOT, "icon-512.png"))
    feature().save(os.path.join(ROOT, "feature-1024x500.png"))
    for lang, caps in CAPTIONS.items():
        src = os.path.join(ROOT, "raw", lang)
        if not os.path.isdir(src):
            continue
        out = os.path.join(ROOT, "screenshots", lang)
        os.makedirs(out, exist_ok=True)
        for i, cap in enumerate(caps, 1):
            p = os.path.join(src, f"{i:02d}.png")
            if os.path.exists(p):
                framed(p, cap).save(os.path.join(out, f"{i:02d}.png"))
    print("ok")


if __name__ == "__main__":
    main()
