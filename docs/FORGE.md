# Forge build and validation

`forge-versions.json` pins the Forge releases used for each exact Minecraft
target. Forge has no release for Minecraft 1.17; its first 1.17 target is 1.17.1.

The model engine, configuration and game-version rendering adapters are shared
with the Fabric builds. The Forge packager uses the exact SDK exported by each
Fabric build only as a compile/mapping source. Fabric Loader and Fabric API are
not bundled or required by the Forge mod.

## Building

Use the JDK/toolchain setup from the main README, including Java 8 and 16 for
the older game clients. The packager also requires Python 3.11+ and JDK 25.

```sh
./gradlew collectForgeMods
# Or one exact target:
./gradlew -Pminecraft=1.16.5 collectForgeMods
```

Release jars go to `build/distributions-forge`. `-Pselftest` builds a separate
set in `build/forge-selftest` and each module's `build/test-libs`, so testing
never overwrites its release jar. Exported release artifacts are checked before
the launcher enables their supported versions:

```sh
python tools/bundle_forge.py --launcher "../Mako Launcher"
```

## Runtime differences

Forge 1.8.9 and 1.12.2 use their native client tick and player-render events.
They do not load or bundle Mixin. The player layer is attached once per renderer.
Their FML annotation explicitly marks the mod as client-only and accepts a
remote server without the mod.

Forge 1.16.5 and newer supply Mixin. The same required client injections are
remapped to Forge's runtime names, and access wideners are converted to access
transformers. The metadata includes the exact Minecraft version, a client-only
display test, `pack.mcmeta`, and an explicit Mixin minimum version. The pack-format metadata follows the exact schema shipped by the pinned
Forge universal/MDK, with Spectra's own description. Combining the resource
and data format ranges would conflict with the transitional 1.21.9 codecs.

The pinned Forge releases through 1.20.4 use SRG runtime member names. The
pinned 1.20.6+ releases use Mojang runtime names, including games whose upstream
distribution was still obfuscated. Their access transformers use those same
Mojang names; the 26.x upstream distribution change is a separate boundary.

Sparse Fabric mappings omit members that Mojang did not obfuscate. Forge still
renames some of them, including `MultiBufferSource.getBuffer`. The packager
therefore enumerates all declared fields and methods from the actual game SDK
before joining the Fabric and MCP/SRG mappings. Inheritance is resolved against
that SDK during bytecode remapping.

The newer game-specific renderers retain their required Java 21/25 target.
Their simple injection classes use Java 17 bytecode against that same game's
SDK. This also supports Forge 1.20.6's bundled Mixin 0.8.5, which predates the
JAVA_21 compatibility level. No newer Mixin or other loader is bundled.

## Launcher ownership

Forge discovers `mods/spectra-launcher-cosmetics.jar` at startup. The launcher
records its content hash outside the game folder, replaces only its own jar,
and keeps it when nothing is worn so other players remain visible. It removes
the owned jar when the selected game/loader combination is unsupported. A file
modified outside the launcher is preserved and produces an actionable error.
Cloning an instance removes the copied internal jar using its ownership record.

The internal jar and personal wardrobe configuration are excluded from backups,
MRPACK/CurseForge overrides, shared packs and cloud mod synchronization. They
are also omitted from the user's mod list and provider fingerprint matching.

## Game tests

The ignored launcher integration test
`forge_production_jars_render_through_the_launcher_engine` installs and launches
real Forge clients in `SPECTRA_SMOKE_ROOT`, for the comma-separated versions in
`SPECTRA_SMOKE_GAMES`. It requires self-test jars and an isolated absolute test
root. It checks the exit status and rendering marker and stops on cosmetics or
Mixin errors, including a missing Spectra data pack.

The driver creates a disposable flat world, captures nine viewpoints/actions,
tests unequipping and re-equipping without restart, then exits. Night captures
must also pass `tools/check_emissive.py`; a geometry marker alone is insufficient.
`docs/COMPATIBILITY.md` records completed validation separately from compilation.
