"""Verify and copy built jars. Publish these copies without rebuilding them."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import tomllib
import zipfile

ROOT = Path(__file__).resolve().parents[1]
TARGETS = {'fabric': ['1.20.1', '1.21.1', '1.21.4', '1.21.5', '1.21.8', '1.21.10', '1.21.11',
                      '26.1.1', '26.1.2', '26.2', '26.3', '26.4'],
           'neoforge': ['1.21.1', '1.21.4', '1.21.5', '1.21.8', '1.21.10', '1.21.11', '26.2', '26.3', '26.4'],
           'forge': ['1.20.1']}
NEOFORGE = {'1.21.1': '21.1.252', '1.21.4': '21.4.161', '1.21.5': '21.5.101', '1.21.8': '21.8.57',
            '1.21.10': '21.10.64', '1.21.11': '21.11.48', '26.2': '26.2.0.88', '26.3': '26.3.0.37-beta',
            '26.4': '26.4.0.34-beta'}
FORGE = {'1.20.1': '47.1.0'}
# Other patches these jars ran on. Each loader's build.gradle declares the same ranges.
ALSO_RUNS_ON = {'fabric': {'1.21.8': ['1.21.6', '1.21.7'], '1.21.10': ['1.21.9'], '26.4': ['26.4.1']},
                'neoforge': {'26.4': ['26.4.1']}}
# Fabric targets Quilt can't load, so --quilt leaves their files alone. Quilt Loader 0.30.2 and 0.31.0-beta.6 report
# themselves as Fabric Loader 0.19.5, and Fabric API for 26.4 needs 0.20. Remove a target once a Quilt server starts
# with its jar.
NO_QUILT = ['26.4']
# Fabric targets that build a game version set in gradle.properties. A snapshot, pre-release, or release candidate
# stays out of releases unless --snapshots asks for it. Snapshots then publish as alpha, the others as beta.
GAME_VERSION_PROPERTIES = {'26.4': 'minecraft_26_4'}
# The one plugin jar runs on these servers. List a version only after docs/plugin.md's checks pass on it.
PLUGIN_GAME_VERSIONS = ['1.20.1', '1.21.1', '1.21.4', '1.21.5', '1.21.8', '1.21.10', '1.21.11', '26.1.2', '26.2', '26.3', '26.4', '26.4.1']
# CraftBukkit without Spigot lacks the chat API the plugin uses, so the bukkit loader is not listed.
PLUGIN_LOADERS = ['paper', 'spigot', 'purpur']
PLUGIN_LANGUAGES = ['en_us', 'zh_cn', 'zh_tw', 'ru_ru', 'uk_ua', 'es_mx', 'es_es', 'pt_br', 'de_de', 'fr_fr',
                    'it_it', 'ja_jp', 'ko_kr', 'pl_pl', 'tr_tr']


def fabric_game_version(mc):
    """Fabric Loader reads 26.1-snapshot-1 as 26.1-alpha.1 and 26.1-pre-1 as 26.1-pre.1."""
    return re.sub(r'-(pre|rc)-(\d+)$', r'-\1.\2', re.sub(r'-snapshot-(\d+)$', r'-alpha.\1', mc))


def preview_type(game_version):
    if '-snapshot-' in game_version:
        return 'alpha'
    return 'beta' if re.search(r'-(pre|rc)-\d+$', game_version) else None


def game_version(loader, target, properties):
    if loader == 'fabric' and target in GAME_VERSION_PROPERTIES:
        return properties[GAME_VERSION_PROPERTIES[target]]
    return target


def runs_on(loader, mc):
    """Every game version a jar declares, oldest first."""
    versions = [mc, *ALSO_RUNS_ON.get(loader, {}).get(mc, [])]
    return sorted(versions, key=lambda version: [int(part) for part in version.split('-')[0].split('.')])


def release_type(loader, mc):
    beta_loader = loader == 'neoforge' and NEOFORGE[mc].endswith('-beta')
    return preview_type(mc) or ('beta' if beta_loader else 'release')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--output', type=Path)
    parser.add_argument('--snapshots', action='store_true',
                        help='Also verify and copy snapshot, pre-release, and release candidate builds')
    args = parser.parse_args()
    properties = dict(line.split('=', 1) for line in (ROOT / 'gradle.properties').read_text().splitlines()
                      if '=' in line and not line.startswith('#'))
    version = properties['mod_version']
    output = args.output or ROOT / 'build/releases' / version
    commit = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    refuse_other_release(output, commit)
    if subprocess.check_output(['git', 'status', '--porcelain', '--untracked-files=no'], cwd=ROOT, text=True).strip():
        raise SystemExit('Commit the tested source before generating the release manifest.')
    output.mkdir(parents=True, exist_ok=True)
    files = []
    for loader, targets in TARGETS.items():
        for target in targets:
            mc = game_version(loader, target, properties)
            if preview_type(mc) and not args.snapshots:
                continue
            release_version = f'{version}+{mc}' + ('' if loader == 'fabric' else f'-{loader}')
            base = ROOT / ('versions' if loader == 'fabric' else f'{loader}/build') / target
            folder = base / ('build/libs' if loader == 'fabric' else 'libs')
            path = folder / f'familytree-{release_version}.jar'
            with zipfile.ZipFile(path) as jar:
                names = jar.namelist()
                assert 'LICENSE_familytree' in names, f'{path}: missing MIT license'
                assert 'assets/familytree/icon.png' in names, f'{path}: missing icon'
                assert not any('/demo/' in name or '/smoke/' in name for name in names), f'{path}: development classes'
                assert not example_files(names), f'{path}: example data packs'
                assert not any(name.startswith('journeymap/') for name in names), f'{path}: JourneyMap API stubs'
                assert jar.read('LICENSE_familytree') == (ROOT / 'LICENSE').read_bytes()
                game_versions = runs_on(loader, mc)
                if loader == 'fabric':
                    metadata = json.loads(jar.read('fabric.mod.json'))
                    assert metadata['version'] == release_version
                    predicate = '=' + fabric_game_version(mc) if len(game_versions) == 1 else f'>={game_versions[0]} <={game_versions[-1]}'
                    assert metadata['depends']['minecraft'] == predicate
                    dependencies = [{'project_id': 'P7dR8mSH', 'dependency_type': 'required'}]
                    minimum_loader = metadata['depends']['fabricloader']
                elif loader == 'neoforge':
                    metadata = tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())
                    assert metadata['mods'][0]['version'] == release_version
                    assert metadata['mods'][0].get('logoFile', metadata['mods'][0].get('iconFile')) == 'assets/familytree/icon.png'
                    version_range = '[' + ','.join(dict.fromkeys([game_versions[0], game_versions[-1]])) + ']'
                    assert any(item['modId'] == 'minecraft' and item['versionRange'] == version_range
                               for item in metadata['dependencies']['familytree'])
                    dependencies = []
                    minimum_loader = NEOFORGE[mc]
                else:
                    metadata = tomllib.loads(jar.read('META-INF/mods.toml').decode())
                    assert metadata['mods'][0]['version'] == release_version
                    assert metadata['mods'][0]['logoFile'] == 'assets/familytree/icon.png'
                    assert any(item['modId'] == 'minecraft' and item['versionRange'] == '[' + mc + ']'
                               for item in metadata['dependencies']['familytree'])
                    assert any(item['modId'] == 'forge' and item['versionRange'].startswith('[' + FORGE[mc] + ',')
                               for item in metadata['dependencies']['familytree'])
                    assert 'MixinConfigs: familytree.mixins.json' in jar.read('META-INF/MANIFEST.MF').decode()
                    assert json.loads(jar.read('familytree.mixins.json'))['refmap'] in names, f'{path}: missing refmap'
                    assert 'pack.mcmeta' in names, f'{path}: missing pack.mcmeta'
                    dependencies = []
                    minimum_loader = FORGE[mc]
                java = 17 if mc == '1.20.1' else 21 if mc.startswith('1.') else 25
                expected_major = java + 44
                for name in names:
                    if name.endswith('.class') and name.startswith('com/egakh/familytree/'):
                        assert int.from_bytes(jar.read(name)[6:8], 'big') == expected_major, f'{path}: wrong Java target'
            destination = output / path.name
            shutil.copyfile(path, destination)
            files.append({'filename': path.name, 'version': release_version, 'minecraft': mc,
                'game_versions': game_versions, 'loader': loader,
                'minimum_loader': minimum_loader, 'java': java, 'dependencies': dependencies,
                'release_type': release_type(loader, mc),
                'sha512': hashlib.sha512(destination.read_bytes()).hexdigest(), 'size': destination.stat().st_size})
            source = folder / f'familytree-{release_version}-sources.jar'
            shutil.copyfile(source, output / source.name)
    files.append(plugin_file(version, output))
    manifest = {'mod_version': version, 'commit': commit, 'license': 'MIT', 'files': files}
    (output / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    print(f'Verified {len(files)} release jars at {commit}. Output: {output}')


def refuse_other_release(output, commit):
    """A folder whose manifest names another commit holds jars that may already be published, so never overwrite it."""
    path = output / 'manifest.json'
    if not path.exists():
        return
    manifest = json.loads(path.read_text())
    if manifest.get('commit') != commit:
        raise SystemExit(f'{output} already holds the {manifest.get("mod_version")} release built from '
                         f'{manifest.get("commit")}, and HEAD is {commit}. Bump mod_version in gradle.properties, '
                         'or pass --output with a new folder.')


def example_files(names):
    """Jar entries that came from the optional data packs in examples/."""
    folders = {'breeding_rules'} | {path.name for path in (ROOT / 'examples').iterdir()}
    return [name for name in names if folders & set(name.split('/'))]


def plugin_file(version, output):
    """The Paper and Spigot plugin: one jar, Java 17, for every listed server version."""
    release_version = f'{version}+plugin'
    folder = ROOT / 'paper/build/libs'
    path = folder / f'familytree-{release_version}.jar'
    with zipfile.ZipFile(path) as jar:
        names = jar.namelist()
        assert jar.read('LICENSE_familytree') == (ROOT / 'LICENSE').read_bytes(), f'{path}: missing MIT license'
        assert 'assets/familytree/icon.png' in names, f'{path}: missing icon'
        assert not any('/smoke/' in name for name in names), f'{path}: development classes'
        assert not example_files(names), f'{path}: example data packs'
        metadata = dict(line.split(':', 1) for line in jar.read('plugin.yml').decode().splitlines()
                        if ':' in line and not line.startswith((' ', '#')))
        assert metadata['version'].strip().strip("'") == release_version, f'{path}: plugin.yml version'
        assert metadata['api-version'].strip().strip("'") == '1.20', f'{path}: api-version'
        main = metadata['main'].strip().replace('.', '/') + '.class'
        assert main in names, f'{path}: missing {main}'
        for code in PLUGIN_LANGUAGES:
            assert f'assets/familytree/lang/{code}.json' in names, f'{path}: missing {code}'
            assert f'familytree-plugin/lang/{code}.json' in names, f'{path}: missing plugin {code}'
        for name in names:
            if name.endswith('.class') and name.startswith('com/egakh/familytree/'):
                assert int.from_bytes(jar.read(name)[6:8], 'big') == 61, f'{path}: {name} is not Java 17'
    destination = output / path.name
    shutil.copyfile(path, destination)
    source = folder / f'familytree-{release_version}-sources.jar'
    shutil.copyfile(source, output / source.name)
    return {'filename': path.name, 'version': release_version, 'minecraft': 'plugin', 'game_versions': PLUGIN_GAME_VERSIONS,
            'loader': 'plugin', 'loaders': PLUGIN_LOADERS, 'minimum_loader': None, 'java': 17, 'dependencies': [],
            'release_type': 'release', 'sha512': hashlib.sha512(destination.read_bytes()).hexdigest(),
            'size': destination.stat().st_size}


if __name__ == '__main__':
    main()
