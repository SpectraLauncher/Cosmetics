"""Package the shared exact-game SDK for NeoForge; no extra loader is bundled."""
from __future__ import annotations
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tomllib
import zipfile
import forge

ROOT = forge.ROOT
CACHE = ROOT / 'build/neoforge-cache'
VERSIONS = json.loads((ROOT / 'neoforge-versions.json').read_text(encoding='utf-8'))


def maven(coordinate: str) -> Path:
    coordinate, _, extension = coordinate.partition('@')
    group, artifact, version, *classifier = coordinate.split(':')
    name = f'{artifact}-{version}' + (f'-{classifier[0]}' if classifier else '') + '.' + (extension or 'jar')
    relative = '/'.join([group.replace('.', '/'), artifact, version, name])
    return forge.fetch('https://maven.neoforged.net/releases/' + relative, CACHE / relative)


def build(mc: str, javac: Path) -> Path:
    neo = VERSIONS[mc]
    target = next(t for t in json.loads((ROOT / 'versions.json').read_text()) if t['minecraft'] == mc)
    sdk = json.loads((ROOT / f'fabric-{mc}/build/forge-sdk.json').read_text(encoding='utf-8'))
    with zipfile.ZipFile(sdk['jar']) as jar:
        version = re.search(r'^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1]
        assert json.loads(jar.read('fabric.mod.json'))['version'] == version, 'Export the current Fabric SDK before packaging NeoForge'
        selftest = any(name.endswith('/SelfTest.class') for name in jar.namelist())
    directory = ROOT / f'neoforge-{mc}/build'
    directory.mkdir(parents=True, exist_ok=True)
    version = re.search(r'^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1]
    output = directory / ('test-libs' if selftest else 'libs') / f'spectra-cosmetics-neoforge-{mc}-{version}.jar'
    output.parent.mkdir(exist_ok=True)

    if mc == '1.20.1':
        # This first NeoForge release still uses Forge's packages and SRG.
        # Build the already validated shared Forge renderer from the same SDK.
        source = forge.build(mc, javac)
        with zipfile.ZipFile(maven(f'net.neoforged:forge:{mc}-{neo}:universal')) as upstream:
            pack = json.loads(upstream.read('pack.mcmeta'))
        pack['pack']['description'] = 'Spectra Cosmetics resources'
        with zipfile.ZipFile(source) as jar, zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as result:
            for name in jar.namelist():
                result.writestr(name, json.dumps(pack).encode() if name == 'pack.mcmeta' else jar.read(name))
    else:
        universal = maven(f'net.neoforged:neoforge:{neo}:universal')
        with zipfile.ZipFile(maven(f'net.neoforged:neoforge:{neo}:userdev')) as jar:
            config = json.loads(jar.read('config.json'))
        assert config['mcp'].split(':')[2].startswith(mc + '-'), (mc, config['mcp'])
        api = [maven(c) for c in config['libraries'] if c.startswith('net.neoforged.fancymodloader:loader:') or c.startswith('net.neoforged:mergetool:')]
        with zipfile.ZipFile(universal) as jar:
            upstream_meta = 'META-INF/mods.toml' if mc == '1.20.4' else 'META-INF/neoforge.mods.toml'
            language = tomllib.loads(jar.read(upstream_meta).decode())['loaderVersion']
            pack = json.loads(jar.read('pack.mcmeta'))
        pack['pack']['description'] = 'Spectra Cosmetics resources'

        source = directory / 'generated-entry/app/spectra/cosmetics/neoforge/SpectraNeoForge.java'
        source.parent.mkdir(parents=True, exist_ok=True)
        dist_import = '' if mc == '1.20.4' else 'import net.neoforged.api.distmarker.Dist;'
        annotation = '@Mod("spectra_cosmetics")' if mc == '1.20.4' else '@Mod(value="spectra_cosmetics", dist=Dist.CLIENT)'
        source.write_text(f'''package app.spectra.cosmetics.neoforge;
import net.neoforged.fml.common.Mod;
{dist_import}
{annotation}
public final class SpectraNeoForge {{}}
''', encoding='utf-8')
        sources = [source]
        sources += sorted((ROOT / f"adapters/{target['renderer']}/java").glob('**/mixin/*.java'))
        sources += sorted((ROOT / 'adapters/mojmap/java').glob('**/mixin/*.java'))
        sources += sorted((ROOT / f'fabric-{mc}/src/main/java').glob('**/mixin/*.java'))
        entries = directory / 'entry'
        entries.mkdir(exist_ok=True)
        subprocess.run([str(javac), '--release', '17', '-proc:none', '-encoding', 'UTF-8', '-cp',
                        os.pathsep.join(map(str, api + [Path(sdk['jar'])] + list(map(Path, sdk['classpath'])))),
                        '-d', str(entries), *map(str, sources)], check=True)
        entry_names = {p.relative_to(entries).as_posix() for p in entries.rglob('*.class')}
        with zipfile.ZipFile(sdk['jar']) as jar, zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as result:
            for name in jar.namelist():
                if name in entry_names or name.startswith('META-INF/') or name == 'fabric.mod.json' or name.endswith('.accesswidener'): continue
                data = jar.read(name)
                if name.endswith('.mixins.json'):
                    mixins = json.loads(data)
                    mixins.update(minVersion='0.8.4', compatibilityLevel='JAVA_17')
                    data = json.dumps(mixins, indent=2).encode()
                result.writestr(name, data)
            for path in entries.rglob('*.class'): result.write(path, path.relative_to(entries).as_posix())
            manifest = 'Manifest-Version: 1.0\n'
            if mc == '1.20.4': manifest += 'MixinConfigs: spectra_cosmetics.mixins.json\n'
            result.writestr('META-INF/MANIFEST.MF', manifest + '\n')
            result.writestr('pack.mcmeta', json.dumps(pack))
            dependency = 'mandatory=true' if mc == '1.20.4' else 'type="required"'
            metadata = f'''modLoader="javafml"
loaderVersion="{language}"
license="AGPL-3.0-only"
[[mods]]
modId="spectra_cosmetics"
version="{version}"
displayName="Spectra Cosmetics"
displayTest="IGNORE_ALL_VERSION"
description=''' + "'''Client cosmetics for Spectra Launcher.'''" + f'''
[[dependencies.spectra_cosmetics]]
modId="minecraft"
{dependency}
versionRange="[{mc}]"
ordering="NONE"
side="CLIENT"
'''
            if mc != '1.20.4': metadata += '\n[[mixins]]\nconfig="spectra_cosmetics.mixins.json"\n'
            access = forge.access_transformer(mc, {}, {}, {})
            if access:
                result.writestr('META-INF/accesstransformer.cfg', access)
                metadata += '\n[[accessTransformers]]\nfile="META-INF/accesstransformer.cfg"\n'
            result.writestr(upstream_meta, metadata)

    info = dict(minecraft=mc, neoforge=neo, java=target['java'], file=output.name, directory=output.parent.name,
                sha256=hashlib.sha256(output.read_bytes()).hexdigest())
    (directory / ('selftest-artifact.json' if selftest else 'artifact.json')).write_text(json.dumps(info, indent=2) + '\n', encoding='utf-8')
    print(f'PACKAGED {mc} NeoForge {neo}: {output.name}', flush=True)
    return output


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--minecraft', required=True)
    parser.add_argument('--javac', type=Path, default=Path(shutil.which('javac') or 'javac'))
    args = parser.parse_args()
    for game in args.minecraft.split(','): build(game, args.javac)
