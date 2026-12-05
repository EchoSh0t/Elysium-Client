#!/usr/bin/env python3
"""Renders the Elysium launcher artwork from the site's own files.

The sources are copied from the website into tools/elysium-artwork/:

    website/public/elysium-logo.png   -> elysium-logo.png
    website/src/app/icon.png           -> elysium-star.png

Run it from the repository root:

    python3 tools/build-elysium-assets.py

It writes the launcher's own resources and the icon for every platform.
"""

import argparse
import math
import os
import subprocess
import tempfile

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ARTWORK = os.path.join(ROOT, "tools", "elysium-artwork")
RESOURCES = os.path.join(ROOT, "src", "main", "resources", "net", "runelite", "launcher")

BACKGROUND_TOP = (0x0f, 0x15, 0x28)
BACKGROUND_BOTTOM = (0x05, 0x07, 0x0f)
ACCENT = (0x74, 0xa2, 0xf2)

CORNER_FRACTION = 0.2237
STAR_FRACTION = 0.52
GLOW_STRENGTH = 96

LOGO_SIZE = (600, 380)
SPLASH_SIZE = (200, 200)
ICON_SIZE = (128, 128)


def load(source, name):
    path = os.path.join(source, name)
    if not os.path.isfile(path):
        raise SystemExit("missing source artwork: " + path)
    return Image.open(path).convert("RGBA")


def fit(image, height):
    ratio = image.width / image.height
    return image.resize((int(round(height * ratio)), height), Image.LANCZOS)


def gradient(size, top, bottom):
    strip = Image.new("RGBA", (1, size[1]))
    pixels = strip.load()
    for y in range(size[1]):
        t = y / max(1, size[1] - 1)
        pixels[0, y] = (
            int(round(top[0] + (bottom[0] - top[0]) * t)),
            int(round(top[1] + (bottom[1] - top[1]) * t)),
            int(round(top[2] + (bottom[2] - top[2]) * t)),
            255,
        )
    return strip.resize(size, Image.BILINEAR)


def glow(size, colour, strength):
    light = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pixels = light.load()
    centre = (size - 1) / 2.0
    radius = size * 0.42
    for y in range(size):
        dy = y - centre
        for x in range(size):
            dx = x - centre
            distance = math.hypot(dx, dy)
            if distance >= radius:
                continue
            fall = (1.0 - distance / radius) ** 2
            pixels[x, y] = (colour[0], colour[1], colour[2], int(round(strength * fall)))
    return light


def app_icon(source, size):
    """The app icon: the site's night background, a glow and the star."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        (0, 0, size - 1, size - 1), radius=int(round(size * CORNER_FRACTION)), fill=255)

    canvas.paste(gradient((size, size), BACKGROUND_TOP, BACKGROUND_BOTTOM), (0, 0), mask)

    light = glow(size, ACCENT, GLOW_STRENGTH)
    light.putalpha(Image.composite(light.getchannel("A"), Image.new("L", (size, size), 0), mask))
    canvas = Image.alpha_composite(canvas, light)

    star = fit(load(source, "elysium-star.png"), int(round(size * STAR_FRACTION)))
    canvas.alpha_composite(star, ((size - star.width) // 2, (size - star.height) // 2))
    return canvas


def star_icon(source):
    canvas = Image.new("RGBA", ICON_SIZE, (0, 0, 0, 0))
    star = fit(load(source, "elysium-star.png"), 120)
    canvas.alpha_composite(star, ((ICON_SIZE[0] - star.width) // 2, (ICON_SIZE[1] - star.height) // 2))
    return canvas


def wordmark(source):
    return load(source, "elysium-logo.png").resize(LOGO_SIZE, Image.LANCZOS)


def splash(source):
    canvas = Image.new("RGBA", SPLASH_SIZE, (0, 0, 0, 0))
    mark = fit(load(source, "elysium-logo.png"), 114)
    canvas.alpha_composite(mark, ((SPLASH_SIZE[0] - mark.width) // 2, (SPLASH_SIZE[1] - mark.height) // 2))
    return canvas


def write_icns(image):
    with tempfile.TemporaryDirectory() as tmp:
        iconset = os.path.join(tmp, "elysium.iconset")
        os.makedirs(iconset)
        for size in (16, 32, 128, 256, 512):
            image.resize((size, size), Image.LANCZOS).save(
                os.path.join(iconset, "icon_%dx%d.png" % (size, size)))
            image.resize((size * 2, size * 2), Image.LANCZOS).save(
                os.path.join(iconset, "icon_%dx%d@2x.png" % (size, size)))
        out = os.path.join(ROOT, "osx", "elysium.icns")
        subprocess.run(["iconutil", "-c", "icns", iconset, "-o", out], check=True)
        return out


def write_ico(image, path):
    image.save(path, format="ICO", sizes=[(s, s) for s in (16, 32, 48, 64, 128, 256)])
    return path


def check(path, size):
    with Image.open(path) as image:
        if image.size != size:
            raise SystemExit("%s is %s, expected %s" % (path, image.size, size))


def main():
    parser = argparse.ArgumentParser(description="Renders the Elysium launcher artwork.")
    parser.add_argument("--source", default=ARTWORK, help="where the source artwork lives")
    args = parser.parse_args()
    source = os.path.abspath(args.source)

    icon = app_icon(source, 1024)

    written = []
    for name, image in (
        ("elysium_128.png", star_icon(source)),
        ("elysium_logo.png", wordmark(source)),
        ("elysium_splash.png", splash(source)),
    ):
        path = os.path.join(RESOURCES, name)
        image.save(path)
        written.append(path)

    written.append(write_icns(icon))
    written.append(write_ico(icon, os.path.join(ROOT, "native", "src", "win32", "elysium.ico")))
    written.append(write_ico(icon, os.path.join(ROOT, "innosetup", "elysium.ico")))

    appimage = os.path.join(ROOT, "appimage", "elysium.png")
    icon.resize(ICON_SIZE, Image.LANCZOS).save(appimage)
    written.append(appimage)

    check(os.path.join(RESOURCES, "elysium_128.png"), ICON_SIZE)
    check(os.path.join(RESOURCES, "elysium_logo.png"), LOGO_SIZE)
    check(os.path.join(RESOURCES, "elysium_splash.png"), SPLASH_SIZE)
    check(appimage, ICON_SIZE)

    for path in written:
        print("wrote " + os.path.relpath(path, ROOT))


if __name__ == "__main__":
    main()
