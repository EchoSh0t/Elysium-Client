# Elysium — Launcher Branding Design

## 1. What this covers

The chrome of the Elysium launcher: the window a player sees when they open it, the splash
screen, the app icon, and the links the launcher points at.

The artwork and the palette are the website's own. Nothing is invented for the launcher: the
wordmark and the star come from `website/public/`, and the colours come from the site's
`globals.css`.

This is the launcher repository's work. The server, the website and the game client are not
changed, except that the website's two PNGs are copied in as source artwork.

One decision shapes most of the rest: **the server address is compiled into the build**. A
player cannot point the launcher somewhere else.

## 2. Starting point

Verified against the working tree before designing, not assumed:

| Fact | Evidence |
|---|---|
| The hub window is plain Swing with the system look and feel | `ElysiumHub.buildContent`: a bold "Elysium" `JLabel`, a "Server:" `JLabel`, a `JTextField`, a "Play" `JButton` and a `JTextArea` log; `show()` sets the system look and feel and a 560x320 minimum |
| The server address is a runtime constant with a persisted override | `ElysiumHub.DEFAULT_SERVER` is `https://play.elysiumrs.com`; `elysium.json` in the work dir holds the last-used address and is read back into the field |
| The launcher still ships RuneLite's artwork | `runelite_128.png` (128x128) and `runelite_splash.png` (200x200) are RuneLite's flaming "R" |
| The macOS icon is branded but is a different mark | `osx/elysium.icns` is 1024x1024, a neon cyan compass on navy; the website's mark is a silver-blue star |
| Windows and Linux carry the same compass | `native/src/win32/elysium.ico` and `innosetup/elysium.ico` are 256x256, `appimage/elysium.png` is 128x128, all showing the compass on a dark circle |
| The website artwork is tightly cropped | `elysium-logo.png` is 1200x758 RGBA with content 1195x758; `elysium-star.png` is 237x256 RGBA with content filling the frame |
| The site has the same mark at a usable size | `website/src/app/icon.png` is 512x512 RGBA and holds the same star, which is the source for the app icon |
| The site palette is already defined | `website/src/app/globals.css`: `--color-night-950 #05070f`, `--color-night-900 #0a0f1e`, `--color-star-300 #b4cfff`, `--color-star-500 #74a2f2`, `--color-star-700 #3a5594`, `--color-mist #e4ebf8`, `--color-mist-dim #9ba8c6` |
| The launcher's website domain is wrong | `gradle.properties` has `website=elysium.rs`; the live site is `elysiumrs.com`. It feeds the Discord invite, the troubleshooting link, the download link and the Windows installer's `AppSupportURL` |
| The Discord and troubleshooting links point at routes the site does not have | `launcher.properties` builds `https://${project.website}/redirect/launcher/discord` and `.../troubleshooting`; the site has no `redirect` route |
| No Discord is configured anywhere | `NEXT_PUBLIC_DISCORD_URL` is empty in `/opt/elysium/website/.env.local`; `DiscordBand` renders nothing when it is empty |
| The splash is a fixed 200x200 layout | `SplashScreen`: `setLayout(null)`, `logoLabel.setBounds(0, 0, 200, 200)`, background `(30, 30, 30)`, bar tinted with `runelite.color` |
| The launcher can already open a URL | `net.runelite.launcher.LinkBrowser.browse(String)` |
| The artifact count is known before any download starts | `ArtifactStore.forPlatform(platform)` returns the pinned list first |
| The jar's entry point is the hub | `build.gradle.kts` sets `Main-Class` to `net.runelite.launcher.elysium.ElysiumHub` |
| CI builds all three platforms | `.github/workflows/build.yml` runs `./gradlew build` on JDK 21 for macOS, Windows and Linux, and uploads the jar, the `.dmg`s, the installers and the AppImages |

## 3. Decisions

Made by the owner during the design, not inferred:

1. **Layout A.** The wordmark across the top, the controls beneath it, on the site's dark palette.
2. **The server is a build constant.** It changes only when a new launcher is built.
3. **No server row.** The window does not show a server field, editable or otherwise.
4. **A Register button**, which opens the website's registration page.
5. **No URL anywhere on screen.** The progress area says what is happening in plain language.
6. **W2.** A progress bar and one status line, with no log area.
7. **The splash shows the wordmark.** The app icon is the star.
8. **No Discord yet**, so the Discord button comes out of the error dialog.
9. **A custom background with real Swing controls**, so keyboard and focus behaviour survive.

## 4. Build-time configuration

`gradle.properties` gains the server and loses the wrong domain:

```properties
finalName=Elysium
lowerName=elysium
website=elysiumrs.com
server=https://play.elysiumrs.com
colorScheme=#74a2f2
launcherDescription=Launcher for the Elysium private server
appId=rs.elysium.launcher
```

`launcher.properties` is expanded at build time, so these become the launcher's runtime
configuration:

| Key | Value | Why |
|---|---|---|
| `runelite.website` | `${project.website}` | `elysiumrs.com`; used in error text and as a button label |
| `runelite.server` | `${project.server}` | The address the launcher plays |
| `runelite.register.link` | `https://${project.website}/register` | The Register button's target |
| `runelite.download.link` | `https://${project.website}/downloads/Elysium.jar` | The "download a newer launcher" action |
| `runelite.wiki.troubleshooting.link` | `https://${project.website}/play` | The "troubleshooting steps" action; the site's "How to play" guide |
| `runelite.128` | `${runelite_128}` | Expands to `elysium_128.png` |
| `runelite.splash` | `${runelite_splash}` | Expands to `elysium_splash.png` |
| `runelite.color` | `${project.colorScheme}` | `#74a2f2`, the site's `star-500` |

`runelite.discord.invite` is deleted, along with `LauncherProperties.getDiscordInvite()`.

`build.gradle.kts` maps the renamed resources:

```kotlin
"runelite_128" to "elysium_128.png",
"runelite_splash" to "elysium_splash.png"
```

The old `runelite_128.png` and `runelite_splash.png` are removed from
`src/main/resources/net/runelite/launcher/`, because the RuneLite artwork is the thing being
replaced.

**Building against another server** is a build flag, not a runtime option:

```bash
./gradlew build -Pserver=http://127.0.0.1:8080
```

`README.md` is updated: the `--server` flag it documents no longer exists.

## 5. The hub window

A fixed-size dark window, 520x420, not resizable. The native title bar is left alone; the
content area carries the theme.

```
+--------------------------------------------------+
|                                                  |
|              [ Elysium wordmark ]                |
|                                                  |
|            [        Play        ]                |
|                                                  |
|          Need an account?  Register             |
|                                                  |
|  ----------------------------------------        |
|  Connected to Elysium (world 255)               |
+--------------------------------------------------+
```

### 5.1 Components

Real Swing components on a custom-painted background, so focus, keyboard activation,
tooltips and screen readers keep working. Only the skin is replaced.

| Component | Type | Notes |
|---|---|---|
| Background | `JPanel` subclass | Paints `#05070f` and a radial `#74a2f2` glow behind the wordmark |
| Wordmark | `JLabel` with an `Icon` | The site wordmark scaled to 300x190, centred |
| Play | `JButton` | Full width, 40px tall, rounded 6px corners, a `#74a2f2` to `#3a5594` vertical gradient, a soft outer glow; a lighter fill on hover, a pressed fill on press |
| Register | `JButton` beside a dim `JLabel` | The label reads "Need an account?" in `#9ba8c6`; the button reads "Register" in `#b4cfff`, underlined, with no button chrome |
| Bar | `JProgressBar` with a custom UI | 6px tall, rounded, `#151d36` track, gradient fill |
| Status | `JLabel` | One line, `#9ba8c6`, 11.5px |

The colours come from the site: background `#05070f`, panel `#0a0f1e`, accent `#74a2f2`,
dark accent `#3a5594`, text `#e4ebf8`, dim text `#9ba8c6`.

The theme code lives in a new `ElysiumHubTheme` class next to `ElysiumHub`, holding the
palette and the factories for the background, the buttons and the bar.

### 5.2 Behaviour

- The launcher opens on the wordmark splash, and the window opens once it has been seen.
- The window opens with the status line reading `Ready` and the bar empty.
- Play disables itself for the duration of the launch and is re-enabled when the client
  exits.
- Register opens `https://elysiumrs.com/register` through `LinkBrowser.browse`.
- The window icon is the star.
- The hub has no server field, no URL, and no log area.

### 5.3 What is removed

- The `JTextField` and the "Server:" label.
- `elysium.json`, and with it `readSettings()`, `writeSettings()` and the `Settings` class. The
  file is left on disk if an older build created one; nothing reads it.
- The `--server` flag and the bare-URL argument in `main`. `--help` now reads
  `Usage: Elysium [--play]`.
- The `DEFAULT_SERVER` constant. `LauncherProperties.getServer()` replaces it.

`ElysiumServer.discover` still runs at runtime, so a redirect is still followed and the
world id is still read. Only the player loses the ability to change the address.

## 6. Progress reporting

`ElysiumClient.Progress` grows a second method:

```java
public interface Progress
{
    /** A step of the launch, named in plain language. */
    void status(String message);

    /**
     * How far the current step has got. A total of zero or less means the step
     * has no measurable progress and the bar is indeterminate.
     */
    void fraction(int done, int total);
}
```

The rule is simple: `status` starts a new step and leaves the bar indeterminate;
`fraction` makes it determinate. The hub implements `Progress` and updates the bar and the
status line on the event thread.

| Step | Status line | Bar |
|---|---|---|
| Idle | `Ready` | empty |
| Discovery | `Connecting to Elysium` | indeterminate |
| Discovery done | `Connected to Elysium (world 255)` | indeterminate |
| Download | `Downloading the client` | determinate, `done` of `total` artifacts |
| Patch | `Preparing the client` | indeterminate |
| Launch | `Starting the game` | indeterminate |
| Running | `The game is running` | full |
| Failure | `Could not start the game: <reason>` | empty |

No message contains a URL, a file name or a server address.

Two changes in `ElysiumClient` follow from this:

- `prepare` keeps the paths it already downloaded instead of calling `materialize` a second
  time for the client, injected and api jars. The second call found the cached file but
  re-hashed three large jars to do it.
- The per-artifact message "Downloading `<name>`" becomes one `Downloading the client` step,
  with the count carried by `fraction` instead. The file name was the closest thing to a
  leak of the game's internals that the window had.

## 7. Assets

The two website PNGs are copied into the launcher repository and rendered into the shapes the
launcher needs.

| Source | Target | Treatment |
|---|---|---|
| `elysium-logo.png` (1200x758) | `src/main/resources/net/runelite/launcher/elysium_logo.png` | 600x380, the wordmark at twice the size the window uses, so it stays sharp on a Retina screen |
| `elysium-logo.png` | `src/main/resources/net/runelite/launcher/elysium_splash.png` | 200x200 transparent canvas, the wordmark scaled to 180 wide and centred |
| `elysium-star.png` (512x512) | `src/main/resources/net/runelite/launcher/elysium_128.png` | 128x128 transparent canvas, the star scaled to 120 tall and centred |
| `elysium-star.png` | `osx/elysium.icns` | Drawn as the artwork below, at every size the dock asks for |
| `elysium-star.png` | `native/src/win32/elysium.ico` | The same artwork at 16, 32, 48, 64, 128 and 256 pixels |
| `elysium-star.png` | `innosetup/elysium.ico` | The same artwork |
| `elysium-star.png` | `appimage/elysium.png` | The same artwork at 128x128, which is the size the AppImage installs it at |

The star is taken from the site's own 512x512 app icon, `website/src/app/icon.png`, which is the
same mark as `website/public/elysium-star.png` at a resolution that survives a 1024x1024
icon. The 237x256 copy is not used, because enlarging it would soften the mark.

**The app icon is drawn, not swapped.** The existing icons are a neon compass over a dark
background, and the compass is drawn straight into the pixels, so it cannot be lifted out and
replaced. The new icon is composed from the site's palette instead:

- A rounded square, the corner radius at 22% of the width, which is the shape macOS has used
  since Big Sur. The corners outside it are transparent for the `.icns`.
- A vertical gradient from `#0f1528` to `#05070f` behind the mark.
- A soft radial glow in `#74a2f2` behind the star, so the mark sits in light the way the old
  compass did.
- The star at 52% of the width, centred.

**The small sizes are drawn their own way.** An icon a couple of pixels across has to say what it
is in those few pixels, so at 64 pixels and below the glow is dropped, because at that size it is
only mush, and the star is drawn at 70% of the width instead of 52%. At 32 pixels and below the
outer points of the star would fall below a pixel, so the alpha of the star is lifted to keep
them solid. Above 64 pixels the icon is exactly the artwork described above.

The Windows and Linux icons are the same artwork, so the mark and its weight are identical on
every platform, apart from the small sizes every platform draws the same way.

The splash background moves from `#1e1e1e` to the site's `#05070f`, so the wordmark sits on
the same colour as the hub window. The splash is undecorated and its layout is absolute, so
the 200x200 canvas is all that has to change.

The wordmark needs its own resource as well as the splash canvas: the splash is a fixed
200x200 frame and the window wants a 300x190 wordmark, and neither can be cut out of the
other.

Rendering is done by a new script, `tools/build-elysium-assets.py`, so the binaries can be
regenerated when the site artwork changes rather than being redrawn by hand. It uses Pillow
and `iconutil` for the `.icns`, which means the Apple icon can only be rebuilt on macOS.
Every icon is rendered at the size it is used at rather than downscaled from one bitmap, and
the script checks that the `.png`, `.ico` and `.icns` files it wrote really hold the sizes
they should. The rendered files are committed.

## 8. Links and the error dialog

| Where | Now | Becomes |
|---|---|---|
| `runelite.website` | `elysium.rs` | `elysiumrs.com` |
| `runelite.download.link` | `https://elysium.rs/` | `https://elysiumrs.com/downloads/Elysium.jar` |
| `runelite.wiki.troubleshooting.link` | `https://elysium.rs/redirect/launcher/troubleshooting` | `https://elysiumrs.com/play` |
| `runelite.discord.invite` | `https://elysium.rs/redirect/launcher/discord` | removed |
| Inno Setup `AppSupportURL` | `elysium.rs` | `elysiumrs.com` |

`FatalErrorDialog` loses its "Get help on Discord" button. The "Troubleshooting steps"
button stays and points at the site's guide. The window's own Register link is the
replacement path to the community.

## 9. Files touched

| File | Change |
|---|---|
| `gradle.properties` | `server` added, `website` fixed, `colorScheme` set to the site's accent |
| `src/main/resources/net/runelite/launcher/launcher.properties` | New keys; Discord key removed; resources renamed |
| `build.gradle.kts` | The 128 and splash token mapping |
| `src/main/java/net/runelite/launcher/LauncherProperties.java` | `getServer()` and `getRegisterLink()` added; `getDiscordInvite()` removed |
| `src/main/java/net/runelite/launcher/elysium/ElysiumHub.java` | Rewritten window; server field, settings file and `--server` removed |
| `src/main/java/net/runelite/launcher/elysium/ElysiumHubTheme.java` | New: palette, background, buttons, bar |
| `src/main/java/net/runelite/launcher/elysium/ElysiumClient.java` | `Progress.fraction` added; messages humanised; downloads not re-materialised |
| `src/main/java/net/runelite/launcher/FatalErrorDialog.java` | Discord button removed |
| `src/main/java/net/runelite/launcher/SplashScreen.java` | Background colour and the renamed splash resource |
| `src/main/resources/net/runelite/launcher/elysium_128.png` | New: the star |
| `src/main/resources/net/runelite/launcher/elysium_logo.png` | New: the wordmark |
| `src/main/resources/net/runelite/launcher/elysium_splash.png` | New: the wordmark on a splash canvas |
| `src/main/resources/net/runelite/launcher/runelite_128.png` | Deleted |
| `src/main/resources/net/runelite/launcher/runelite_splash.png` | Deleted |
| `tools/elysium-artwork/elysium-logo.png` | New: the website wordmark, copied in as the source |
| `tools/elysium-artwork/elysium-star.png` | New: the website app icon, copied in as the source |
| `osx/elysium.icns` | Regenerated |
| `native/src/win32/elysium.ico` | Regenerated |
| `innosetup/elysium.ico` | Regenerated |
| `appimage/elysium.png` | Regenerated |
| `tools/build-elysium-assets.py` | New: the renderer |
| `README.md` | The `--server` flag replaced with `-Pserver=` |
| `.gitignore` | `.superpowers/` ignored |

`build-osx-x64.sh` also picks up the executable bit its sibling `build-osx-aarch64.sh`
already has.

## 10. Sequencing

Each step is verifiable on its own and is committed on its own.

| Step | Produces | Verified by |
|---|---|---|
| 1. Configuration | The server property, the fixed domain, the new link properties | The built jar's `launcher.properties` holds `runelite.server=https://play.elysiumrs.com` and `runelite.website=elysiumrs.com` |
| 2. Artwork | The script and the regenerated icons and splash | Each rendered file opens and shows the star or the wordmark; the `.icns` still builds an `.app` |
| 3. The window | The new hub, the theme class, the progress plumbing | The window opens with the wordmark, Play, Register and a bar; Play runs the bar through every step and starts the client |
| 4. The links | The Discord key, its accessor and the button that reads it, all removed together | The crash dialog shows the troubleshooting button and no Discord button, and the built jar's `launcher.properties` holds no `runelite.discord.invite` |
| 5. Packaging | A rebuilt, signed and notarised macOS `.dmg` | `spctl` accepts the artifact and the staple validates |

## 11. Out of scope

- **The client's own login screen.** The launcher opens the game; it does not theme it.
- **A client theme.** The game window stays as it is.
- **A public release or a `v*` tag.** Publishing stays a separate decision.
- **The dead `src/resources/main/` copy of the old RuneLite images.** It is not on the
  runtime classpath and is left where it is.
- **A Discord.** Nothing is configured for one yet, so nothing links to one.

## 12. Risks

| Risk | Mitigation |
|---|---|
| The star reads badly at 16 pixels | The 128 canvas keeps the star at 120 pixels, and every platform icon is rendered at the size it is used at rather than downscaled from one bitmap; at 64 pixels and below the star is drawn larger and without the glow, and at 32 pixels and below its points are kept solid |
| The wordmark is too tall for the window | The splash canvas and the window label both scale it explicitly rather than letting Swing lay it out at its natural size |
| A player cannot point the launcher at a second server | Deliberate. The build flag exists for development; a second server means a second build |
| An old `elysium.json` is left behind | Nothing reads it; it is harmless |
| The dark window clashes with a light native title bar | The title bar is the platform's, and the content area is the launcher's. The same split is how most branded launchers look |
| The Windows and Linux icons drift from the macOS one | All three are rendered from the same source in one script |

## 13. Verification

The work is done when:

- `./gradlew build` succeeds, and the built `launcher.properties` inside the jar holds the
  production server address.
- The hub window opens and shows the wordmark, a Play button, a Register link, a progress bar
  and a status line, with no URL anywhere on screen.
- Pressing Play walks the bar through `Connecting to Elysium`, `Connected to Elysium`,
  `Downloading the client`, `Preparing the client` and `Starting the game`, and the game
  window opens.
- Pressing Register opens `https://elysiumrs.com/register` in the browser.
- The hub's status messages name no URL and no file name; the only place the server address
  appears is the compiled-in `runelite.server` property.
- The crash dialog offers a troubleshooting link that resolves to the site's play guide, and
  offers no Discord button.
- The macOS `.dmg` passes `spctl -a -t open --context context:primary-signature` with
  `source=Notarized Developer ID`, the staple validates, and the dock shows the star.
