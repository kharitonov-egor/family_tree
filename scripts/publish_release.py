"""Publish one verified release to Modrinth, CurseForge, and Hangar. It only reports unless --publish is passed."""
import argparse
from pathlib import Path

import publish_curseforge
import publish_hangar
import publish_modrinth
from publish_common import required_secret, secret


def modrinth(args, publish):
    token = required_secret('MODRINTH_TOKEN') if args.publish else secret('MODRINTH_TOKEN')
    api = publish_modrinth.Modrinth(token)
    if token:
        print('Modrinth publisher:', api.request('GET', 'user')['username'])
    else:
        print('MODRINTH_TOKEN is not set, so only public versions were checked.')
    return publish_modrinth.publish_versions(api, args.manifest, args.quilt, publish)


def curseforge(args, publish):
    token = required_secret('CURSEFORGE_TOKEN') if args.publish else secret('CURSEFORGE_TOKEN')
    if not token:
        print("CURSEFORGE_TOKEN is not set, so CurseForge's version tags were not checked.")
    api = publish_curseforge.CurseForge(token) if token else None
    return publish_curseforge.upload_files(api, args.manifest, args.quilt, args.first_upload, publish)


def hangar(args, publish):
    api_key = required_secret('HANGAR_API_KEY') if args.publish else secret('HANGAR_API_KEY')
    api = publish_hangar.Hangar(api_key, secret('HANGAR_PROJECT') or publish_hangar.PROJECT)
    if api_key:
        api.authenticate()
    else:
        print('HANGAR_API_KEY is not set, so only public Hangar data was checked.')
    return publish_hangar.publish_plugin(api, args.manifest, publish)


PLATFORMS = {'modrinth': modrinth, 'curseforge': curseforge, 'hangar': hangar}


def run(platforms, args, publish):
    totals = {}
    for platform in platforms:
        print(f'\n{platform}:')
        results = PLATFORMS[platform](args, publish)
        totals[platform] = {status: sum(1 for _, found in results if found == status)
                            for status in ['present', 'uploaded', 'pending']}
    return totals


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manifest', type=Path, required=True, help='build/releases/<version>/manifest.json')
    parser.add_argument('--publish', action='store_true',
                        help='Upload. Without it the script checks every platform and uploads nothing.')
    parser.add_argument('--targets', nargs='+', choices=PLATFORMS, default=list(PLATFORMS),
                        help='Platforms to publish to. Default: all three.')
    parser.add_argument('--skip', nargs='+', choices=PLATFORMS, default=[], help='Platforms to leave out.')
    parser.add_argument('--quilt', action='store_true',
                        help='Also list Fabric files for Quilt, except the targets in release_manifest.NO_QUILT')
    parser.add_argument('--first-upload', action='store_true',
                        help='CurseForge only: this version has no curseforge-published.json yet. Check the '
                             "project's Files page first, because the upload token cannot list files.")
    args = parser.parse_args(argv)
    platforms = [platform for platform in PLATFORMS if platform in args.targets and platform not in args.skip]
    if not platforms:
        raise SystemExit('Every platform was skipped.')
    if not args.manifest.exists():
        raise SystemExit(f'{args.manifest} does not exist. Run scripts/release_manifest.py first.')
    print('Checking', ', '.join(platforms), 'before any upload.')
    totals = run(platforms, args, publish=False)
    if args.publish:
        print('\nEvery platform passed its checks. Uploading.')
        totals = run(platforms, args, publish=True)
    print()
    for platform, counts in totals.items():
        print(f'{platform}: {counts["uploaded"]} uploaded, {counts["present"]} already there, '
              f'{counts["pending"]} to upload')
    if not args.publish:
        print('Dry run. Nothing was uploaded. Add --publish to upload.')


if __name__ == '__main__':
    main()
