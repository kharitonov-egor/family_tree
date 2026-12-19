"""Upload the plugin jar from a release manifest to Hangar, PaperMC's plugin repository. Run it through
publish_release.py."""
import hashlib
import json
import urllib.error
import urllib.parse
import urllib.request

from publish_common import USER_AGENT, changelog, multipart, verified_jar

API = 'https://hangar.papermc.io/api/v1/'
# The slug Hangar gives a project named FamilyTree. HANGAR_PROJECT overrides it if that name was taken.
PROJECT = 'FamilyTree'
# Hangar's platforms are Paper, Velocity, and Waterfall. Purpur runs Paper plugins and has no platform of its own, and
# Hangar doesn't list Spigot, so the one jar goes up as a Paper file.
PLATFORM = 'PAPER'
# Hangar creates only the Release channel. Add the other two on the project's Channels page before a beta or alpha.
CHANNELS = {'release': 'Release', 'beta': 'Beta', 'alpha': 'Alpha'}


class Hangar:
    def __init__(self, api_key, project=PROJECT):
        """Without an API key only public reads work, which is all a dry run needs."""
        self.api_key = api_key
        self.project = project
        self.project_path = 'projects/' + urllib.parse.quote(project, safe='')
        self.jwt = None

    def request(self, method, path, data=None, content_type='application/json', missing_ok=False):
        headers = {'User-Agent': USER_AGENT, 'Content-Type': content_type}
        if self.jwt:
            headers['Authorization'] = self.jwt
        request = urllib.request.Request(API + path, data=data, method=method, headers=headers)
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                body = response.read()
                return json.loads(body) if body else None
        except urllib.error.HTTPError as error:
            with error:
                detail = error.read().decode(errors='replace')[:1000]
            if error.code == 404 and missing_ok:
                return None
            for hidden in filter(None, [self.api_key, self.jwt]):
                detail = detail.replace(hidden, '***')
            raise RuntimeError(f'Hangar {method} {path.split("?")[0]} failed with HTTP {error.code}: {detail}') from None

    def authenticate(self):
        """Hangar takes the API key once, in the query string, and answers with a short-lived JWT for the header."""
        try:
            session = self.request('POST', 'authenticate?apiKey=' + urllib.parse.quote(self.api_key, safe=''))
        except RuntimeError as error:
            raise SystemExit(f'Hangar did not accept HANGAR_API_KEY. {error}') from None
        self.jwt = session['token']


def paper_versions(api):
    """Every Paper version Hangar accepts: each release line and its patch releases."""
    accepted = set()
    for line in api.request('GET', f'platforms/{PLATFORM}/versions'):
        accepted.update([line['version']] + line['subVersions'])
    return accepted


def version_upload(manifest, item):
    return {'version': item['version'], 'channel': CHANNELS[item['release_type']],
            'description': changelog(manifest), 'platformDependencies': {PLATFORM: item['game_versions']},
            'pluginDependencies': {PLATFORM: []}, 'files': [{'platforms': [PLATFORM]}]}


def require_project(api):
    project = api.request('GET', api.project_path, missing_ok=True)
    if project is None:
        seen = 'no project' if api.jwt else 'no public project'
        raise SystemExit(f'Hangar has {seen} named {api.project}. Create it first, following "Hangar" in '
                         'docs/distribution.md, or set HANGAR_PROJECT if it has another name. To publish to the '
                         'other platforms now, pass --skip hangar.')
    namespace = project['namespace']['owner'] + '/' + project['namespace']['slug']
    print('Hangar project:', namespace)
    if api.jwt:
        query = urllib.parse.urlencode({'permissions': 'create_version', 'project': api.project})
        if not api.request('GET', 'permissions/hasAll?' + query)['result']:
            raise SystemExit(f'HANGAR_API_KEY cannot create versions in {api.project}. Create a key with the '
                             'create_version permission from an account that owns or maintains the project.')
    return namespace


def refuse_other_version(existing, item, content):
    """Hangar keeps a version name for good, so one that holds another jar needs a person to look."""
    download = existing.get('downloads', {}).get(PLATFORM) or {}
    theirs = (download.get('fileInfo') or {}).get('sha256Hash')
    if theirs != hashlib.sha256(content).hexdigest():
        raise SystemExit(f'Hangar already has {item["version"]} with another Paper file. Bump mod_version if the '
                         'jar was rebuilt.')


def publish_plugin(api, manifest_path, publish=True):
    """Uploads the plugin jar unless Hangar has that version, which it then checks by SHA-256. Without publish it
    uploads nothing and writes no record. Returns each version with 'present', 'uploaded', or 'pending'."""
    manifest = json.loads(manifest_path.read_text())
    items = [item for item in manifest['files'] if item['loader'] == 'plugin']
    if not items:
        print('No plugin jar in', manifest_path)
        return []
    namespace = require_project(api)
    accepted = paper_versions(api)
    published, results = [], []
    for item in items:
        content = verified_jar(manifest_path, item)
        if 'paper' not in item['loaders']:
            raise SystemExit(f'{item["filename"]} does not list the paper loader, so it is not a Hangar file.')
        unknown = [version for version in item['game_versions'] if version not in accepted]
        if unknown:
            raise SystemExit(f'Hangar does not list Paper {", ".join(unknown)} yet, so it would reject '
                             f'{item["version"]}. Pass --skip hangar and publish there once Hangar adds it.')
        existing = api.request('GET', f'{api.project_path}/versions/' + urllib.parse.quote(item['version'], safe=''),
                               missing_ok=True)
        if existing:
            refuse_other_version(existing, item, content)
            url, status = f'https://hangar.papermc.io/{namespace}/versions/{item["version"]}', 'present'
        elif not publish:
            print('Would upload to Hangar:', item['version'], 'for Paper', ', '.join(item['game_versions']))
            results.append((item['version'], 'pending'))
            continue
        else:
            body, content_type = multipart('versionUpload', version_upload(manifest, item), 'files',
                                           item['filename'], content)
            url, status = api.request('POST', api.project_path + '/upload', body, content_type)['url'], 'uploaded'
        results.append((item['version'], status))
        if publish:
            published.append({'version': item['version'], 'url': url, 'sha512': item['sha512']})
            (manifest_path.parent / 'hangar-published.json').write_text(json.dumps(published, indent=2) + '\n')
        print('Verified Hangar version:', item['version'], url)
    return results
