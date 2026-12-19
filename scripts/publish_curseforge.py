"""Upload verified release jars to CurseForge with the local upload token."""
import argparse
import json
from pathlib import Path
import urllib.error
import urllib.request

from publish_common import USER_AGENT, changelog, lists_quilt, multipart, required_secret, verified_jar

PROJECT = 1718788
API = 'https://minecraft.curseforge.com/api/'
LOADERS = {'fabric': 'Fabric', 'neoforge': 'NeoForge', 'forge': 'Forge'}


def java_for(minecraft):
    if minecraft.startswith('1.20'):
        return 'Java 17'
    return 'Java 21' if minecraft.startswith('1.21') else 'Java 25'


class CurseForge:
    def __init__(self, token):
        self.token = token

    def request(self, method, path, data=None, content_type='application/json'):
        request = urllib.request.Request(API + path, data=data, method=method,
            headers={'X-Api-Token': self.token, 'User-Agent': USER_AGENT, 'Content-Type': content_type})
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                return json.loads(response.read())
        except urllib.error.HTTPError as error:
            with error:
                detail = error.read().decode(errors='replace')[:1000]
            raise RuntimeError(f'CurseForge {method} {path} failed with HTTP {error.code}: {detail}') from None

    def version_ids(self):
        types = {item['id']: item['slug'] for item in self.request('GET', 'game/version-types')}
        ids = {}
        for item in self.request('GET', 'game/versions'):
            slug = types.get(item['gameVersionTypeID'], '')
            if slug.startswith('minecraft-') or slug in ('modloader', 'java', 'environment'):
                ids[(slug, item['name'])] = item['id']
        return ids

    def upload(self, metadata, filename, content):
        return self.request('POST', f'projects/{PROJECT}/upload-file',
                            *multipart('metadata', metadata, 'file', filename, content))


def game_version(ids, name):
    matches = [value for (slug, version), value in ids.items() if version == name and slug.startswith('minecraft-')]
    if len(matches) != 1:
        raise SystemExit(f'CurseForge lists {len(matches)} Minecraft versions named {name}, and a file needs exactly '
                         'one. A new game version can take a few days to appear there.')
    return matches[0]


def tag(ids, kind, name):
    if (kind, name) not in ids:
        raise SystemExit(f'CurseForge lists no {kind} tag named {name}, so no file was uploaded.')
    return ids[(kind, name)]


def published_files(record, first_upload):
    """The upload API can't list a project's files, so the local record is the only way to skip earlier uploads."""
    if record.exists():
        if first_upload:
            raise SystemExit(f'{record} exists, so this is not a first upload. Run without --first-upload to '
                             'upload only the files it does not list.')
        return json.loads(record.read_text())
    if not first_upload:
        raise SystemExit(f'{record} does not exist. If this version was uploaded to CurseForge by hand, write that '
                         'file instead of uploading again. If no file of this version is on CurseForge yet, '
                         'run again with --first-upload.')
    return []


def file_metadata(ids, manifest, item, quilt):
    loaders = [LOADERS[item['loader']]] + (['Quilt'] if lists_quilt(item, quilt) else [])
    versions = [game_version(ids, name) for name in item.get('game_versions', [item['minecraft']])]
    versions += [tag(ids, 'java', java_for(item['minecraft'])), tag(ids, 'environment', 'Client'),
                 tag(ids, 'environment', 'Server')]
    versions += [tag(ids, 'modloader', loader) for loader in loaders]
    metadata = {'changelog': changelog(manifest), 'changelogType': 'markdown',
                'displayName': f'Family Tree {manifest["mod_version"]} for {item["minecraft"]} '
                               + LOADERS[item['loader']],
                'gameVersions': versions, 'releaseType': item['release_type']}
    if item['loader'] == 'fabric':
        metadata['relations'] = {'projects': [{'slug': 'fabric-api', 'type': 'requiredDependency'}]}
    return metadata


def upload_files(api, manifest_path, quilt, first_upload, publish=True):
    """Uploads the mod jars the local record lacks. Without publish it uploads nothing and writes no record, and
    without an api it also skips resolving CurseForge's tag IDs, which needs the token. Returns each version with
    'present', 'uploaded', or 'pending'."""
    record = manifest_path.parent / 'curseforge-published.json'
    published = published_files(record, first_upload)
    manifest = json.loads(manifest_path.read_text())
    ids = api.version_ids() if api else None
    done = {item['version']: item.get('sha512') for item in published}
    results = []
    for item in manifest['files']:
        if item['loader'] == 'plugin':
            print('Skipping', item['filename'], '- CurseForge lists Bukkit plugins in a separate project')
            continue
        if item['version'] in done:
            if done[item['version']] not in (None, item['sha512']):
                raise SystemExit(f'{record} lists {item["version"]} with another SHA-512. That upload was a '
                                 'different jar, so bump mod_version instead of uploading this one.')
            print('Already uploaded:', item['version'])
            results.append((item['version'], 'present'))
            continue
        content = verified_jar(manifest_path, item)
        metadata = file_metadata(ids, manifest, item, quilt) if ids is not None else None
        if not publish:
            print('Would upload to CurseForge:', item['version'])
            results.append((item['version'], 'pending'))
            continue
        try:
            result = api.upload(metadata, item['filename'], content)
        except (RuntimeError, OSError) as error:
            raise SystemExit(f'CurseForge did not confirm {item["version"]}: {error}\nThe file may be there anyway. '
                             f"Check the project's Files page before rerunning. If it is listed, add it to {record} "
                             'with its file ID first, or the rerun uploads it twice.') from None
        published.append({'version': item['version'], 'id': result['id'], 'sha512': item['sha512']})
        record.write_text(json.dumps(published, indent=2) + '\n')
        print('Uploaded to CurseForge:', item['version'], result['id'])
        results.append((item['version'], 'uploaded'))
    return results


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--manifest', type=Path, required=True)
    parser.add_argument('--quilt', action='store_true',
                        help='Also tag Fabric files as Quilt-compatible, except the targets in '
                             'release_manifest.NO_QUILT')
    parser.add_argument('--first-upload', action='store_true',
                        help="Upload a version that has no curseforge-published.json yet. Check the project's Files "
                             'page first: the upload token cannot list files, so this script cannot see uploads '
                             'made by hand.')
    args = parser.parse_args()
    published_files(args.manifest.parent / 'curseforge-published.json', args.first_upload)
    upload_files(CurseForge(required_secret('CURSEFORGE_TOKEN')), args.manifest, args.quilt, args.first_upload)


if __name__ == '__main__':
    main()
