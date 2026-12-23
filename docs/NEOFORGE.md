# NeoForge

`neoforge-versions.json` pins 15 exact loader/game combinations. Minecraft
1.20.1 uses the initial NeoForge artifact published as `net.neoforged:forge`;
later targets use `net.neoforged:neoforge`. The pinned 1.21.9, initial 26.1 and
26.4 loaders are beta releases. A build for 26.1.2 is not a build for 26.1.

```sh
./gradlew collectNeoForgeMods
./gradlew -Pminecraft=1.21.1 collectNeoForgeMods
python tools/bundle_neoforge.py --verify-only
python tools/bundle_neoforge.py --launcher "../Mako Launcher"
```

Build prerequisites and SDK selection are the same as the Forge build. Release
and self-test jars are separated into `libs` and `test-libs` in each module,
and the collected outputs go to `build/distributions-neoforge` or
`build/neoforge-selftest`.

1.20.1 reuses the verified Forge-compatible renderer and SRG mapping, because
that NeoForge release still uses Forge's API packages. Its own upstream pack
metadata is retained. The launcher downloads its installer from the historical
Maven namespace, and gives its version cache a distinct name without breaking
the installer's processor paths.

From 1.20.4 the runtime uses Mojang names. The same exact-game model engine and
rendering adapters are packaged without a Fabric or Forge dependency. Injection
classes use Java 17 bytecode; the game-specific renderer keeps its Java 17, 21
or 25 requirement. Access transformers use the runtime's Mojang names.

1.20.4 uses `META-INF/mods.toml` and the manifest's Mixin registration. Later
targets use `META-INF/neoforge.mods.toml` with explicit Mixin registration and a
physical-client-only entrypoint. The older 1.20.4 entrypoint is empty on both
sides and the injections are client-only. No network channels or server-side
content are registered. `pack.mcmeta` follows the pinned NeoForge artifact's
schema, with Spectra's own description.

The launcher uses the same content-hash ownership and export/sync exclusion
rules as Forge. All 15 pinned combinations passed installation and world/render
tests through the launcher engine, live wardrobe reload and strict nighttime
emission checks. Release class bytes exactly match those exercised in game. The ignored
`neoforge_production_jars_render_through_the_launcher_engine` test uses
`SPECTRA_SMOKE_ROOT` and `SPECTRA_SMOKE_GAMES`, verifies a fresh rendering/reload
proof, and checks the nighttime image for full-colour emission.

NeoForge 1.21.4 reports OpenGL API diagnostics on this machine both with and
without Spectra Cosmetics. The separate no-mod baseline reaches resource
initialization; this is recorded independently from the rendering assertions.
