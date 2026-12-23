# Compatibility boundaries

## Wisp and particle selection in 0.5.2

Wisp no longer bundles an implicit trail. A regression test reproduces the old
two-emitter result with Wisp equipped, then verifies repeated trail/aura/None
changes leave one emitter or zero while retaining the companion model. Native
Fabric 1.21.1 and 26.2 tests repeat that sequence twice through live config reloads;
None stops particle draw counts and leaves zero purple star pixels in both captures.
All 52 release jars are checked for the absence of Wisp's old particle definition.
Existing game sessions must restart to load the updated mod.

## Independent particle choices in 0.5.1

The launcher's Particles slot offers Stardust aura, Stardust trail and None.
The actual EXE was checked for selection, live configuration writes and
persistence after a process restart. The preview test covers aura following,
world-space trail positions and removing the effect. All 52 production jars
contain both particle-only cosmetics and the updated network whitelist.
Pure bundled aura passed a world/reload/night-pixel check on Fabric 1.21.1;
pure bundled trail passed a world/reload/walking-pixel check on Fabric 26.2.
The broader 0.5 engine matrix below is separate coverage.

## Particle extension in 0.5

All 52 release targets compile with the particle engine. Native particle-only
aura world/reload checks passed on 12 Fabric/Legacy targets: 1.8.9, 1.12.2,
1.16.5, 1.17, 1.20.1, 1.21.1, 1.21.4, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.2.
World-space trail checks passed on 1.8.9, 1.21.1 and 26.2. The world extension
also has a unit test for moving/turning the wearer at large world coordinates.

Forge 1.8.9/1.16.5/1.17.1/1.20.1/1.21.1 and NeoForge 1.21.4/1.21.9/26.2 passed
world/render/reload tests with positive particle-quad counts and the existing
strict emissive checks. Two actual clients plus isolated PostgreSQL passed on
Forge 1.8.9 and NeoForge 26.2, including remote Wisp particles and an empty local
wardrobe. The new feature's runtime coverage is separate from the older full
base-renderer matrix below.

The glyph check exposed a missing compatibility module on Fabric 1.21.9/1.21.10.
Both resource-loader API generations are now included where the official
Fabric API release contains both. The launcher's minimum Fabric Loader follows
those nested modules' real requirements. Modern font checks passed on the
affected versions and on 1.21.11/26.1/26.2. Bundling checks the dependency floor.

See `PARTICLES.md` for authoring, supported components and visibility limits.

## Existing renderer boundaries

`versions.json` lists exact build targets. Each jar declares only its own Minecraft release and is compiled against that release. A patch number is not automatically considered compatible.

| Rendering adapter | Build targets | Difference |
| --- | --- | --- |
| `opengl` | 1.8.9, 1.12.2 | Legacy Fabric, fixed-function OpenGL, restored GL state and a separate full-bright pass |
| `matrix116` | 1.16.5 | Java 8, matrix/vertex buffers and fixed-function render state |
| `legacy` | 1.17, 1.17.1, 1.18.2, 1.19.2 | Older entity accessors and Mojang matrix classes |
| `buffer` | 1.20.1, 1.20.4, 1.20.6 | JOML vertex buffers; 1.20.6 changes normal submission independently |
| `direct` | 1.21, 1.21.1 | New vertex consumer API, live-player render layers |
| `state` | 1.21.4, 1.21.5, 1.21.8 | Cosmetics are captured into each player's render state |
| `queue` | 1.21.9, 1.21.10 | Avatar render states and queued custom geometry |
| `avatar` | 1.21.11, 26.1, 26.2, 26.3, 26.4 | Moved model/render-type classes; Identifier replaces ResourceLocation. 26.3 moves pipelines to `com.mojang.renderpearl`; 26.4 builds the glow pass from an entity pipeline variant and registers textures through `TextureResources` |

The 26.x targets use the unobfuscated Loom plugin (1.20.1 with Gradle 9.9 for 26.3/26.4) and do not remap their jars. Their Java 25 bytecode is deliberately separate from Java 17 and 21 builds.

## Rendering ownership

Each render state holds its own `CosmeticFrame`, including copies of the animation's bone arrays. A queued draw captures a private player pose and the extracted frame. It never resolves an entity by ID, retains a live player or reads an animator after the command is submitted. Mannequins, invisible players and spectators receive an empty frame. The 64-block distance limit is retained.

Vertex callbacks guard their own exceptions because queued callbacks execute after the layer's `submit()` call has returned. Mixins are required within a compatible jar, so a broken injection fails validation rather than silently shipping a mod that draws nothing.

## Emissive textures

`emissive.png` is an RGBA overlay in the same UV layout as the base texture. Glowing pixels contain their intended full colour; other pixels are transparent. The overlay ignores the world's light level and hurt overlay. It does not emit block light or add bloom.

The previous sample generator multiplied emissive RGB by 0.35 and rendered it with the additive mob-eyes layer. Samples now preserve full RGB. Versions 1.17 through 1.21.4 use the unlit eyes shader with alpha blending, no culling and no depth writes. Minecraft's built-in translucent-emissive shader still applies directional lighting and the hurt overlay, so it is deliberately not used. Versions 1.21.5 and newer have a dedicated alpha-blended pipeline with `EMISSIVE`, `NO_OVERLAY` and `NO_CARDINAL_LIGHTING`, including queued geometry. Its access widener uses intermediary names in release jars and official names for unobfuscated 26.x. Base textures and model/animation files are unchanged.

Queued emissive geometry is submitted in a later ordering group than opaque geometry. Without that boundary, grouping by render type can let a base texture overwrite another cosmetic's glow. `tools/check_emissive.py` checks bright cyan/gold pixels on all three glowing cosmetics in the smoke driver's nighttime screenshot, and rejects that regression even when the geometry-count smoke test passes. Its per-cosmetic brightness-area thresholds also reject directional shading (about 250 bright crown pixels instead of the unlit reference of about 680 at 854 by 480).

## Launcher integration

- The bundled registry is generated from verified release jars, with a SHA-256 manifest.
- Fabric requires the minimum loader declared by its exact artifact.
- Quilt uses its own version check (at least 0.29.2) and `loader.addMods`. Quilt 26.x and the Legacy Fabric 1.8.9/1.12.2 targets are not enabled.
- Vanilla uses the artifact's pinned Fabric Loader only while cosmetics are equipped. The saved instance is not rewritten.
- Unsupported games and loaders keep their normal launch path. Existing JVM mod paths are preserved and the same cosmetic path is not added twice.
- The mod remains client-only and does not add a networking or server dependency.

## Loader ports

The shared engine and runtime use Java 8-compatible code. Minecraft 1.8.9 and
1.12.2 use Legacy Fabric and LWJGL 2; 1.16.5 runs on Java 8 and 1.17/1.17.1 on
Java 16. The exact Forge and NeoForge pins live in their own version matrices.
The launcher enables 20 Fabric/Legacy Fabric, 19 Forge and 13 NeoForge jars.
Forge has no Minecraft 1.17 release; 1.17.1 is included instead.

## Adding a release

1. Add an exact target to `versions.json`, including its Java, loader and renderer generation.
2. Add `fabric-<version>/build.gradle` and the small `Platform`/`RenderApi` bridge. Reuse an adapter only after compiling against the new version.
3. Add its development `TestPlatform` world/screenshot bridge when needed.
4. Build, run the production rendering smoke test and inspect screenshots. Keep compile-only and in-game validation distinct.
5. Rebuild without `-Pselftest`, then run `tools/bundle.py --launcher <checkout>` and the launcher's cosmetics tests.

Primary API references: [Fabric 1.21.9 rendering changes](https://fabricmc.net/2025/09/23/1219.html), [Fabric 1.21.11 and the unobfuscated transition](https://fabricmc.net/2025/12/05/12111.html), [Quilt system properties](https://github.com/QuiltMC/quilt-loader/wiki/System-Properties).

## Validation checkpoint

All 52 release artifacts pass packaging, exact-game metadata, Java bytecode,
access widening/transformer and development-code exclusion checks. The core
engine has 9 passing tests. The final launcher check has 132 passing unit tests and 11 tests ignored by
default; the real-game checks were explicitly executed separately.

"World" below means a production renderer in an actual disposable game world,
nine screenshots, rendered-geometry proof and live unequip/re-equip. Night
captures pass the strict full-colour emission check. "Build" does not claim
an in-game Fabric test. Vanilla's transient loader selection is unit tested;
a complete launch through the desktop UI was not performed.

| Minecraft | Fabric/Legacy Fabric | Quilt 0.29.2 | Forge | NeoForge |
| --- | --- | --- | --- | --- |
| 1.8.9 | World | Unavailable | World | Unavailable |
| 1.12.2 | World | Unavailable | World | Unavailable |
| 1.16.5 | World | World | World | Unavailable |
| 1.17 | World | World | Unavailable | Unavailable |
| 1.17.1 | World | World | World | Unavailable |
| 1.18.2 | Build | Not tested | World | Unavailable |
| 1.19.2 | Build | Not tested | World | Unavailable |
| 1.20.1 | World | Not tested | World | World |
| 1.20.4 | Build | Not tested | World | World |
| 1.20.6 | Build | Not tested | World | World |
| 1.21 | Build | Not tested | World | World |
| 1.21.1 | World | World | World | World |
| 1.21.4 | World | Not tested | World | World |
| 1.21.5 | Build | Not tested | World | World |
| 1.21.8 | World | Not tested | World | World |
| 1.21.9 | Build | Not tested | World | World |
| 1.21.10 | World | Not tested | World | World |
| 1.21.11 | World | Not tested | World | World |
| 26.1 | Build | Unavailable | World | World |
| 26.2 | World | Unavailable | World | World |
| 26.3 | World | Unavailable | World | World |
| 26.4 | World | Unavailable | World | World |

All 21 Forge combinations and all 15 NeoForge combinations were installed and
started through the launcher's real engine. Release class bytes match the tested
jars; the two legacy Forge entrypoints only differ by their exact-game annotation.
Artifacts were bundled only after those checks passed. The pinned NeoForge
1.21.9, initial 26.1 and 26.4 releases are beta loaders. Forge 26.4 is the first
67.0.0 release.

NeoForge 1.21.4 emits OpenGL API diagnostics on this machine with and without
Spectra Cosmetics. The separate no-mod baseline reached sound/texture
initialization and recorded 208 diagnostics in the game log (192 on stdout).
This establishes that those diagnostics do not require Spectra Cosmetics;
it does not diagnose the underlying graphics/NeoForge cause.

## Translucent models in 0.7.2

The optional geometry-description boolean `spectra_translucent` selects the
blended entity material on each renderer adapter, including legacy OpenGL.
Opaque models and outline hulls retain their original cutout behavior.
Core flag-validation tests and all 20 Fabric, 19 Forge and 13 NeoForge release
builds passed. The release bundlers verified metadata and bytecode before copying
the 52 jars into the local launcher checkout. This is compilation and artifact
validation; a new in-game screenshot matrix for translucent pets has not been run.

## Multiplayer and branding in 0.4

See `MULTIPLAYER.md` for the protocol and rollout. Microsoft/Minecraft profiles
publish a scoped UUID wardrobe; the mod reads visible players asynchronously.
The renderer is present even with an empty local outfit. The Spectra name badge
uses a render-only component or a legacy billboard without changing server data.

Two-client checks with production HTTP handlers and an isolated PostgreSQL 17
database pass for Legacy Fabric 1.8.9, Fabric 1.21.1/26.2, Forge 1.8.9/1.12.2
and NeoForge 1.21.1/1.21.4/1.21.9/26.2. The modern Fabric reruns also check that
the badge font resolves to its bitmap glyph instead of a missing-glyph box.
Each checks distinct outfits in both directions, live changes, an empty local
wardrobe, and positive name-badge draws. Native first-person captures verify the
other player's actual rendering. Scoped test sessions are seeded for those game
fixtures; Minecraft-token validation is tested separately through HTTP endpoints.

The 0.3 local-only findings below are historical: that limitation prompted the
0.4 implementation. Offline publishing and uploading private Blockbench files
remain outside this release's Microsoft/Minecraft account scope.

The service remains private by default in source. The reviewed Spectra-Web API
commit 749676d was pushed with the owner's explicit approval; the owner deployed
it and enabled its cosmetics flag. Production probes confirm public session
validation and rejection of invalid capabilities. The older base-renderer matrix above records the
0.3 checkpoint; 0.4 multiplayer tests are listed separately here.
