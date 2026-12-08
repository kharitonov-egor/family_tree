"""Check PlaceholderAPI placeholders and BlueMap markers on a real Paper server with a vanilla client.

Put the PlaceholderAPI and BlueMap jars for that Minecraft version in one folder and pass it with --plugins. The
script starts a disposable server through plugin_client_check.py's Session, lets BlueMap write its config, turns on
`placeholders` and `mapMarkers`, joins a client named Tester, summons wolves for Tester and for another owner, and
checks `papi parse` and BlueMap's live markers.json before and after `/familytree map on` and `off`. See docs/plugin.md.

    python scripts/plugin_integrations_check.py --minecraft 26.3 --plugins path/to/jars --display :93 --fresh
"""
import argparse
import json
from pathlib import Path
import re
import shutil
import sys
import time
import urllib.request
import uuid

sys.path.insert(0, str(Path(__file__).resolve().parent))
import plugin_client_check as pcc  # noqa: E402

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--minecraft', default='26.3')
    parser.add_argument('--plugins', type=Path, required=True, help='Folder with the PlaceholderAPI and BlueMap jars')
    parser.add_argument('--display', default=':93')
    parser.add_argument('--port', type=int, default=25793)
    parser.add_argument('--web-port', type=int, default=8193)
    parser.add_argument('--dir', type=Path)
    parser.add_argument('--fresh', action='store_true')
    options = parser.parse_args()

    run = options.dir or ROOT / 'paper' / 'run' / f'integrations-{options.minecraft}'
    args = argparse.Namespace(minecraft=options.minecraft, software='paper', server_jar=None, dir=run,
                              port=options.port, display=options.display)
    s = pcc.Session(args)
    plugins = s.server_dir / 'plugins'
    modern_names = pcc.version_tuple(options.minecraft) >= (1, 21, 5) if options.minecraft.startswith('1.') else True

    def name(text):
        return f'"{text}"' if modern_names else "'\"" + text + "\"'"

    def papi(placeholder):
        out = s.ask(f'papi parse Tester {placeholder}', 2)
        lines = [line for line in out.splitlines() if 'INFO]' in line and 'papi parse' not in line]
        return lines[-1].split('INFO]:', 1)[-1].strip() if lines else '<none>'

    def markers():
        try:
            url = f'http://127.0.0.1:{options.web_port}/maps/world/live/markers.json'
            with urllib.request.urlopen(url, timeout=10) as response:
                return json.dumps(json.load(response))
        except Exception as failure:
            return f'error: {failure}'

    def config(values):
        path = plugins / 'FamilyTree' / 'config.yml'
        text = path.read_text()
        for key, value in values.items():
            text, count = re.subn(rf'(?m)^{key}: .*$', f'{key}: {value}', text)
            if count != 1:
                raise SystemExit(f'{key} missing from {path}')
        path.write_text(text)

    if options.fresh:
        shutil.rmtree(run, ignore_errors=True)
    plugins.mkdir(parents=True, exist_ok=True)
    for jar in options.plugins.glob('*.jar'):
        shutil.copy(jar, plugins / jar.name)

    first = not (plugins / 'BlueMap' / 'core.conf').exists()
    s.start_server(fresh=first)
    if first:
        s.stop_server()
        core = plugins / 'BlueMap' / 'core.conf'
        core.write_text(core.read_text().replace('accept-download: false', 'accept-download: true'))
        web = plugins / 'BlueMap' / 'webserver.conf'
        web.write_text(re.sub(r'(?m)^port: \d+', f'port: {options.web_port}', web.read_text()))
        config({'placeholders': 'true', 'mapMarkers': 'true', 'mapMarkerSeconds': '10'})
        s.start_server(fresh=False)

    log = s.log()
    s.check('placeholders registered', 'Family Tree added its PlaceholderAPI placeholders' in log)
    s.check('BlueMap found', 'Family Tree found BlueMap' in log)
    s.check('no Family Tree errors at startup',
            'Error occurred while enabling FamilyTree' not in log and 'Family Tree could not' not in log)

    s.start_client()
    tester = uuid.UUID(re.search(r'UUID of player Tester is ([0-9a-f-]+)', s.log()).group(1))
    ints = [int.from_bytes(tester.bytes[i:i + 4], 'big', signed=True) for i in range(0, 16, 4)]
    owner = f'[I;{ints[0]},{ints[1]},{ints[2]},{ints[3]}]'
    s.console('gamemode creative Tester')
    s.console('tp Tester 0 -60 0')
    time.sleep(2)
    for x, pet in [(3.5, 'Biscuit'), (5.5, 'Twin'), (7.5, 'Twin')]:
        s.console(f'summon wolf {x} -60 3.5 {{NoAI:1b,Owner:{owner},CustomName:{name(pet)}}}')
    s.console(f'summon wolf 9.5 -60 3.5 {{NoAI:1b,Owner:[I;1,2,3,4],CustomName:{name("Rover")}}}')
    time.sleep(2)
    s.console('familytree scan')
    time.sleep(2)

    s.check('pets counts the player\'s three wolves', papi('%familytree_pets%') == '3')
    s.check('pets_living', papi('%familytree_pets_living%') == '3')
    location = papi('%familytree_location_Biscuit%')
    s.check('location of own pet', location == '4, -60, 4', location)
    s.check('dimension of own pet', papi('%familytree_dimension_Biscuit%') == 'minecraft:overworld')
    for pet in ['Rover', 'Twin', 'Nobody']:
        value = papi(f'%familytree_location_{pet}%')
        s.check(f'location of {pet} is empty', value == '', value)

    s.check('no markers before opt-in', 'familytree-pets' not in markers())
    s.chat('/familytree map on')
    time.sleep(8)
    optins = s.server_dir / 'world' / 'familytree-map-owners.txt'
    s.check('opt-in saved', optins.exists() and str(tester) in optins.read_text())
    shown = markers()
    s.check('BlueMap shows the owner\'s pets', 'familytree-pets' in shown and 'Biscuit' in shown and shown.count('"Twin"') >= 2,
            shown[:300])
    s.check('BlueMap hides the other player\'s pet', 'Rover' not in shown)
    s.chat('/familytree map off')
    time.sleep(8)
    s.check('opting out removes the markers', 'Biscuit' not in markers())

    config({'ownersCanLocate': 'false'})
    s.console('familytree reload')
    time.sleep(2)
    s.check('location empty without familytree.locate', papi('%familytree_location_Biscuit%') == '')
    s.chat('/familytree map on')
    time.sleep(3)
    s.check('map on refused without familytree.locate', str(tester) not in optins.read_text())
    config({'placeholders': 'false', 'ownersCanLocate': 'true'})
    s.console('familytree reload')
    time.sleep(2)
    value = papi('%familytree_pets%')
    s.check('reload removes the placeholders', value in ('%familytree_pets%', '<none>'), value)

    s.stop_client()
    s.stop_server()
    (run / 'integrations-check.txt').write_text('\n'.join(s.results) + '\n')
    print('\n'.join(s.results))
    sys.exit(0 if all(line.startswith('PASS') for line in s.results) else 1)


if __name__ == '__main__':
    main()
