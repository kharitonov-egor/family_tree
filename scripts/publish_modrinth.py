"""Publish verified artifacts and page assets with the repository's local PAT."""
import argparse
import json
import re
from pathlib import Path
import urllib.error
import urllib.parse
import urllib.request

from publish_common import ROOT, USER_AGENT, changelog, lists_quilt, multipart, required_secret, verified_jar

PROJECT = 'CVQKDAe7'
MIME = {'.png': 'image/png', '.webp': 'image/webp', '.gif': 'image/gif', '.jpg': 'image/jpeg'}


class Modrinth:
    def __init__(self, token):
        """Without a token only public reads work, which is all a dry run needs."""
        self.token = token

    def request(self, method, path, data=None, content_type='application/json'):
        if isinstance(data, dict):
            data = json.dumps(data).encode()
        headers = {'User-Agent': USER_AGENT, 'Content-Type': content_type}
        if self.token:
            headers['Authorization'] = self.token
        request = urllib.request.Request('https://api.modrinth.com/v2/' + path, data=data, method=method,
                                         headers=headers)
        try:
            with urllib.request.urlopen(request, timeout=90) as response:
                body = response.read()
                return json.loads(body) if body else None
        except urllib.error.HTTPError as error:
            with error:
                detail = error.read().decode(errors='replace')[:1000]
            raise RuntimeError(f'Modrinth {method} {path.split("?")[0]} failed with HTTP {error.code}: {detail}') from None

    def version(self, metadata, filename, content):
        return self.request('POST', 'version', *multipart('data', metadata, 'file', filename, content))


def publish_versions(api, manifest_path, quilt, publish=True):
    """Creates a version for each jar Modrinth lacks and checks the ones it has. Without publish it uploads nothing
    and writes no record. Returns each version with 'present', 'uploaded', or 'pending'."""
    manifest = json.loads(manifest_path.read_text())
    versions = api.request('GET', f'project/{PROJECT}/version')
    published, results = [], []
    for item in manifest['files']:
        loaders = item.get('loaders') or [item['loader']] + (['quilt'] if lists_quilt(item, quilt) else [])
        game_versions = item.get('game_versions', [item['minecraft']])
        content = verified_jar(manifest_path, item)
        version = next((found for found in versions if found['version_number'] == item['version']), None)
        status = 'present' if version else 'uploaded'
        if version:
            refuse_other_version(version, item, game_versions, loaders)
        elif not publish:
            print('Would publish to Modrinth:', item['version'])
            results.append((item['version'], 'pending'))
            continue
        else:
            metadata = {'project_id': PROJECT, 'version_number': item['version'],
                'name': f'Family Tree {manifest["mod_version"]} for Paper and Spigot' if item['loader'] == 'plugin'
                else f'Family Tree {manifest["mod_version"]} for {item["minecraft"]} {item["loader"].capitalize()}',
                'changelog': changelog(manifest),
                'dependencies': item['dependencies'], 'game_versions': game_versions,
                'version_type': item['release_type'], 'loaders': loaders,
                'featured': True, 'file_parts': ['file'], 'primary_file': 'file'}
            version = api.version(metadata, item['filename'], content)
        results.append((item['version'], status))
        if publish:
            published.append({'version': item['version'], 'id': version['id'], 'sha512': item['sha512']})
            (manifest_path.parent / 'modrinth-published.json').write_text(json.dumps(published, indent=2) + '\n')
        print('Verified Modrinth version:', item['version'], version['id'])
    return results


def refuse_other_version(version, item, game_versions, loaders):
    """Modrinth never reuses a version number, so one that holds another jar or other tags needs a person to look."""
    different = []
    if not any(file['hashes']['sha512'] == item['sha512'] for file in version['files']):
        different.append('a file with another SHA-512')
    if sorted(version['game_versions']) != sorted(game_versions):
        different.append(f'game versions {sorted(version["game_versions"])}, not {sorted(game_versions)}')
    if sorted(version['loaders']) != sorted(loaders):
        different.append(f'loaders {sorted(version["loaders"])}, not {sorted(loaders)}')
    if different:
        raise SystemExit(f'Modrinth already has {item["version"]} with ' + ' and '.join(different)
                         + '. Check --quilt, or bump mod_version if the jar was rebuilt.')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--manifest', type=Path)
    parser.add_argument('--media', type=Path)
    parser.add_argument('--prune-gallery', action='store_true', help='With --media, delete gallery items missing from it')
    parser.add_argument('--update-page', action='store_true')
    parser.add_argument('--icon', type=Path, help='Replace the project icon with this PNG or WebP')
    parser.add_argument('--fix-archive', action='store_true')
    parser.add_argument('--quilt', action='store_true',
                        help='Also list Fabric files for Quilt, except the targets in release_manifest.NO_QUILT')
    args = parser.parse_args()
    api = Modrinth(required_secret('MODRINTH_TOKEN'))
    user = api.request('GET', 'user')
    print('Authenticated publisher:', user['username'])
    if args.manifest:
        publish_versions(api, args.manifest, args.quilt)
    if args.media:
        sync_gallery(api, published_media(args.media), args.prune_gallery)
    if args.fix_archive:
        for version_id in ['9j4QmEV4', 'tJWEkJby', 'jKecFBLl']:
            version = api.request('GET', f'version/{version_id}')
            dependencies = [item for item in version['dependencies'] if item.get('project_id') != 'P7dR8mSH']
            dependencies.append({'project_id': 'P7dR8mSH', 'dependency_type': 'required'})
            patch = {'dependencies': dependencies}
            if version_id == '9j4QmEV4':
                patch['game_versions'] = ['26.1.1']
                note = 'Archive note: the primary file is for Minecraft 26.1.1. The secondary +26.2 file is retained for manual historical downloads. For current Minecraft 26.2 installations, use the separate matching 1.1.0 release. Both old files require Fabric API.\n\n'
                patch['changelog'] = note + version['changelog'].removeprefix(note)
            api.request('PATCH', f'version/{version_id}', patch)
            print('Corrected archived metadata:', version_id)
    if args.icon:
        api.request('PATCH', f'project/{PROJECT}/icon?ext={args.icon.suffix[1:]}', args.icon.read_bytes(),
                    'image/png' if args.icon.suffix == '.png' else 'image/webp')
        print('Updated icon:', api.request('GET', f'project/{PROJECT}')['icon_url'])
    if args.update_page:
        page = json.loads((ROOT / 'docs/modrinth_page.json').read_text())
        body = page_body(api, published_media(ROOT / 'docs/media.json'))
        api.request('PATCH', f'project/{PROJECT}', {'title': page['title'], 'description': page['summary'],
            'categories': page['categories'], 'additional_categories': page['additional_categories'], 'body': body})
        project = api.request('GET', f'project/{PROJECT}')
        assert project['body'] == body and project['title'] == page['title'] and project['description'] == page['summary']
        assert sorted(project['categories']) == sorted(page['categories'])
        print('Verified project page:', 'https://modrinth.com/mod/familytree')


def published_media(path):
    """Media for features that haven't shipped carry hold_until with the release that ships them, and stay off the page."""
    return [item for item in json.loads(path.read_text()) if 'hold_until' not in item]


def gallery_url(item):
    return item.get('raw_url') or item['url']


def sync_gallery(api, media, prune):
    """Uploads docs/media.json items by title, applies their order and captions, and with prune deletes the rest."""
    titles = {item['title'] for item in media}
    if prune:
        for image in api.request('GET', f'project/{PROJECT}')['gallery']:
            if image['title'] not in titles:
                api.request('DELETE', f'project/{PROJECT}/gallery?url=' + urllib.parse.quote(image['url'], safe=''))
                print('Removed media:', image['title'])
    registry = {}
    for item in media:
        path = ROOT / item['file']
        content = path.read_bytes()
        assert len(content) <= 5 * 1024 * 1024, 'Modrinth gallery limit exceeded'
        existing = next((image for image in api.request('GET', f'project/{PROJECT}')['gallery']
                         if image['title'] == item['title']), None)
        if not existing:
            query = urllib.parse.urlencode({'ext': path.suffix[1:], 'featured': str(item['featured']).lower(),
                'title': item['title'], 'description': item['description'], 'ordering': item['ordering']})
            api.request('POST', f'project/{PROJECT}/gallery?{query}', content, MIME[path.suffix])
            existing = next(image for image in api.request('GET', f'project/{PROJECT}')['gallery']
                            if image['title'] == item['title'])
        else:
            query = urllib.parse.urlencode({'url': existing['url'], 'featured': str(item['featured']).lower(),
                'title': item['title'], 'description': item['description'], 'ordering': item['ordering']})
            api.request('PATCH', f'project/{PROJECT}/gallery?{query}')
        registry[item['key']] = gallery_url(existing)
        print('Published media:', item['title'])
    (ROOT / 'build/implementation').mkdir(parents=True, exist_ok=True)
    (ROOT / 'build/implementation/media-urls.json').write_text(json.dumps(registry, indent=2) + '\n')


def page_body(api, media):
    """Replaces media:<key> links in modrinth_description.md with the gallery's CDN URLs."""
    gallery = {image['title']: gallery_url(image) for image in api.request('GET', f'project/{PROJECT}')['gallery']}
    urls = {item['key']: gallery[item['title']] for item in media if item['title'] in gallery}
    body = (ROOT / 'modrinth_description.md').read_text()
    missing = sorted(set(re.findall(r'\(media:([a-z0-9-]+)\)', body)) - set(urls))
    assert not missing, f'Upload these gallery items first: {missing}'
    return re.sub(r'\(media:([a-z0-9-]+)\)', lambda match: '(' + urls[match.group(1)] + ')', body)

if __name__ == '__main__':
    main()
