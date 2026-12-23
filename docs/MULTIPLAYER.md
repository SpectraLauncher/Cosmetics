# Shared outfits and the Spectra name badge

Version 0.4 synchronizes the four bundled wardrobe items by Minecraft UUID.
Version 0.5.1 adds `stardust_aura` and `stardust_trail` as independent particle
choices; observers need 0.5.1 and the API catalog from commit `2e5d552`.
Publishing requires a valid Microsoft/Minecraft session. Observers use the
Spectra client mod and a cosmetics session; an ordinary Minecraft server needs
no Spectra plugin or mod.

Remote lookup uses the UUID supplied by the Minecraft server. Servers that
replace Microsoft profile UUIDs with offline/name-derived UUIDs do not match
these authenticated profiles. Offline-account and UUID-alias support is outside
this release's Microsoft/Minecraft account scope.

The launcher includes the matching renderer even when its own wardrobe is empty.
Supported Vanilla targets therefore use the transient Fabric Loader. The saved
instance loader is not rewritten. Unsupported combinations retain their normal
loader selection.

## Connection

After installing the game, the launcher sends its Minecraft access token and
the selected bundled IDs to `POST /api/cosmetics/session` on its Spectra origin.
The service verifies the token against Minecraft's profile endpoint. Its UUID
is authoritative; a submitted UUID or nickname cannot choose another profile.
The launcher checks the returned UUID against the account it is launching.

The response contains a separate, 24-hour cosmetics capability. Only that
limited token and the cosmetics endpoint go into the game's personal
`config/spectra-cosmetics.json`. Minecraft and Spectra account tokens never go
to the mod. On an account switch the old cosmetics connection is removed
before creating a new one. The config is excluded from pack export, sharing
and cloud synchronization.

`POST /api/cosmetics/state`, authenticated by that capability, updates only its
own UUID and reads at most 128 requested player UUIDs. The service stores token
hashes and marks presence active for 90 seconds.
The Java 8-compatible client polls asynchronously every five seconds, refreshes
after local edits, limits responses to 256 KiB, and expires cached outfits after
at most 30 seconds. Network failures preserve local rendering and use a bounded
retry delay. UUID lists contain players currently present in the client world;
no server address, position, chat or model files are transmitted.

Each remote entity gets its own selected item list and animators. Remote
textures come from the bundled catalog in a separate namespace, so an
observer's local Blockbench override cannot replace somebody else's shared
appearance. Local custom files remain local; this version does not upload
models or textures. `everyone=true` remains a modelling option that repeats
the local outfit.

## Looks

Version 0.6.0 reads `looks` from the state response: one object for the local
player and one in each player row, keyed by worn cosmetic id. The service builds
them from the website wardrobe of the Spectra account that created the newest
live session for that Minecraft profile; the launcher sends its Spectra account
token with the session request. Looks are render instructions (`colors`, `hide`,
`glow`, `outline`, `mirror`), so the mod needs no per-cosmetic declaration.
Each distinct look gets its own textures in a bounded cache, released between
frames. Parsing is strict; a malformed look keeps the authored look. Protocol 1
is unchanged and earlier clients ignore the field.

## Protocol 2: published decorations

Version 0.7.0 sends `"protocol": 2`. The answer adds the local player's website
wardrobe (`wear`) and, for every cosmetic it names, the SHA-512 of the published
bundle it is drawn from (`models`). A profile linked to a Spectra account wears
that account's website wardrobe, filtered to published decorations; what the
game reports never changes the wardrobe, so a game started with an old local
outfit cannot overwrite the website. An unlinked profile wears what it reports,
limited to the bundled six. Protocol 1 games only ever hear of the bundled six,
and looks without the protocol 2 options.

Bundles are fetched with the same scoped capability from
`/api/cosmetics/models/<sha512>` (published only) and custom cape pictures from
`/api/cosmetics/capes/<sha512>` (only while a live session wears them). Nothing
else can be requested: the path is built from a validated hash, redirects are
not followed and responses are size-limited (2.5 MB bundles, 4 MB capes).
`ModelStore` keeps them in `<game>/spectra-cosmetics-cache/<sha512>.*`, uses a
file only when its bytes hash to its name, removes a tampered copy, writes by
moving a finished temporary file into place, and never blocks a frame: a
cosmetic waits for its bundle (or shows the bundled copy) and is applied when
it arrives. Bundles are read as JSON and PNG only; unknown file names are
ignored and nothing is executed. Cape decorations become a 10×16×1 box for the
22×17, 64×32 and 46×22 layouts at any whole scale. The cape is static (no sway)
and drawn over the vanilla cape layer rather than replacing it.

Looks gain `height` (pixels, at most 4 either way) and `cape` (a preset id or
`upload:<sha512>`). The launcher writes the last wardrobe it read, the bundle
hashes and looks into `spectra-cosmetics.json` so an offline game still wears
it; online the service's answer wins.

## Badge

The badge uses Spectra's existing 32-pixel launcher icon. Modern versions add
a namespaced bitmap-font component before the normal name, preserving the
original component's team/rank formatting. Direct renderers distinguish the
main label from scoreboard labels. State and queued renderers decorate
`getNameTag` before the text is captured or submitted.

Fabric Loader alone does not register mod asset packs. The modern Fabric jars
therefore nest Fabric's resource-loader module and its required dependencies,
pinned per game in `fabric-resource-versions.json`. No separate Fabric API
installation or user-selected resource pack is required. Forge/NeoForge use
their native asset registration. World tests check the font's measured glyph
advance as well as draw counts, so the missing-glyph box cannot pass as a logo.

Minecraft 1.8.9/1.12.2 use an OpenGL billboard beside the existing label. Fabric
hooks the label method; Forge uses its native name-render event and visibility
predicate. GL state is restored after the draw. Legacy Forge layer registration
checks the successful return value because 1.8.9 also has a removal method with
the same parameter signature.

The badge is render-only. It does not change the account name, server packets,
chat messages or scoreboards. A remote badge requires current service presence,
including when that player wears no decorative items.

## Backend rollout

The API is implemented in the sibling Spectra-Web checkout. Its single
`NUXT_COSMETICS_PUBLIC` flag defaults to false. Closed-beta sessions require a
current, unbanned administrator; revocation is checked on every update. Opening
the cosmetics flag allows Minecraft-authenticated sessions without requiring
a separate Spectra account. This is separate from the catalog publication flag.

Source changes alone do not publish the service. Until the API is deployed,
the launcher falls back to local outfits. No git push or deployment is part
of local validation.

## Reproducible checks

`core:WardrobeClientTest` checks asynchronous I/O, UUID selection, id
validation, expiry, protocol 2 and transport restrictions. `core:ModelStoreTest`
checks hash integrity, tampered caches, size limits, malformed bundles, path
traversal and cape layouts. Spectra-Web's `cosmetics.test.ts` checks
session identity, private access, revocation, validation and real HTTP routes.

The opt-in `test/integration/cosmetics-game.test.ts` starts an isolated
PostgreSQL 17 container with the production schema and H3 endpoint. It launches
two disposable clients through the launcher engine and checks both directions
in three phases: distinct outfits, live changes, and an empty local wardrobe
that still renders the other player. Fresh nonce proofs and native screenshots
include the name badge. Minecraft-token verification is tested separately with
a controlled profile response; game fixtures use scoped test sessions rather
than real account credentials.

Set `SPECTRA_GAME_TESTS=true`, `SPECTRA_GAME_TEST_ROOT`,
`SPECTRA_GAME_CACHE_ROOT`, and optionally `SPECTRA_WARDROBE_MC` and
`SPECTRA_WARDROBE_LOADER`. Prepare that target's self-test jar first. The cache
root must contain the selected game's assets/libraries and provisioned runtimes.
The test prepares both installations before starting either client to avoid
Windows locks on shared installer outputs. Its PostgreSQL container is removed
after the run; game evidence remains in the selected test root.
