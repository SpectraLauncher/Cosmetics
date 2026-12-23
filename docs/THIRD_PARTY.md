# Bundled resource integration

Modern Fabric client jars include the matching Fabric Resource Loader and the
dependencies declared in its official Maven POM. These are parts of Fabric API,
published by FabricMC under Apache-2.0. Their original nested jars, metadata and
license notices are preserved. A separate Fabric API installation is optional.

The exact artifacts are pinned per Minecraft release in
`fabric-resource-versions.json`. `tools/pin_fabric_resources.py` deliberately
refreshes those pins from `https://maven.fabricmc.net/`; ordinary builds use
only the recorded coordinates. `tools/bundle.py` validates their IDs, versions,
bytecode and presence before making launcher resources.

Upstream: https://github.com/FabricMC/fabric-api

Legacy Fabric uses a directly uploaded OpenGL badge texture and does not bundle
these modules. Forge and NeoForge register assets through their native loaders.
