# Elysium

The launcher for [Elysium](https://elysium.rs), an Old School RuneScape private
server.

It is a small desktop app: put in the address of an Elysium server, press Play,
and the game starts. Under the hood it finds the server, downloads the pinned
RuneLite client, patches that client for the server it is about to play on, and
runs it.

## Using it

1. Download the build for your platform from the
   [releases](https://github.com/EchoSh0t/Elysium-Client/releases) page and
   unpack it.
2. Start **Elysium**.
3. Put the server address in the **Server** field, for example
   `http://elysium.rs:8080`.
4. Press **Play**.

The first run downloads the client and its dependencies into `~/.elysium` and
takes a few minutes. Later runs start straight away.

The game keeps its own state in `~/.elysium`, separate from any RuneLite
installation on the same machine, so it never touches your RuneLite profiles,
cache or logs.

## Building it

The build needs a JDK 21 and CMake.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew build
```

That produces `build/libs/Elysium.jar`, which runs on its own:

```bash
java -jar build/libs/Elysium.jar --play --server http://127.0.0.1:8080
```

`--play` skips the window and starts the client straight away, which is what
the packaging and the smoke test use.

### Distributables

The platform packages are built with [packr](https://github.com/runelite/packr),
which bundles the launcher, a JRE and the client into one folder that needs
nothing installed:

```bash
./build-osx-aarch64.sh Elysium elysium --build    # macOS arm64
./build-osx-x64.sh Elysium elysium --build         # macOS intel
./build-linux-x86_64.sh Elysium elysium            # Linux
./build-win64.sh Elysium elysium                   # Windows
```

The macOS and Linux scripts also produce a `.dmg` and an `.AppImage`; the
Windows ones produce an InnoSetup installer. GitHub Actions builds all of them
on every push, and tags a release publish the installers.

Every release also carries `Elysium.jar`: the launcher on its own, with no
installer and no bundled JRE. It runs anywhere a JDK 21 or newer is installed,
which is the fallback when an installer will not run on a machine.

```bash
java -jar Elysium.jar
```

## How it works

The launcher never ships the game. It downloads it, so the client a player runs
is always the one the server expects.

Everything the launcher does is in `net.runelite.launcher.elysium`:

| Class | What it does |
| --- | --- |
| `ElysiumServer` | Reads the server's `jav_config` and takes the login RSA modulus from it |
| `ArtifactStore` | Downloads the pinned artifacts and checks every sha256 |
| `ClientPatcher` | Rewrites the client for the server it is about to play on |
| `ElysiumClient` | Assembles the classpath and starts the game in its own JVM |
| `ElysiumHub` | The window players use |

The patching is the interesting part, and it is written up in
[docs/design.md](docs/design.md).

## Layout

```
src/main/java/net/runelite/launcher/elysium/    the launcher
src/main/resources/net/runelite/launcher/elysium/artifacts.json    the pinned artifacts
packr/                                          the packr configs, one per platform
native/                                         the packr native binary
```

The upstream launcher sources are kept as they are. The Elysium app sits
alongside them and the jar's main class points at `ElysiumHub`.

## License

The launcher is a fork of the [RuneLite launcher](https://github.com/runelite/launcher),
which is licensed under the BSD 2-clause license. See [LICENSE](LICENSE).

RuneLite itself is a separate project and is neither included nor modified by
this repository.
