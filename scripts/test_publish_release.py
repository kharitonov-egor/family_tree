"""Run with python -m unittest discover -s scripts -p 'test_*.py'. FakeWeb answers every request, so nothing here
reaches Modrinth, CurseForge, or Hangar."""
import contextlib
import hashlib
import io
import json
import os
from pathlib import Path
import re
import tempfile
import unittest
from unittest import mock
import urllib.error

import publish_common
import publish_hangar
import publish_release
import release_manifest

MODRINTH = 'https://api.modrinth.com/v2/'
CURSEFORGE = 'https://minecraft.curseforge.com/api/'
HANGAR = 'https://hangar.papermc.io/api/v1/'
SECRETS = {'MODRINTH_TOKEN': 'modrinth-secret', 'CURSEFORGE_TOKEN': 'curseforge-secret',
           'HANGAR_API_KEY': 'hangar-secret-key'}
JWT = 'jwt-secret'
FABRIC, NEOFORGE, PLUGIN = '1.3.0+26.3', '1.3.0+26.3-neoforge', '1.3.0+plugin'
FILES = [
    {'version': FABRIC, 'minecraft': '26.3', 'game_versions': ['26.3'], 'loader': 'fabric',
     'dependencies': [{'project_id': 'P7dR8mSH', 'dependency_type': 'required'}], 'release_type': 'release'},
    {'version': NEOFORGE, 'minecraft': '26.3', 'game_versions': ['26.3'], 'loader': 'neoforge',
     'dependencies': [], 'release_type': 'beta'},
    {'version': PLUGIN, 'minecraft': 'plugin', 'game_versions': ['1.20.1', '26.3'], 'loader': 'plugin',
     'loaders': ['paper', 'spigot', 'purpur'], 'dependencies': [], 'release_type': 'release'}]


def jar(version):
    return ('jar for ' + version).encode()


class Response:
    def __init__(self, payload):
        self.body = json.dumps(payload).encode()

    def __enter__(self):
        return self

    def __exit__(self, *error):
        return False

    def read(self):
        return self.body


class FakeWeb:
    """Stands in for urllib.request.urlopen. The newest matching route answers, and a request without a route fails
    the test."""

    def __init__(self):
        self.routes = []
        self.calls = []
        self.failures = {}

    def route(self, method, url, payload, status=200):
        self.routes.insert(0, (method, url, payload, status))

    def raise_on(self, method, url, error):
        self.failures[(method, url)] = error

    def __call__(self, request, timeout=None):
        method, url = request.get_method(), request.full_url
        self.calls.append((method, url, dict(request.header_items()), request.data))
        if (method, url) in self.failures:
            raise self.failures[(method, url)]
        for route_method, route_url, payload, status in self.routes:
            if route_method == method and re.fullmatch(route_url, url):
                if status >= 400:
                    raise urllib.error.HTTPError(url, status, 'refused', {}, io.BytesIO(json.dumps(payload).encode()))
                return Response(payload)
        raise AssertionError(f'No route for {method} {url}')

    def uploads(self, api=''):
        return [call for call in self.calls if call[0] == 'POST' and 'authenticate' not in call[1]
                and call[1].startswith(api)]

    def modrinth(self, versions=()):
        self.route('GET', re.escape(MODRINTH + 'user'), {'username': 'publisher'})
        self.route('GET', re.escape(MODRINTH + 'project/CVQKDAe7/version'), list(versions))
        self.route('POST', re.escape(MODRINTH + 'version'), {'id': 'NEWVERSN'})

    def curseforge(self, without=(), upload_status=200):
        types = {1: 'minecraft-26-3', 2: 'modloader', 3: 'java', 4: 'environment'}
        names = {10: (1, '26.3'), 20: (2, 'Fabric'), 21: (2, 'NeoForge'), 22: (2, 'Quilt'), 30: (3, 'Java 25'),
                 40: (4, 'Client'), 41: (4, 'Server')}
        self.route('GET', re.escape(CURSEFORGE + 'game/version-types'),
                   [{'id': number, 'slug': slug} for number, slug in types.items()])
        self.route('GET', re.escape(CURSEFORGE + 'game/versions'),
                   [{'id': number, 'gameVersionTypeID': kind, 'name': name} for number, (kind, name) in names.items()
                    if name not in without])
        self.route('POST', re.escape(CURSEFORGE + 'projects/1718788/upload-file'), {'id': 9000}, upload_status)

    def hangar(self, project=True, version=None, can_create=True, paper=('1.20.1', '26.3')):
        self.route('POST', re.escape(HANGAR + 'authenticate?apiKey=' + SECRETS['HANGAR_API_KEY']),
                   {'token': JWT, 'expiresIn': 600000})
        self.route('GET', re.escape(HANGAR + 'projects/FamilyTree'),
                   {'name': 'FamilyTree', 'namespace': {'owner': 'Publisher', 'slug': 'FamilyTree'}},
                   200 if project else 404)
        self.route('GET', re.escape(HANGAR + 'permissions/hasAll?permissions=create_version&project=FamilyTree'),
                   {'result': can_create})
        self.route('GET', re.escape(HANGAR + 'platforms/PAPER/versions'),
                   [{'version': '26.3', 'subVersions': []},
                    {'version': '1.20', 'subVersions': [name for name in paper if name.startswith('1.20')]}]
                   if '26.3' in paper else [])
        self.route('GET', re.escape(HANGAR + 'projects/FamilyTree/versions/1.3.0%2Bplugin'), version,
                   200 if version else 404)
        self.route('POST', re.escape(HANGAR + 'projects/FamilyTree/upload'),
                   {'url': 'https://hangar.papermc.io/Publisher/FamilyTree/versions/1.3.0+plugin'})

    def everything(self):
        self.modrinth()
        self.curseforge()
        self.hangar()


def metadata(call):
    """The JSON part of a multipart upload."""
    return json.loads(call[3].split(b'Content-Type: application/json\r\n\r\n', 1)[1].split(b'\r\n--familytree-', 1)[0])


def modrinth_version(item, loaders, sha512=None):
    return {'id': 'OLD' + item['loader'], 'version_number': item['version'], 'game_versions': item['game_versions'],
            'loaders': loaders, 'files': [{'hashes': {'sha512': sha512 or item['sha512']}}]}


def hangar_version(content):
    return {'name': PLUGIN, 'downloads': {'PAPER': {'fileInfo': {'sha256Hash': hashlib.sha256(content).hexdigest()}}}}


class PublisherTest(unittest.TestCase):
    def setUp(self):
        root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.folder = root / 'release'
        self.folder.mkdir()
        self.files = []
        for item in FILES:
            filename = f'familytree-{item["version"]}.jar'
            (self.folder / filename).write_bytes(jar(item['version']))
            self.files.append(dict(item, filename=filename, sha512=hashlib.sha512(jar(item['version'])).hexdigest()))
        self.manifest = self.folder / 'manifest.json'
        self.manifest.write_text(json.dumps({'mod_version': '1.3.0', 'commit': '0' * 40, 'files': self.files}))
        self.env = root / 'secrets.env'
        self.secrets(SECRETS)
        environment = {name: value for name, value in os.environ.items() if name not in SECRETS}
        self.enterContext(mock.patch.dict(os.environ, dict(environment, FAMILYTREE_ENV=str(self.env)), clear=True))
        self.web = FakeWeb()
        self.enterContext(mock.patch('urllib.request.urlopen', self.web))

    def secrets(self, values):
        self.env.write_text(''.join(f'{name}={value}\n' for name, value in values.items()))

    def run_script(self, *arguments):
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            publish_release.main(['--manifest', str(self.manifest), *arguments])
        return output.getvalue()

    def refused(self, *arguments):
        with self.assertRaises(SystemExit) as refusal, contextlib.redirect_stdout(io.StringIO()):
            publish_release.main(['--manifest', str(self.manifest), *arguments])
        return str(refusal.exception)

    def snapshot(self):
        return {path.name: path.read_bytes() for path in sorted(self.folder.iterdir())}


class Secrets(PublisherTest):
    def test_the_env_file_is_read_without_its_quotes(self):
        self.env.write_text('# comment\nMODRINTH_TOKEN="quoted"\n')
        self.assertEqual(publish_common.secret('MODRINTH_TOKEN'), 'quoted')

    def test_the_environment_wins_over_the_env_file(self):
        with mock.patch.dict(os.environ, {'MODRINTH_TOKEN': 'from-environment'}):
            self.assertEqual(publish_common.secret('MODRINTH_TOKEN'), 'from-environment')

    def test_a_missing_secret_is_named_without_a_value(self):
        self.secrets({})
        self.assertIsNone(publish_common.secret('HANGAR_API_KEY'))
        with self.assertRaises(SystemExit) as refusal:
            publish_common.required_secret('HANGAR_API_KEY')
        self.assertIn('HANGAR_API_KEY is not set', str(refusal.exception))


class DryRun(PublisherTest):
    def test_the_default_uploads_nothing_and_writes_no_record(self):
        self.web.everything()
        before = self.snapshot()
        output = self.run_script('--first-upload')
        self.assertEqual(self.web.uploads(), [])
        self.assertEqual(self.snapshot(), before)
        self.assertIn('Nothing was uploaded', output)
        self.assertIn('modrinth: 0 uploaded, 0 already there, 3 to upload', output)
        self.assertIn('curseforge: 0 uploaded, 0 already there, 2 to upload', output)
        self.assertIn('hangar: 0 uploaded, 0 already there, 1 to upload', output)

    def test_it_runs_without_any_token(self):
        self.secrets({})
        self.web.everything()
        output = self.run_script('--first-upload')
        for name in SECRETS:
            self.assertIn(name + ' is not set', output)
        self.assertEqual([call for call in self.web.calls if call[0] == 'POST'], [])
        self.assertFalse(any('Authorization' in call[2] or 'X-api-token' in call[2] for call in self.web.calls))

    def test_a_jar_that_changed_is_refused(self):
        self.web.everything()
        (self.folder / f'familytree-{PLUGIN}.jar').write_bytes(b'rebuilt')
        self.assertIn(f'familytree-{PLUGIN}.jar changed', self.refused('--publish', '--first-upload'))
        self.assertEqual(self.web.uploads(), [])


class Publish(PublisherTest):
    def test_all_three_platforms_get_their_files(self):
        self.web.everything()
        output = self.run_script('--publish', '--first-upload', '--quilt')
        modrinth = {metadata(call)['version_number']: metadata(call) for call in self.web.uploads(MODRINTH)}
        self.assertEqual(sorted(modrinth), sorted([FABRIC, NEOFORGE, PLUGIN]))
        self.assertEqual(modrinth[FABRIC]['loaders'], ['fabric', 'quilt'])
        self.assertEqual(modrinth[NEOFORGE]['version_type'], 'beta')
        self.assertEqual(modrinth[PLUGIN]['loaders'], ['paper', 'spigot', 'purpur'])
        curseforge = {metadata(call)['displayName']: metadata(call) for call in self.web.uploads(CURSEFORGE)}
        self.assertEqual(sorted(curseforge), ['Family Tree 1.3.0 for 26.3 Fabric', 'Family Tree 1.3.0 for 26.3 NeoForge'])
        fabric = curseforge['Family Tree 1.3.0 for 26.3 Fabric']
        self.assertEqual(fabric['gameVersions'], [10, 30, 40, 41, 20, 22])
        self.assertEqual(fabric['relations'], {'projects': [{'slug': 'fabric-api', 'type': 'requiredDependency'}]})
        self.assertEqual(curseforge['Family Tree 1.3.0 for 26.3 NeoForge']['releaseType'], 'beta')
        self.assertEqual(len(self.web.uploads(HANGAR)), 1)
        for record, count in [('modrinth', 3), ('curseforge', 2), ('hangar', 1)]:
            self.assertEqual(len(json.loads((self.folder / f'{record}-published.json').read_text())), count)
        self.assertIn('modrinth: 3 uploaded, 0 already there, 0 to upload', output)

    def test_tokens_stay_out_of_the_output(self):
        self.web.everything()
        output = self.run_script('--publish', '--first-upload')
        for value in [*SECRETS.values(), JWT]:
            self.assertNotIn(value, output)

    def test_a_second_run_uploads_nothing(self):
        self.web.everything()
        self.run_script('--publish', '--first-upload')
        self.web.modrinth([modrinth_version(self.files[0], ['fabric']), modrinth_version(self.files[1], ['neoforge']),
                           modrinth_version(self.files[2], ['paper', 'spigot', 'purpur'])])
        self.web.hangar(version=hangar_version(jar(PLUGIN)))
        self.web.calls.clear()
        output = self.run_script('--publish')
        self.assertEqual(self.web.uploads(), [])
        self.assertIn('modrinth: 0 uploaded, 3 already there, 0 to upload', output)
        self.assertIn('curseforge: 0 uploaded, 2 already there, 0 to upload', output)
        self.assertIn('hangar: 0 uploaded, 1 already there, 0 to upload', output)

    def test_a_missing_hangar_project_stops_every_upload(self):
        self.web.everything()
        self.web.hangar(project=False)
        message = self.refused('--publish', '--first-upload')
        self.assertIn('no project named FamilyTree', message)
        self.assertIn('docs/distribution.md', message)
        self.assertIn('--skip hangar', message)
        self.assertEqual(self.web.uploads(), [])

    def test_skip_leaves_a_platform_alone(self):
        self.web.modrinth()
        self.web.curseforge()
        self.run_script('--publish', '--first-upload', '--skip', 'hangar')
        self.assertEqual(len(self.web.uploads(MODRINTH)), 3)
        self.assertEqual(len(self.web.uploads(CURSEFORGE)), 2)
        self.assertFalse((self.folder / 'hangar-published.json').exists())

    def test_targets_picks_one_platform(self):
        self.web.hangar()
        self.run_script('--publish', '--targets', 'hangar')
        self.assertTrue(all(call[1].startswith(HANGAR) for call in self.web.calls))
        self.assertEqual(len(self.web.uploads(HANGAR)), 1)

    def test_every_token_is_needed_before_any_upload(self):
        self.secrets({name: value for name, value in SECRETS.items() if name != 'HANGAR_API_KEY'})
        self.web.everything()
        self.assertIn('HANGAR_API_KEY is not set', self.refused('--publish', '--first-upload'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_missing_curseforge_record_stops_every_upload(self):
        self.web.everything()
        self.assertIn('--first-upload', self.refused('--publish'))
        self.assertEqual(self.web.uploads(), [])


class HangarVersion(PublisherTest):
    def test_the_upload_is_a_paper_file_on_the_release_channel(self):
        self.web.hangar()
        self.run_script('--publish', '--targets', 'hangar')
        upload = self.web.uploads(HANGAR)[0]
        self.assertEqual(metadata(upload), {
            'version': PLUGIN, 'channel': 'Release', 'description': publish_common.changelog({'mod_version': '1.3.0'}),
            'platformDependencies': {'PAPER': ['1.20.1', '26.3']}, 'pluginDependencies': {'PAPER': []},
            'files': [{'platforms': ['PAPER']}]})
        self.assertIn(b'name="files"; filename="familytree-1.3.0+plugin.jar"', upload[3])
        self.assertIn(jar(PLUGIN), upload[3])
        record = json.loads((self.folder / 'hangar-published.json').read_text())
        self.assertEqual(record[0]['version'], PLUGIN)
        self.assertEqual(record[0]['sha512'], self.files[2]['sha512'])

    def test_the_api_key_goes_only_to_authenticate(self):
        self.web.hangar()
        self.run_script('--publish', '--targets', 'hangar')
        for method, url, headers, body in self.web.calls:
            if 'authenticate' in url:
                self.assertNotIn('Authorization', headers)
            else:
                self.assertNotIn(SECRETS['HANGAR_API_KEY'], url)
                self.assertEqual(headers['Authorization'], JWT)

    def test_beta_and_alpha_have_their_own_channels(self):
        for release_type, channel in [('beta', 'Beta'), ('alpha', 'Alpha')]:
            upload = publish_hangar.version_upload({'mod_version': '1.3.0'}, dict(self.files[2], release_type=release_type))
            self.assertEqual(upload['channel'], channel)

    def test_a_new_project_may_be_hidden_from_a_run_without_a_key(self):
        self.secrets({})
        self.web.hangar(project=False)
        self.assertIn('no public project named FamilyTree', self.refused('--targets', 'hangar'))

    def test_another_project_name_comes_from_the_env_file(self):
        self.secrets(dict(SECRETS, HANGAR_PROJECT='FamilyTreePets'))
        self.web.hangar()
        self.web.route('GET', re.escape(HANGAR + 'projects/FamilyTreePets'), {}, 404)
        self.assertIn('no project named FamilyTreePets', self.refused('--targets', 'hangar'))

    def test_a_version_holding_another_file_is_refused(self):
        self.web.hangar(version=hangar_version(b'some other jar'))
        self.assertIn('another Paper file', self.refused('--publish', '--targets', 'hangar'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_version_already_there_is_recorded_under_the_projects_owner(self):
        self.web.hangar(version=hangar_version(jar(PLUGIN)))
        self.run_script('--publish', '--targets', 'hangar')
        self.assertEqual(self.web.uploads(), [])
        record = json.loads((self.folder / 'hangar-published.json').read_text())
        self.assertEqual(record[0]['url'], 'https://hangar.papermc.io/Publisher/FamilyTree/versions/' + PLUGIN)

    def test_a_paper_version_hangar_lacks_is_refused(self):
        self.web.hangar(paper=('26.3',))
        message = self.refused('--publish', '--targets', 'hangar')
        self.assertIn('does not list Paper 1.20.1', message)
        self.assertEqual(self.web.uploads(), [])

    def test_a_key_that_cannot_create_versions_is_refused(self):
        self.web.hangar(can_create=False)
        self.assertIn('create_version', self.refused('--publish', '--targets', 'hangar'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_rejected_key_is_not_echoed(self):
        key = SECRETS['HANGAR_API_KEY']
        self.web.route('POST', re.escape(HANGAR + 'authenticate?apiKey=' + key), {'message': 'Bad key ' + key}, 401)
        message = self.refused('--targets', 'hangar')
        self.assertIn('did not accept HANGAR_API_KEY', message)
        self.assertNotIn(key, message)


class ModrinthVersions(PublisherTest):
    def test_a_version_holding_another_file_is_refused(self):
        self.web.modrinth([modrinth_version(self.files[0], ['fabric'], sha512='f' * 128)])
        self.assertIn(f'already has {FABRIC} with a file with another SHA-512',
                      self.refused('--publish', '--targets', 'modrinth'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_forgotten_quilt_flag_is_reported(self):
        self.web.modrinth([modrinth_version(self.files[0], ['fabric', 'quilt'])])
        self.assertIn('--quilt', self.refused('--publish', '--targets', 'modrinth'))
        self.assertEqual(self.web.uploads(), [])


class GameVersionRanges(unittest.TestCase):
    def test_a_later_patch_follows_its_target_and_a_preview_stays_exact(self):
        self.assertEqual(release_manifest.runs_on('fabric', '26.4'), ['26.4', '26.4.1'])
        self.assertEqual(release_manifest.runs_on('fabric', '1.21.8'), ['1.21.6', '1.21.7', '1.21.8'])
        self.assertEqual(release_manifest.runs_on('fabric', '26.4-rc-1'), ['26.4-rc-1'])


class Quilt(unittest.TestCase):
    def test_the_flag_covers_fabric_files_only(self):
        self.assertTrue(publish_common.lists_quilt({'loader': 'fabric', 'minecraft': '26.3'}, True))
        self.assertFalse(publish_common.lists_quilt({'loader': 'fabric', 'minecraft': '26.3'}, False))
        self.assertFalse(publish_common.lists_quilt({'loader': 'neoforge', 'minecraft': '26.3'}, True))

    def test_a_target_quilt_cannot_load_is_left_alone(self):
        for minecraft in ['26.4', '26.4-rc-1']:
            self.assertFalse(publish_common.lists_quilt({'loader': 'fabric', 'minecraft': minecraft}, True))


class CurseForgeFiles(PublisherTest):
    def record(self, sha512):
        (self.folder / 'curseforge-published.json').write_text(
            json.dumps([{'version': FABRIC, 'id': 1, 'sha512': sha512}]))

    def test_the_record_skips_files_already_uploaded(self):
        self.record(self.files[0]['sha512'])
        self.web.curseforge()
        self.run_script('--publish', '--targets', 'curseforge')
        self.assertEqual([metadata(call)['displayName'] for call in self.web.uploads()],
                         ['Family Tree 1.3.0 for 26.3 NeoForge'])
        record = json.loads((self.folder / 'curseforge-published.json').read_text())
        self.assertEqual([item['version'] for item in record], [FABRIC, NEOFORGE])

    def test_a_record_of_another_jar_is_refused(self):
        self.record('f' * 128)
        self.web.curseforge()
        self.assertIn('another SHA-512', self.refused('--publish', '--targets', 'curseforge'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_tag_curseforge_lacks_is_named(self):
        for missing, message in [('Java 25', 'no java tag named Java 25'), ('NeoForge', 'no modloader tag named NeoForge'),
                                 ('Server', 'no environment tag named Server'),
                                 ('26.3', 'lists 0 Minecraft versions named 26.3')]:
            self.web.curseforge(without=[missing])
            self.assertIn(message, self.refused('--publish', '--targets', 'curseforge', '--first-upload'))
            self.assertEqual(self.web.uploads(), [])

    def test_an_empty_tag_list_stops_the_upload(self):
        self.web.curseforge()
        self.web.route('GET', re.escape(CURSEFORGE + 'game/versions'), [])
        self.assertIn('Minecraft versions named 26.3', self.refused('--publish', '--targets', 'curseforge', '--first-upload'))
        self.assertEqual(self.web.uploads(), [])

    def test_a_failed_upload_says_to_check_the_files_page(self):
        self.record(self.files[0]['sha512'])
        self.web.curseforge()
        before = self.snapshot()
        self.web.route('POST', re.escape(CURSEFORGE + 'projects/1718788/upload-file'), {'errorMessage': 'busy'}, 502)
        message = self.refused('--publish', '--targets', 'curseforge')
        self.assertIn(f'did not confirm {NEOFORGE}', message)
        self.assertIn('HTTP 502', message)
        self.assertIn('Files page', message)
        self.assertNotIn(SECRETS['CURSEFORGE_TOKEN'], message)
        self.assertEqual(self.snapshot(), before)

    def test_a_dropped_connection_gets_the_same_advice(self):
        self.record(self.files[0]['sha512'])
        self.web.curseforge()
        self.web.raise_on('POST', CURSEFORGE + 'projects/1718788/upload-file', TimeoutError('timed out'))
        self.assertIn('Files page', self.refused('--publish', '--targets', 'curseforge'))


class PageSource(unittest.TestCase):
    """curseforge_description.py and --update-page both resolve these links, so a pasted CDN URL breaks one of them."""

    def test_every_image_is_a_media_key_from_media_json(self):
        root = Path(__file__).resolve().parents[1]
        body = (root / 'modrinth_description.md').read_text()
        keys = {item['key'] for item in json.loads((root / 'docs/media.json').read_text()) if 'hold_until' not in item}
        images = re.findall(r'!\[[^\]]*\]\(([^)]+)\)', body)
        self.assertTrue(images)
        for image in images:
            self.assertRegex(image, r'^media:[a-z0-9-]+$')
            self.assertIn(image.removeprefix('media:'), keys)


if __name__ == '__main__':
    unittest.main()
