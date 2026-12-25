"""Run with python -m unittest discover -s scripts -p 'test_*.py'. Nothing here builds jars or calls an API."""
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

import check_mc_release
import publish_curseforge
import release_manifest

SCRIPTS = Path(__file__).resolve().parent
HEAD = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=SCRIPTS, text=True).strip()
OTHER = '976d03a95d665cabebd165a9a88e3477738a2c91' if HEAD != '976d03a95d665cabebd165a9a88e3477738a2c91' else '0' * 40
# Any request that slips past a guard fails at this closed port instead of reaching CurseForge.
OFFLINE = dict(os.environ, https_proxy='http://127.0.0.1:9', http_proxy='http://127.0.0.1:9')


def release_folder(root, commit):
    folder = Path(root) / 'release'
    folder.mkdir()
    manifest = {'mod_version': '1.3.0', 'commit': commit, 'license': 'MIT', 'files': [
        {'filename': 'familytree-1.3.0+26.3.jar', 'version': '1.3.0+26.3', 'minecraft': '26.3', 'loader': 'fabric',
         'release_type': 'release', 'sha512': '0' * 128}]}
    (folder / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
    (folder / 'familytree-1.3.0+26.3.jar').write_bytes(b'published jar')
    return folder


def snapshot(folder):
    return {path.name: path.read_bytes() for path in sorted(folder.iterdir())}


class ReleaseIssue(unittest.TestCase):
    def test_only_a_supported_release_without_files_or_an_issue_gets_one(self):
        ours, fabric_api = check_mc_release.FAMILY_TREE, check_mc_release.FABRIC_API
        releases = {'26.4.1': '2026-12-17T14:36:40+00:00'}
        title = 'Support Minecraft 26.4.1'
        for version, builds, titles, opens in (
                ('26.4.1', {fabric_api: ['0.170.1']}, set(), True),
                ('26.4.1', {fabric_api: ['0.170.1'], ours: ['1.7.1']}, set(), False),
                ('26.4.1', {fabric_api: ['0.170.1']}, {title}, False),
                ('26.4.1', {}, set(), False),
                ('26.5', {fabric_api: ['0.170.1']}, set(), False)):
            with self.subTest(version=version, builds=builds, titles=titles), mock.patch.object(
                    check_mc_release, 'modrinth_versions', lambda project, *_: builds.get(project, [])):
                reason = check_mc_release.reason_to_skip(version, releases, titles)
                self.assertEqual(reason is None, opens, reason)


class ReleaseManifestGuard(unittest.TestCase):
    def test_a_new_folder_is_allowed(self):
        with tempfile.TemporaryDirectory() as root:
            release_manifest.refuse_other_release(Path(root) / 'missing', HEAD)

    def test_the_same_commit_may_regenerate_its_folder(self):
        with tempfile.TemporaryDirectory() as root:
            release_manifest.refuse_other_release(release_folder(root, HEAD), HEAD)

    def test_another_commit_is_refused(self):
        with tempfile.TemporaryDirectory() as root:
            with self.assertRaises(SystemExit) as refused:
                release_manifest.refuse_other_release(release_folder(root, OTHER), HEAD)
            self.assertIn(OTHER, str(refused.exception))
            self.assertIn(HEAD, str(refused.exception))

    def test_the_script_leaves_the_folder_unchanged_when_it_refuses(self):
        with tempfile.TemporaryDirectory() as root:
            folder = release_folder(root, OTHER)
            before = snapshot(folder)
            run = subprocess.run([sys.executable, str(SCRIPTS / 'release_manifest.py'), '--output', str(folder)],
                                 capture_output=True, text=True, env=OFFLINE)
            self.assertNotEqual(run.returncode, 0)
            self.assertIn('already holds the 1.3.0 release', run.stderr)
            self.assertEqual(snapshot(folder), before)


class ExamplePackGuard(unittest.TestCase):
    def test_a_bundled_example_pack_is_found_at_any_path(self):
        rule = 'data/familytree_wilder_wild/familytree/breeding_rules/mooblooms.json'
        for name in [rule, 'wilder-wild-breeding-rules/pack.mcmeta', 'examples/wilder-wild-breeding-rules/' + rule]:
            self.assertEqual(release_manifest.example_files(['fabric.mod.json', name]), [name])

    def test_the_mods_own_breeding_classes_are_not_example_files(self):
        self.assertEqual(release_manifest.example_files(
            ['com/egakh/familytree/breeding/BreedingRules.class', 'com/egakh/familytree/network/payloads/BreedingRulesPayload.class']), [])


class PreviewGameVersions(unittest.TestCase):
    def test_snapshots_publish_as_alpha(self):
        self.assertEqual(release_manifest.preview_type('26.4-snapshot-6'), 'alpha')

    def test_pre_releases_and_release_candidates_publish_as_beta(self):
        self.assertEqual(release_manifest.preview_type('26.4-pre-3'), 'beta')
        self.assertEqual(release_manifest.preview_type('26.4-rc-1'), 'beta')

    def test_releases_are_not_previews(self):
        for version in ['26.4', '26.3', '1.21.10']:
            self.assertIsNone(release_manifest.preview_type(version))

    def test_the_26_4_target_reads_its_game_version_from_gradle_properties(self):
        properties = (SCRIPTS.parent / 'gradle.properties').read_text()
        self.assertIn(release_manifest.GAME_VERSION_PROPERTIES['26.4'] + '=', properties)
        self.assertIn('26.4', release_manifest.TARGETS['fabric'])

    def test_a_fabric_preview_leaves_the_neoforge_jar_alone(self):
        properties = {'minecraft_26_4': '26.4-rc-1'}
        self.assertEqual(release_manifest.game_version('fabric', '26.4', properties), '26.4-rc-1')
        self.assertEqual(release_manifest.game_version('neoforge', '26.4', properties), '26.4')


class NeoForgeLoaders(unittest.TestCase):
    def test_the_manifest_names_the_loaders_the_build_uses(self):
        build = (SCRIPTS.parent / 'neoforge' / 'build.gradle').read_text()
        self.assertEqual(sorted(release_manifest.NEOFORGE), sorted(release_manifest.TARGETS['neoforge']))
        for target, loader in release_manifest.NEOFORGE.items():
            self.assertIn(f"'{target}': '{loader}'", build)

    def test_a_beta_loader_publishes_as_beta(self):
        self.assertEqual(release_manifest.release_type('neoforge', '26.4'), 'beta')
        self.assertEqual(release_manifest.release_type('neoforge', '26.3'), 'beta')
        self.assertEqual(release_manifest.release_type('neoforge', '26.2'), 'release')
        self.assertEqual(release_manifest.release_type('fabric', '26.4'), 'release')
        self.assertEqual(release_manifest.release_type('fabric', '26.4-snapshot-6'), 'alpha')


class CurseForgeFirstUploadGuard(unittest.TestCase):
    def test_a_missing_record_needs_the_flag(self):
        with tempfile.TemporaryDirectory() as root:
            with self.assertRaises(SystemExit) as refused:
                publish_curseforge.published_files(Path(root) / 'curseforge-published.json', False)
            self.assertIn('--first-upload', str(refused.exception))

    def test_the_flag_starts_an_empty_record(self):
        with tempfile.TemporaryDirectory() as root:
            self.assertEqual(publish_curseforge.published_files(Path(root) / 'curseforge-published.json', True), [])

    def test_an_existing_record_is_read(self):
        with tempfile.TemporaryDirectory() as root:
            record = Path(root) / 'curseforge-published.json'
            record.write_text(json.dumps([{'version': '1.3.0+26.3', 'id': 1, 'sha512': '0' * 128}]))
            self.assertEqual([item['version'] for item in publish_curseforge.published_files(record, False)],
                             ['1.3.0+26.3'])

    def test_the_flag_is_refused_when_a_record_exists(self):
        with tempfile.TemporaryDirectory() as root:
            record = Path(root) / 'curseforge-published.json'
            record.write_text('[]')
            with self.assertRaises(SystemExit):
                publish_curseforge.published_files(record, True)

    def test_the_script_stops_before_reading_the_token_or_uploading(self):
        with tempfile.TemporaryDirectory() as root:
            folder = release_folder(root, OTHER)
            before = snapshot(folder)
            run = subprocess.run([sys.executable, str(SCRIPTS / 'publish_curseforge.py'),
                                  '--manifest', str(folder / 'manifest.json')],
                                 capture_output=True, text=True, env=OFFLINE)
            self.assertNotEqual(run.returncode, 0)
            self.assertIn('does not exist', run.stderr)
            self.assertNotIn('Traceback', run.stderr)
            self.assertEqual(snapshot(folder), before)


if __name__ == '__main__':
    unittest.main()
