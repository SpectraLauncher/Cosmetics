# Spectra Cosmetics (client beta)

Draws Bedrock models from Blockbench on players, with animations.

Version 0.4 adds shared bundled outfits by Minecraft UUID and a Spectra icon before player names. It uses a scoped game session with the Spectra cosmetics API; see `docs/MULTIPLAYER.md` for account requirements and backend rollout.

Version 0.5 adds Snowstorm/Bedrock particle emitters, including player-bound auras
and trails left in world space. Editable
examples and a Polish authoring guide are in `template/particles/`,
`template/particles-trail/` and `docs/PARTICLES.md`.

Version 0.5.1 exposes **Stardust aura** and **Stardust trail** as independent
wardrobe choices in the **Particles** slot, including animated launcher previews.

Version 0.5.2 removes the old implicit trail from Wisp. The companion and the
particle slot are independent; choosing None leaves Wisp equipped without particles.

Version 0.6.0 draws the look chosen in the Spectra website wardrobe: colors,
styles that hide bones or the glow, an outline and the companion's side. They
arrive with each outfit, for the local player and for other players; see
`docs/MULTIPLAYER.md`. Older clients ignore them and draw the authored look.

- `core` knows nothing about Minecraft: model and animation files, Molang, posing. Java 8, unit tested against the oldest Gson API used by the games.
- `fabric-common` shares loading, configuration, textures, player tracking and bundled cosmetics. A separate Fabric API installation is not needed: the exact resource-loader modules are nested in modern Fabric jars, so fonts also load with a bare Fabric Loader.
- `adapters` contains the rendering integrations: legacy vertex buffers, modern buffers, entity render states and deferred geometry submission.
- `fabric-<version>` contains the small API bridges for each exact Minecraft release. `versions.json` is the build matrix; unsupported releases are never inferred from a version range.

Build targets: **1.8.9, 1.12.2, 1.16.5, 1.17, 1.17.1, 1.18.2, 1.19.2, 1.20.1, 1.20.4, 1.20.6, 1.21, 1.21.1, 1.21.4, 1.21.5, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.2, 26.3, 26.4**.

The launcher selects the matching client jar. Fabric uses `-Dfabric.addMods`, Quilt uses `-Dloader.addMods`. For supported Vanilla targets, the renderer selects Fabric for that launch, including an empty local wardrobe so other players remain visible; the saved instance stays Vanilla. The Fabric/Quilt jars stay outside the instance's `mods` folder. 1.8.9 and 1.12.2 use Legacy Fabric (including its intermediary mappings and LWJGL 2 native libraries). Quilt is enabled for the official Fabric 1.x targets with Loader 0.29.2 or newer; 26.x currently uses Fabric only.

**Forge is verified on all 21 available targets** in `forge-versions.json` (Minecraft 1.17 has no Forge release; 1.17.1 is included). Its launcher-owned jar goes into `mods` and is excluded from exports, sharing and sync. See `docs/FORGE.md` for the build and ownership rules. NeoForge is verified on all 15 pinned targets from 1.20.1 to 26.4; see `docs/NEOFORGE.md`. See `docs/COMPATIBILITY.md` for validation results.

## Try it

```
gradlew :fabric-1.21.1:runClient              # development game
gradlew :fabric-1.21.1:prodClient             # the built jar in an ordinary game
gradlew :fabric-1.21.1:prodClient -Pselftest  # same, takes screenshots into fabric-1.21.1/run/screenshots and quits
gradlew build                              # all release jars in build/distributions
gradlew -Pminecraft=1.20.1,26.2 build       # only selected targets
python tools/bundle.py --launcher "../Mako Launcher"
```

Building requires Gradle to run on Java 25 (`JAVA_HOME`), because the Loom release for 26.3/26.4 needs it, plus installed JDK 8, 16, 17, 21 and 25 toolchains. Gradle can also find portable JDK 8/16 installs via the SPECTRA_JDK8 and SPECTRA_JDK16 environment variables. Game jars use Java 8 through 1.16.5, Java 16 for 1.17/1.17.1, Java 17 through 1.20.4, Java 21 through 1.21.11, and Java 25 for 26.x.

In an existing Fabric instance add a Java argument: `-Dfabric.addMods=<path to the matching jar>`. For Quilt use `-Dloader.addMods=<path to the matching jar>` instead. `tools/bundle.py` validates every release jar, copies it into the launcher, and generates its embedded version registry and SHA-256 manifest. Run a normal build without `-Pselftest` before bundling.

To run the rendering smoke test against a production jar:

```
gradlew -Pminecraft=1.21.10 :fabric-1.21.10:prodClient -Pselftest
```

It creates a disposable flat world inside the target module's `run` folder, exercises animations, saves nine screenshots, checks that cosmetic vertices were rendered and exits. The final log contains `SPECTRA_SELFTEST_PASS`. Test classes are compiled only with `-Pselftest` and cannot be bundled by `tools/bundle.py`. The world-creation driver covers the new legacy targets and 1.20.1+; all drivers also verify live unequip/re-equip. A run-specific proof file supplements the console marker, and `tools/check_emissive.py` verifies full-colour glowing faces in the nighttime capture.

## Wearing things

`config/spectra-cosmetics.json`, read again while the game runs:

```json
{ "wear": ["crystal_crown", "moth_wings", "fox_tail", "wisp"], "everyone": false }
```

An optional `looks` object tries a look without the website, and wins over it:

```json
"looks": {
  "moth_wings": { "colors": [{ "layer": "base", "from": "#8868a1", "to": "#2f9e5a" }], "outline": "#ffffff" },
  "crystal_crown": { "hide": ["gem", "ring"] },
  "wisp": { "mirror": true }
}
```

`tints` colors the `color_<n>` channels in order. `colors` move the `base` texture, the `glow` (emissive mask and the pixels under it) or the `particles` from an authored average to another color. `hide` removes bones with their children, `"glow": false` drops the emissive layer, `outline` draws grown, inside-out cubes in that color with back faces culled, and `mirror` moves free-hanging bones to the other side. A malformed look is ignored.

A folder `config/spectra-cosmetics/<id>/` replaces or adds a cosmetic and reloads when a file in it is saved:

| File | |
|---|---|
| `*.geo.json` or `geometry.json` | Bedrock geometry. At most 400 cubes. |
| the `.png`, or `texture.png` | At most 256 x 256. |
| `*.animation.json` or `animations.json` | Optional. |
| `triggers.json` | Optional, see below. |
| `emissive.png` | Optional. Unlit RGBA overlay: use the intended full colour on glowing areas and transparent pixels elsewhere. |
| `channels.json` | Optional. `[{ "label": "Petals", "default": "#f7a8c4" }]`: faces in bones named `color_<n>` (or inside one) multiply their white/grey texels by channel n's colour. Give each channel its own texture area. |

A bone named `head`, `body`, `right_arm`, `left_arm`, `right_leg` or `left_leg` follows that part. Any other top bone stays beside the player. Bones starting with `ref_` are left out.

From **0.7.2**, set `"spectra_translucent": true` in the geometry description for
models with partially transparent PNG texels, such as slime shells. This selects
alpha blending instead of the default cutout material. Keep opaque inner pieces
before their outer shell in the bone list; disable inverted-hull outlines for
these layered models. Ordinary cutout models need no changes.

`template/` is an empty cosmetic with a player to model around. Open `my_cosmetic.geo.json` in Blockbench.

## Animations

Name an animation `idle`, `jump`, `land`, `swing`, `sneak` or `hurt` and it plays then (`animation.hat.jump` counts too). For anything else add `triggers.json`:

```json
[
  { "on": "idle", "animation": "idle" },
  { "on": "jump", "animation": "hop", "priority": 5 },
  { "on": "tick", "animation": "spin", "priority": 2, "chance": 0.006 }
]
```

`tick` is 20 times a second. The highest priority plays, changes ease over 0.15 s, and chance comes from the player and the world clock, so everyone sees the same roll without any network traffic.

Molang: arithmetic, conditions, `math.*` (degrees), `query.anim_time`, `query.life_time`, `query.modified_move_speed`, `query.modified_distance_moved`.

Not supported: texture meshes, locators, particle and sound keyframes, variables.

## Not here yet

Skin masks, armour and clipping rules, slim-arm models, first-person arms, left/right variants, capes, emotes, particle collisions/events/sounds, downloading custom models/textures. The bounded particle format is documented in `docs/PARTICLES.md`. Bundled outfit IDs and the name badge are synchronized through the API described in `docs/MULTIPLAYER.md`.

`tools/samples.py` draws the four sample cosmetics.

## Releases

GitHub Actions (`.github/workflows/build.yml`) tests and builds every mod on each push. To release, set `mod_version` in `gradle.properties`, commit, and push a matching tag such as `v0.7.3`. The release holds one ZIP to unpack into the launcher's `src-tauri/resources/cosmetics`. To check that a ZIP was built there:

```
gh attestation verify spectra-cosmetics-v0.7.3.zip --repo SpectraLauncher/Cosmetics
```

## License

Spectra Cosmetics is licensed under the [GNU Affero General Public License v3.0](LICENCE) (AGPL-3.0-only). The Fabric API modules nested in the Fabric jars keep their own Apache-2.0 license, see `docs/THIRD_PARTY.md`.
