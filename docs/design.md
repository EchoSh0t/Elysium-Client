# How the launcher works

Jagex's client only talks to Jagex. The launcher is what turns a stock RuneLite
client into an Elysium client, and every change it makes exists because of one
of Jagex's checks.

This is the reasoning behind the patches. The code is in
`src/main/java/net/runelite/launcher/elysium/ClientPatcher.java`.

## What the launcher changes

Four edits, all applied to the downloaded client before it is run:

1. The login RSA modulus becomes the server's.
2. The game's codebase host guard stops refusing non-Jagex hosts.
3. RuneLite's jav_config host policy stops refusing non-Jagex jav_configs.
4. The client's state directory moves out of `~/.runelite`.

The last two are what make a server on its own domain work at all. The first is
what makes the login work.

## The login modulus

The client encrypts the login password with a public key whose modulus is a
constant in the game code. In revision 242 that is a 256-character lowercase
hex string in `ar.class`, next to the exponent `10001`.

The launcher finds it by content rather than by class name, because the name
changes with every game revision: it scans every class in the injected client
for a 256-character hex constant and requires exactly one match. The server
publishes its own modulus in the jav_config, so the launcher reads it from the
server it is about to play on. One launcher build therefore works against any
Elysium server, including one whose keys were regenerated after it was
installed.

The replacement has the same length as the original, so the class file stays
valid and nothing else in it moves.

## The game's host guard

`ud.ahv(int)` checks the host of the jav_config's `codebase` against a Jagex
allowlist — `jagex.com`, `*.jagex.com`, `runescape.com`, `*.runescape.com`,
`127.0.0.1`, `192.168.1.*` and any numeric IPv4 literal — and reports
`invalidhost` for anything else.

`127.0.0.1` is on that list, which is why the client works against a server on
the same machine without any patching. A server on its own domain is not, and
the client would refuse to start.

The guard is reached from three places: `client.init()`, `client.aco()` and
`client.acn()`. Three sibling checks, `ud.ajn()`, `ud.ajo()` and `ud.ajx()`,
look like they do the same thing but have no callers at all in revision 242.

### How the launcher finds it

By content, again. The class that enforces the policy is the one that mentions
the `invalidhost` error, and the guard methods are the ones in that class that
mention it and return a boolean. The launcher then finds every call to those
methods anywhere in the jar, so it does not depend on the method being called
`ahv` or on the class being called `ud`.

### How the launcher neutralises it

The call is replaced with a sequence that has the same stack effect but always
yields "the host is allowed": the arguments and the receiver are popped and
`true` is pushed in their place.

```
aload_0                  ; this
ldc      -865392999      ; the argument
invokevirtual ud/ahv:(I)Z
ifne     continue
return
```

becomes

```
aload_0
ldc      -865392999
pop
pop
iconst_1
ifne     continue
```

The guard no longer runs, so it cannot throw, and the branch it guarded is
always taken. Nothing else moves: the stack depth at every point is the same as
before, so the stack map frames and the maximum stack depth of the method are
untouched. The `return` is left in place, unreachable.

This matters more than it looks. An earlier version of this patch tried to
remove the guard's instructions and to rebuild the frames, and it produced a
class the JVM rejected. A patch that changes the stack map frames of game code
has to be right about every frame, and there are a lot of them.

## RuneLite's jav_config host policy

`ClientLoader.downloadConfig()` rejects any jav_config whose host does not end
in `.jagex.com` or `.runescape.com`:

```
java.lang.IllegalArgumentException: invalid jav_config host: 127.0.0.1
```

The launcher drops the exception the method builds and throws. The two
`endsWith` checks that precede it stay where they are, so the code falls
through to the label that follows them. No branch targets the removed
instructions, so no stack map frame moves.

## State directory isolation

The client keeps its profiles, cache, logs and settings in `~/.runelite`. The
launcher rewrites that string constant to `~/.elysium`, so a player who already
has RuneLite installed never has their profiles or cache touched, and the
launcher's own state is easy to find and to delete.

Both names are the same length, so the class files keep their shape.

## The pinned artifacts

`src/main/resources/net/runelite/launcher/elysium/artifacts.json` lists every
jar the launcher downloads, with its URL, its sha256 and the platforms it is
for. `ArtifactStore` checks the hash of everything it downloads and refuses
anything that does not match.

The client, the injected client and the API are pinned to RuneLite 1.13.6,
which is revision 242 of the game. The full API jar is used rather than the
`runtime` classifier, because the runtime jar strips the `net.runelite.api.gameval`
classes.

## What the launcher does not do

**It does not ship the game.** The game is downloaded at run time from
RuneLite's own repository, so a player always runs the client the server
expects.

**It does not serve the JS5 gamepack.** The client fetches the gamepack from
RuneLite's CDN, not from the codebase. The server's `codebase` only decides
which host the game socket goes to, and the game always dials port 43594.

**It does not enable developer mode.** Developer mode needs assertions and
switches on RuneLite's built-in developer tools. Players get neither. It also
needs the full API jar, which is why that one is on the classpath.

**It does not talk to Jagex.** There is no Jagex account, no Jagex session and
no Jagex auth.

## Security

The server's private key never leaves the server. Only the public modulus is
published, in the jav_config, and a public modulus is public.

The launcher talks to exactly two places: the server it was pointed at, and
RuneLite's repository and CDN for the client artifacts. Every artifact is
checked against a pinned hash before it is used.

## Updating to a new game revision

When RuneLite publishes a new client:

1. Add the new artifacts to `artifacts.json` with their sha256 and remove the
   old ones.
2. Run the launcher against a server and look at what the patcher reports.

The patcher fails loudly rather than silently doing nothing: if the
`invalidhost` constant is not where it expects, or if the guard it finds is
never called, it throws instead of shipping a client that will not start. It
does not care how many times the guard is called — every call is neutralised.

The two things that need checking by hand after a revision bump are the login
modulus — the constant is still 256 hex characters, but it is worth confirming
there is still exactly one of them — and the guard, which is worth confirming
still exists. A server on its own domain will not start if the guard comes
back under a new name or a new shape.
