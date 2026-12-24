"""Check a real built CustomMusic JAR (Python 3.11+; no network)."""
import argparse
from pathlib import Path
import re
import tomllib
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]


def check(version, directory):
    if not re.fullmatch(r'[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9]+(?:\.[A-Za-z0-9]+)*)?', version):
        raise ValueError(f'Unexpected mod version: {version!r}')
    jar = directory / f'custommusic-1.21.1-{version}.jar'
    with ZipFile(jar) as archive:
        path = 'META-INF/neoforge.mods.toml'
        if archive.namelist().count(path) != 1:
            raise ValueError('Expected exactly one top-level NeoForge mod descriptor')
        with archive.open(path) as stream:
            mods = tomllib.load(stream)['mods']
    versions = [entry['version'] for entry in mods if entry['modId'] == 'custommusic']
    if versions != [version]:
        raise ValueError(f'Expected custommusic version {version}, found {versions}')
    print(f'OK: {jar.name} contains custommusic {version}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--dir', type=Path, default=ROOT / 'build' / 'libs')
    parser.add_argument('--version', help='effective -PmodVersion override, if used')
    args = parser.parse_args()
    if args.version is None:
        versions = re.findall(r'^modVersion=(\S+)\s*$', (ROOT / 'gradle.properties').read_text(), re.M)
        if len(versions) != 1:
            parser.error('expected one modVersion entry in gradle.properties')
        args.version = versions[0]
    check(args.version, args.dir)
