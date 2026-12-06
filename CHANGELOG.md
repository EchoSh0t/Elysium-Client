# Changelog

All notable changes to the Elysium launcher are recorded in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and
the project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

This repository is a fork of the [RuneLite launcher](https://github.com/OpenRune/Launcher).
The `main` branch tracks upstream and is not released from here. The releases
are built from the `elysium` branch, and this changelog records what Elysium
changed rather than the upstream history.

## [Unreleased]

Nothing yet.

## [1.0.1] - 2026-12-06

The game client is branded. Everything a player can see in it now says Elysium
rather than RuneLite: the window, the macOS menu bar and dock, the splash, the
names in the dialogs and the settings, and the links it offers.

### Changed

- The client the launcher patches is branded as well as adapted. Its artwork is
  our artwork, the names a player reads are rewritten, the RuneLite links are
  taken out of the About panel, the Plugin Hub tab is taken out of the settings,
  and the account plugin, which signs a player in to RuneLite, is off by
  default.
- The Discord is off, and every link the client offers points at a page of
  [elysiumrs.com](https://elysiumrs.com).
- The application name is Elysium on macOS, in the menu bar, in the app switcher
  and on the dock, and the dock carries the Elysium star instead of the Java
  icon.

### Added

- A test that patches the real client jar, the same one the launcher downloads
  and with the same checksum, and then checks the artwork, the settings, the
  names, the two panels and the class files that came out.

## [1.0.0] - 2026-12-05

The first release of the Elysium launcher. It finds the server, downloads the
pinned client, patches that client for the server you are about to play on, and
starts it. There is nothing to configure and nothing to type.

The installers are also on [elysiumrs.com/play](https://elysiumrs.com/play).

### Added

- A launcher of its own in `net.runelite.launcher.elysium`, sitting alongside the
  upstream sources: `ElysiumHub` is the window, `ElysiumClient` assembles the
  classpath and starts the game in its own process, `ArtifactStore` downloads
  the pinned client and checks every sha256, `ClientPatcher` rewrites the
  client for the server it is about to play on, and `ElysiumServer` reads the
  login RSA modulus out of the server's `jav_config`.
- The server address is compiled into the build. There is no field to fill in
  and no flag to pass; `./gradlew build -Pserver=...` points a local build at a
  different server.
- The site's own artwork: the wordmark splash, the branded window, and an icon
  drawn at every size it is used at, so it stays sharp in a list view instead of
  turning to mush.
- Packages for macOS on Apple silicon and Intel, Windows on 64-bit, 32-bit and
  ARM64, and Linux on x86-64 and ARM64, plus `Elysium.jar` for any machine with
  a Java 11 or newer runtime. The installers and the AppImage carry their own
  Java, so they need nothing installed.
- A test suite that covers the player-visible messages, the artwork, the icon
  files, the server config parsing and the download progress.
- A GitHub Actions workflow that builds all three platforms on every push and
  publishes the installers from a version tag.

### Changed

- The window was rebuilt around the site's branding: a wide Play button, a
  centred Register link, and a progress bar that reports what is happening.
- Every message is plain language and names no server, no file and no URL. The
  detail of a failure belongs in the log, at `~/.elysium/logs/launcher.log`. A
  guard finds every one of those messages by reflection, so a message added
  later cannot slip past it.
- The launcher keeps its state in `~/.elysium`, separate from any RuneLite
  installation on the same machine, so it never touches a player's profiles,
  cache or logs.
- The Discord button and the old domain are gone. The launcher links only to
  the site it belongs to.

### Fixed

- The launcher wrote its log to the home of the machine that built it, so every
  player wrote to the same path instead of their own.
- The splash was never shown, and the window opened before the splash had gone.
- Every icon was scaled down from one bitmap, which turned the small sizes to
  mush. Each is now rendered natively at the size it is used at.
- The Windows setup tool showed a splash image and a colour that never reached
  the form, so a wrong install size could not be caught.
- The release job had no checkout, so tagging a version failed to publish.
- The crash dialogs named the domain, the file path and the file name.

[unreleased]: https://github.com/EchoSh0t/Elysium-Client/compare/v1.0.1...HEAD
[1.0.1]: https://github.com/EchoSh0t/Elysium-Client/releases/tag/v1.0.1
[1.0.0]: https://github.com/EchoSh0t/Elysium-Client/releases/tag/v1.0.0
