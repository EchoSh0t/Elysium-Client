# Elysium Launcher Branding Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the Elysium launcher the website's own branding — a dark hub window with the wordmark, a wordmark splash screen, the site star as the app icon — and compile the server address into the build so a player cannot change it.

**Architecture:** The hub window is rebuilt in Swing as a custom-painted background holding real controls, so focus and keyboard behaviour survive while the skin is replaced. Every string a player sees lives in one class, `ElysiumMessages`, so a test can prove none of them names a URL or a file. The server address, the website and the link targets become build properties expanded into `launcher.properties` at package time. The artwork is rendered from the website's own files by a committed Python script, so the binaries can be regenerated rather than redrawn.

**Tech Stack:** Java 8 source level (the build pins `sourceCompatibility = "1.8"`), Swing/AWT, Gradle with `shadow`, JUnit 4.12, Pillow and `iconutil` for the artwork.

**Spec:** `docs/superpowers/specs/2026-12-05-elysium-launcher-branding-design.md`

## Global Constraints

- The Java source level is 8. No `var`, no `List.of`, no text blocks, no `switch` expressions. Lambdas, local classes and default methods are fine.
- JUnit is 4.12. Use `org.junit.Test` and `org.junit.Assert`, not the JUnit 5 API.
- Java files use tabs for indentation and Allman braces, matching the surrounding code.
- Comments explain a non-obvious constraint or a non-obvious reason. Nothing else gets a comment.
- Constants are `SCREAMING_SNAKE_CASE`.
- Every commit message goes to `/tmp/elysium-commit-msg.txt` and is applied with `git commit -F`. Heredocs break on apostrophes.
- Gradle needs Java 21: `export JAVA_HOME=$(/usr/libexec/java_home -v 21)` before any `./gradlew` call.
- Work on the `elysium` branch. `main` stays byte-identical to upstream.
- Never copy `.data/game.key` anywhere. The `Modulus:` line of `.data/client.key` is public.
- The server address is a build property. Do not add a runtime override, an editable field or a command-line flag for it.
- The artwork sources are the website's own files, copied into `tools/elysium-artwork/`. Do not redraw the mark.
- A file whose mtime changed since it was last read cannot be overwritten by the `write` tool. Re-read it first.
- Every task leaves the build green. If a task removes a property, it removes the code that reads it in the same task.

---

## File Structure

| File | Responsibility |
|---|---|
| `gradle.properties` | The build's identity: name, domain, server address, accent colour |
| `src/main/resources/net/runelite/launcher/launcher.properties` | The runtime configuration, expanded at package time from the build properties |
| `src/main/java/net/runelite/launcher/LauncherProperties.java` | Reads `launcher.properties` and hands the values out |
| `src/main/java/net/runelite/launcher/elysium/ElysiumMessages.java` | Every string a player sees, in one place |
| `src/main/java/net/runelite/launcher/elysium/ElysiumHubTheme.java` | The palette and the painted parts of the window |
| `src/main/java/net/runelite/launcher/elysium/ElysiumHub.java` | The window: layout, the play flow, the progress consumer |
| `src/main/java/net/runelite/launcher/elysium/ElysiumClient.java` | Downloads, patches and starts the client, reporting progress |
| `src/main/java/net/runelite/launcher/SplashScreen.java` | The window shown while the launcher is working |
| `tools/build-elysium-assets.py` | Renders every launcher image from the site's own files |
| `tools/elysium-artwork/` | The site's artwork, copied in as the source |

---

### Task 1: Compile the server address into the build

**Files:**
- Modify: `gradle.properties`
- Modify: `src/main/resources/net/runelite/launcher/launcher.properties`
- Modify: `src/main/java/net/runelite/launcher/LauncherProperties.java:34-65`
- Create: `src/test/java/net/runelite/launcher/LauncherPropertiesTest.java`

**Interfaces:**
- Consumes: nothing. This is the first task.
- Produces: `LauncherProperties.getServer()` returning the compiled-in server address and `LauncherProperties.getRegisterLink()` returning the registration URL. Task 4 calls both. `LauncherProperties.getLogo()` is added in Task 2, when the wordmark resource exists.

- [ ] **Step 1: Write the failing test**

Create `src/test/java/net/runelite/launcher/LauncherPropertiesTest.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher;

import org.junit.Assert;
import org.junit.Test;

public class LauncherPropertiesTest
{
	@Test
	public void testServerIsCompiledIn()
	{
		String server = LauncherProperties.getServer();
		Assert.assertNotNull("The launcher has no server address", server);
		Assert.assertFalse("The launcher has an empty server address", server.trim().isEmpty());
		Assert.assertTrue("The server address is not a URL: " + server,
			server.startsWith("http://") || server.startsWith("https://"));
	}

	@Test
	public void testRegisterLinkIsCompiledIn()
	{
		String link = LauncherProperties.getRegisterLink();
		Assert.assertNotNull("The launcher has no registration link", link);
		Assert.assertTrue("The registration link is not a URL: " + link,
			link.startsWith("https://"));
		Assert.assertTrue("The registration link does not point at the register page: " + link,
			link.endsWith("/register"));
	}

	@Test
	public void testWebsiteIsTheLiveSite()
	{
		Assert.assertEquals("elysiumrs.com", LauncherProperties.getWebsite());
	}
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*LauncherPropertiesTest'
```

Expected: COMPILATION ERROR — `LauncherProperties.getServer()` and `getRegisterLink()` do not exist.

- [ ] **Step 3: Add the build properties**

Rewrite `gradle.properties`:

```properties
finalName=Elysium
lowerName=elysium
website=elysiumrs.com
server=https://play.elysiumrs.com
colorScheme=#74a2f2
launcherDescription=Launcher for the Elysium private server
appId=rs.elysium.launcher
```

- [ ] **Step 4: Point the runtime configuration at the build properties**

Rewrite `src/main/resources/net/runelite/launcher/launcher.properties`:

```properties
runelite.launcher.version=${project.version}
runelite.name=${project.finalName}
runelite.name.lower=${project.lowerName}
runelite.website=${project.website}
runelite.server=${project.server}
runelite.register.link=https://${project.website}/register
runelite.wiki.troubleshooting.link=https://${project.website}/play
runelite.dnschange.link=https://1.1.1.1/dns/#setup-instructions
runelite.download.link=https://${project.website}/downloads/Elysium.jar
runelite.discord.invite=https://${project.website}/redirect/launcher/discord
runelite.bootstrap=https://raw.githubusercontent.com/Mark7625/hosting/refs/heads/master/hazy/client/live/bootstrap.json
runelite.bootstrapsig=https://raw.githubusercontent.com/Mark7625/hosting/refs/heads/master/hazy/client/live/bootstrap.json.sha256
runelite.main=net.runelite.client.RuneLite
runelite.128=${runelite_128}
runelite.splash=${runelite_splash}
runelite.color=${project.colorScheme}
```

The Discord key stays until Task 5, which removes the key, the accessor and the button that uses it in one go. The download link now points at the jar, which resolves:

```bash
curl -sI --max-time 20 https://elysiumrs.com/downloads/Elysium.jar | head -1
```

Expected: `HTTP/2 200`.

- [ ] **Step 5: Add the accessors**

In `src/main/java/net/runelite/launcher/LauncherProperties.java`, add the two key constants next to the existing ones:

```java
	private static final String SERVER = "runelite.server";
	private static final String REGISTER_LINK = "runelite.register.link";
```

Add the two accessors after `getWebsite()`:

```java
	public static String getServer()
	{
		return properties.getProperty(SERVER);
	}

	public static String getRegisterLink()
	{
		return properties.getProperty(REGISTER_LINK);
	}
```

- [ ] **Step 6: Run the test to verify it passes**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*LauncherPropertiesTest'
```

Expected: PASS — three tests, `BUILD SUCCESSFUL`.

- [ ] **Step 7: Check the expanded properties inside the built jar**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew shadowJar
unzip -p build/libs/Elysium.jar net/runelite/launcher/launcher.properties
```

Expected: the output contains `runelite.server=https://play.elysiumrs.com`, `runelite.website=elysiumrs.com` and `runelite.register.link=https://elysiumrs.com/register`.

- [ ] **Step 8: Commit**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
printf '%s\n' \
'feat(launcher): compile the server address into the build' \
'' \
'The launcher let a player retype the server address, and the address in' \
'launcher.properties pointed at elysium.rs, which is not the site. The' \
'address is now a build property, so it changes only when a new launcher' \
'is built, and the links point at the live site.' \
> /tmp/elysium-commit-msg.txt
git add gradle.properties src/main/resources/net/runelite/launcher/launcher.properties src/main/java/net/runelite/launcher/LauncherProperties.java src/test/java/net/runelite/launcher/LauncherPropertiesTest.java
git commit -F /tmp/elysium-commit-msg.txt
```

---

### Task 2: Render the artwork

**Files:**
- Create: `tools/elysium-artwork/elysium-logo.png`
- Create: `tools/elysium-artwork/elysium-star.png`
- Create: `tools/build-elysium-assets.py`
- Create: `src/main/resources/net/runelite/launcher/elysium_128.png`
- Create: `src/main/resources/net/runelite/launcher/elysium_logo.png`
- Create: `src/main/resources/net/runelite/launcher/elysium_splash.png`
- Delete: `src/main/resources/net/runelite/launcher/runelite_128.png`
- Delete: `src/main/resources/net/runelite/launcher/runelite_splash.png`
- Modify: `build.gradle.kts:81-87`
- Modify: `src/main/resources/net/runelite/launcher/launcher.properties`
- Modify: `src/main/java/net/runelite/launcher/LauncherProperties.java:34-65`
- Modify: `src/main/java/net/runelite/launcher/SplashScreen.java:60-84`
- Regenerate: `osx/elysium.icns`, `native/src/win32/elysium.ico`, `innosetup/elysium.ico`, `appimage/elysium.png`
- Create: `src/test/java/net/runelite/launcher/elysium/ElysiumAssetsTest.java`

**Interfaces:**
- Consumes: `gradle.properties` from Task 1.
- Produces: the resources `elysium_128.png`, `elysium_logo.png` and `elysium_splash.png`, all under `/net/runelite/launcher/`, and `LauncherProperties.getLogo()`. Task 4 loads the logo and the icon through `LauncherProperties.getLogo()` and `LauncherProperties.getRuneLite128()`.

- [ ] **Step 1: Copy the website's artwork in**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
mkdir -p tools/elysium-artwork
cp ../ElysiumRSPS/website/public/elysium-logo.png tools/elysium-artwork/elysium-logo.png
cp ../ElysiumRSPS/website/src/app/icon.png tools/elysium-artwork/elysium-star.png
python3 -c "
from PIL import Image
for p in ('tools/elysium-artwork/elysium-logo.png', 'tools/elysium-artwork/elysium-star.png'):
    im = Image.open(p)
    print(p, im.size, im.mode)
"
```

Expected: `elysium-logo.png 1200 758 RGBA` and `elysium-star.png 512 512 RGBA`.

- [ ] **Step 2: Write the failing test**

Create `src/test/java/net/runelite/launcher/elysium/ElysiumAssetsTest.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.Assert;
import org.junit.Test;

public class ElysiumAssetsTest
{
	private static BufferedImage read(String name) throws IOException
	{
		try (InputStream in = ElysiumAssetsTest.class.getResourceAsStream("/net/runelite/launcher/" + name))
		{
			Assert.assertNotNull("The launcher is missing " + name, in);
			return ImageIO.read(in);
		}
	}

	@Test
	public void testTheIconIsThere() throws IOException
	{
		BufferedImage icon = read("elysium_128.png");
		Assert.assertEquals(128, icon.getWidth());
		Assert.assertEquals(128, icon.getHeight());
	}

	@Test
	public void testTheWordmarkIsThere() throws IOException
	{
		BufferedImage logo = read("elysium_logo.png");
		Assert.assertEquals(600, logo.getWidth());
		Assert.assertEquals(380, logo.getHeight());
	}

	@Test
	public void testTheSplashIsThere() throws IOException
	{
		BufferedImage splash = read("elysium_splash.png");
		Assert.assertEquals(200, splash.getWidth());
		Assert.assertEquals(200, splash.getHeight());
	}
}
```

- [ ] **Step 3: Run the test to verify it fails**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumAssetsTest'
```

Expected: FAIL — `elysium_128.png` is not on the classpath.

- [ ] **Step 4: Write the renderer**

Create `tools/build-elysium-assets.py`:

```python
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
```

- [ ] **Step 5: Run the renderer**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
python3 tools/build-elysium-assets.py
```

Expected: a `wrote ...` line for each of the seven outputs, and no `SystemExit`.

- [ ] **Step 6: Look at what it produced**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
python3 -c "
from PIL import Image
Image.open('osx/elysium.icns').convert('RGB').resize((256, 256)).save('/tmp/elysium-icon-check.png')
Image.open('src/main/resources/net/runelite/launcher/elysium_splash.png').convert('RGB').resize((256, 256)).save('/tmp/elysium-splash-check.png')
print('ok')
"
```

Read `/tmp/elysium-icon-check.png` and `/tmp/elysium-splash-check.png` and confirm: the icon shows the star on a dark rounded square, and the splash shows the Elysium wordmark. If the star is too small, too large or cropped, change `STAR_FRACTION` in the script and run it again.

- [ ] **Step 7: Point the build at the new resources**

In `build.gradle.kts`, change the expand map inside `processResources`:

```kotlin
                "runelite_128" to "elysium_128.png",
                "runelite_splash" to "elysium_splash.png",
                "runelite_logo" to "elysium_logo.png"
```

Add the wordmark key to `src/main/resources/net/runelite/launcher/launcher.properties`, directly under the splash key:

```properties
runelite.logo=${runelite_logo}
```

Add the accessor to `src/main/java/net/runelite/launcher/LauncherProperties.java`, next to the other key constants:

```java
	private static final String LOGO = "runelite.logo";
```

and, after `getRegisterLink()`:

```java
	public static String getLogo()
	{
		return properties.getProperty(LOGO);
	}
```

Delete the old artwork:

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
git rm src/main/resources/net/runelite/launcher/runelite_128.png src/main/resources/net/runelite/launcher/runelite_splash.png
```

- [ ] **Step 8: Move the splash onto the site's background**

In `src/main/java/net/runelite/launcher/SplashScreen.java`, replace the background colour constant:

```java
	private static final Color DARKER_GRAY_COLOR = new Color(5, 7, 15);
```

and delete the debug print that sits above it:

```java
		System.out.println(LauncherProperties.getRuneColorScheme());
```

- [ ] **Step 9: Run the test to verify it passes**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumAssetsTest'
```

Expected: PASS — three tests, `BUILD SUCCESSFUL`.

- [ ] **Step 10: Commit**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
printf '%s\n' \
'feat(launcher): use the site artwork for the splash and the icons' \
'' \
'The launcher still shipped RuneLite flaming R on the splash and a neon' \
'compass on every platform icon. Both are now drawn from the website own' \
'wordmark and star, by a script, so they can be regenerated when the site' \
'artwork changes rather than redrawn by hand.' \
> /tmp/elysium-commit-msg.txt
git add tools/elysium-artwork tools/build-elysium-assets.py build.gradle.kts src/main/resources/net/runelite/launcher src/main/java/net/runelite/launcher/LauncherProperties.java src/main/java/net/runelite/launcher/SplashScreen.java src/test/java/net/runelite/launcher/elysium/ElysiumAssetsTest.java osx/elysium.icns native/src/win32/elysium.ico innosetup/elysium.ico appimage/elysium.png
git commit -F /tmp/elysium-commit-msg.txt
```

---

### Task 3: Say what the launcher is doing in plain language

**Files:**
- Create: `src/main/java/net/runelite/launcher/elysium/ElysiumMessages.java`
- Modify: `src/main/java/net/runelite/launcher/elysium/ElysiumClient.java:32-40,60-115`
- Create: `src/test/java/net/runelite/launcher/elysium/ElysiumMessagesTest.java`

**Interfaces:**
- Consumes: nothing from Tasks 1 and 2.
- Produces: `ElysiumMessages` with the constants `READY`, `CONNECTING`, `DOWNLOADING`, `PREPARING`, `STARTING`, `RUNNING`, `CLOSED`, `FAILED_SERVER` and `FAILED_CLIENT`, the methods `connected(int)` and `all()`, and `ElysiumClient.Progress.fraction(int, int)`. Task 4 uses every one of these.

- [ ] **Step 1: Write the failing test**

Create `src/test/java/net/runelite/launcher/elysium/ElysiumMessagesTest.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import org.junit.Assert;
import org.junit.Test;

public class ElysiumMessagesTest
{
	@Test
	public void testNoMessageNamesAUrlOrAFile()
	{
		for (String message : ElysiumMessages.all())
		{
			Assert.assertFalse("A message names a URL: " + message, message.contains("http"));
			Assert.assertFalse("A message names a path: " + message, message.contains("/"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".jar"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".ws"));
			Assert.assertFalse("A message names a file: " + message, message.contains(".png"));
		}
	}

	@Test
	public void testConnectedNamesTheWorld()
	{
		Assert.assertEquals("Connected to Elysium (world 255)", ElysiumMessages.connected(255));
		Assert.assertEquals("Connected to Elysium", ElysiumMessages.connected(-1));
	}

	@Test
	public void testTheStepsSayWhatTheyAre()
	{
		Assert.assertEquals("Ready", ElysiumMessages.READY);
		Assert.assertEquals("Connecting to Elysium", ElysiumMessages.CONNECTING);
		Assert.assertEquals("Downloading the client", ElysiumMessages.DOWNLOADING);
		Assert.assertEquals("Preparing the client", ElysiumMessages.PREPARING);
		Assert.assertEquals("Starting the game", ElysiumMessages.STARTING);
		Assert.assertEquals("The game is running", ElysiumMessages.RUNNING);
	}
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumMessagesTest'
```

Expected: COMPILATION ERROR — `ElysiumMessages` does not exist.

- [ ] **Step 3: Write the messages class**

Create `src/main/java/net/runelite/launcher/elysium/ElysiumMessages.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Every string the launcher puts in front of a player.
 *
 * <p>They live in one place so that they can be read at a glance, and so that
 * the test can prove that none of them names a server, a file or a URL. The
 * detail of a failure belongs in the log, not in the window.
 */
public final class ElysiumMessages
{
	public static final String READY = "Ready";
	public static final String CONNECTING = "Connecting to Elysium";
	public static final String DOWNLOADING = "Downloading the client";
	public static final String PREPARING = "Preparing the client";
	public static final String STARTING = "Starting the game";
	public static final String RUNNING = "The game is running";
	public static final String CLOSED = "The game has closed";
	public static final String FAILED_SERVER = "Could not start the game: the server could not be reached";
	public static final String FAILED_CLIENT = "Could not start the game: the client could not be prepared";

	private ElysiumMessages()
	{
	}

	/**
	 * The line shown once the server has answered.
	 */
	public static String connected(int worldId)
	{
		return worldId > 0 ? "Connected to Elysium (world " + worldId + ")" : "Connected to Elysium";
	}

	/**
	 * Every message the launcher can put on screen.
	 */
	public static List<String> all()
	{
		return Collections.unmodifiableList(Arrays.asList(
			READY,
			CONNECTING,
			DOWNLOADING,
			PREPARING,
			STARTING,
			RUNNING,
			CLOSED,
			FAILED_SERVER,
			FAILED_CLIENT,
			connected(255),
			connected(-1)
		));
	}
}
```

- [ ] **Step 4: Give the progress callback a fraction**

In `src/main/java/net/runelite/launcher/elysium/ElysiumClient.java`, replace the `Progress` interface:

```java
	/** Reports what the launcher is doing, for the status window. */
	public interface Progress
	{
		/**
		 * A step of the launch, named in plain language.
		 */
		void status(String message);

		/**
		 * How far the current step has got. A total of zero or less means the
		 * step has no measurable progress and the bar is indeterminate.
		 */
		default void fraction(int done, int total)
		{
		}
	}
```

The default method keeps the existing one-argument lambda in `ElysiumHub` compiling.

- [ ] **Step 5: Make the client report in plain language**

In the same file, replace the body of `prepare` so the download is one step with a count, and the artifacts are not downloaded twice:

```java
	/**
	 * Downloads the client, patches it for the given server and assembles the classpath.
	 */
	public Launch prepare(ElysiumServer server, Progress progress) throws IOException
	{
		ArtifactStore store = ArtifactStore.load();
		String platform = ArtifactStore.currentPlatform();

		Path cacheDir = workDir.resolve("repository");
		Path patchedDir = workDir.resolve("patched");
		Files.createDirectories(patchedDir);

		List<Path> classpath = new ArrayList<>();
		Path clientJar = null;
		Path injectedJar = null;
		Path apiJar = null;
		List<Path> dependencies = new ArrayList<>();

		List<Artifact> selected = store.forPlatform(platform);
		progress.status(ElysiumMessages.DOWNLOADING);
		int done = 0;
		for (Artifact artifact : selected)
		{
			Path file = store.materialize(artifact, cacheDir);
			switch (artifact.getRole())
			{
				case "client":
					clientJar = file;
					break;
				case "injected":
					injectedJar = file;
					break;
				case "api":
					apiJar = file;
					break;
				default:
					dependencies.add(file);
					break;
			}
			progress.fraction(++done, selected.size());
		}

		if (clientJar == null || injectedJar == null || apiJar == null)
		{
			throw new IOException("The artifact manifest is missing the RuneLite client jars");
		}

		progress.status(ElysiumMessages.PREPARING);
		Path patchedClient = patchedDir.resolve(clientJar.getFileName().toString());
		ClientPatcher.patchRuneLiteClient(clientJar, patchedClient, "Elysium", server.getJavConfigUrl());

		Path patchedInjected = patchedDir.resolve(injectedJar.getFileName().toString());
		ClientPatcher.patchInjectedClient(injectedJar, patchedInjected, server.getModulus());

		classpath.add(patchedClient);
		classpath.add(patchedInjected);
		classpath.add(apiJar);
		classpath.addAll(dependencies);

		return new Launch(classpath, server.getJavConfigUrl());
	}
```

In `launch`, replace the status line:

```java
		progress.status(ElysiumMessages.STARTING);
```

- [ ] **Step 6: Run the test to verify it passes**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumMessagesTest'
```

Expected: PASS — three tests, `BUILD SUCCESSFUL`.

- [ ] **Step 7: Check nothing still names a file**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
grep -rn 'progress.status("' src/main/java/net/runelite/launcher/elysium/ || echo "clean"
```

Expected: `clean`. Every progress message now comes from `ElysiumMessages`.

- [ ] **Step 8: Commit**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
printf '%s\n' \
'feat(launcher): say what the launcher is doing in plain language' \
'' \
'The status messages named the server address and the name of every file' \
'being downloaded. The window now says connecting to Elysium, downloading' \
'the client, preparing the client and starting the game, and the progress' \
'callback carries a count so the bar can show how far the download has got.' \
> /tmp/elysium-commit-msg.txt
git add src/main/java/net/runelite/launcher/elysium/ElysiumMessages.java src/main/java/net/runelite/launcher/elysium/ElysiumClient.java src/test/java/net/runelite/launcher/elysium/ElysiumMessagesTest.java
git commit -F /tmp/elysium-commit-msg.txt
```

---

### Task 4: Rebuild the hub window

**Files:**
- Create: `src/main/java/net/runelite/launcher/elysium/ElysiumHubTheme.java`
- Modify: `src/main/java/net/runelite/launcher/elysium/ElysiumHub.java`
- Create: `src/test/java/net/runelite/launcher/elysium/ElysiumHubOptionsTest.java`

**Interfaces:**
- Consumes: `LauncherProperties.getServer()`, `LauncherProperties.getRegisterLink()`, `LauncherProperties.getLogo()`, `LauncherProperties.getRuneLite128()`, the `ElysiumMessages` constants and `ElysiumMessages.connected(int)`, and `ElysiumClient.Progress.status(String)` and `.fraction(int, int)`. All of these exist once Tasks 1 to 3 are done.
- Produces: `ElysiumHub.parseArgs(String[])` returning `ElysiumHub.Options`, and `ElysiumHubTheme` with the palette constants `BACKGROUND`, `PANEL`, `TRACK`, `ACCENT`, `ACCENT_DARK`, `TEXT` and `TEXT_DIM`.

- [ ] **Step 1: Write the failing test**

Create `src/test/java/net/runelite/launcher/elysium/ElysiumHubOptionsTest.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import org.junit.Assert;
import org.junit.Test;

public class ElysiumHubOptionsTest
{
	@Test
	public void testPlayIsRecognised()
	{
		Assert.assertTrue(ElysiumHub.parseArgs(new String[]{"--play"}).play);
	}

	@Test
	public void testHelpIsRecognised()
	{
		Assert.assertTrue(ElysiumHub.parseArgs(new String[]{"--help"}).help);
	}

	@Test
	public void testAServerArgumentIsIgnored()
	{
		ElysiumHub.Options options = ElysiumHub.parseArgs(new String[]{"--server", "http://127.0.0.1:9"});
		Assert.assertFalse(options.play);
		Assert.assertFalse(options.help);
	}

	@Test
	public void testABareAddressIsIgnored()
	{
		ElysiumHub.Options options = ElysiumHub.parseArgs(new String[]{"http://127.0.0.1:9"});
		Assert.assertFalse(options.play);
		Assert.assertFalse(options.help);
	}
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumHubOptionsTest'
```

Expected: COMPILATION ERROR — `ElysiumHub.parseArgs` does not exist.

- [ ] **Step 3: Write the theme class**

Create `src/main/java/net/runelite/launcher/elysium/ElysiumHubTheme.java`:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;

/**
 * The colours and the painted parts of the Elysium launcher window.
 *
 * <p>The palette is the website's: the night backgrounds, the star blues and
 * the mist text. Everything is drawn rather than taken from the look and feel,
 * so the window looks the same on every platform.
 */
public final class ElysiumHubTheme
{
	public static final Color BACKGROUND = new Color(0x05, 0x07, 0x0f);
	public static final Color PANEL = new Color(0x0a, 0x0f, 0x1e);
	public static final Color TRACK = new Color(0x15, 0x1d, 0x36);
	public static final Color ACCENT = new Color(0x74, 0xa2, 0xf2);
	public static final Color ACCENT_DARK = new Color(0x3a, 0x55, 0x94);
	public static final Color TEXT = new Color(0xe4, 0xeb, 0xf8);
	public static final Color TEXT_DIM = new Color(0x9b, 0xa8, 0xc6);

	private static final String RESOURCE_ROOT = "/net/runelite/launcher/";
	private static final int GLOW_ALPHA = 0x33;

	private ElysiumHubTheme()
	{
	}

	/**
	 * Reads an image out of the launcher's own resources.
	 */
	public static BufferedImage load(String name)
	{
		try (InputStream in = ElysiumHubTheme.class.getResourceAsStream(RESOURCE_ROOT + name))
		{
			if (in == null)
			{
				throw new IllegalStateException("The launcher is missing " + name);
			}
			return ImageIO.read(in);
		}
		catch (IOException e)
		{
			throw new IllegalStateException("Could not read " + name, e);
		}
	}

	/**
	 * The panel the window sits on: the night background with a glow behind the
	 * wordmark.
	 */
	public static JPanel background()
	{
		JPanel panel = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(BACKGROUND);
				g2.fillRect(0, 0, getWidth(), getHeight());
				g2.setPaint(new RadialGradientPaint(
					new Point2D.Float(getWidth() / 2f, 0f),
					Math.max(1f, getWidth() / 1.8f),
					new float[]{0f, 1f},
					new Color[]{new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), GLOW_ALPHA),
						new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0)}));
				g2.fillRect(0, 0, getWidth(), getHeight());
				g2.dispose();
			}
		};
		panel.setOpaque(true);
		panel.setBackground(BACKGROUND);
		return panel;
	}

	/**
	 * The wordmark, scaled to fit a box.
	 */
	public static JLabel wordmark(BufferedImage image, int width, int height)
	{
		JLabel label = new JLabel(new ImageIcon(
			image.getScaledInstance(width, height, Image.SCALE_SMOOTH)));
		label.setHorizontalAlignment(JLabel.CENTER);
		return label;
	}

	/**
	 * The Play button: a filled gradient with a soft glow.
	 */
	public static JButton playButton(String text)
	{
		class PaintButton extends JButton
		{
			boolean hovered;

			PaintButton(String text)
			{
				super(text);
			}

			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int width = getWidth();
				int height = getHeight();
				g2.setColor(new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0x55));
				g2.fill(new RoundRectangle2D.Float(-2, -2, width + 4, height + 4, 16, 16));
				g2.setPaint(new GradientPaint(0, 0, hovered ? ACCENT.brighter() : ACCENT,
					0, height, ACCENT_DARK));
				g2.fill(new RoundRectangle2D.Float(0, 0, width, height, 12, 12));
				g2.dispose();
				super.paintComponent(g);
			}
		}

		PaintButton button = new PaintButton(text);
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setOpaque(false);
		button.setFocusPainted(false);
		button.setForeground(Color.WHITE);
		button.setFont(button.getFont().deriveFont(Font.BOLD, 13f));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.hovered = true;
				source.repaint();
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				PaintButton source = (PaintButton) e.getSource();
				source.hovered = false;
				source.repaint();
			}
		});
		return button;
	}

	/**
	 * The Register link: text only, underlined, with no button chrome.
	 */
	public static JButton linkButton(String text)
	{
		JButton button = new JButton("<html><u>" + text + "</u></html>");
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setOpaque(false);
		button.setFocusPainted(false);
		button.setForeground(new Color(0xb4, 0xcf, 0xff));
		button.setFont(button.getFont().deriveFont(12f));
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return button;
	}

	/**
	 * The progress bar: a rounded track with a gradient fill.
	 *
	 * <p>The bar repaints itself while it is indeterminate, because the
	 * look and feel animates an indeterminate bar whether or not it is drawn.
	 */
	public static JProgressBar progressBar()
	{
		JProgressBar bar = new JProgressBar()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				int width = getWidth();
				int height = getHeight();
				g2.setColor(TRACK);
				g2.fillRoundRect(0, 0, width, height, height, height);
				if (isIndeterminate())
				{
					int band = Math.max(height * 2, width / 3);
					int x = (int) (System.currentTimeMillis() / 40 % (width + band)) - band;
					g2.setPaint(new GradientPaint(x, 0, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0),
						x + band, 0, new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), 0xcc)));
					g2.fillRoundRect(x, 0, band, height, height, height);
				}
				else if (getValue() > 0)
				{
					int filled = (int) Math.round(width * (getValue() / (double) Math.max(1, getMaximum())));
					g2.setPaint(new GradientPaint(0, 0, ACCENT, width, 0, ACCENT_DARK));
					g2.fillRoundRect(0, 0, Math.max(filled, height), height, height, height);
				}
				g2.dispose();
			}
		};
		bar.setOpaque(false);
		bar.setMaximum(1);
		bar.setValue(0);
		bar.setPreferredSize(new Dimension(0, 6));
		return bar;
	}
}
```

- [ ] **Step 4: Rewrite the hub**

Replace `src/main/java/net/runelite/launcher/elysium/ElysiumHub.java` with:

```java
/*
 * Copyright (c) 2026, Elysium
 * All rights reserved.
 */
package net.runelite.launcher.elysium;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import lombok.extern.slf4j.Slf4j;
import net.runelite.launcher.LauncherProperties;
import net.runelite.launcher.LinkBrowser;

/**
 * The Elysium launcher.
 *
 * <p>It has two modes. The window is what a player sees: the wordmark, a play
 * button and a progress bar. {@code --play} skips the window and starts the
 * client straight away, which is what the packaging and the smoke test use.
 *
 * <p>The server is compiled into the build. There is no way to point the
 * launcher somewhere else.
 */
@Slf4j
public final class ElysiumHub
{
	private static final String WINDOW_TITLE = "Elysium";
	private static final int WINDOW_WIDTH = 520;
	private static final int WINDOW_HEIGHT = 420;
	private static final int LOGO_WIDTH = 300;
	private static final int LOGO_HEIGHT = 190;

	private final Path workDir;

	private JButton playButton;
	private JProgressBar progressBar;
	private JLabel statusLabel;

	ElysiumHub(Path workDir)
	{
		this.workDir = workDir;
	}

	/**
	 * What the command line asked for.
	 */
	static final class Options
	{
		final boolean play;
		final boolean help;

		Options(boolean play, boolean help)
		{
			this.play = play;
			this.help = help;
		}
	}

	/**
	 * Reads the command line. An argument that is not a known flag is ignored,
	 * so a server address cannot be given at runtime.
	 */
	static Options parseArgs(String[] args)
	{
		boolean play = false;
		boolean help = false;
		for (String arg : args)
		{
			if ("--play".equals(arg))
			{
				play = true;
			}
			else if ("--help".equals(arg) || "-h".equals(arg))
			{
				help = true;
			}
		}
		return new Options(play, help);
	}

	public static void main(String[] args)
	{
		Options options = parseArgs(args);

		if (options.help)
		{
			System.out.println("Usage: Elysium [--play]");
			return;
		}

		Path workDir = ElysiumClient.defaultWorkDir();
		ElysiumHub hub = new ElysiumHub(workDir);

		if (options.play)
		{
			System.exit(hub.play(message -> System.out.println(message)));
		}

		SwingUtilities.invokeLater(hub::show);
	}

	private void show()
	{
		try
		{
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
		}
		catch (Exception ignored)
		{
		}

		JFrame frame = new JFrame(WINDOW_TITLE);
		frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
		frame.setIconImage(ElysiumHubTheme.load(LauncherProperties.getRuneLite128()));
		frame.setContentPane(buildContent());
		frame.setResizable(false);
		frame.pack();
		frame.setSize(WINDOW_WIDTH, WINDOW_HEIGHT);
		frame.setLocationRelativeTo(null);
		frame.setVisible(true);
	}

	private JPanel buildContent()
	{
		JPanel root = ElysiumHubTheme.background();
		root.setLayout(new BorderLayout());
		root.setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));

		JPanel centre = new JPanel(new GridBagLayout());
		centre.setOpaque(false);

		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;

		BufferedImage logo = ElysiumHubTheme.load(LauncherProperties.getLogo());
		c.gridy = 0;
		centre.add(ElysiumHubTheme.wordmark(logo, LOGO_WIDTH, LOGO_HEIGHT), c);

		playButton = ElysiumHubTheme.playButton("Play");
		playButton.addActionListener(e -> onPlay());
		c.gridy = 1;
		c.insets = new Insets(18, 0, 0, 0);
		centre.add(playButton, c);

		c.gridy = 2;
		c.insets = new Insets(10, 0, 0, 0);
		centre.add(buildRegisterRow(), c);

		progressBar = ElysiumHubTheme.progressBar();
		c.gridy = 3;
		c.insets = new Insets(22, 0, 0, 0);
		centre.add(progressBar, c);

		statusLabel = new JLabel(ElysiumMessages.READY);
		statusLabel.setForeground(ElysiumHubTheme.TEXT_DIM);
		statusLabel.setHorizontalAlignment(JLabel.LEFT);
		c.gridy = 4;
		c.insets = new Insets(8, 0, 0, 0);
		centre.add(statusLabel, c);

		root.add(centre, BorderLayout.CENTER);
		return root;
	}

	private JPanel buildRegisterRow()
	{
		JPanel row = new JPanel(new GridBagLayout());
		row.setOpaque(false);

		JLabel prompt = new JLabel("Need an account?");
		prompt.setForeground(ElysiumHubTheme.TEXT_DIM);

		JButton register = ElysiumHubTheme.linkButton("Register");
		register.addActionListener(e -> LinkBrowser.browse(LauncherProperties.getRegisterLink()));

		GridBagConstraints c = new GridBagConstraints();
		c.gridx = 0;
		c.weightx = 1;
		c.anchor = GridBagConstraints.LINE_END;
		row.add(prompt, c);
		c.gridx = 1;
		c.weightx = 0;
		c.insets = new Insets(0, 6, 0, 0);
		row.add(register, c);
		return row;
	}

	private void onPlay()
	{
		playButton.setEnabled(false);
		statusLabel.setText(ElysiumMessages.CONNECTING);
		progressBar.setIndeterminate(true);

		Thread worker = new Thread(() ->
		{
			int exit = play(new WindowProgress());
			SwingUtilities.invokeLater(() ->
			{
				playButton.setEnabled(true);
				if (exit != 0 && ElysiumMessages.RUNNING.equals(statusLabel.getText()))
				{
					statusLabel.setText(ElysiumMessages.CLOSED);
				}
			});
		}, "elysium-play");
		worker.setDaemon(true);
		worker.start();
	}

	private int play(ElysiumClient.Progress progress)
	{
		progress.status(ElysiumMessages.CONNECTING);

		ElysiumServer server;
		try
		{
			server = ElysiumServer.discover(LauncherProperties.getServer());
		}
		catch (IOException e)
		{
			log.warn("Could not reach the Elysium server", e);
			progress.status(ElysiumMessages.FAILED_SERVER);
			return 1;
		}

		progress.status(ElysiumMessages.connected(server.getWorldId()));

		try
		{
			ElysiumClient client = new ElysiumClient(workDir);
			ElysiumClient.Launch launch = client.prepare(server, progress);
			Process process = client.launch(launch, progress);
			progress.status(ElysiumMessages.RUNNING);
			return ElysiumClient.waitFor(process);
		}
		catch (IOException e)
		{
			log.warn("Could not start the Elysium client", e);
			progress.status(ElysiumMessages.FAILED_CLIENT);
			return 1;
		}
	}

	/**
	 * Feeds the launcher's progress into the window.
	 */
	private final class WindowProgress implements ElysiumClient.Progress
	{
		@Override
		public void status(String message)
		{
			SwingUtilities.invokeLater(() ->
			{
				statusLabel.setText(message);
				if (ElysiumMessages.RUNNING.equals(message))
				{
					progressBar.setIndeterminate(false);
					progressBar.setMaximum(1);
					progressBar.setValue(1);
				}
				else
				{
					progressBar.setIndeterminate(true);
				}
			});
		}

		@Override
		public void fraction(int done, int total)
		{
			SwingUtilities.invokeLater(() ->
			{
				progressBar.setIndeterminate(false);
				progressBar.setMaximum(total);
				progressBar.setValue(done);
			});
		}
	}
}
```

- [ ] **Step 5: Run the test to verify it passes**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test --tests '*ElysiumHubOptionsTest'
```

Expected: PASS — four tests, `BUILD SUCCESSFUL`.

- [ ] **Step 6: Run the whole test suite**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew test
```

Expected: every test passes. `UpdaterTest` and `VersionTest` are untouched upstream tests.

- [ ] **Step 7: Open the window and look at it**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew shadowJar
java -jar build/libs/Elysium.jar
```

The window opens on top. Confirm: the wordmark is centred, the Play button fills the width, "Need an account? Register" sits under it, and the bar and the status line "Ready" are at the bottom. No URL is on screen.

Take a screenshot to check it against the design:

```bash
screencapture -x -o /tmp/elysium-hub-check.png
```

Read `/tmp/elysium-hub-check.png`. If the layout is wrong, adjust the `Insets` and the `LOGO_HEIGHT` constants in `ElysiumHub` and repeat this step.

- [ ] **Step 8: Check that a server address cannot be given at runtime**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
java -jar build/libs/Elysium.jar --server http://127.0.0.1:9 --help
```

Expected: `Usage: Elysium [--play]`. The address is ignored.

- [ ] **Step 9: Commit**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
printf '%s\n' \
'feat(launcher): rebuild the hub window with the site branding' \
'' \
'The window was a system look and feel form with an editable server field' \
'and a log. It is now the website own dark window: the wordmark, a Play' \
'button, a Register link and a progress bar that says what the launcher is' \
'doing. The server field is gone, because the server is compiled in now.' \
> /tmp/elysium-commit-msg.txt
git add src/main/java/net/runelite/launcher/elysium/ElysiumHub.java src/main/java/net/runelite/launcher/elysium/ElysiumHubTheme.java src/test/java/net/runelite/launcher/elysium/ElysiumHubOptionsTest.java
git commit -F /tmp/elysium-commit-msg.txt
```

---

### Task 5: Drop the dead Discord link and fix the README

**Files:**
- Modify: `src/main/resources/net/runelite/launcher/launcher.properties`
- Modify: `src/main/java/net/runelite/launcher/LauncherProperties.java:36-37,77-80`
- Modify: `src/main/java/net/runelite/launcher/FatalErrorDialog.java:155-162`
- Modify: `README.md:36-40`

**Interfaces:**
- Consumes: nothing. Task 1 added the domain and the link properties.
- Produces: nothing that later tasks use.

- [ ] **Step 1: Remove the Discord property**

Delete this line from `src/main/resources/net/runelite/launcher/launcher.properties`:

```properties
runelite.discord.invite=https://${project.website}/redirect/launcher/discord
```

- [ ] **Step 2: Remove the accessor**

In `src/main/java/net/runelite/launcher/LauncherProperties.java`, delete the constant:

```java
	private static final String DISCORD_INVITE = "runelite.discord.invite";
```

and the method:

```java
	public static String getDiscordInvite()
	{
		return properties.getProperty(DISCORD_INVITE);
	}
```

- [ ] **Step 3: Remove the button that used it**

In `src/main/java/net/runelite/launcher/FatalErrorDialog.java`, delete this line:

```java
		addButton("Get help on Discord", () -> LinkBrowser.browse(LauncherProperties.getDiscordInvite()));
```

The "Troubleshooting steps" button below it stays and points at the site's play guide.

This dialog is reached from the upstream RuneLite launcher classes, which the Elysium jar carries but does not run. Removing the button removes a link that points at a domain that is not the site, and it costs nothing.

- [ ] **Step 4: Build to check it compiles**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./gradlew compileJava
```

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Fix the README**

In `README.md`, replace:

```
java -jar build/libs/Elysium.jar --play --server http://127.0.0.1:8080
```

with:

```
java -jar build/libs/Elysium.jar --play
```

and add, directly below it:

```
The server address is compiled into the build. To play against another
server, build with `./gradlew build -Pserver=http://127.0.0.1:8080`.
```

- [ ] **Step 6: Check that no dead domain is left**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
grep -rn "elysium\.rs" --include="*.java" --include="*.properties" --include="*.md" --include="*.iss" --include="*.kts" . | grep -v "^./build/" || echo "clean"
```

Expected: `clean`. The old domain is gone from the source.

- [ ] **Step 7: Commit**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
printf '%s\n' \
'fix(launcher): drop the Discord button and the dead domain' \
'' \
'The error dialog offered a Discord invite that pointed at elysium.rs, and' \
'no Discord is configured for the server, so the button went. The README' \
'still told a developer to pass a server address on the command line, which' \
'is a build flag now.' \
> /tmp/elysium-commit-msg.txt
git add src/main/resources/net/runelite/launcher/launcher.properties src/main/java/net/runelite/launcher/LauncherProperties.java src/main/java/net/runelite/launcher/FatalErrorDialog.java README.md
git commit -F /tmp/elysium-commit-msg.txt
```

---

### Task 6: Package and publish the macOS launcher

**Files:**
- Regenerate: `Elysium-aarch64.dmg`, `Elysium-x64.dmg`

**Interfaces:**
- Consumes: everything above.
- Produces: the signed, notarised installers, published to the download host.

This task needs the owner's go-ahead before anything is published. Do not publish without it.

- [ ] **Step 1: Push the branch and watch CI**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
git push origin elysium
gh run list --branch elysium --limit 3 -R EchoSh0t/Elysium-Client
```

Expected: a run for the pushed commit. Watch it to the end:

```bash
gh run watch <run-id> -R EchoSh0t/Elysium-Client
```

Expected: the macOS, Windows and Linux jobs all succeed.

- [ ] **Step 2: Build the macOS installers locally**

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
cd /Users/snail/Documents/MiniMax/Elysium-Client
./build-osx-aarch64.sh Elysium elysium --build --dmg
./build-osx-x64.sh Elysium elysium --build --dmg
```

Expected: `Elysium-aarch64.dmg` and `Elysium-x64.dmg` in the repository root.

- [ ] **Step 3: Sign and notarise**

The Apple notarisation keychain profile is already installed on this machine. Notarise and staple each disk image:

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
xcrun notarytool submit Elysium-aarch64.dmg --keychain-profile AC_PASSWORD --wait
xcrun stapler staple Elysium-aarch64.dmg
xcrun notarytool submit Elysium-x64.dmg --keychain-profile AC_PASSWORD --wait
xcrun stapler staple Elysium-x64.dmg
```

Expected: each submit prints `status: Accepted`.

- [ ] **Step 4: Check the gatekeeper result**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
spctl -a -t open --context context:primary-signature -v Elysium-aarch64.dmg
spctl -a -t open --context context:primary-signature -v Elysium-x64.dmg
```

Expected: both report `accepted` with `source=Notarized Developer ID`.

- [ ] **Step 5: Ask the owner before publishing**

The installers go to the download host, which is public. Show the owner what will be published and where, and wait for the answer.

- [ ] **Step 6: Publish, if the owner says yes**

```bash
cd /Users/snail/Documents/MiniMax/Elysium-Client
scp -i ~/.ssh/id_ed25519 Elysium-aarch64.dmg Elysium-x64.dmg deploy@82.38.2.90:/tmp/
ssh -i ~/.ssh/id_ed25519 deploy@82.38.2.90 'sudo install -m 644 -o deploy -g deploy /tmp/Elysium-aarch64.dmg /tmp/Elysium-x64.dmg /srv/elysium/downloads/'
curl -sI https://elysiumrs.com/downloads/Elysium-aarch64.dmg | head -1
```

Expected: `HTTP/2 200`. The copies in `/tmp` on the box are left for the box's own housekeeping.

- [ ] **Step 7: Record it**

Append a line to the ledger, `.superpowers/sdd/2026-12-03-elysium-vps-baseline/progress.md`, saying that the launcher was rebranded, which commit did it, and which artifacts were published.

---

## Self-Review

**Spec coverage.** Section 4 (build-time configuration) is Task 1. Section 5 (the hub window) is Task 4. Section 6 (progress reporting) is Task 3. Section 7 (assets) is Task 2. Section 8 (links and the error dialog) is Task 1 for the domain and the link targets, Task 5 for the Discord removal. Section 9 (files touched) is covered across all of them; `build-osx-x64.sh`'s executable bit was already committed with the spec. Sections 10 to 13 (sequencing, out of scope, risks, verification) are the task order and the steps themselves. The spec's verification list is checked in Task 4 Step 7, Task 4 Step 8, Task 5 Step 6 and Task 6 Step 4.

**Ordering.** The Discord property, the accessor and the button that reads it are all removed in Task 5, so the build stays green through every task. The `runelite.logo` key and the `runelite_logo` token are added in Task 2, the same task that creates the resource, so `processResources` never expands a token that does not exist.

**Placeholder scan.** No step says "implement later" or "write appropriate error handling". Every code block is complete and compiles as written.

**Type consistency.** `ElysiumMessages.connected(int)` is used in Task 4 and tested in Task 3. `ElysiumClient.Progress.fraction(int, int)` is added in Task 3 and implemented in Task 4. `LauncherProperties.getServer()` and `getRegisterLink()` are added in Task 1 and used in Task 4; `getLogo()` is added in Task 2 and used in Task 4. `ElysiumHubTheme.load(String)` returns a `BufferedImage` and is used in Task 4 for both the logo and the window icon. `ElysiumHub.parseArgs(String[])` returns `ElysiumHub.Options`, which the Task 4 test reads. `ElysiumHubTheme.wordmark(BufferedImage, int, int)` takes the image the hub loaded and the box to fit it into.

**Verified.** The code in this plan was applied in a throwaway git worktree and built. `./gradlew test` passed 15 tests with no failures — the 13 new ones and the 2 upstream ones. `./gradlew shadowJar` produced a jar whose `launcher.properties` expands `runelite.server=https://play.elysiumrs.com`, `runelite.website=elysiumrs.com`, `runelite.register.link=https://elysiumrs.com/register`, `runelite.128=elysium_128.png`, `runelite.splash=elysium_splash.png` and `runelite.logo=elysium_logo.png`, and whose resources are the three new images and not RuneLite's. The artwork script rendered all seven outputs. The window was opened and screenshotted: the wordmark, the gradient Play button, the underlined Register link, the progress bar and the status line all appear as designed, with no URL on screen.

That run found one defect, a missing `import java.awt.RadialGradientPaint;` in `ElysiumHubTheme`, which is fixed in the code above. The worktree was removed afterwards; nothing from the verification is in the repository.
