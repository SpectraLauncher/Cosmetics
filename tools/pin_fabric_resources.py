"""Refresh exact resource-loader modules from Fabric's official Maven POMs.

Run deliberately when updating the supported Minecraft matrix. Normal builds
use the checked-in pins, not Maven's latest version metadata.
"""
import json
import io
import re
from pathlib import Path
import urllib.request
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
BASE = 'https://maven.fabricmc.net/net/fabricmc/fabric-api/'
NS = {'m': 'http://maven.apache.org/POM/4.0.0'}


def dependencies(artifact, version):
    url = f'{BASE}{artifact}/{version}/{artifact}-{version}.pom'
    pom = ET.fromstring(urllib.request.urlopen(url, timeout=30).read())
    return {d.find('m:artifactId', NS).text: d.find('m:version', NS).text
            for d in pom.findall('.//m:dependency', NS)
            if d.find('m:groupId', NS).text == 'net.fabricmc.fabric-api'}


def main():
    metadata = ET.fromstring(urllib.request.urlopen(BASE + 'fabric-api/maven-metadata.xml', timeout=30).read())
    versions = [node.text for node in metadata.findall('.//version')]
    pins = {}
    targets = json.loads((ROOT / 'versions.json').read_text(encoding='utf-8'))
    for target in targets:
        if target.get('legacy'): continue
        mc = target['minecraft']
        suffix = {'1.16.5': '1.16', '1.17.1': '1.17'}.get(mc, mc)
        version = [v for v in versions if v.endswith('+' + suffix)][-1]
        modules = dependencies('fabric-api', version)
        # Transitional releases keep automatic mod-asset registration in v0;
        # v1 alone supplies the new API but leaves ordinary assets invisible.
        loaders = [key for key in ('fabric-resource-loader-v0', 'fabric-resource-loader-v1') if key in modules]
        pending, selected = [(key, modules[key]) for key in loaders], {}
        while pending:
            artifact, pinned = pending.pop()
            if artifact in selected:
                assert selected[artifact] == pinned
                continue
            selected[artifact] = pinned
            pending.extend(dependencies(artifact, pinned).items())
        minimum = tuple(map(int, target['minimumLoader'].split('.')))
        for artifact, pinned in selected.items():
            url = f'{BASE}{artifact}/{pinned}/{artifact}-{pinned}.jar'
            with ZipFile(io.BytesIO(urllib.request.urlopen(url, timeout=30).read())) as jar:
                metadata = json.loads(jar.read('fabric.mod.json'))
            requirement = metadata.get('depends', {}).get('fabricloader', '*')
            if requirement != '*':
                match = re.fullmatch(r'>=([0-9]+\.[0-9]+\.[0-9]+)', requirement)
                if not match: raise ValueError(f'Inspect Fabric Loader requirement: {requirement}')
                minimum = max(minimum, tuple(map(int, match[1].split('.'))))
        target['minimumLoader'] = '.'.join(map(str, minimum))
        pins[mc] = {'fabricApi': version, 'modules': [f'net.fabricmc.fabric-api:{a}:{v}' for a, v in sorted(selected.items())]}
    (ROOT / 'fabric-resource-versions.json').write_text(json.dumps(pins, indent=2) + '\n', encoding='utf-8')
    (ROOT / 'versions.json').write_text(json.dumps(targets, indent=2) + '\n', encoding='utf-8')
    print(f'Pinned resource integration for {len(pins)} targets')


if __name__ == '__main__':
    main()
