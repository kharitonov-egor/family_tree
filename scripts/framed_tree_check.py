"""Check framed family trees on a dedicated Fabric server with three real clients.

    python scripts/framed_tree_check.py --minecraft 26.4 --loader 0.20.1 --fabric-api <jar> --display :77

Run `./gradlew :<minecraft>:build` first. The script starts a disposable server with scripts/plugin_server.py and
this build's jar, then:

1. joins the development client (`runDemo -PframeServer=frame`), which frames three wolves and hangs the tree,
2. joins a vanilla client through portablemc, which must see the tree, punch it down, pick the item up, and hang it,
3. joins a Fabric client with the Family Tree release from --previous-jar, which must stay connected and open its browser,
4. restarts the server with only --previous-jar and joins the development client, which must show no Frame button.

Steps 3 and 4 need --previous-jar, a Family Tree release jar for the same Minecraft version. Screenshots land in
<dir>/shots. Start an Xvfb display first, such as `Xvfb :77 -screen 0 1600x1000x24`.
"""
import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import signal
import subprocess
import sys
import time
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[1]
WALL_Z = 6


def offline_uuid(name):
    return uuid.UUID(bytes=hashlib.md5(f'OfflinePlayer:{name}'.encode()).digest(), version=3)


def owner_nbt(name):
    value = offline_uuid(name).int
    parts = [(value >> shift) & 0xFFFFFFFF for shift in (96, 64, 32, 0)]
    return '[I;' + ','.join(str(part - (1 << 32) if part >= 1 << 31 else part) for part in parts) + ']'


class Check:
    def __init__(self, args):
        self.args = args
        self.run = args.dir or ROOT / 'build' / f'framed-tree-check-{args.minecraft}'
        self.shots = self.run / 'shots'
        self.server_dir = self.run / 'server'
        self.log_path = self.run / 'server.log'
        self.results = []
        self.server = None
        self.client = None
        self.development = None
        self.env = {key: value for key, value in os.environ.items() if key != 'WAYLAND_DISPLAY'}
        self.env.update({'DISPLAY': args.display, 'SDL_VIDEODRIVER': 'x11', 'SDL_VIDEO_DRIVER': 'x11',
                         'DBUS_SESSION_BUS_ADDRESS': 'disabled:'})

    def launcher(self):
        jar = self.run / f'fabric-server-{self.args.minecraft}-{self.args.loader}.jar'
        if not jar.exists():
            url = f'https://meta.fabricmc.net/v2/versions/loader/{self.args.minecraft}/{self.args.loader}/{self.args.installer}/server/jar'
            urllib.request.urlretrieve(url, jar)
        return jar

    def start_server(self, name, family_tree_jar):
        mods = self.run / f'mods-{name}'
        shutil.rmtree(mods, ignore_errors=True)
        mods.mkdir(parents=True)
        shutil.copy(family_tree_jar, mods / family_tree_jar.name)
        shutil.copy(self.args.fabric_api, mods / self.args.fabric_api.name)
        self.server_dir = self.run / f'server-{name}'
        shutil.rmtree(self.server_dir, ignore_errors=True)
        self.log_offset = self.log_path.stat().st_size if self.log_path.exists() else 0
        self.server = subprocess.Popen([sys.executable, str(ROOT / 'scripts' / 'plugin_server.py'), '--minecraft', self.args.minecraft,
                                        '--software', 'fabric', '--dir', str(self.server_dir), '--port', str(self.args.port),
                                        '--server-jar', str(self.launcher()), '--mods', str(mods)],
                                       stdout=open(self.log_path, 'a'), stderr=subprocess.STDOUT)
        self.wait_log('Done (', 600)
        for command in ['forceload add -16 -16 15 15', 'fill -8 100 -6 8 100 7 smooth_stone', 'fill -8 101 -6 8 108 5 air',
                        f'fill -8 101 {WALL_Z} 8 108 {WALL_Z} spruce_planks', 'time set day', 'weather clear']:
            self.console(command)

    def stop_server(self):
        self.console('stop')
        self.server.wait(180)

    def console(self, command):
        with open(self.server_dir / 'console.fifo', 'w') as fifo:
            fifo.write(command + '\n')
        time.sleep(0.4)

    def log(self):
        with open(self.log_path, errors='replace') as log:
            log.seek(self.log_offset)
            return log.read()

    def wait_log(self, text, seconds):
        deadline = time.time() + seconds
        while time.time() < deadline:
            if text in self.log():
                return
            if self.server.poll() is not None:
                raise SystemExit(f'Server stopped. See {self.log_path}')
            time.sleep(0.5)
        raise SystemExit(f'Timed out waiting for "{text}". See {self.log_path}')

    def ask(self, command, wait=1.5):
        start = len(self.log())
        self.console(command)
        time.sleep(wait)
        return self.log()[start:]

    def count(self, selector):
        match = re.search(r'Test passed[.,] [Cc]ount: (\d+)', self.ask(f'execute if entity {selector}'))
        return int(match.group(1)) if match else 0

    def hung_frames(self):
        """Family Tree 1.7 hangs glow item frames, and earlier releases plain ones."""
        return self.count('@e[type=minecraft:item_frame]') + self.count('@e[type=minecraft:glow_item_frame]')

    def check(self, what, passed, detail=''):
        self.results.append(f'{"PASS" if passed else "FAIL"} {what}' + (f' ({detail})' if detail and not passed else ''))
        print(self.results[-1], flush=True)

    def wolves(self, owner, names):
        for index, name in enumerate(names):
            self.console(f'summon minecraft:wolf {index * 2 - 6} 101 -3 {{Owner:{owner_nbt(owner)},Sitting:1b,PersistenceRequired:1b,'
                         f'CustomName:"{name}"}}')
        time.sleep(1)

    # Clients

    def development_client(self, mode):
        """The Gradle demo runner writes its verdict to build/demo-<minecraft>/demo-result.txt."""
        game = ROOT / 'build' / f'demo-{self.args.minecraft}'
        game.mkdir(parents=True, exist_ok=True)
        (game / 'demo-result.txt').unlink(missing_ok=True)
        shutil.rmtree(game / 'screenshots', ignore_errors=True)
        (game / 'options.txt').write_text('guiScale:2\ntutorialStep:none\nonboardAccessibility:false\nskipMultiplayerWarning:true\n'
                                          'joinedFirstServer:true\nsoundCategory_master:0.0\npauseOnLostFocus:false\n')
        gradle = subprocess.Popen(['./gradlew', '--no-daemon', '--console=plain', f':{self.args.minecraft}:runDemo', '-Pdemo',
                                   f'-PframeServer={mode}', f'-PdemoServer=127.0.0.1:{self.args.port}', '-PdemoUser=Framer'],
                                  cwd=ROOT, env=self.env, stdout=open(self.run / f'development-client-{mode}.log', 'w'),
                                  stderr=subprocess.STDOUT, start_new_session=True)
        self.development = gradle
        self.wait_log('Framer joined the game', 600)
        for command in ['tp Framer 0.5 101 2.5 0 0', 'gamemode survival Framer', 'give Framer minecraft:map 16']:
            self.console(command)
        gradle.wait(600)
        result = game / 'demo-result.txt'
        text = result.read_text().strip() if result.exists() else 'no result'
        for shot in sorted((game / 'screenshots').glob('frame-server-*.png')):
            shutil.copy(shot, self.shots / shot.name)
        return text

    def start_client(self, version, name, mods=()):
        game = self.run / f'game-{name}'
        shutil.rmtree(game / 'mods', ignore_errors=True)
        (game / 'mods').mkdir(parents=True)
        for jar in mods:
            shutil.copy(jar, game / 'mods' / jar.name)
        (game / 'options.txt').write_text('onboardAccessibility:false\nguiScale:2\nlang:en_us\npauseOnLostFocus:false\n'
                                          'renderDistance:4\nsimulationDistance:5\nmaxFps:30\ntutorialStep:none\n'
                                          'skipMultiplayerWarning:true\njoinedFirstServer:true\nsoundCategory_master:0.0\n')
        self.game = game
        self.client = subprocess.Popen(['portablemc', '--main-dir', str(Path.home() / '.cache' / 'pmc'), 'start', version,
                                        '--mc-dir', str(game), '-u', name, '--join-server', '127.0.0.1',
                                        '--join-server-port', str(self.args.port), '--resolution', '1280x720', '--jvm-arg=-Xmx2G'],
                                       stdout=open(self.run / f'client-{name}.log', 'w'), stderr=subprocess.STDOUT, env=self.env)
        self.wait_log(f'{name} joined the game', 900)
        time.sleep(10)

    def stop_client(self):
        if self.client and self.client.poll() is None:
            for pid in subprocess.run(['pgrep', '-f', str(self.game)], capture_output=True, text=True).stdout.split():
                subprocess.run(['kill', pid])
            self.client.wait(60)

    def xdo(self, *args):
        return subprocess.run(['xdotool', *args], env=self.env, capture_output=True, text=True).stdout.strip()

    def focus(self):
        """26.x clients map a hidden utility window too, so take the largest window named Minecraft."""
        tree = subprocess.run(['xwininfo', '-root', '-children'], env=self.env, capture_output=True, text=True).stdout
        best, area = '', 0
        for match in re.finditer(r'(0x[0-9a-f]+) "(Minecraft[^"]*)".*?(\d+)x(\d+)\+', tree):
            size = int(match.group(3)) * int(match.group(4))
            if 'Hidden' not in match.group(2) and size > area:
                best, area = match.group(1), size
        if best:
            self.xdo('windowfocus', '--sync', best)

    def click(self, button):
        self.focus()
        self.xdo('click', button)
        time.sleep(1.5)

    def shot(self, name):
        subprocess.run(['import', '-window', 'root', str(self.shots / f'{name}.png')], env=self.env)

    # Scenarios

    def framed_by_the_development_client(self):
        self.wolves('Framer', ['Moss', 'Fern', 'Clover'])
        self.console('familytree pair Moss Fern Clover')
        verdict = self.development_client('frame')
        self.check('the client mod frames a family and hangs it on a dedicated server', verdict.startswith('PASS'), verdict)
        self.frames = self.hung_frames()
        self.check('the server holds the tree as item frames', self.frames >= 2, str(self.frames))

    def carries_one_map(self):
        """The drop sometimes lands within reach and the player has it before the server can count it."""
        return 'Found 1 matching' in self.ask('clear Viewer minecraft:filled_map 0')

    def seen_by_a_vanilla_client(self):
        self.start_client(self.args.minecraft, 'Viewer')
        for command in ['gamemode survival Viewer', 'tp Viewer 0.5 101 1.0 0 -9']:
            self.console(command)
        time.sleep(6)
        self.shot('vanilla-sees-the-tree')
        self.console('tp Viewer 0.5 101 3.2 0 0')
        time.sleep(2)
        self.click('1')
        left = self.hung_frames()
        drops = self.count('@e[type=minecraft:item]')
        caught = drops == 0 and self.carries_one_map()
        self.check('a punch from a vanilla client takes the whole tree down as one item', left == 0 and (drops == 1 or caught),
                   f'{left} frames, {drops} items on the ground, {int(caught)} caught by the player')
        self.shot('vanilla-took-it-down')
        self.console('execute as Viewer at @e[type=minecraft:item,limit=1] run tp @s ~ ~ ~')
        time.sleep(3)
        self.check('the vanilla player picks the framed tree up', self.carries_one_map())
        self.console('tp Viewer 0.5 101 3.2 0 0')
        time.sleep(2)
        self.click('3')
        hung = self.hung_frames()
        self.check('a vanilla client hangs the tree again with a right click', self.frames > 0 and hung == self.frames, f'{hung} of {self.frames} frames')
        self.console('tp Viewer 0.5 101 1.0 0 -9')
        time.sleep(4)
        self.shot('vanilla-hung-it-again')
        self.stop_client()

    def joined_by_the_previous_release(self):
        self.wolves('Oldie', ['Rex'])
        self.start_client(f'fabric:{self.args.minecraft}:{self.args.loader}', 'Oldie', [self.args.previous_jar, self.args.fabric_api])
        self.console('tp Oldie 0.5 101 1.0 0 -9')
        time.sleep(5)
        self.shot('previous-release-sees-the-tree')
        self.focus()
        self.xdo('key', 'h')
        time.sleep(4)
        self.shot('previous-release-browser')
        online = 'Oldie' in self.ask('list')
        problems = [line for line in self.log().splitlines() if 'Oldie lost connection' in line or 'Oldie left the game' in line]
        self.check('a client with the previous Family Tree release stays connected and opens its browser', online and not problems,
                   '; '.join(problems) or 'not online')
        self.stop_client()

    def older_server(self):
        self.start_server('previous', self.args.previous_jar)
        self.wolves('Framer', ['Moss', 'Fern', 'Clover'])
        verdict = self.development_client('outdated')
        self.check('the client mod shows no Frame button on a server with the previous release', verdict.startswith('PASS'), verdict)
        self.stop_server()

    def play(self):
        self.shots.mkdir(parents=True, exist_ok=True)
        build = sorted((ROOT / 'versions' / self.args.minecraft / 'build' / 'libs').glob('familytree-*[!s].jar'))
        build = [jar for jar in build if not jar.name.endswith('-sources.jar')]
        if not build:
            raise SystemExit(f'Run ./gradlew :{self.args.minecraft}:build first')
        try:
            self.start_server('build', build[0])
            self.framed_by_the_development_client()
            self.seen_by_a_vanilla_client()
            if self.args.previous_jar:
                self.joined_by_the_previous_release()
            self.stop_server()
            if self.args.previous_jar:
                self.older_server()
        finally:
            self.stop_client()
            if self.development and self.development.poll() is None:
                os.killpg(self.development.pid, signal.SIGTERM)
            if self.server and self.server.poll() is None:
                self.stop_server()
        (self.run / 'results.txt').write_text('\n'.join(self.results) + '\n')
        failed = [result for result in self.results if result.startswith('FAIL')]
        print(f'{len(self.results) - len(failed)} passed, {len(failed)} failed. Screenshots: {self.shots}')
        sys.exit(1 if failed else 0)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--minecraft', default='26.4')
    parser.add_argument('--loader', default='0.20.1', help='Fabric Loader for the server and the previous-release client')
    parser.add_argument('--installer', default='2.0.1', help='Fabric installer version that builds the server launcher')
    parser.add_argument('--fabric-api', type=Path, required=True, help='Fabric API jar for this Minecraft version')
    parser.add_argument('--previous-jar', type=Path, help='A Family Tree release jar without framed trees, such as 1.5.0')
    parser.add_argument('--display', required=True, help='An Xvfb display, such as :77')
    parser.add_argument('--port', type=int, default=25733)
    parser.add_argument('--dir', type=Path)
    Check(parser.parse_args()).play()


if __name__ == '__main__':
    main()
