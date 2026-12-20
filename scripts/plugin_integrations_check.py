"""Check PlaceholderAPI placeholders, BlueMap markers, and LuckPerms nodes on a real server with a vanilla client.

For Paper, Purpur, or Spigot, put the PlaceholderAPI, BlueMap, and LuckPerms jars for that Minecraft version in one
folder and pass it with --plugins. For Fabric, pass its server launcher with --server-jar and a folder with the mod,
Fabric API, BlueMap, and LuckPerms with --mods. The script skips the checks of an integration whose jar is missing and
lists it as SKIP, and stops if the folder has none of them.

It starts a new disposable server through plugin_client_check.py's Session, lets BlueMap write its config, turns on
`placeholders` and `mapMarkers`, and joins a client named Tester who isn't an operator. It summons animals for Tester
and a wolf for another owner, then checks `papi parse`, BlueMap's live markers around `/familytree map on` and `off` and
after a restart, and every `familytree.*` node while LuckPerms denies or grants it. See docs/plugin.md.

    python scripts/plugin_integrations_check.py --minecraft 26.3 --plugins path/to/jars --display :93
    python scripts/plugin_integrations_check.py --minecraft 26.4 --software fabric --server-jar fabric-server.jar \\
        --mods path/to/mods --display :93
"""
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import urllib.request
import uuid

sys.path.insert(0, str(Path(__file__).resolve().parent))
import plugin_client_check as pcc  # noqa: E402

ROOT = Path(__file__).resolve().parents[1]
OWN_ANIMALS = [('wolf', 3.5, 'Biscuit'), ('wolf', 5.5, 'Twin'), ('wolf', 7.5, 'Twin'), ('wolf', 11.5, 'Juniper'),
               ('horse', 14.5, 'Comet')]
STRANGERS_WOLF = 9.5
TESTER = uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:Tester').digest(), version=3)

# Each node with a command that needs it and part of the reply when the player may run it.
OWNER_NODES = [
    ('scan', '/familytree scan', 'scan complete'),
    ('locate', '/familytree locate Biscuit', 'Biscuit is at'),
    ('parents', '/familytree unpair Biscuit', 'Cleared parent links for Biscuit'),
    ('age', '/familytree setage Biscuit 0', 'Set Biscuit to 0 days old'),
    ('breed', '/familytree breed Biscuit Juniper', 'inbreeding coefficient'),
    ('map', '/familytree map on', 'now show on the web map'),
    ('use', '/familytree list', 'Tracked animals'),
]
OPERATOR_NODES = [
    ('others.view', '/familytree info Rover', 'generation:'),
    ('others.manage', '/familytree locate Rover', 'Rover is at'),
    ('prune', '/familytree prune deceased', 'nothing was removed'),
    ('reload', '/familytree reload', 'Reloaded Family Tree settings'),
    ('settings', '/familytree settings', 'Family Tree settings from'),
]
REFUSALS = {'others.view': ["No record for 'Rover'"], 'others.manage': ["Only a pet's owner or a server operator"]}
# A family page's buttons in the bottom row, where an empty slot shows the same pane as the browser's first page at BROWSER_PANE.
BUTTONS = {'Locate': 47, 'Rename': 48, 'Show relatives': 45}
BACK, CLOSE = 46, 52


class Integrations(pcc.Session):
    def __init__(self, options):
        super().__init__(options)
        self.fabric = options.software == 'fabric'
        self.web_port = options.web_port
        self.jars = options.mods if self.fabric else options.plugins
        self.bluemap = self.server_dir / ('config/bluemap' if self.fabric else 'plugins/BlueMap')
        self.settings = self.server_dir / ('config/familytree-server.properties' if self.fabric else 'plugins/FamilyTree/config.yml')
        self.opt_ins = self.server_dir / 'world' / 'familytree-map-owners.txt'
        self.result = self.run / 'integrations-check.txt'
        self.integrations = ['bluemap', 'luckperms'] if self.fabric else ['placeholderapi', 'bluemap', 'luckperms']

    def has(self, name):
        return any(name in jar.name.lower() for jar in self.jars.glob('*.jar'))

    def configure(self, values):
        text = self.settings.read_text()
        for key, value in values.items():
            text, count = re.subn(rf'(?m)^{key}(: |=).*$', rf'{key}\g<1>{value}', text)
            if count != 1:
                raise SystemExit(f'{key} missing from {self.settings}')
        self.settings.write_text(text)

    def reload(self, values):
        self.configure(values)
        self.console('familytree reload')
        time.sleep(2)

    def prepare(self):
        shutil.rmtree(self.server_dir, ignore_errors=True)
        if not self.fabric:
            plugins = self.server_dir / 'plugins'
            plugins.mkdir(parents=True, exist_ok=True)
            for jar in self.jars.glob('*.jar'):
                shutil.copy(jar, plugins / jar.name)
        self.start_server(fresh=True)
        self.stop_server()
        if self.has('bluemap'):
            core, web = self.bluemap / 'core.conf', self.bluemap / 'webserver.conf'
            core.write_text(core.read_text().replace('accept-download: false', 'accept-download: true'))
            web.write_text(re.sub(r'(?m)^port: \d+', f'port: {self.web_port}', web.read_text()))
        self.configure({'mapMarkers': 'true', 'mapMarkerSeconds': '10'})
        if self.has('placeholderapi'):
            self.configure({'placeholders': 'true'})
        self.start_server(fresh=False)

    def until(self, condition, seconds=25):
        deadline = time.time() + seconds
        while not condition():
            if time.time() > deadline:
                return False
            time.sleep(1)
        return True

    def heard(self, action, wait=1.0):
        """What Tester's chat shows while `action` runs and shortly after."""
        start = self.client_log.stat().st_size
        action()
        time.sleep(wait)
        with open(self.client_log, errors='replace') as log:
            log.seek(start)
            return ' / '.join(line.split('[CHAT] ', 1)[1].strip() for line in log if '[CHAT] ' in line)

    def summon(self, kind, x, name, owner):
        quoted = f'"{name}"' if pcc.version_tuple(self.minecraft) >= (1, 21, 5) else "'\"" + name + "\"'"
        self.console(f'summon {kind} {x} -60 3.5 {{NoAI:1b,Tame:1b,Owner:[I;{owner}],CustomName:{quoted}}}')

    # PlaceholderAPI

    def papi(self, placeholder):
        out = self.ask(f'papi parse Tester {placeholder}', 2)
        lines = [line for line in out.splitlines() if 'INFO]' in line and 'papi parse' not in line]
        return lines[-1].split('INFO]:', 1)[-1].strip() if lines else '<none>'

    def check_placeholders(self):
        count = str(len(OWN_ANIMALS))
        self.check('placeholders count the player\'s animals',
                   self.papi('%familytree_pets%') == count and self.papi('%familytree_pets_living%') == count)
        location = self.papi('%familytree_location_Biscuit%')
        self.check('placeholder gives an own pet\'s location', location == '4, -60, 4', location)
        self.check('placeholder gives an own pet\'s dimension', self.papi('%familytree_dimension_Biscuit%') == 'minecraft:overworld')
        for pet, why in [('Rover', 'another player\'s pet'), ('Twin', 'a shared name'), ('Nobody', 'an unknown name')]:
            value = self.papi(f'%familytree_location_{pet}%')
            self.check(f'placeholder is empty for {why}', value == '', value)
        self.reload({'ownersCanLocate': 'false'})
        self.check('placeholder is empty without familytree.locate', self.papi('%familytree_location_Biscuit%') == '')
        self.reload({'placeholders': 'false', 'ownersCanLocate': 'true'})
        value = self.papi('%familytree_pets%')
        self.check('a reload removes the placeholders', value in ('%familytree_pets%', '<none>'), value)

    # BlueMap

    def web(self, path):
        with urllib.request.urlopen(f'http://127.0.0.1:{self.web_port}/{path}', timeout=10) as response:
            return json.load(response)

    def pets(self):
        """The labels of Family Tree's live markers on every map, or None while BlueMap doesn't answer."""
        try:
            maps = [self.web(f'maps/{name}/live/markers.json') for name in self.web('settings.json')['maps']]
            return sorted(marker['label'] for markers in maps for group in markers.values()
                          for key, marker in group['markers'].items() if key.startswith('familytree-'))
        except (OSError, ValueError, KeyError):
            return None

    def shows_pets(self):
        return self.pets() == sorted(name for _, _, name in OWN_ANIMALS)

    def shows_none(self):
        return self.pets() == []

    def stays_empty(self, seconds=20):
        """Family Tree updates the markers at most 15 seconds after a change, so an empty map has to outlast that."""
        return not self.until(lambda: not self.shows_none(), seconds)

    def opted_in(self):
        return self.opt_ins.exists() and str(TESTER) in self.opt_ins.read_text()

    def check_markers(self):
        self.check('BlueMap shows no pets before an opt-in', self.until(lambda: self.pets() is not None, 180) and self.stays_empty())
        said = self.heard(lambda: self.chat('/familytree map on'))
        self.check('/familytree map on saves the opt-in', 'now show on the web map' in said and self.opted_in(), said)
        self.check('BlueMap shows the owner\'s pets', self.until(self.shows_pets), self.pets())
        self.check('BlueMap hides the other player\'s pet', 'Rover' not in (self.pets() or ['Rover']))
        self.chat('/familytree map off')
        self.check('/familytree map off removes the markers', self.until(self.shows_none) and not self.opted_in())
        self.reload({'ownersCanLocate': 'false'})
        said = self.heard(lambda: self.chat('/familytree map on'))
        self.check('map on is refused with ownersCanLocate off', self.refused('map', said) and not self.opted_in(), said)
        self.reload({'ownersCanLocate': 'true'})

    def check_markers_after_restart(self):
        self.chat('/familytree map on')
        self.until(self.opted_in)
        self.stop_client()
        self.stop_server()
        self.start_server(fresh=False)
        self.check('the opt-in survives a restart with its owner offline', self.until(self.shows_pets, 180))

    # LuckPerms

    def node(self, path, value=None):
        """True grants a node, False denies it, and None leaves it to Family Tree's default."""
        change = 'unset' if value is None else 'set'
        self.console(f'lp user Tester permission {change} familytree.{path}' + ('' if value is None else f' {str(value).lower()}'))
        time.sleep(2)

    def refused(self, path, reply):
        if path in REFUSALS:
            texts = REFUSALS[path]
        elif self.fabric and path == 'use':
            texts = ['Unknown or incomplete command', 'Incorrect argument for command']
        else:
            texts = [f"You don't have permission for that (familytree.{path})."]
        return any(text in reply for text in texts)

    def family_page(self, shot):
        """The buttons of BUTTONS that the first pet's family page shows. Back where the browser has its filter, and the same Close, prove the page is open."""
        browser = f'{shot}-browser'
        self.chat('/familytree')
        self.move(20, 20)
        self.shot(browser)
        self.slot(0)
        self.move(20, 20)
        self.shot(shot)
        self.key('Escape')
        if self.same_slot(shot, BACK, BACK, browser) or not self.same_slot(shot, CLOSE, CLOSE, browser):
            return 'no family page'
        return [name for name, slot in BUTTONS.items() if not self.same_slot(shot, pcc.BROWSER_PANE, slot, browser)]

    def action_bar(self, shot):
        """Counts bright pixels where the action bar draws its text. Grass alone has none."""
        self.look(OWN_ANIMALS[-1][1], 3.5)
        time.sleep(4)
        self.shot(shot)
        x, y = self.point(pcc.WIDTH / pcc.GUI_SCALE / 2 - 160, pcc.HEIGHT / pcc.GUI_SCALE - 74)
        result = subprocess.run(['convert', str(self.shots / f'{shot}.png'), '-crop', f'640x28+{x}+{y}', '+repage', '-colorspace', 'Gray',
                                 '-threshold', '85%', '-format', '%[fx:w*h*mean]', 'info:'], capture_output=True, text=True)
        return float(result.stdout)

    def check_nodes(self):
        for path, command, allowed in OWNER_NODES:
            self.node(path, False)
            reply = self.heard(lambda: self.chat(command))
            self.check(f'LuckPerms denies familytree.{path}', self.refused(path, reply) and allowed not in reply, reply)
            self.node(path)
            reply = self.heard(lambda: self.chat(command))
            self.check(f'familytree.{path} is allowed again once unset', allowed in reply, reply)
        for path, command, allowed in OPERATOR_NODES:
            reply = self.heard(lambda: self.chat(command))
            self.check(f'familytree.{path} is refused by default', self.refused(path, reply) and allowed not in reply, reply)
            self.node(path, True)
            reply = self.heard(lambda: self.chat(command))
            self.check(f'LuckPerms grants familytree.{path}', allowed in reply, reply)
        for path, _, _ in OPERATOR_NODES:
            self.node(path)

        shown = self.family_page('nodes-family')
        self.check('the chest menu has Locate, Rename, and Show relatives by default', shown == list(BUTTONS), shown)
        self.node('rename', False)
        self.node('relatives', False)
        shown = self.family_page('nodes-family-denied')
        self.check('LuckPerms denies familytree.rename and familytree.relatives', shown == ['Locate'], shown)
        self.node('rename')
        self.node('relatives')
        self.node('menu', False)
        reply = self.heard(lambda: self.chat('/familytree menu'))
        self.check('LuckPerms denies familytree.menu', self.refused('menu', reply), reply)
        self.node('menu')

        self.console('clear Tester')
        self.console(f'give Tester {self.name_tag("familytree").replace("name_tag", "stick", 1)}')
        self.look(OWN_ANIMALS[0][1], 3.5)
        self.node('linkingstick', False)
        reply = self.heard(self.use)
        self.check('LuckPerms denies familytree.linkingstick', self.refused('linkingstick', reply), reply)
        self.node('linkingstick')
        reply = self.heard(self.use)
        self.check('familytree.linkingstick is allowed again once unset', 'Selected Biscuit as' in reply, reply)
        self.console('clear Tester')

        bright = self.action_bar('nodes-appraise')
        self.check('looking at a horse shows its stats by default', bright > 100, bright)
        self.node('appraise', False)
        bright = self.action_bar('nodes-appraise-denied')
        self.node('appraise')
        again = self.action_bar('nodes-appraise-again')
        self.check('LuckPerms denies familytree.appraise until it is unset', bright == 0 and again > 100, f'{bright}, then {again}')

    def check_map_node(self):
        self.chat('/familytree map on')
        shown = self.until(self.shows_pets)
        self.node('map', False)
        self.check('an online owner who loses familytree.map leaves BlueMap', shown and self.until(self.shows_none) and self.opted_in())
        self.node('map')
        self.check('the markers return with familytree.map', self.until(self.shows_pets))
        self.chat('/familytree map off')
        self.node('locate', False)
        said = self.heard(lambda: self.chat('/familytree map on'))
        self.check('map on is refused without familytree.locate', self.refused('locate', said) and not self.opted_in(), said)
        self.node('locate')

    def play(self):
        self.results += [f'SKIP {name}, no jar in {self.jars}' for name in self.integrations if not self.has(name)]
        self.prepare()
        log = self.log()
        if self.has('placeholderapi'):
            self.check('placeholders registered', 'Family Tree added its PlaceholderAPI placeholders' in log)
        if self.has('bluemap'):
            self.check('BlueMap found', 'Family Tree found BlueMap' in log)
        self.check('no Family Tree errors at startup',
                   'Error occurred while enabling FamilyTree' not in log and 'Family Tree could not' not in log)

        self.start_client()
        owner = ','.join(str(int.from_bytes(TESTER.bytes[i:i + 4], 'big', signed=True)) for i in range(0, 16, 4))
        self.console('gamemode creative Tester')
        self.console('time set day')
        self.console('tp Tester 0 -60 0')
        time.sleep(2)
        for kind, x, name in OWN_ANIMALS:
            self.summon(kind, x, name, owner)
        self.summon('wolf', STRANGERS_WOLF, 'Rover', '1,2,3,4')
        time.sleep(2)
        self.console('familytree scan')
        time.sleep(2)

        if self.has('placeholderapi'):
            self.check_placeholders()
        if self.has('bluemap'):
            self.check_markers()
        if self.has('luckperms'):
            self.check_nodes()
            if self.has('bluemap'):
                self.check_map_node()
        if self.has('bluemap'):
            self.check_markers_after_restart()


def main():
    parser = pcc.session_parser()
    parser.set_defaults(display=':93', port=25793)
    parser.add_argument('--plugins', type=Path, help='Paper, Purpur, Spigot: folder with the integration jars')
    parser.add_argument('--web-port', type=int, default=8193)
    options = parser.parse_args()
    if (options.mods if options.software == 'fabric' else options.plugins) is None:
        parser.error('Fabric needs --mods, and the other servers need --plugins')
    name = 'integrations' if options.software == 'paper' else f'integrations-{options.software}'
    options.dir = options.dir or ROOT / 'paper' / 'run' / f'{name}-{options.minecraft}'

    s = Integrations(options)
    if not any(s.has(name) for name in s.integrations):
        parser.error(f'{s.jars} has no jar of {", ".join(s.integrations)}')
    s.run.mkdir(parents=True, exist_ok=True)
    s.result.unlink(missing_ok=True)
    finished = False
    try:
        try:
            s.play()
        finally:
            try:
                s.stop_client()
            finally:
                if s.server and s.server.poll() is None:
                    s.stop_server()
        finished = True
    finally:
        passed = finished and not any(line.startswith('FAIL') for line in s.results)
        s.results.append('RESULT PASS' if passed else 'RESULT FAIL')
        s.result.write_text('\n'.join(s.results) + '\n')
        print('\n'.join(s.results))
    sys.exit(0 if passed else 1)


if __name__ == '__main__':
    main()
