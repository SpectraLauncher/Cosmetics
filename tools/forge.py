"""Package the shared per-game renderer for Forge, without bundling a loader.

First run :build-tools:exportRuntime and :fabric-<game>:exportSdk, optionally
with -Pselftest. This reads that exact SDK and its mappings, not another game's.
"""
from __future__ import annotations
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / 'build' / 'forge-cache'
VERSIONS = json.loads((ROOT / 'forge-versions.json').read_text(encoding='utf-8'))


def fetch(url: str, path: Path) -> Path:
    if not path.exists():
        request = urllib.request.Request(url, headers={'User-Agent': 'Gradle/9.6.1'})
        with urllib.request.urlopen(request, timeout=90) as response:
            data = response.read()
        # All fetched artifacts here are ZIP/JAR files. Verify the archive
        # before publishing it, so interrupted downloads cannot poison a build.
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            assert archive.testzip() is None, url
        path.parent.mkdir(parents=True, exist_ok=True)
        temporary = path.with_suffix(path.suffix + '.tmp')
        temporary.write_bytes(data)
        temporary.replace(path)
    return path


def maven(coordinate: str) -> Path:
    coordinate, _, extension = coordinate.partition('@')
    extension = extension or 'jar'
    group, artifact, version, *classifier = coordinate.split(':')
    name = f'{artifact}-{version}' + (f'-{classifier[0]}' if classifier else '') + f'.{extension}'
    relative = '/'.join([group.replace('.', '/'), artifact, version, name])
    return fetch('https://maven.minecraftforge.net/' + relative, CACHE / relative)


def descriptor(value: str, classes: dict[str, str]) -> str:
    return re.sub(r'L([^;]+);', lambda m: 'L' + classes.get(m[1], m[1]) + ';', value)


def mappings(mc: str, forge: str, directory: Path, sdk: dict, java: Path) -> tuple[Path, dict, dict, dict]:
    legacy = mc in ('1.8.9', '1.12.2')
    if legacy:
        archive = maven(f'de.oceanlabs.mcp:mcp:{mc}:srg@zip')
        with zipfile.ZipFile(archive) as z:
            data = z.read(next(n for n in z.namelist() if n.endswith('joined.srg'))).decode()
    else:
        with zipfile.ZipFile(maven(f'net.minecraftforge:forge:{mc}-{forge}:userdev')) as z:
            config = json.loads(z.read('config.json'))
        with zipfile.ZipFile(maven(config['mcp'])) as z:
            data = z.read('config/joined.tsrg').decode()

    class_srg, field_srg, method_srg = {}, {}, {}
    if legacy:
        for line in data.splitlines():
            p = line.split()
            if not p: continue
            if p[0] == 'CL:': class_srg[p[1]] = p[2]
            if p[0] == 'FD:':
                owner, name = p[1].rsplit('/', 1)
                field_srg[owner, name] = p[2].rsplit('/', 1)[1]
            if p[0] == 'MD:':
                owner, name = p[1].rsplit('/', 1)
                method_srg[owner, name, p[2]] = p[3].rsplit('/', 1)[1]
    else:
        owner = None
        for line in data.splitlines():
            p = line.split()
            if not p or p[0] == 'tsrg2' or line.startswith('\t\t'): continue
            if not line.startswith('\t'):
                owner = p[0]; class_srg[owner] = p[1]
            elif len(p) >= 3 and p[1].startswith('('): method_srg[owner, p[0], p[1]] = p[2]
            elif len(p) >= 2: field_srg[owner, p[0]] = p[1]

    loom = Path(os.environ.get('GRADLE_USER_HOME', str(Path.home() / '.gradle'))) / 'caches/fabric-loom' / mc
    candidates = [p for p in loom.glob('**/mappings.tiny') if '-forge-' not in str(p)]
    trees = []
    for candidate in candidates:
        lines = candidate.read_text(encoding='utf-8').splitlines()
        namespaces = lines[0].split('\t')[3:]
        if namespaces[0] == 'official' and 'named' in namespaces: trees.append((lines, namespaces))
    if not trees: raise RuntimeError(f'No compiled SDK mappings for {mc}; export its SDK first')
    lines, namespaces = trees[0]
    named_index = namespaces.index('named')
    classes = {}
    members = []
    owner = None
    for line in lines[1:]:
        p = line.split('\t')
        if p[0] == 'c': owner = p[1]; classes[owner] = p[1 + named_index]
        elif len(p) >= 4 and p[0] == '' and p[1] in ('f', 'm'):
            members.append((owner, p[1], p[2], p[3], p[3 + named_index]))
    # Since 1.17 Forge keeps Mojang's class names and SRG member names.
    keep_class_names = tuple(map(int, mc.split('.')[:2])) >= (1, 17)
    class_names = {name: (name if keep_class_names else class_srg.get(obf, name)) for obf, name in classes.items()}
    # Mojang deliberately leaves some interface methods unobfuscated, such as
    # MultiBufferSource.getBuffer. Sparse Fabric mappings omit these identity
    # entries, while Forge still gives them SRG names. Enumerate the actual SDK
    # so those calls and fields cannot silently escape the Forge remapping.
    runtime = (ROOT / 'tools/build-tools/build/runtime.txt').read_text(encoding='utf-8')
    game = next(p for p in sdk['classpath'] if 'minecraft-merged' in p and p.endswith('.jar'))
    listing = directory / 'sdk-members.tsv'
    subprocess.run([str(java), '-cp', runtime, 'app.spectra.tools.SdkMembers', game, str(listing)], check=True)
    inverse_classes = {named: obf for obf, named in classes.items()}
    declared = {(classes[owner], kind, named, descriptor(desc, classes)): (old, desc)
                for owner, kind, desc, old, named in members}
    by_owner = {}
    for line in listing.read_text(encoding='utf-8').splitlines():
        kind, owner, name, desc = line.split('\t')
        by_owner.setdefault(owner, []).append((kind, name, desc))
    fields, methods = {}, {}
    result = ['tiny\t2\t0\tnamed\tsrg']
    for name, entries in by_owner.items():
        obf = inverse_classes.get(name, name)
        class_names.setdefault(name, name if keep_class_names else class_srg.get(obf, name))
        result.append(f'c\t{name}\t{class_names[name]}')
        for kind, named, mapped_desc in entries:
            old, desc = declared.get((name, kind, named, mapped_desc), (named, descriptor(mapped_desc, inverse_classes)))
            mapped = (field_srg.get((obf, old), named) if kind == 'f'
                      else method_srg.get((obf, old, desc), named))
            result.append(f'\t{kind}\t{mapped_desc}\t{named}\t{mapped}')
            (fields if kind == 'f' else methods)[name, named, mapped_desc] = mapped
    output = directory / 'named-srg.tiny'
    output.write_text('\n'.join(result) + '\n', encoding='utf-8')
    return output, class_names, fields, methods


def access_transformer(mc: str, classes: dict, fields: dict, methods: dict) -> str:
    source = ROOT / f'fabric-{mc}/src/main/resources/spectra_cosmetics.accesswidener'
    if not source.exists(): return ''
    lines = []
    for line in source.read_text(encoding='utf-8').splitlines()[1:]:
        p = line.split()
        if not p or p[0].startswith('#'): continue
        if p[0] != 'accessible': raise ValueError(f'Unsupported access rule: {line}')
        owner = classes.get(p[2], p[2]).replace('/', '.')
        if p[1] == 'class': lines.append(f'public {owner}')
        elif p[1] == 'field': lines.append(f'public {owner} {fields.get((p[2], p[3], p[4]), p[3])}')
        elif p[1] == 'method':
            name = methods.get((p[2], p[3], p[4]), p[3])
            lines.append(f'public {owner} {name}{descriptor(p[4], classes)}')
    return '\n'.join(lines) + '\n'


def build(mc: str, javac: Path) -> Path:
    target = next(t for t in json.loads((ROOT / 'versions.json').read_text()) if t['minecraft'] == mc)
    forge = VERSIONS[mc]
    version = re.search(r'^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text(), re.M)[1]
    legacy = bool(target.get('legacy'))
    sdk = json.loads((ROOT / f'fabric-{mc}/build/forge-sdk.json').read_text(encoding='utf-8'))
    with zipfile.ZipFile(sdk['jar']) as source:
        assert json.loads(source.read('fabric.mod.json'))['version'] == version, 'Export the current Fabric SDK before packaging Forge'
        selftest = any(name.endswith('/SelfTest.class') for name in source.namelist())
    directory = ROOT / f'forge-{mc}/build'
    directory.mkdir(parents=True, exist_ok=True)
    universal = maven(f'net.minecraftforge:forge:{mc}-{forge}:universal')
    api = [universal]
    if not legacy and mc != '1.16.5': api.append(maven(f'net.minecraftforge:javafmllanguage:{mc}-{forge}'))
    sources = sorted((ROOT / 'forge-common' / ('legacy' if legacy else 'modern')).rglob('*.java'))
    if legacy:
        original = next(path for path in sources if path.name == 'SpectraForge.java')
        generated = directory / 'generated-entry/app/spectra/cosmetics/forge/SpectraForge.java'
        generated.parent.mkdir(parents=True, exist_ok=True)
        generated.write_text(original.read_text(encoding='utf-8').replace('@VERSION@', version).replace('@MINECRAFT@', mc), encoding='utf-8')
        sources = [generated if path == original else path for path in sources]
    if target['java'] > 17:
        # Forge 1.20.6 ships Mixin 0.8.5, which predates JAVA_21. These
        # simple injection classes use Java 17 syntax/bytecode against the
        # same game's SDK; the renderer keeps the game's Java 21/25 target.
        sources += sorted((ROOT / f"adapters/{target['renderer']}/java").glob('**/mixin/*.java'))
        sources += sorted((ROOT / 'adapters/mojmap/java').glob('**/mixin/*.java'))
        sources += sorted((ROOT / f'fabric-{mc}/src/main/java').glob('**/mixin/*.java'))
    entries = directory / 'entry'
    entries.mkdir(exist_ok=True)
    subprocess.run([str(javac), '--release', str(min(target['java'], 17)), '-proc:none', '-encoding', 'UTF-8',
                    '-cp', os.pathsep.join(map(str, api + [Path(sdk['jar'])] + list(map(Path, sdk['classpath'])))),
                    '-d', str(entries), *map(str, sources)], check=True)
    raw = directory / 'named.jar'
    entry_names = {path.relative_to(entries).as_posix() for path in entries.rglob('*.class')}
    with zipfile.ZipFile(sdk['jar']) as source, zipfile.ZipFile(raw, 'w', zipfile.ZIP_DEFLATED) as jar:
        for name in source.namelist():
            if name in entry_names: continue
            if name.startswith('META-INF/') or name == 'fabric.mod.json' or name.endswith('.accesswidener'): continue
            if legacy and ('/mixin/' in name or name.endswith('.mixins.json')): continue
            data = source.read(name)
            if name.endswith('.mixins.json'):
                config = json.loads(data)
                config['minVersion'] = '0.8.4'
                config['compatibilityLevel'] = f"JAVA_{min(target['java'], 17)}"
                data = json.dumps(config, indent=2).encode()
            jar.writestr(name, data)
        for path in entries.rglob('*.class'): jar.write(path, path.relative_to(entries).as_posix())
        manifest = 'Manifest-Version: 1.0\n'
        if not legacy: manifest += 'MixinConfigs: spectra_cosmetics.mixins.json\n'
        jar.writestr('META-INF/MANIFEST.MF', manifest + '\n')
        # Forge's MDK declares the data-pack format for a mod jar. Reuse the
        # exact schema shipped by this pinned Forge release; combining resource
        # and data ranges conflicts with the transitional 1.21.9 codecs.
        with zipfile.ZipFile(universal) as forge_jar:
            if 'pack.mcmeta' in forge_jar.namelist():
                pack = json.loads(forge_jar.read('pack.mcmeta'))['pack']
            else: pack = {'pack_format': 1 if mc == '1.8.9' else 3}
        pack['description'] = 'Spectra Cosmetics resources'
        jar.writestr('pack.mcmeta', json.dumps({'pack': pack}))
        if legacy:
            jar.writestr('mcmod.info', json.dumps([dict(modid='spectra_cosmetics', name='Spectra Cosmetics',
                version=version, mcversion=mc, clientSideOnly=True, description='Client cosmetics for Spectra Launcher.')]))
        else:
            major = forge.split('.')[0]
            jar.writestr('META-INF/mods.toml', f'''modLoader="javafml"
loaderVersion="[{major},)"
license="AGPL-3.0-only"
clientSideOnly=true
[[mods]]
modId="spectra_cosmetics"
version="{version}"
displayName="Spectra Cosmetics"
displayTest="IGNORE_ALL_VERSION"
description=''' + "'''Client cosmetics for Spectra Launcher.'''" + f'''
[[dependencies.spectra_cosmetics]]
modId="minecraft"
mandatory=true
versionRange="[{mc}]"
ordering="NONE"
side="CLIENT"
''')

    # Current Forge releases for 1.20.6+ use Mojang names at runtime, even
    # while the upstream game distribution was still obfuscated. Older Forge
    # targets need SRG. This is separate from Mojang's 26.x distribution change.
    if int(forge.split('.')[0]) >= 50:
        mapping = directory / 'named-srg.tiny'
        mapping.write_text('tiny\t2\t0\tnamed\tsrg\n', encoding='utf-8')
        classes, fields, methods = {}, {}, {}
    else: mapping, classes, fields, methods = mappings(mc, forge, directory, sdk, javac.with_name('java' + javac.suffix))
    access = access_transformer(mc, classes, fields, methods)
    if access:
        with zipfile.ZipFile(raw, 'a', zipfile.ZIP_DEFLATED) as jar:
            jar.writestr('META-INF/accesstransformer.cfg', access)
    output = directory / ('test-libs' if selftest else 'libs') / f'spectra-cosmetics-forge-{mc}-{version}.jar'
    output.parent.mkdir(exist_ok=True)
    runtime = (ROOT / 'tools/build-tools/build/runtime.txt').read_text(encoding='utf-8')
    java = javac.with_name('java' + javac.suffix)
    if output.exists(): output.unlink()
    # A classpath is essential here: inherited Minecraft members must resolve
    # against the same game version before their runtime names are substituted.
    subprocess.run([str(java), '-cp', runtime, 'app.spectra.tools.ForgeRemap', str(mapping), str(raw), str(output), *sdk['classpath']], check=True)
    digest = hashlib.sha256(output.read_bytes()).hexdigest()
    (directory / ('selftest-artifact.json' if selftest else 'artifact.json')).write_text(json.dumps(dict(minecraft=mc, forge=forge, java=target['java'],
        sha256=digest, file=output.name, directory=output.parent.name), indent=2) + '\n', encoding='utf-8')
    print(f'PACKAGED {mc} Forge {forge}: {output.name} ({digest[:12]})', flush=True)
    return output


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--minecraft', required=True, help='Comma separated exact versions')
    parser.add_argument('--javac', type=Path, default=Path(shutil.which('javac') or 'javac'))
    args = parser.parse_args()
    for game in args.minecraft.split(','): build(game, args.javac)
