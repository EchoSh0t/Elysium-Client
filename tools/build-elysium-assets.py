#!/usr/bin/env python3
"""Renders the Elysium launcher artwork from the site's own files.

The sources are copied from the website into tools/elysium-artwork/:

    website/public/elysium-logo.png   -> elysium-logo.png
    website/src/app/icon.png           -> elysium-star.png

Run it from the repository root:

    python3 tools/build-elysium-assets.py

It needs Pillow, and it needs macOS for the Apple icon, because only macOS
ships iconutil to write an .icns. Without iconutil the script still writes
the Windows and Linux icons and says that it left the macOS one alone.

Every icon is rendered at the size it is used at, rather than downsampled
from one large image, so the small sizes stay sharp and the star still reads
as a star in a list view.

It writes the launcher's own resources and the icon for every platform.
"""

import argparse
import math
import os
import shutil
import subprocess
import sys
import tempfile

try:
    from PIL import Image, ImageDraw
except ImportError:
    raise SystemExit("Pillow is required to render the artwork: pip install Pillow")

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ARTWORK = os.path.join(ROOT, "tools", "elysium-artwork")
RESOURCES = os.path.join(ROOT, "src", "main", "resources", "net", "runelite", "launcher")

BACKGROUND_TOP = (0x0f, 0x15, 0x28)
BACKGROUND_BOTTOM = (0x05, 0x07, 0x0f)
ACCENT = (0x74, 0xa2, 0xf2)

CORNER_FRACTION = 0.2237
STAR_FRACTION = 0.52
GLOW_STRENGTH = 96

# At or below this size the icon is drawn differently. The glow is dropped,
# because at a few pixels across it is only mush, and the star is made
# larger so that it still reads as a star rather than as a dot.
SMALL_ICON_SIZE = 64
SMALL_STAR_FRACTION = 0.70

# At the very smallest sizes the outer points of the star fall below a
# pixel and it turns into a blob, so the alpha of the star is lifted to
# keep the points solid.
SOLID_STAR_SIZE = 32
SOLID_STAR_GAIN = 3

LOGO_SIZE = (600, 380)
SPLASH_SIZE = (200, 200)
ICON_SIZE = (128, 128)
STAR_ICON_HEIGHT = 120

# The in-game client asks for a 16 pixel icon of its own, so that size is
# written out as a file rather than only living inside the .ico and the .icns.
SMALL_APP_ICON_SIZE = 16

APP_ICON_SIZES = (16, 32, 48, 64, 128, 256, 512, 1024)
ICNS_SIZES = (16, 32, 128, 256, 512)
ICO_SIZES = (16, 32, 48, 64, 128, 256)

ICO_PATHS = (
    os.path.join("native", "src", "win32", "elysium.ico"),
    os.path.join("innosetup", "elysium.ico"),
)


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


def solid_star(star):
    """Lifts the faint edges of the star so that its points stay solid."""
    alpha = star.getchannel("A").point(lambda v: min(255, int(v * SOLID_STAR_GAIN)))
    star.putalpha(alpha)
    return star


def app_icon(source, size):
    """The app icon: the site's night background, a glow and the star.

    The small sizes are drawn their own way, because an icon only a couple
    of pixels across has to say what it is in those few pixels.
    """
    small = size <= SMALL_ICON_SIZE
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        (0, 0, size - 1, size - 1), radius=int(round(size * CORNER_FRACTION)), fill=255)

    canvas.paste(gradient((size, size), BACKGROUND_TOP, BACKGROUND_BOTTOM), (0, 0), mask)

    if not small:
        light = glow(size, ACCENT, GLOW_STRENGTH)
        light.putalpha(Image.composite(light.getchannel("A"), Image.new("L", (size, size), 0), mask))
        canvas = Image.alpha_composite(canvas, light)

    fraction = SMALL_STAR_FRACTION if small else STAR_FRACTION
    star = fit(load(source, "elysium-star.png"), int(round(size * fraction)))
    if size <= SOLID_STAR_SIZE:
        star = solid_star(star)
    canvas.alpha_composite(star, ((size - star.width) // 2, (size - star.height) // 2))
    return canvas


def star_icon(source):
    canvas = Image.new("RGBA", ICON_SIZE, (0, 0, 0, 0))
    star = fit(load(source, "elysium-star.png"), STAR_ICON_HEIGHT)
    canvas.alpha_composite(star, ((ICON_SIZE[0] - star.width) // 2, (ICON_SIZE[1] - star.height) // 2))
    return canvas


def wordmark(source):
    return load(source, "elysium-logo.png").resize(LOGO_SIZE, Image.LANCZOS)


def splash(source):
    canvas = Image.new("RGBA", SPLASH_SIZE, (0, 0, 0, 0))
    mark = fit(load(source, "elysium-logo.png"), 114)
    canvas.alpha_composite(mark, ((SPLASH_SIZE[0] - mark.width) // 2, (SPLASH_SIZE[1] - mark.height) // 2))
    return canvas


def write_icns(renders, path):
    with tempfile.TemporaryDirectory() as tmp:
        iconset = os.path.join(tmp, "elysium.iconset")
        os.makedirs(iconset)
        for size in ICNS_SIZES:
            renders[size].save(os.path.join(iconset, "icon_%dx%d.png" % (size, size)))
            renders[size * 2].save(os.path.join(iconset, "icon_%dx%d@2x.png" % (size, size)))
        subprocess.run(["iconutil", "-c", "icns", iconset, "-o", path], check=True)
    return path


def write_ico(renders, path):
    """Writes a Windows icon that holds every size, each drawn at its own size."""
    master = renders[max(renders)]
    master.save(path, format="ICO", sizes=[(s, s) for s in ICO_SIZES],
                append_images=[renders[s] for s in ICO_SIZES])
    return path


def check(path, size):
    with Image.open(path) as image:
        if image.size != size:
            raise SystemExit("%s is %s, expected %s" % (path, image.size, size))


def check_icon(path, sizes):
    """Checks that a Windows icon really holds every size it should."""
    try:
        with Image.open(path) as image:
            found = set(image.info.get("sizes", []))
    except (OSError, ValueError) as e:
        raise SystemExit("%s is not an icon file: %s" % (path, e))
    missing = [size for size in sizes if (size, size) not in found]
    if missing:
        raise SystemExit("%s is missing the sizes %s" % (path, ", ".join(str(s) for s in missing)))


def check_icns(path):
    """Checks that the Apple icon holds the sizes a macOS dock asks for."""
    with Image.open(path) as image:
        if image.format != "ICNS":
            raise SystemExit("%s is not an icns file" % path)
        found = image.info.get("sizes", [])
        pixels = image.size
    widths = set(size[0] for size in found)
    missing = [size for size in ICNS_SIZES if size not in widths]
    if missing:
        raise SystemExit("%s is missing the sizes %s" % (path, ", ".join(str(s) for s in missing)))
    if pixels[0] < ICNS_SIZES[-1]:
        raise SystemExit("%s is only %dpx wide" % (path, pixels[0]))


def main():
    parser = argparse.ArgumentParser(description="Renders the Elysium launcher artwork.")
    parser.add_argument("--source", default=ARTWORK, help="where the source artwork lives")
    args = parser.parse_args()
    source = os.path.abspath(args.source)

    renders = dict((size, app_icon(source, size)) for size in APP_ICON_SIZES)

    written = []
    for name, image in (
        ("elysium_16.png", renders[SMALL_APP_ICON_SIZE]),
        ("elysium_128.png", star_icon(source)),
        ("elysium_logo.png", wordmark(source)),
        ("elysium_splash.png", splash(source)),
    ):
        path = os.path.join(RESOURCES, name)
        image.save(path)
        written.append(path)

    icns = os.path.join(ROOT, "osx", "elysium.icns")
    if shutil.which("iconutil"):
        write_icns(renders, icns)
        written.append(icns)
    else:
        sys.stderr.write("skipped the macOS icon: iconutil is only on macOS, so the .icns was left alone\n")

    for relative in ICO_PATHS:
        path = write_ico(renders, os.path.join(ROOT, relative))
        written.append(path)

    appimage = os.path.join(ROOT, "appimage", "elysium.png")
    renders[ICON_SIZE[0]].save(appimage)
    written.append(appimage)

    check(os.path.join(RESOURCES, "elysium_16.png"), (SMALL_APP_ICON_SIZE, SMALL_APP_ICON_SIZE))
    check(os.path.join(RESOURCES, "elysium_128.png"), ICON_SIZE)
    check(os.path.join(RESOURCES, "elysium_logo.png"), LOGO_SIZE)
    check(os.path.join(RESOURCES, "elysium_splash.png"), SPLASH_SIZE)
    check(appimage, ICON_SIZE)
    for relative in ICO_PATHS:
        check_icon(os.path.join(ROOT, relative), ICO_SIZES)
    if icns in written:
        check_icns(icns)

    for path in written:
        print("wrote " + os.path.relpath(path, ROOT))


if __name__ == "__main__":
    main()
