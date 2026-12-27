# Runtime validation

`./gradlew buildAll --no-parallel` builds twelve Fabric targets, nine NeoForge, and one Forge target, and runs the shared JUnit suite for each. Install JDK 17, JDK 21, and JDK 25. The 1.20.1 tests and development runs use JDK 17. Tests cover saved records, names, ancestry, ownership, PNG exports, byte-bounded snapshot pages, parent validation, horse stat units checked against the Minecraft Wiki's values, variant inheritance and rarity, animal categories, tracking settings, the farm limit and cleanup order, large farm layouts, and portrait transparency, the relations the world highlight names, and the relatives reply's range, cap, and permission filter. `WireFormatTest` expects the same payload bytes on every target, which checks the 1.20.1 codec backport against Minecraft's codecs.

The development mods under `src/smoke` and `src/demo` never enter release jars. Their runners fail the Gradle task when the expected PASS file is missing. Use disposable worlds under `build/`. Never use a normal game directory, and never copy a newer Minecraft world into an older target.

## Dedicated server checks

Enable the runner with `-Psmoke`. Fabric uses `build/smoke-<minecraft>/`; NeoForge uses `build/smoke-neoforge-<minecraft>/`; Forge uses `build/smoke-forge-<minecraft>/`. Prepare each directory with an accepted Minecraft EULA and these local-only settings:

```properties
level-name=smoke
server-ip=127.0.0.1
server-port=0
online-mode=false
view-distance=3
simulation-distance=3
spawn-protection=0
```

```sh
./gradlew :1.20.1:runSmoke :1.21.1:runSmoke :1.21.4:runSmoke :1.21.5:runSmoke :1.21.8:runSmoke :1.21.10:runSmoke :1.21.11:runSmoke -Psmoke --no-parallel
./gradlew :26.1.1:runSmoke :26.1.2:runSmoke :26.2:runSmoke :26.3:runSmoke :26.4:runSmoke -Psmoke --no-parallel
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.1
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.4
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.5
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.8
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.10
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=1.21.11
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=26.2
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=26.3
./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=26.4
./gradlew -p forge runSmoke -Psmoke -Pminecraft=1.20.1
```

The runner adds tame wolves, invokes Minecraft's breeding method, and checks entity-load discovery, the breeding mixin, inherited ownership, edit permissions, renaming, and death records. It kills a wolf through Minecraft's own `die`, which fires the loader's death event, and adds a saved copy with the same UUID. The record must stay dead while the wolf is dying and while Minecraft rejects the copy, which only NeoForge and Forge announce, and turn alive when the copy joins. A living wolf that an old save calls dead must turn alive when it loads, and one that loads with no health must not. It then adds owned horses and a llama, breeds a foal, and checks the recorded stats at discovery, birth, and unload. A camel and an ownerless skeleton horse must stay unrecorded. A horse that gets an owner and then `setTamed(true)` while it stands in the world, the way another mod tames one, must be recorded in the same tick, and a horse that hasn't joined the world must not. Then it checks animals other than pets: a wild cow and a cow bred without a player stay out, a player's sheep breeding records the lamb and both parents for the breeder with mixed wool colors, a recorded family keeps growing without a player, an added axolotl keeps its color, and every vanilla variant reads and applies on the running Minecraft version. It rewrites `config/familytree-server.properties` to check a disabled category, the farm limit, and opt-in cleanup with its backup, then restores the file. It makes a framed tree of six maps, checks that a wall too small or a protected clicked block hangs none of it, that a click at the wall's top corner hangs it in glow frames 1 block lower and 1 block left, and that a click on that tree hangs nothing over it. Then it hangs the tree where it was aimed. Then it takes the tree down through Minecraft's own code five times, by damage, a removed wall block, a piston move, an explosion, and damage with entity drops off, and checks that every frame is gone each time and that one item drops, or none with the game rule off. It writes the map numbers to `frame-smoke.txt`, and a second run on the same world checks that those maps kept their colors and stayed locked through the restart. On NeoForge it last runs `/familytree list` for one player who may use Family Tree and one denied `familytree.use`, and fails if the second gets the list. It writes `smoke-result.txt` and stops the server. The first death check calls the shared handler. The separate gameplay run checks a real Fabric death event.

For an upgrade test, copy a previous release's Family Tree data into a disposable world for the same Minecraft version and preserve its save path. To create horse history with an older release, run its jar on a Fabric dedicated server, `forceload` a few chunks, and summon owned horses, for example `summon minecraft:horse 0 -60 0 {Tame:1b,Owner:[I;1,2,3,4],InLove:600}` twice. AI breeding records a foal. Swap in the new jar, let the chunks load, and check `/familytree info` for the retained parents and filled-in stats. Use `-PsmokeHistory=<expected-count>` to require retained records before creating new pets. Every 1.20.1 and 1.21.x target uses `smoke/data/familytree.dat`; 26.x worlds use `smoke/dimensions/minecraft/overworld/data/familytree/familytree.dat`.

Every 1.21.x target reads the 1.21.1 file in place, without an import step. 1.21.1 and 1.21.4 load it through Minecraft's older `SavedData.Factory`, and 1.21.5 and newer through `SavedDataType`. To check an upgrade, run the 1.21.1 smoke on a fresh world, copy its `smoke` folder into the newer target's smoke directory, such as `build/smoke-1.21.10/` or `build/smoke-neoforge-1.21.4/`, and run that smoke with `-PsmokeHistory` set to the number of records the 1.21.1 run created. Repeat the copy from 1.21.4 to 1.21.5 to cross the change in save API. Copying that world on into `build/smoke-26.1.1/` checks the one-time 26.x import. A 1.20.1 world upgrades to 1.21.1 the same way: copy its `smoke` folder into `build/smoke-1.21.1/` and run that smoke with `-PsmokeHistory`.

## Client and network checks

Enable the runner with `-Pdemo`. Put a matching disposable world at `build/demo-<minecraft>/saves/Family Tree demo/`, `build/demo-neoforge-<minecraft>/saves/Family Tree demo/`, or `build/demo-forge-<minecraft>/saves/Family Tree demo/`. A Minecraft window opens during the run. To make a 1.20.1 world without copying a newer one, start the vanilla 1.20.1 server jar with `level-name=Family Tree demo` and `level-type=minecraft\:flat`, stop it with `stop`, and copy the world folder.

```sh
./gradlew :1.20.1:runDemo :1.21.1:runDemo :1.21.4:runDemo :1.21.5:runDemo :1.21.8:runDemo :1.21.10:runDemo :1.21.11:runDemo -Pdemo --no-parallel
./gradlew :26.1.1:runDemo :26.1.2:runDemo :26.2:runDemo :26.3:runDemo :26.4:runDemo -Pdemo --no-parallel
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.1
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.4
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.5
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.8
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.10
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.11
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=26.2
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=26.3
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=26.4
./gradlew -p forge runDemo -Pdemo -Pminecraft=1.20.1
```

The runner tests a real snapshot, captures `browser-onboarding.png` and the read-only example family in `example-tree.png`, checks that the example has no Rename, Locate, Export, Frame, Open folder, Add or Edit parents, Refresh, Plan breeding, or Waypoint button, and tests the discovery round trip. It then displays a staged example for browser, tree, portrait, and export checks. It opens Getting started, chooses a different parent in the picker, confirms through the real network, and verifies the server's saved parent ID. Last, it scrolls a thirty-pet list and sends clicks through the browser's own click handler, once on a row and once on the example card, and checks that each opens the right tree. Screenshots and `demo-result.txt` go into the test directory. Test GUI scale 2 and a compact scale such as 4.

On this laptop, Minecraft 26.3 crashed in the Intel OpenGL driver before opening the world. Its Vulkan client passed. Use `-PgraphicsBackend=vulkan` with the 26.3 demo to select that backend explicitly. A crash can cause Minecraft to reset its saved graphics preference. This override affects only the development run.

## First session

```sh
./gradlew :26.3:runDemo -Pdemo -Ponboarding
./gradlew -p neoforge runDemo -Pdemo -Ponboarding -Pminecraft=26.3
./gradlew -p forge runDemo -Pdemo -Ponboarding -Pminecraft=1.20.1
```

The onboarding runner clears the demo world's Family Tree records and captures `onboarding-empty.png`. It then adds three owned wolves with unknown parents to the server's history and captures `onboarding-near-empty.png`, the example family in `onboarding-example-tree.png`, and `/familytree menu` with the cursor over the info item in `onboarding-menu-info.png`. In between it opens Settings, turns **Show example family** off, and checks that the browser drops the example and keeps the Add parents line, then turns it on again and checks that the example is back. `onboarding-settings.png`, `onboarding-settings-off.png`, and `onboarding-example-off.png` show those steps. The scene uses no API newer than 1.4.0, so copying `src/demo` into an older checkout captures the same steps from that release. 1.4.0 has no example family and 1.4.1 no setting for it, so `demo-result.txt` says which of the two the build lacks.

### Tree screen layout

```sh
./gradlew :26.4:runDemo -Pdemo -PtreeScreen
./gradlew -p forge runDemo -Pdemo -PtreeScreen -Pminecraft=1.20.1
```

The tree screen runner replaces the demo world's records with eight owned horses over four generations and captures, at the GUI scale in `options.txt`: the example family, Ember's tree with its stats panel, the **More...** drawer when the window is short enough to have one, the status after **Frame**, the parent editor, the rename dialog, the horse species view, and both pages of a species view of 80 horses, whose page arrows may sit in the drawer. Files are named `tree-s<scale>-*.png`. Run it once with `guiScale:4` and once with `guiScale:2` at 1600x1000, and once with `-PdemoWindow=854x480`. The runner presses buttons by their label and reads no field added after 1.6.0, so copying `TreeScreenCapture` and its two lines in `DemoClient` and `build.gradle` into a 1.6.0 checkout captures the same scenes before a change.

## Animals other than pets

```sh
./gradlew :26.3:runDemo -Pdemo -Panimals
./gradlew -p neoforge runDemo -Pdemo -Panimals -Pminecraft=1.21.1
```

The animal runner names four sheep and a blue axolotl with real name tags, which records them for the player through the name tag hook. It feeds the sheep wheat in two pens, and vanilla AI breeds a pink lamb from red and white parents and a purple lamb from blue and red parents. It also feeds two frogs slime balls, which records both frogs for the player because frog spawn hatches later without parents. The client must receive both lambs with their wool colors, the pink lamb's `mixed` origin saved at birth, the frogs, and the axolotl through the network. It opens the browser and the pink lamb's tree, exports it, and opens the axolotl's tree. `python scripts/build_media.py --animals build/demo-26.3` copies the export and screens into `docs/`. Each run clears the demo world's Family Tree records first.

To check a modded animal, put the mod's jar in the run directory's `mods/` folder and name the species and its breeding food:

```sh
./gradlew -p neoforge runDemo -Pdemo -Panimals -PmoddedAnimal=naturalist:deer -PmoddedFood=minecraft:apple -Pminecraft=1.21.1
```

The same steps then run with four deer: name tags, feeding, AI breeding, both babies with their parents over the network, the tree, and the export. Naturalist 2.0.7 for NeoForge 1.21.1 passed this check. [Animals from other mods](#animals-from-other-mods) checks every animal of a mod at once.

```sh
./gradlew :26.3:runDemo -Pdemo -Pfarm
```

The farm runner fences 400 cows, sheep, pigs, and chickens, feeds every one, and waits for vanilla AI breeding to finish. It writes `perf-result.txt` with the save encoding time and compressed size, the snapshot build time, page count, and bytes, a cleanup backup's time and size, the snapshot round trip, and frame rates for the world, a text-only screen, the browser, and the sheep forest. It then adds synthetic records, labeled as such, until the history holds 5,000 unnamed farm animals and measures again. Frame rates under Xvfb come from software rendering and depend on the machine's load, so compare each screen with the text-only screen from the same run.

## Real gameplay capture

```sh
./gradlew :26.2:runDemo -Pdemo -Pgameplay
```

This runner sets up named vanilla wolves in a disposable scene. Feeding uses vanilla interaction methods; the wolves' normal AI produces the puppy. The mod must record the actual child and parents. A real damage event kills one parent. The runner then requests the actual family through the network and exports it. No synthetic AnimalRecord creates that family.

This is an automated demonstration scene, not footage from a long-running survival world. The older three-generation example is staged data and remains labeled as an example.

```sh
./gradlew :26.3:runDemo -Pdemo -Phorses
./gradlew -p neoforge runDemo -Pdemo -Phorses -Pminecraft=1.21.1
./gradlew :1.20.1:runDemo -Pdemo -Phorses
./gradlew -p forge runDemo -Pdemo -Phorses -Pminecraft=1.20.1
```

The horse runner tames two vanilla horses, feeds them golden carrots, and waits for AI breeding. The client must receive the foal's and parents' stats through the network. It rides a camel to check that the rider becomes its owner, sorts the browser by speed, opens the foal's tree, and exports it. Then it stands next to the foal, aims at it, and checks that the client received an appraisal whose ▲, ▼, or no marker for each stat matches the foal's live stats against both parents' records on the server. Last, it rides Comet with the view turned up to the sky and checks that the ridden mount's line arrives after the dismount hint. Then it raises the foal's speed above both parents' and lowers its health below both, and checks for ▲ on speed and ▼ on health. It ends on the settings and help screens. `horses-appraisal-look.png`, `horses-appraisal-ride.png`, and `horses-appraisal-markers.png` show the action bar, and `demo-result.txt` ends with the lines the client built. Each run clears the demo world's Family Tree records first, so use a disposable world. `python scripts/build_media.py --horses build/demo-26.3` copies the tree screenshot and the export into `docs/`.

```sh
./gradlew :26.3:runDemo -Pdemo -Pplanner
./gradlew :1.20.1:runDemo -Pdemo -Pplanner
./gradlew -p neoforge runDemo -Pdemo -Pplanner -Pminecraft=1.21.1
```

The planner runner fences five pens and breeds seven horses, a donkey, and two llamas through four generations with golden carrots, hay bales, and vanilla AI breeding. Between rounds it moves each planned pair into a pen, resets breeding cooldowns, and grows and tames the foals so they can breed in the next round. The game picks every stat. The runner checks each foal's recorded stats against the planner's range for its actual parents and fails if one falls outside. `planner-result.txt` lists every foal with its range, most likely value, and chance to beat both parents, and counts how many foals beat both parents next to the planner's expected count. The runner then selects one card in the tree and Shift-clicks another through the screen's own click handling, opens the planner from **Plan breeding**, checks that the pair are half siblings, opens **Best pairs** and its top pair, plans a mule and a llama pair, and runs `/familytree breed`. Last, it opens `/familytree menu` and clicks Quill, **Plan breeding**, and Sorrel with real inventory clicks, and checks that the plan opens as a book. Each step's screen goes into `screenshots/`, and `planner-clip-*.png` frames cover the planner walk-through at ten frames a second.

```sh
./gradlew :26.3:runDemo -Pdemo -Prules
./gradlew :1.20.1:runDemo -Pdemo -Prules
./gradlew -p neoforge runDemo -Pdemo -Prules -Pminecraft=26.3
./gradlew -p forge runDemo -Pdemo -Prules -Pminecraft=1.20.1
```

The breeding rules runner stages two horses with fixed speed, jump, and health and two named frogs, then captures the planner for both pairs, **Best pairs**, and pages of the chest menu's plan book as `rules-*.png`. Fixed stats make its screenshots comparable between builds. Last, it installs a data pack with a horse rule while the planner is open and runs `/reload`, then removes the pack while **Best pairs** is open and reloads again. Both screens must show the new odds without being reopened, and `rules-reload-*.png` shows them before and after. On 1.4.1 this step fails, because that release sends changed rules only with the browser's next snapshot.

Run the scene once without rules and once with a [breeding rule](breeding-rules.md) data pack in the demo world's `datapacks/` folder. A pack with these three files under `data/demo/familytree/breeding_rules/` changes both captures, and the server should skip `broken.json` with a warning:

```text
# frogs.json
{ "species": "minecraft:frog", "variants": [{ "parents": ["*", "*"], "offspring": { "$parents": 2, "$other": 1 } }] }
# horses.json
{ "species": "minecraft:horse", "stats": { "speed": { "type": "uniform", "min": 0.2, "max": 0.45 } } }
# broken.json
{ "species": "minecraft:horse", "variants": [{ "parents": ["*", "*"], "offspring": { "white/none": -1 } }] }
```

Give the pack a `pack.mcmeta` whose format matches the game version, such as `{"pack": {"description": "Breeding rule demo", "min_format": 121, "max_format": 121}}` for 26.3.

On Linux without a free display, run the client under Xvfb: `xvfb-run -a -s "-screen 0 1600x1000x24" ./gradlew ...`. Unset `WAYLAND_DISPLAY` first so the window cannot open on a desktop session. Minecraft 26.3 opens its window through SDL; set `SDL_VIDEO_DRIVER=x11` so SDL uses Xvfb. To test GUI scale 4, set `guiScale:4` in the run directory's `options.txt`. Fabric runners take `-PdemoWindow=1280x720` for a smaller window. Minecraft lowers the GUI scale until the screen is at least 320x240, so 1280x720 runs at scale 3 even with `guiScale:4`. Before trusting a run, read `DISPLAY` from the game process's `/proc/<pid>/environ` to confirm it uses the Xvfb display.

### Breeding rules for a modded animal

Put the mod and its dependencies in the run directory's `mods/` folder and the data pack in the demo world's `datapacks/` folder. Then name the species and two variants to plan:

```sh
./gradlew :26.3:runDemo -Pdemo -Prules -PmoddedAnimal=wilderwild:moobloom -PmoddedVariants=wilderwild:dandelion,wilderwild:poppy
./gradlew -p neoforge runDemo -Pdemo -Prules -PmoddedAnimal=wilderwild:moobloom -PmoddedVariants=wilderwild:dandelion,wilderwild:poppy -Pminecraft=26.2
```

The runner names one animal after each variant, taming it first when its species can be tamed because a name tag doesn't record a wild pet, captures the planner and `/familytree breed`, feeds the pair `-PmoddedFood` (wheat by default), and captures the tree of the baby that vanilla AI breeds. Then it takes every variant in the game's registries that the species accepts. For each pair of variants it calls the mod's `getBreedOffspring` 2,000 times, with each animal as the first parent half the time, and compares the babies with the client planner's odds. `rules-modded-odds.txt` has one line per pair. The run fails when the planner has no odds for a pair, when an outcome's count is more than five standard deviations from its odds, or when a baby has a variant the planner leaves out. Five standard deviations is a wide margin: an outcome planned at 50% passes from 44.4% to 55.6%, and one planned at 1.2% or less passes even if the mod never breeds it. Raise `BABIES` in `ModdedRulesCapture` before you trust it for rare variants.

The run also fails unless every pair's odds come from a breeding rule. For a species whose odds are built into Family Tree, such as the Wilder Wild moobloom since 1.6.0, add `-PbuiltInOdds` and leave the data pack out. The run then fails if a rule answers for any pair, and still compares every pair with the babies. For a species the planner should have no odds for, add `-PwithoutRule`. The run then fails if the planner has odds for any pair, and the file shows what the mod breeds, which helps when you write a rule. `-PscreensOnly` stops after the three screenshots and checks nothing, which lets the same scene run on a build that can't read the variant.

The runner takes variants from a registry, or the numbers from 0 for a mod that numbers them, as Critters and Companions and Alex's Mobs do.

A mod can ask for a newer loader than the one Family Tree builds against. A demo run takes `-PdemoLoader=0.19.5` for Fabric Loader, `-PdemoFabricApi=0.160.0+26.2` for the Fabric API of the target with that suffix, and `-PdemoNeoForge=26.3.0.95` for NeoForge. Release builds ignore all three.

Rerun it when Wilder Wild updates, before you change `ModdedOdds` or the `description` or `max_format` of the [example pack](breeding-rules.md#example-pack-for-wilder-wild). For 1.5.0 these runs passed with the example pack, with odds from its rule for all 120 pairs of the 15 mooblooms:

| Game | Wilder Wild | FrozenLib |
| --- | --- | --- |
| Fabric 26.3 | 4.3.3 | 3.0.3 |
| Fabric 26.2 | 4.3.3 | 3.0.3 |
| Fabric 26.1.2 | 4.2.9 | 2.4.4 |
| NeoForge 26.3, loader 26.3.0.84 | 4.3.3 | 3.0.3 |
| NeoForge 26.2, loader 26.2.0.88 | 4.3.3 | 3.0.3 |

For 1.6.0 these runs passed with `-PbuiltInOdds` and no data pack. The planner had odds for all 120 pairs, none from a rule, and 2,000 calves per pair fit them:

| Game | Wilder Wild | FrozenLib |
| --- | --- | --- |
| Fabric 26.3 | 4.3.3 | 3.0.3 |
| Fabric 26.2 | 4.3.3 | 3.0.3 |
| Fabric 26.1.2 | 4.2.9 | 2.4.4 |
| Fabric 1.21.11 | 4.2.4 | 2.3 |
| Fabric 1.21.10 | 4.2.1 | 2.3 |
| Fabric 1.21.8 | 4.2.1 | 2.2.4 |
| Fabric 1.21.5 | 4.2.1 | 2.2.4 |
| Fabric 1.21.4 | 4.2.1 | 2.2.4 |
| Fabric 1.21.1 | 4.2.1 | 2.2.4 |
| NeoForge 26.3, loader 26.3.0.95 | 4.3.3 | 3.0.3 |
| NeoForge 26.2, loader 26.2.0.88 | 4.3.3 | 3.0.3 |

One more run on NeoForge 26.3 had the example pack in the world's `datapacks/` folder and no flag. All 120 pairs took their odds from the pack's rule, so a pack that is already installed still answers first.

Wilder Wild 3.0.7.2 for 1.20.1 has no moobloom, and the mod has NeoForge builds only for 26.2 and 26.3. Minecraft 26.1.1 takes the same Wilder Wild jar as 26.1.2 and was not run on its own. Wilder Wild had no 26.4 build on Modrinth on 2026-12-19.

FrozenLib 3.0.3 crashes at startup on 26.3.0.37-beta, the NeoForge 26.3 version that `neoforge/build.gradle` uses. Run 26.3 with `-PdemoNeoForge=26.3.0.95`.

## Animals from other mods

The sweep runner checks every animal of one mod in one run. Name the mod's namespace:

```sh
./gradlew -p forge runDemo -Pdemo -Psweep=alexsmobs -Pminecraft=1.20.1
./gradlew -p neoforge runDemo -Pdemo -Psweep=naturalist -Pminecraft=1.21.1
./gradlew :26.3:runDemo -Pdemo -Psweep=naturalist -PdemoLoader=0.19.5
```

On Fabric and NeoForge, put the mod and its libraries in the run directory's `mods/` folder. Forge 1.20.1 mods use SRG names and a development run uses Mojang's, so a jar in `mods/` crashes there. Put those jars in `build/demo-forge-1.20.1/extra-mods/`, and the Forge build remaps them like the integration mods.

The runner builds a glass pen for every entity type in the namespace that is an `Animal`. In each pen it:

1. Summons 24 animals and notes which variants Family Tree reads, then adds every registry ID the species accepts and, for a mod that numbers its variants, every number from 0.
2. Keeps two adults with different variants and feeds them the first item they accept as food, through `mobInteract` as a player would.
3. Waits 20 seconds for the mod's own AI to breed them, and notes whether Family Tree recorded the baby and both parents.
4. Notes whether a pair without a baby already has both parents recorded, as after an egg, then calls the game's `spawnChildFromBreeding` on it.
5. Calls the mod's `getBreedOffspring` 2,000 times for each pair of up to eight variants, with each animal as the first parent half the time, and compares the babies with the planner's odds. Where the planner has no odds it breeds 400 babies for three pairs, to show what the mod does.

`sweep-<mod>.txt` in the run directory has every species, and `sweep-world.png`, `sweep-babies.png`, and `sweep-browser.png` show the pens and the browser. The run fails when a pair's babies are more than five standard deviations from the planner's odds. A species that doesn't breed in its pen is not a failure, because many need water, a nest, or more than 20 seconds. Read the report for those.

### Results for 1.6.0

Each row is one sweep of 1.6.0 on 2026-12-19. Every sweep ended with no pair outside the planner's odds. The Livestock Overhaul row ran after the merge with main's SWEM work. The four Forge 1.20.1 rows ran again after the review fixes below and are the numbers shown. The other seven Naturalist rows ran while tortoises still had built-in odds, so their 45 pairs include six tortoise pairs that 1.6.0 no longer predicts.

| Mod | Loader and game | Animal species | Babies recorded | Bred by the mod's AI | Pairs that fit the odds |
| --- | --- | --- | --- | --- | --- |
| Naturalist 2.0.9 | Forge 1.20.1, 47.4.28 | 36 | 27 | 17 | 39 |
| Naturalist 2.0.9 | Fabric 1.20.1, Loader 0.19.5 | 36 | 27 | 18 | 45 |
| Naturalist 2.0.7 | Fabric 1.21.1, Loader 0.19.3 | 36 | 27 | 17 | 45 |
| Naturalist 2.0.7 | NeoForge 1.21.1, 21.1.252 | 36 | 27 | 18 | 45 |
| Naturalist 2.0.7 | Fabric 26.2, Loader 0.19.5, Fabric API 0.160.0 | 36 | 27 | 18 | 45 |
| Naturalist 2.0.7 | NeoForge 26.2, 26.2.0.88 | 36 | 27 | 17 | 45 |
| Naturalist 2.0.7 | Fabric 26.3, Loader 0.19.5 | 36 | 27 | 18 | 45 |
| Naturalist 2.0.7 | NeoForge 26.3, 26.3.0.95 | 36 | 27 | 18 | 45 |
| Critters and Companions 2.7.2 | Forge 1.20.1, 47.4.28 | 14 | 13 | 13 | 112 |
| Friends&Foes 5.0.9 | Forge 1.20.1, 47.4.28 | 5 | 2 | 2 | 0 |
| Alex's Mobs 1.22.9 | Forge 1.20.1, 47.4.28 | 60 | 54 | 47 | 15 |
| DragN's Livestock Overhaul 4.0.2 | NeoForge 1.21.1, 21.1.252 | 19 | 15 | 2 | 0 |

Naturalist on Fabric 1.20.1, 26.2, and 26.3 asks for Fabric Loader 0.19.5, Naturalist on Fabric 26.2 for Fabric API 0.160.0, and Naturalist on NeoForge 26.3 for NeoForge 26.3.0.95, so those runs used the overrides above. The Forge sweeps ran with all four mods and their libraries loaded together: Citadel 2.6.3, Architectury 9.2.14, YetAnotherConfigLib 3.6.6, and GeckoLib 4.8.6. Critters and Companions, Friends&Foes, and Alex's Mobs were tested on Forge 1.20.1 only.

Babies that the direct call recorded but the AI didn't are species that hadn't bred within 20 seconds in a glass pen. Which species those are changes from run to run.

#### Naturalist

Naturalist behaves the same on all eight rows.

- Family Tree reads a variant for every animal. Five species have several looks and breed a baby: crab, giant isopod, hedgehog, rat, and tiger. The browser shows "Tiger · White tiger", and the tree and planner show "White tiger". The baby takes one parent's look, 50% each, and all 39 pairs fit.
- A species with one look has a variant named after itself, such as `naturalist:bear`. Family Tree saves it and shows no text for it. A plain tiger gets no text either.
- Birds, lizards, snakes, and jungle scorpions have several looks and show them, but the mod breeds no baby for them, so the planner has no odds.
- Butterflies breed caterpillars. The caterpillar is recorded with both butterflies as parents, and the planner has no odds.
- Alligators, ostriches, snails, and tortoises lay an egg. The player who fed them gets both parents' records, as with turtles, and the sweep report says so before the direct call. The hatchling has no recorded parents.
- Tortoises have three looks and no planner odds. `Tortoise.createEggBlockState` writes the laying tortoise's look into the egg, and `TortoiseEggBlock` hatches that look. The tortoise whose goal runs first lays the egg, so the game's tick order decides it. The mod's `getBreedOffspring` flips a coin, but its `EggLayingBreedGoal` never calls it, and the sweep's direct call did, which is why the first 1.6.0 build listed tortoises at 50% each.
- Ants, caterpillars, desert scorpions, fireflies, and great white sharks never bred, by AI or by the direct call.
- Anglerfish, bass, blobfish, catfish, clams, dragonflies, jellyfish, piranhas, rays, starfish, and vultures are not `Animal` entities and can't breed, so Family Tree never records them.

#### Critters and Companions

- All 13 breeding species bred through the mod's AI, and Family Tree recorded each baby with both parents: ferret, jumping spider, ladybug, leaf insect, otter, red panda, roly poly, sea bunny, shima enaga, snail, stag beetle, stick bug, and weevil.
- The mod numbers its looks from 0 and has no names for them, so Family Tree saves the number and shows "Variant 1" for 0. Eight species have several: ferret 2, jumping spider 8, leaf insect 3, roly poly 7, sea bunny 3, snail 3, stag beetle 6, and stick bug 3. The baby takes one parent's look, 50% each, and all 112 pairs fit.
- The dragonfly didn't breed in the pen and the direct call gave no baby.
- Koi fish and dumbo octopuses are not `Animal` entities.

#### Friends&Foes

- Mooblooms and glares bred through the mod's AI and were recorded with both parents.
- Family Tree reads the moobloom's flower, such as "Buttercup". The mod's jar ships one flower, the buttercup, and takes any others from data packs, so the sweep had no mixed pair to sample. The planner's odds, one parent's flower at 50% each, come from reading `MoobloomEntity.getBreedOffspring` in the mod's jar. A player can change a moobloom's flower by feeding it one, so the tree explains a calf's flower only from the origin saved at birth.
- Crabs and penguins lay eggs through the mod's own brain tasks, `CrabBreedTask` and `PenguinBreedTask`, which never reach the game's breeding methods. Family Tree records neither the parents nor the hatchling. Recording them needs a mixin into Friends&Foes itself, which would break with the mod's next refactor, so 1.6.0 leaves them out. Name tags and the linking stick still work.
- The mauler has no breeding food and never breeds.
- Barnacles, copper golems, iceologers, illusioners, rascals, tuff golems, and wildfires are not `Animal` entities.

#### Alex's Mobs

- 47 of 60 species bred through the mod's AI in the pens and were recorded with both parents. Seven more were recorded only through the direct call. Caimans, crocodiles, platypuses, and terrapins lay eggs on their own, and the player who fed them gets both parents' records. Mimic octopuses, orcas, and shoebills didn't breed within 20 seconds in a dry glass pen.
- The mod numbers the looks of ten species. Family Tree saves the number and shows "Variant 1" for 0: banana slug, capuchin monkey, emu, enderiophage, hummingbird, mantis shrimp, orca, rain frog, seal, and toucan.
- The planner has odds for three of them, and all 15 pairs fit. A baby mantis shrimp gets one of the three looks at random whatever its parents have. Hummingbird and seal babies always get the first look.
- Banana slugs, capuchin monkeys, emus, rain frogs, and toucans give the baby the look of the parent whose breeding code runs. The sweep saw exactly 200 of 400 babies for each parent because it alternates the first parent. In the game, the order the two animals tick in decides it, so the planner shows no odds for them.
- Enderiophages, leafcutter ants, spectres, sunbirds, and tarantula hawks gave no baby, by AI or by the direct call. The mod's `getBreedOffspring` returns nothing for them. Tarantula hawks still breed. The mod ends the pair's love and sets both on cooldown, so the player who fed them gets both parents' records, as with an egg.
- Froststalkers refused the pork chop in the pen, so the sweep set them in love without a player. Family Tree records nothing for animals that breed with no player involved, and it recorded nothing here.
- Looks that the mod keeps as separate true-or-false fields, such as a white tiger, are not variants and Family Tree doesn't read them. Each one would need code for that species.
- Fish, squid, and the other water creatures the report lists are not `Animal` entities.

#### DragN's Livestock Overhaul

[The SWEM notes](#other-mods-that-add-horse-coats) tested this mod's horse before 1.6.0 could read numbered looks, so the sweep ran on the merged code, with GeckoLib 4.9.6 and Patchouli 1.21.1-93.

- All 19 animal species number their looks through a public `getVariant()`. Family Tree saves the number and shows "Variant 1" for 0. That includes `dragnlivestock:o_horse`, which had no coat text before the merge. The mod's overlay and breed are separate fields, and Family Tree doesn't read them.
- Grubs and bees bred through the mod's AI. 13 more species were recorded through the direct call. Caribou, camels, donkeys, horses, llamas, rabbits, and unicorns refused the food the sweep offered. Farm goats, cows, mountain goats, mooshrooms, pigs, and sheep took it and didn't breed within 20 seconds in the pen.
- Family Tree recorded no baby for mooblooms, chickens, frogs, and mules, by AI or by the direct call.
- The planner has no odds for the mod. Of 400 sampled babies from a mixed pair, 5% to 19% got a number neither parent has, so one parent's look at 50% each doesn't fit.
- Horses, donkeys, llamas, and unicorns keep their speed, jump, and health in the browser.
- SWEM and Realistic Horse Genetics horses never reach this reader. `EntityVariants` skips it for a species that `ModdedTraits` reads, so their coat text is what the SWEM notes describe. Neither mod ran again on the merged code.

#### Saves, the protocol, and vanilla animals

These ran on 2026-12-19. `buildAll` and the smokes ran again on the code with the review fixes. The save check ran before those fixes, which change no saved field.

- `buildAll` passed on all 22 mod targets and the plugin, with the unit tests on each.
- Server smokes passed on Fabric 26.3, 1.21.1, and 1.20.1, NeoForge 1.21.1 and 26.2, and Forge 1.20.1. They cover vanilla pets, horses, and farm animals. The fox and turtle goals and two stand-in mod goals run through `BreedGoal.tick()`, where the new hook sits. A stand-in that breeds nothing leaves its pair unrecorded, and one that ends the pair's love, as an egg layer does, records both parents.
- A species with no offspring. When the game's breeding gets no baby it changes nothing, so both animals stay in love and the goal breeds them again every three seconds. Family Tree records nothing for a pair that is still in love with no cooldown after `breed()`. None of the four mods has such a species with a breeding goal. Naturalist's birds, lizards, and snakes and the sunbird in Alex's Mobs have no `BreedGoal`. Every egg layer above ends the pair's love in its own `breed()`, which the mods' bytecode shows and the Forge sweeps confirm.
- `BreedGoalMixin`'s two injects are optional. If another mod replaces `BreedGoal.tick()`, the game still starts and eggs from breeding goals record nothing. The smoke's stand-in egg check fails when the injects don't apply.
- A portrait whose model throws while drawing is dropped, and the card shows the pet's initial from then on. On 1.20.1 to 1.21.5 that covers the whole draw. From 1.21.6 the game draws portraits after the screen, so only a failure while it reads the model's state is caught. No mod in these tests throws, so no live run reached the fallback. Asked for look 9999 with `-PmoddedVariants=0,9999 -PscreensOnly`, a Critters and Companions ferret doesn't keep the number, and Family Tree leaves the look it had.
- Saves: two `familytree.dat` files that this code wrote on 1.20.1, each on a Fabric 1.20.1 dedicated server. One holds 81 Naturalist records with variants such as `naturalist:black_panther`, the other a Critters and Companions family with the variants `0` and `1`. This build, the published 1.5.0, 1.4.1, and 1.4.0 jars, and this build again each started on the file, listed every record, and cleared or restored one child's parents, which makes that version write the whole file. After every step the other records were identical, and no build wrote a `familytree.dat.unreadable-*` copy. 1.5.0 and older print a numbered variant as its number, such as `variant: 1`.
- Protocol 4: this change adds no channel and no field, and `WireFormatTest` and the plugin's `WireParityTest` passed with the same bytes. No older client joined a server for it. An older client gets the new variant strings in the existing `variant_id` field and shows them as 1.5.0 does on the server console above.
- The demo source compiles on every Fabric and NeoForge target and on Forge 1.20.1.
- After the merge with main's SWEM work, `buildAll` passed again on all 22 targets and the plugin. The same six server smokes passed with main's taming check and the stand-in goals in one run. The smoke source compiles on the other nine Fabric and seven NeoForge targets, and the demo source on eight Fabric targets, seven NeoForge targets, and Forge 1.20.1. The sweeps above, the Wilder Wild runs, and the save check didn't run again, apart from the Livestock Overhaul sweep.

## Mount appraisal

The horse runner above covers the client mod in singleplayer. A real client and server cover the rest. On 26.3, start a Fabric or Paper dedicated server with `online-mode=false` and the release jar or plugin, and join it with one client that has the mod and one without, as in [Several players](#several-players-permission-mods-and-server-mods).

- Summon a wild horse, a donkey, a llama, and a camel. Look at each within 8 blocks: both clients show speed, jump, and health in the action bar, the llama leads with chest slots, the camel says its stats are fixed, and nothing shows past 8 blocks or through a wall. Tall grass and flowers between the player and the mount don't hide the line.
- Tame and breed two horses. Look at the foal: each stat shows green ▲ when it beats both parents, red ▼ when it trails both, and nothing otherwise. Compare with the foal's tree.
- Ride a tamed horse. The dismount hint shows first, then the stats for five seconds.
- With `viewPolicy=OWN_ONLY`, look at the other player's tamed horse: no line on either client. With `EVERYONE_ALL` the line shows, and a parent owned by a third player counts as unknown. No line ever contains a coordinate or a name.
- Turn **Mount stats in the action bar** off in the mod's settings: the modded client shows nothing and sends no request. Set `mountAppraisal=false` and run `/familytree reload`: the unmodded client stops too, operators included, and the modded client gets a NOT_ALLOWED reply and shows nothing.
- Run `/familytree appraise off` on each client. The unmodded one loses the line within three seconds, keeps that choice after a server restart, and its UUID is in `familytree-appraisal-off.txt` in the world folder. The modded one gets a message that points to its own setting, and the file doesn't change. `scripts/plugin_client_check.py` covers the unmodded part on the mod and the plugin.
- Add Jade to the modded client: looking at a horse shows only Jade's tooltip, and riding still shows the action bar line.
- Join the 26.3 server with a 1.4.0 client: it never asks for appraisals, and the server sends it the action bar line because the client doesn't listen on the appraisal channel.

For 26.4, run `./gradlew :26.4:runDemo -Pdemo -Phorses`, then repeat the list above with a 26.4 server and clients. 26.4 changed nothing the appraisal uses: `AbstractHorse` attributes, `ClientboundSetActionBarTextPacket`, and the overlay call that `WorldRelatives` already adapts for 26.2 and newer.

## Framed family tree

```sh
./gradlew :26.4:runDemo -Pdemo -Pframe
./gradlew :1.21.1:runDemo -Pdemo -Pframe
./gradlew :1.20.1:runDemo -Pdemo -Pframe
./gradlew -p neoforge runDemo -Pdemo -Pframe -Pminecraft=1.21.1
./gradlew -p neoforge runDemo -Pdemo -Pframe -Pminecraft=26.4
./gradlew -p forge runDemo -Pdemo -Pframe -Pminecraft=1.20.1
```

The runner puts the player in survival mode with 16 empty maps in front of a plank wall and stages a wolf family of three generations. It presses **Frame**, waits for the server's item, and checks the status line and that the tree's maps were paid for. The client then sends its own item use on the wall. The runner checks that every map hangs on the wall and the item is gone, that a right click turns no map and uses no held item, and that a punch takes the whole tree down as one item, which it hangs again. Then it presses **Frame** with four empty maps left and checks that the server refuses with the number of maps the tree takes. Last it switches to creative mode, fills all 36 inventory slots, and presses **Frame** again. A creative inventory with no free slot deletes any item it is given, so the runner checks that the tree is in the player's hand and that the server threw the item it replaced. Screenshots `frame-01` to `frame-07`, `frame-09-needs-maps.png`, `frame-10-creative-full-inventory.png`, and a `frame-seq-*` sequence go into the test directory.

Run the same command again without deleting the world. The runner finds the tree on the wall, captures `frame-08-after-restart.png`, and checks that every frame still holds a locked map with a picture.

The runner calls the client's item use directly and never sends mouse events. `scripts/framed_tree_check.py` covers real clicks, other clients, and the previous release on a dedicated Fabric server:

```sh
./gradlew :26.4:build
Xvfb :77 -screen 0 1600x1000x24 &
python scripts/framed_tree_check.py --minecraft 26.4 --loader 0.20.1 --display :77 \
  --fabric-api <fabric-api jar for 26.4> --previous-jar <familytree-1.5.0+26.4.jar>
```

It needs `portablemc`, `xdotool`, and ImageMagick's `import`. The development client frames three wolves and hangs the tree on the server (`-PframeServer=frame`). A vanilla client then joins, and the script screenshots what it sees, punches the tree with a real left click, picks the item up, and hangs it with a real right click. A Fabric client with the release from `--previous-jar` joins next and must stay connected and open its browser. Last, the server restarts with only that release and the development client must show no **Frame** button (`-PframeServer=outdated`). Screenshots land in `build/framed-tree-check-<minecraft>/shots`.

## Relatives in the world

```sh
./gradlew :26.4:runDemo -Pdemo -Prelatives
./gradlew :26.3:runDemo -Pdemo -Prelatives
./gradlew :1.21.8:runDemo -Pdemo -Prelatives
./gradlew :1.20.1:runDemo -Pdemo -Prelatives
./gradlew -p neoforge runDemo -Pdemo -Prelatives -Pminecraft=1.21.1
./gradlew -p neoforge runDemo -Pdemo -Prelatives -Pminecraft=26.2
./gradlew -p neoforge runDemo -Pdemo -Prelatives -Pminecraft=26.3
./gradlew -p neoforge runDemo -Pdemo -Prelatives -Pminecraft=26.4
./gradlew -p forge runDemo -Pdemo -Prelatives -Pminecraft=1.20.1
```

The relatives runner fences a pen and tames horses for the player. Golden carrots and vanilla AI breeding produce three generations: Comet and Dusk have Ember and Willow, Comet and Mira have Pip, and Ember and Sable have Spark and Flint. The runner skips the five-minute breeding cooldown and the foals' growing time with `setAge(0)`, and tames Ember the way a rider would; every foal still comes from AI breeding. Mira belongs to another player's offline UUID, and the run writes `viewPolicy=OWN_ONLY` to the server settings, then restores the file.

The runner holds the key in-process, aims at Ember, Spark, Pip, and Comet, and checks each horse's outline color and label. Pip goes to the owner of whichever parent's breeding code runs, so the runner accepts both outcomes. When Pip is the player's, it must glow as a half sibling, and Mira, its parent, must stay dark. When Pip is the other player's, it must stay dark from every view. The runner then turns **Relatives in the world** off and checks that the key lights nothing and sends no request. Last, it hides the HUD and captures `relatives-clip-*.png` and `relatives-still.png`. `python scripts/build_media.py --relatives build/demo-26.3` crops the still and encodes the clip into `docs/`.

The runner checks state, not pixels, so look at the screenshots. A missing label on 1.20.1 once passed every check. The first run in a fresh world can be dark on 1.20.1, because the client lights the new platform late; run it again.

To check that the key fails cleanly, start a dedicated server with `online-mode=false` and `white-list=false`, then join it with `-PdemoServer`:

```sh
./gradlew :26.3:runDemo -Pdemo -PdemoServer=127.0.0.1:25662 -PrelativesServer=no_server
./gradlew :26.3:runDemo -Pdemo -PdemoServer=127.0.0.1:25663 -PrelativesServer=outdated
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.1 -PdemoServer=127.0.0.1:25664 -PrelativesServer=outdated
```

`no_server` expects a server without Family Tree, such as the vanilla server jar. `outdated` expects the Family Tree 1.3.0 release jar on a Fabric or NeoForge server. The client holds the key and expects the matching action bar message, no relatives channel, Family Tree's other channels only from the 1.3.0 server, a browser that still loads from it, and an intact connection.

## SWEM and modded horse coats

These checks ran on December 19, 2026. Star Worm Equestrian Mod (SWEM) has Forge and NeoForge builds and none for Fabric, so nothing here applies to the Fabric jars or the plugin.

| Setup | Mods |
| --- | --- |
| Forge 1.20.1, 47.4.28 | SWEM 1.6.6, GeckoLib 4.8.6, playerAnimator 1.0.2-rc1 |
| NeoForge 1.21.1, 21.1.268 | SWEM 1.6.14, GeckoLib 4.9.6, and playerAnimator 2.0.4 on the client |
| NeoForge 1.21.1, 21.1.268 | SWEM 7.0.1, Star Worm Core 7.0.1, GeckoLib 4.9.6 |

SWEM 7 needs NeoForge 21.1.265 or newer, and the build compiles against 21.1.252. `-PneoForgeVersion=21.1.268` changes the loader for one development run.

### What SWEM does differently

The facts below come from the mod's class files and from `data get entity` on live horses.

- SWEM 1.6 registers one entity, `swem:swem_horse`. SWEM 7 renames it to `swem:horse` and converts old horses when their chunk loads.
- SWEM has its own breeding goal and a pregnancy. The mare gives birth with `addFreshEntity`. Minecraft's `finalizeSpawnChildFromBreeding` never runs, so Family Tree's breeding mixin never sees the foal.
- SWEM 1.6 tames the foal for the dam's owner only when the server's profile cache knows that owner. With `usercache.json` missing the foal stays untamed. SWEM 7 keeps the owner in its own data and sets the tamed flag on the horse's first tick, after the entity has joined the world.
- Taming a horse goes through SWEM's `tameWithName(GameProfile)`, which sets the owner and then calls Minecraft's `setTamed(true)`. Family Tree hooked only `tameWithName(Player)`.
- SWEM 1.6 saves the coat and both parents in the entity's `Behaviors` list, as `swem:coat` and `swem:lineage`. SWEM 7 saves them under `neoforge:attachments`, in `swcore:components`, as `swcore:coat`, `swcore:lineage/sire`, and `swcore:lineage/dam`.
- A foal has a foal coat such as `swem:foal_chestnut_2_arishant`, and SWEM replaces it when the foal grows up.
- A SWEM 7 horse bred from two horses with genes has `swcore:coat` set to `swcore:none`. SWEM works its color name out of the genes each time it draws the horse and saves it nowhere.
- SWEM rewrites the movement speed attribute for the horse's current gait and changes jump and health with training, so those attributes aren't inherited stats.

### Family Tree 1.5.0

The published 1.5.0 jars ran on dedicated servers driven from the console. Two SWEM horses, Onyx and Hazel, were summoned with an owner and set in love, and the pregnancy was shortened with `data modify`.

| Check | Forge 1.20.1, SWEM 1.6.6 | NeoForge 1.21.1, SWEM 1.6.14 | NeoForge 1.21.1, SWEM 7.0.1 |
| --- | --- | --- | --- |
| Tamed horses when their chunk loads | Recorded | Recorded | Recorded |
| Foal with the owner in the profile cache | Recorded without parents | Recorded without parents | Not recorded at birth |
| Foal without the owner in the profile cache | Not recorded, and `/familytree scan` imports 0 | Same | Not applicable |
| Coat | None | None | None |
| Stats | "1.8 blocks/s", the walking gait | Same | "10.8 blocks/s" |

### This build

`util/ModdedTraits.java` reads the coat and the parents from the entity's saved data, without any SWEM class. `PetLifecycleListeners` records a horse of these mods whose saved sire or dam already has a record, links the parents, and gives an ownerless foal the dam's owner, then the sire's. A mixin on `AbstractHorse.setTamed` records a horse when its tamed flag turns on, which is how another mod's taming shows up. SWEM horses save no stats, and the next sighting clears the stats 1.5.0 wrote for them.

| Check | Result |
| --- | --- |
| Forge 1.20.1 with SWEM 1.6.6, on the world 1.5.0 saved | Burger gained Onyx and Hazel as parents and its foal coat. Crouton, which 1.5.0 never recorded, appeared with both parents. A new foal was recorded at birth. Setting `Owner` and `Tame` with `data modify` recorded the horse at once |
| NeoForge 1.21.1 with SWEM 1.6.14, on the world 1.5.0 saved | The foal gained its parents and coat, and `horse_stats` left the file |
| The same server with `usercache.json` removed | The untamed foal was recorded with both parents and the dam's owner |
| NeoForge 1.21.1 with SWEM 7.0.1, on the world 1.5.0 saved | The foal 1.5.0 missed was recorded on load with both parents, generation 2, and "Foal gray 2 arishant" |
| The same server, a pair with genes | The foal was recorded at birth with both parents and its foal coat |
| A SWEM 1.6.14 world opened with SWEM 7.0.1 | Every record kept its parents and coat, and its species changed to `swem:horse` |
| Family Tree 1.4.0, 1.4.1, and 1.5.0 on Forge 1.20.1, opening the file this build saved | Each listed all ten records and saved them again with the three parent links and ten coats intact |
| Forge 1.20.1 with SWEM 1.6.6, `/familytree unpair` on a foal | The foal lost Onyx and Hazel and stayed without them after `/familytree scan` and after a server restart. The file has `parents_cleared: 1b` on that record only |
| The same server with `discoverPetsOnLoad=false` | A tamed SWEM horse and a tamed vanilla horse that were summoned stayed unrecorded until `/familytree scan`. A SWEM horse whose `Tame` was set afterwards was recorded at once |
| Family Tree 1.4.0, 1.4.1, and 1.5.0 on Forge 1.20.1, opening the file with `parents_cleared` | Each listed all six records, reported nothing unreadable, and saved the file again without the marker |

Coats go into `variant_id` and parents into the existing parent fields. The one new saved field is `parents_cleared`, an optional flag on the record. A player's `/familytree unpair`, the picker's clear, and the linking stick set it, and setting a parent removes it. A SWEM or Realistic Horse Genetics horse still names its sire and dam in its own data after that, so without the flag the next chunk load linked them again. The flag is saved only when it is true, so a file where nobody removed parents is the same as before. It isn't sent to clients, and no packet changed. The plugin reads and writes it too.

The `setTamed` mixin applies to every horse-type mount on every target, so the vanilla paths ran again. It acts only when the flag goes from off to on. A horse that loads already tamed never reaches it, even when its mod sets the flag again every tick, so `discoverPetsOnLoad` still decides about those. The dedicated server smoke check passed on all twelve Fabric targets, nine NeoForge targets, and Forge. The horse runner passed on NeoForge 1.21.1 and Forge 1.20.1 without SWEM installed, and it tames through Minecraft's own `tameWithName(Player)`.

Run the smoke checks with nothing else busy on the machine. Fabric 1.21.11 and 26.1.1 failed with "Entity-load discovery failed" on fresh worlds while a client run was using the processor, and both passed alone on fresh worlds.

### Client runner

```sh
./gradlew -p neoforge runDemo -Pdemo -Pswem -Pminecraft=1.21.1
./gradlew -p neoforge runDemo -Pdemo -Pswem -Pminecraft=1.21.1 -PneoForgeVersion=21.1.268
```

Put SWEM and its libraries in `build/demo-neoforge-1.21.1/mods/` first. The first line is for SWEM 1.6.14 and the second for SWEM 7.0.1. Use a fresh disposable world when changing between them.

The SWEM runner fences a pen and summons Onyx, a black stallion, and Hazel, a chestnut mare, both in love and owned by the player. It summons a third horse and tames it through SWEM's own `tameWithName(GameProfile)`, and checks that Family Tree recorded it in the same tick. SWEM's breeding goal makes Hazel pregnant, and the runner sets her gestation timer to 40 ticks. The client must then receive the foal with its sire, dam, the player as owner, a foal coat, and no stats on any SWEM horse. The runner captures `swem-world.png`, `swem-browser.png`, and `swem-tree.png` before it checks anything, so a failed run still shows the screens, and it exports the foal's tree.

Both lines passed. With the same runner and main's code, the run fails at "SWEM's own taming did not record the horse", and its screenshots show a foal alone in generation 1, white previews, and "1.8 b/s".

With SWEM 1.6 the browser, tree, and export draw each horse in its coat. The export cuts a long coat name short, as in "Foal chestnut 2 a...". `ModdedTraits.apply` sets the coat on the preview entity through SWEM's public `CoatBehavior.COAT` data value, found by reflection. A preview of a foal coat uses the adult model, because a baby preview scaled by its bounding box showed only the legs.

### Release jar in a real Forge client

The Forge development client can't load SWEM. A release jar in `mods/` uses SRG names, and as a remapped dependency SWEM's mixins fail on its refmap (`@Shadow method m_20183_ ... not located`). So the Forge check uses the release jar on both sides:

```sh
portablemc --main-dir ~/.cache/pmc start forge::1.20.1-47.4.28 --mc-dir build/real-forge-swem -u Tester --resolution 1600x1000 --join-server 127.0.0.1 --join-server-port 25701
```

The client and the dedicated server each had the Family Tree jar, SWEM 1.6.6, GeckoLib, and playerAnimator in `mods/`. With this build's jar the browser listed ten horses with black, chestnut, and buckskin previews, and Burger's tree showed Onyx and Hazel above it. With the 1.5.0 jar and the world 1.5.0 saved, the browser listed five white horses with "1.8 b/s · 3.12 jump · 10.0 ♥", and Burger's tree was a single card.

### Other mods that add horse coats

| Mod | Result |
| --- | --- |
| DragN's Livestock Overhaul 4.0.2, NeoForge 1.21.1, with GeckoLib 4.9.6 and Patchouli | Its `dragnlivestock:o_horse` breeds through Minecraft's own code, so 1.5.0 and this build both record the foal with both parents and real stats. The mod saves coats as numbers (`Variant`, `Overlay`, `Breed`) next to texture paths, and `ModdedTraits` reads none of them. Since the merge with the modded animal work, the reader from [Animals from other mods](#animals-from-other-mods) saves the `Variant` number from the horse's public `getVariant()`, and the horse shows "Variant 6". Family Tree doesn't read the overlay or the breed. [The sweep](#dragns-livestock-overhaul) has the details |
| Realistic Horse Genetics 13.5, Forge 1.20.1 | Its `horse_colors` horses, donkeys, and mules have their own pregnancy, and the foals are never tamed. 1.5.0 recorded none of them and `/familytree scan` imported 0. This build reads `FatherUUID` and `MotherUUID`, recorded two older twins on load and two new twins at birth, each with both parents and the dam's owner, and kept their stats. The coat lives in a Base64 `Genes` string, so no coat is recorded |
| Bagek's Coat Addon for SWEM | Modrinth lists it for 1.18.2 only, which Family Tree doesn't support. It wasn't run |

A mod with its own horse entity shows a coat only when Family Tree knows where that mod saves it. `ModdedTraits` is the place to add one.

### What doesn't work

- SWEM 7 horses with genes show no coat text, and every SWEM 7 preview is the mod's default white horse. SWEM 7 has no coat data value to set, and its color comes from code that only its own classes can run. Foal coats and named coats such as "Mr ed" still show as text.
- SWEM coat names come from the coat's ID, so a foal shows "Foal chestnut 2 arishant". SWEM has no translation keys for its coats.
- SWEM stats aren't recorded, so a SWEM horse gets no appraisal line and the planner has no stat ranges for it. The planner predicts no coat either.
- A foal whose sire and dam both have no record isn't recorded until someone tames or names it.
- A SWEM horse that died before the upgrade keeps the stats 1.5.0 saved, such as "1.8 b/s". Stats are cleared when the horse is seen again, and a dead horse never is.
- Going back to 1.5.0 or older writes SWEM's gait speed into the records again, and drops `parents_cleared`, as older releases drop any field they don't know. After a later upgrade, the stats clear at the next sighting, and parents that a player had removed from a SWEM or Realistic Horse Genetics horse come back. Both were seen on Forge 1.20.1 with 1.5.0.
- A Realistic Horse Genetics horse shows its default model without coat text. A Livestock Overhaul horse shows its base coat as a number, without its overlay or breed.

## Optional integrations

`-Pintegrations=<list>` adds real Jade, WTHIT, Mod Menu, JourneyMap, or Xaero's Minimap builds to a client demo run, for example `-Pintegrations=jade,journeymap,xaero,modmenu`. Fabric and NeoForge copy the jars into the run directory's `mods/` folder, as a player's game would load them; Forge adds them remapped to the run classpath. WTHIT brings its Bad Packets dependency. A mod with no build for the target is skipped with a warning. The release jars never include these mods, and every target compiles against them, or against the JourneyMap API stubs in `src/stubs`.

```sh
./gradlew :26.4:runDemo -Pdemo -Pintegrations=jade,journeymap,xaero,modmenu
./gradlew :26.4:runDemo -Pdemo -Pintegrations=wthit,modmenu
./gradlew :26.3:runDemo -Pdemo -Pintegrations=jade,journeymap,xaero,modmenu
./gradlew :1.21.11:runDemo -Pdemo -Pintegrations=wthit,modmenu
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.1 -Pintegrations=jade,journeymap,xaero
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.1 -Pintegrations=wthit
./gradlew -p forge runDemo -Pdemo -Pminecraft=1.20.1 -Pintegrations=jade,journeymap,xaero
./gradlew :1.21.8:runDemo -Pdemo -Pintegrations=jade,journeymap,xaero,modmenu
./gradlew -p neoforge runDemo -Pdemo -Pminecraft=1.21.4 -Pintegrations=jade,journeymap,xaero
```

Fabric warns about missing content when a world saved with a map mod opens without it. Copy a fresh disposable world before changing the mod list.

The integration scene spawns three owned horses with stats, links two of them as the third's parents, and faces the child. It captures `integration-world.png` before the client opens any Family Tree screen, so tooltip lines in that image came from the server provider. It then opens the child's tree, presses **Waypoint** when a map mod is installed, and checks JourneyMap's waypoint list. With Xaero's Minimap it sends the command behind Xaero's **Add** link and captures Xaero's filled-in waypoint form in `integration-xaero-added.png`. It opens the feedback form from Getting started, then the loader's mod list and the Config button's screen, and fails if that screen isn't Family Tree's settings. Last, with Jade or WTHIT it faces a blue sheep and captures its variant line in `integration-variant.png`. Before each tooltip shot it checks that the crosshair is on the animal, and fails if it isn't. `-PintegrationScene` runs the scene without any integration mods and expects no Waypoint button.

To check a dedicated server with integration mods, put their jars in the smoke directory's `mods/` folder and run the smoke test on a fresh world. Fabric 26.2 passed with Jade 26.2.11, JourneyMap 6.0.10, and Xaero's Minimap 26.6.2 installed. WTHIT 20.0.0 needs a newer Fabric API than the 26.2 development runtime, so that combination wasn't run.

`-PsendFeedback` also presses **Send** and records the server's reply in `demo-result.txt`. It sends a real email, so use it sparingly and only with the endpoint's rate limits in mind. Review each screenshot; the runner cannot judge tooltip layout.

## Release jars in a real 1.20.1 instance

The development runs load unobfuscated classes. Check the release jars in launcher-style instances too. [portablemc](https://github.com/mindstorm38/portablemc) launches offline accounts:

```sh
portablemc --main-dir ~/.cache/pmc start fabric:1.20.1:0.19.3 --mc-dir build/real-fabric -u Tester --join-world "Family Tree real"
portablemc --main-dir ~/.cache/pmc start forge::1.20.1-47.4.28 --mc-dir build/real-forge -u Tester --join-world "Family Tree real"
```

Put the release jar in each instance's `mods/`; Fabric also needs Fabric API 0.92.12+1.20.1. Use a disposable 1.20.1 world with commands allowed. Tame two summoned wolves with bones and feed them beef. Breed them, open the tree with **H**, export a PNG, rename and locate a pet, then quit through the pause menu and reopen the world to check the family. Repeat the Forge run on 47.1.0, the oldest Forge build the jar declares.

## Chest menus on a vanilla client

The chest menus need a real dedicated server and an unmodded client. Install the release jar on a Fabric, NeoForge, or Forge server in a disposable directory with `online-mode=false`, `server-ip=127.0.0.1`, and `difficulty=peaceful`. Keep `spawn-animals=true` on 1.21.1 and older; with `false`, those servers delete every animal each tick, including summoned pets. Start a vanilla client with portablemc, for example `portablemc --main-dir ~/.cache/pmc start 1.21.1 --mc-dir build/vanilla-client -u Tester --join-server 127.0.0.1 --join-server-port 25565`. Set `lang:` in its `options.txt` to check the server's translations.

Summon owned, named wolves from the server console with the player's offline UUID as `Owner`, set `InLove:600` on two of them, and summon one inside the ground to record a suffocation. Then type `/familytree` and check:

- the list, filters, search, and Find existing pets,
- a family, moving to a parent and back,
- Locate, Rename, Add parents with its confirmation, and the book,
- a pet owned by someone else, which must show no Locate, Rename, or Add parents,
- **Show relatives nearby** on a family page, which must list the loaded relatives in chat and put a column of colored dust over the pet and each relative. Look at a horse first: its stats must leave the action bar and stay away until the chat list fades,
- shift-click, number keys, double-click, dragging, middle-click, `Q`, `F` over an icon, and closing with an item picked up from the inventory. Compare `data get entity <player> Inventory` before and after, and check the offhand slot in the hotbar.

Join the same server with a modded client as well. `/familytree` must print the command list, and **H** must open the screens.

## Several players, permission mods, and server mods

[Family Tree on servers](servers.md#tested-servers) records the last run of these checks. Install the release jar on a dedicated server with `online-mode=false`, then join one client with the mod and one without, each with `-Xmx1G`. Offline players' UUIDs are the name-based UUID of `OfflinePlayer:<name>`, which `Owner` and `LoveCause` take as int arrays.

- Summon two owned wolves per player with `InLove:600`, plus one pair with a wolf from each player. Summon two cows with `InLove:600`, one with each player's `LoveCause`. Each parent must belong to the player whose `LoveCause` it had.
- Open `/familytree` on the unmodded client and **H** on the modded one. Each player sees only their own animals, and a parent owned by the other player shows as unknown.
- Edit `config/familytree-server.properties` while both are online, run `/familytree reload`, and check the reported problems and the changed behavior without a restart.
- Add LuckPerms, set nodes from the console with `lp user <uuid> permission set familytree.<node> false`, and check that the command, menu button, or screen action is refused. Unset them and check the defaults again. `scripts/plugin_integrations_check.py --software fabric` does this for every node with an unmodded client, and checks BlueMap's markers on the same server.
- For other server mods, drop their jars into `mods/` and repeat breeding, both interfaces, a restart, and `chunky radius 300` with `chunky start`.
- For performance, add records to a copy of a disposable world's `familytree.dat`, then run `/spark profiler start`, use Family Tree, and `/spark profiler stop --save-to-file`. spark saves the profile under `config/spark/`; decode it with spark's protobuf schema instead of uploading it.

## Release jars in real 1.21.x instances

The 1.21.4, 1.21.5, 1.21.8, and 1.21.10 jars were checked with a separate dedicated server and client. The server is the Fabric server launcher for Loader 0.19.3, or NeoForge installed with `--install-server`. The client joins it through portablemc:

```sh
portablemc --main-dir ~/.cache/pmc start fabric:1.21.10:0.19.3 --mc-dir build/real-fabric-1.21.10/client -u Tester --join-server 127.0.0.1 --join-server-port 25612 --jvm-arg=-Xmx2G
portablemc --main-dir ~/.cache/pmc start neoforge::21.10.64 --mc-dir build/real-neoforge-1.21.10/client -u Tester --join-server 127.0.0.1 --join-server-port 25624 --jvm-arg=-Xmx2G
```

Write `onboardAccessibility:false` to the client's `options.txt` first. Send `op Tester` and the setup commands through the server console. Summon a wolf with `NoAI:1b` two blocks in front of the player and right-click it with bones until it is tamed. Do the same for a second wolf, feed both beef, then clear `NoAI` and `Sitting` so vanilla AI breeds them. For horses, summon one with `Temper:100`, mount it with an empty hand, and dismount once it is tamed. Feed two tamed horses golden carrots. Open the browser with **H**, open the species and pet trees, export, then restart the server and client and check the history again.

Tamed wolves sit while their owner is offline, so wolves summoned with an `Owner` for a player who is not connected never breed. Owned horses breed without their owner.

The Fabric 1.21.8 jar also declares 1.21.6 and 1.21.7, and the 1.21.10 jar declares 1.21.9. Both went through the same steps on those versions with their Fabric API builds. Every `net/minecraft` class, method, and field name in the remapped jars was also found in Fabric's intermediary mappings for those versions. Before adding another version to a range, run both checks on it.

## Minecraft 26.4 snapshot

The `26.4-snapshot-6` target ran these checks on 2026-10-31. [The runbook](releases/26.4-runbook.md) repeats them for the 26.4 release.

- Server smoke on an upgraded world: `build/smoke-26.3/smoke`, written by the 26.3 smoke, was copied into `build/smoke-26.4-snapshot-6/` and passed `:26.4-snapshot-6:runSmoke -Psmoke -PsmokeHistory=15`. All 15 records came through. The 7 pets still in the world updated their last-seen position, and the llama's recorded strength went from 0 to 1, because vanilla clamps a reloaded llama's strength to 1 through 5.
- Client demo, `-Panimals`, `-Phorses`, `-Pgameplay`, and `-Pintegrations=modmenu` with Mod Menu 22.0.0-alpha.3, each on a fresh copy of a flat world generated by the vanilla 26.4-snapshot-6 server with `level-type=minecraft\:flat`. Jade, WTHIT, JourneyMap, and Xaero's Minimap had no 26.4 builds.
- Release jar on a dedicated server from Fabric's server launcher for Loader 0.20.1 and Fabric API 0.165.1+26.4, with a copy of the 26.3 smoke world. A portablemc client (`fabric:26.4-snapshot-6:0.20.1`) tamed wolves with bones and horses by riding, bred both, and opened every screen. A vanilla `26.4-snapshot-6` client used the chest menus with its inventory unchanged.

The demo runners press buttons through `Button.onPress` and send no mouse events. A real client is the only check for clicks on browser rows and the tree canvas. Run 26.x clients with `SDL_VIDEODRIVER=x11` and without `WAYLAND_DISPLAY`, write `onboardAccessibility:false` to `options.txt` before `--join-server`, and set `white-list=false` on 26.x dedicated servers, which enable the whitelist by default.

## Minecraft 26.4 release candidate

The `26.4` target ran these checks against `26.4-rc-1` on 2026-12-06, with Fabric Loader 0.20.1 and Fabric API 0.169.1+26.4. [The runbook](releases/26.4-runbook.md) repeats them for the release.

- Upgrade: a fresh 26.3 smoke world (18 records) was copied into `build/smoke-26.4/` and passed `:26.4:runSmoke -Psmoke -PsmokeHistory=18`. All 18 records came through. Only `last_seen` changed on the 10 loaded pets, and the llama's strength was clamped as on the snapshot.
- Downgrade: the 26.4 world's `familytree.dat` (36 records) went into a copy of the 26.3 smoke world, and `:26.3:runSmoke -PsmokeHistory=36` from a `v1.4.0` worktree passed with no unreadable or preserved records.
- Client demo, `-Panimals`, `-Phorses`, `-Pgameplay`, `-Pplanner`, `-Prelatives`, and `-Pintegrations=modmenu` with Mod Menu 22.0.0-beta.2, each on a fresh flat world from the vanilla rc-1 server. The planner run bred 24 foals over four generations, and all 76 stats fell inside the predicted range. The breeding and variant classes the planner models are bytecode-identical between snapshot-6 and rc-1.
- Vanilla client on a Fabric server: `python scripts/plugin_client_check.py --software fabric --minecraft 26.4-rc-1 --server-jar <fabric-server-26.4-rc-1.jar> --mods <folder with the release jar and Fabric API> --display :67` passed every check. `--software fabric` copies `--mods` into the server and checks the mod's own refusal message.

The 26.4 client wraps item tooltips at 170 GUI pixels unless the item's `tooltip_display` component turns `split_lines` off. On rc-1 the menu icons left it on, so their longer lore lines wrapped once more than on 26.3. They turn it off since the release, and the client keeps the server's line breaks.

## Minecraft 26.4

The `26.4` target ran these checks on 2026-12-08, the day 26.4 came out, with Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4.

- Upgrade: a fresh 26.3 smoke world (18 records) was copied into `build/smoke-26.4/` and passed `:26.4:runSmoke -Psmoke -PsmokeHistory=18`, ending with 36 records.
- Integrations: `:26.4:runDemo -Pdemo -Pintegrations=jade,modmenu` with Jade 26.4.1 and Mod Menu 22.0.0-beta.2 passed on a fresh flat world from the vanilla 26.4 server. Jade's tooltip showed the tree name, parents, generation, and horse stats from the server provider.
- Vanilla client on a Fabric server: `python scripts/plugin_client_check.py --software fabric --minecraft 26.4 --server-jar <fabric-server-26.4.jar> --mods <folder with the release jar and Fabric API> --display :71` passed all 14 checks. After the restart it compares the running server's `familytree list` with the saved record count. A menu tooltip measured 210 GUI pixels wide, so the client kept the server's line breaks instead of wrapping at 170.
- Chat links: the server sent `tellraw` links that run `/familytree` and `/familytree confirmlink`, the command behind the linking stick's [Confirm], to a vanilla 26.4 client that wasn't an operator. Clicking them opened the chest menu and printed "Nothing to confirm." A jar built with `PermissionPredicates.custom(..., false)` opened the "Confirm Command Execution" screen for the same click.
- Quilt: Quilt's metadata stops at 26.4-pre-1, so a 26.4 server was started by hand with the libraries of Quilt Loader 0.30.2 and then 0.31.0-beta.6, Fabric API 0.169.2+26.4, and the Family Tree jar. Both loaders refused to start, because they provide `fabricloader` 0.19.5 and Fabric API needs 0.20.0 and Family Tree 0.20.1.
- Paper plugin: `python scripts/plugin_server.py --minecraft 26.4 --server-jar paper-26.4-50.jar --smoke --fresh` and `python scripts/plugin_client_check.py --minecraft 26.4 --server-jar paper-26.4-50.jar --display :97` passed every check on Paper 26.4 build 50, which PaperMC marked as an alpha. `plugin_client_check.py` needs an Xvfb already running on its display.
- Going back to 1.4.0: the 1.4.1 smoke wrote a fresh 26.3 world, and the published 1.4.0 jar for 26.3 then started on a Fabric 26.3 server with that world. Its console `familytree list` showed every record, the file kept the same record count after it stopped, and it logged no read errors and wrote no `familytree.dat.unreadable-*` copy.

### Integrations on 26.4

These checks ran on 2026-12-15, with a build from after 1.4.1 that has WTHIT back in the Fabric jar. The scene is the `-Pintegrations` run from [Optional integrations](#optional-integrations). The server is a dedicated Fabric 26.4 server with Fabric Loader 0.20.1 and Fabric API 0.169.4+26.4, joined by a portablemc client with the same jar. xdotool sent its keys and clicks.

| Integration | Result | What ran |
| --- | --- | --- |
| WTHIT 22.1.0 with Bad Packets 0.13.0 | Pass | Scene and server. The tooltip shows the tree name, parents, generation, and health beside the parents', and a sheep's wool color. WTHIT prints speed and jump itself, so Family Tree leaves those out. The lines came from the server before the client opened a Family Tree screen. Another player's wolf got no Family Tree lines. The server smoke also passed with both jars in `mods/`. |
| Jade 26.4.2 | Pass | Scene, with the same lines on the horse and the sheep. |
| Mod Menu 22.0.0-rc.1 | Pass | Scene. Configure opens Family Tree's settings. Mod Menu has no final 26.4 release yet. |
| JourneyMap 6.0.12 | Pass | Scene and server. **Waypoint** added the beam, the label, and the minimap marker at the horse. |
| Xaero's Minimap 26.6.4 | Pass | Scene and server. Clicking **Waypoint**, Xaero's **Add**, and **Confirm** saved the waypoint at the horse's position. |
| LuckPerms 5.5.95 | Pass | `plugin_integrations_check.py` on Fabric with the mod, and on Paper and Purpur with the plugin. Each of the 17 nodes took effect without a relog. On the modded screens, Locate and Rename refused with the node's name once it was denied. |
| BlueMap 5.31 | Pass | The same three runs, plus the map in a browser. No pets before the owner typed `/familytree map on`, then that owner's pets and nobody else's. The opt-in survived a restart. |
| PlaceholderAPI 2.12.3 | Pass | `plugin_integrations_check.py` on Paper and Purpur. It's a plugin, so the mod has nothing to test. |
| Paper 26.4 build 70 | Pass | Plugin smoke, unmodded client check, and integrations check. PaperMC marks the build as an alpha. |
| Purpur 26.4 build 2665 | Pass | The same three checks. Purpur calls the build experimental. |
| Quilt Loader 0.30.2 and 0.31.0-beta.6 | Fail | Neither loads the Fabric file, and the fix has to come from Quilt. Both still report themselves as Fabric Loader 0.19.5, while Fabric API for 26.4 needs 0.20.0 and Family Tree needs 0.20.1. Quilt's game list stops at 26.4-pre-1, so the 26.4 server was started by hand with each loader's libraries. |

Every mod and plugin in the table has a build for 26.4, so none is marked unavailable. Spigot 26.4 wasn't tested.

The published 1.4.1 jar for 26.4 then opened the world this build had saved. It listed all six animals with their parents and stats, kept every field when it saved again, and wrote no `familytree.dat.unreadable-*` copy. A client with this build browsed a 1.4.1 server, and a 1.4.1 client browsed a server with this build.

Compared with the published 1.4.1 file for 26.4, the new jar only adds the four WTHIT classes and `waila_plugins.json`. `waila_plugins.json` is how WTHIT finds the plugin, so check that a Fabric jar contains it after changing the integration versions in `build.gradle`:

```sh
unzip -l versions/26.4/build/libs/familytree-*+26.4.jar | grep -E 'wthit|waila_plugins'
```

## NeoForge 26.4

The NeoForge 26.4 target ran these checks on 2026-12-15 with NeoForge 26.4.0.34-beta and the jar that `buildAll` produced.

- Smoke: `./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=26.4` passed on a fresh world. A fresh 26.3 smoke world (18 records) then passed on 26.4 with `-PsmokeHistory=18`, ending with 36 records. Only `last_seen` changed on two pets, and the llama's strength was clamped as on Fabric. The smoke also runs `/familytree list` for an allowed and a denied player, because 26.4 commands go through `NeoForgeCommandPermissions`.
- Client demo, `-Panimals`, `-Phorses`, `-Pplanner`, `-Prelatives`, `-Ponboarding`, and `-Pintegrations` with Jade 26.4.2, JourneyMap 6.0.12, and Xaero's Minimap 26.6.6 passed, each on a fresh flat world. All 76 of the planner's stats fell inside the predicted range. WTHIT and Mod Menu had no NeoForge 26.4 builds.
- Upgrade and gameplay: a NeoForge 26.3.0.37-beta server with the published 1.4.1 jar wrote 13 records, including two bred foals. The same world on 26.4 kept all 13 unchanged. A NeoForge 26.4 client then fed the two foals, now grown, with the mouse, and their foal was recorded with both parents. The client opened the browser and tree, renamed the foal, exported the tree, and used Locate and the relatives key. A restart kept all of it.
- Going back: that `familytree.dat` (14 records) went into copies of the 26.3 world. The published 1.4.1 and 1.4.0 NeoForge jars for 26.3 both listed all 14, kept the foal's parents, and wrote no `familytree.dat.unreadable-*` copy.
- Vanilla client: `python scripts/plugin_client_check.py --software neoforge --minecraft 26.4 --server-jar <neoforge-26.4.0.34-beta-installer.jar> --mods <folder with the release jar> --display :141` passed all 14 checks. `--software neoforge` takes the installer and installs the server itself.
- Other loader: the published Fabric 1.4.1 client on the NeoForge server, and the NeoForge client on a Fabric 1.4.1 server, both showed mount stats and relatives, opened the tree, and renamed a pet.
- Protocol 4 with 1.4.0's channels: 1.4.0 has no 26.4 build, so a test copy of the jar registered only the 12 channels 1.4.0 had and sent nothing on the three newer ones. A current client on that server, and that client on a current server, both showed relatives, opened the tree, and renamed a pet. On a NeoForge server without Family Tree, the client joined and the relatives key said the server doesn't have the mod.
- LuckPerms 5.5.95: a player without `familytree.use` got the refusal message from `/familytree`, its aliases, and its subcommands, and the browser received no records. Denying `familytree.locate` and `familytree.rename` and granting `familytree.reload` worked without a relog.

A dedicated server pauses after 60 seconds without players. Set `pause-when-empty-seconds=0` in `server.properties` when console commands breed animals and nobody is online.

## Minecraft 26.4.1

The 26.4 jars ran these checks on 26.4.1 on 2026-12-24, with Fabric Loader 0.20.1, Fabric API 0.170.1+26.4.1, and NeoForge 26.4.1.5-beta. The jars were the 1.7.1 builds unless a line says otherwise.

- Published 1.7.0 jars: Fabric and NeoForge refused to load on 26.4.1. With Fabric Loader's `config/fabric_loader_dependencies.json` overriding the Minecraft version, the Fabric jar passed `plugin_client_check.py`. The Fabric 26.4 jar for 1.7.1 differs from it only in `fabric.mod.json`.
- Smoke: `:26.4:runSmoke -Psmoke -Pminecraft_26_4=26.4.1` and `./gradlew -p neoforge runSmoke -Psmoke -Pminecraft=26.4 -PneoForgeVersion=26.4.1.5-beta` passed with `-PsmokeHistory=21` on a 26.4 world that 1.7.0 wrote. No record was missing. Only `last_seen` changed, and the llama's strength was clamped as in earlier upgrades. NeoForge 26.4.0.34-beta still passes too, on a fresh world and after a restart.
- Client demo: the base run, `-Pgameplay`, `-Panimals`, `-Phorses`, `-Pplanner`, `-Prelatives`, `-PtreeScreen`, `-Pframe`, and `-Ponboarding` passed on both loaders. `-Phorses` failed once on Fabric because another horse stood in front of the foal, so `HorseCapture` now moves the other horses out of the way first.
- Vanilla client: `plugin_client_check.py` passed all 20 checks with Fabric, NeoForge, Paper build 90, Purpur build 2668, and Spigot build 4680.
- Real mouse, Fabric: a portablemc client joined a server with a family that 1.7.0 had saved on 26.4. xdotool clicked a row in the browser, which opened that animal's tree, then selected a card and dragged the canvas. The server saved all four records unchanged.
- LuckPerms on NeoForge: NeoForge 26.4.1.4-beta changed the first parameter of `PermissionNode.PermissionResolver.resolve` and wraps the player in it. With LuckPerms 5.5.98, a jar without the fix in `NeoForgePermissions` crashed the server a second after a player joined. With the fix, the 32 checks of 17 nodes in `plugin_integrations_check.py` passed, including unset nodes that default to allow. The script has no NeoForge option, so a small wrapper outside the repository pointed it at NeoForge's config folder. LuckPerms 5.5.95 on 26.4.0.34-beta passed the same checks. So did LuckPerms 5.5.21 on NeoForge 1.21.11 with the jar CI built, where denying `familytree.use` removes the command instead. Without a permission mod NeoForge never calls the resolver, so the other checks can't catch this.
- Other targets: compared file by file with the published 1.7.0 jars, CI's Fabric, Forge, and plugin jars differ only in metadata, and the NeoForge jars also in `NeoForgePermissions`.
- Real mouse, NeoForge, on 2026-12-25: a NeoForge 26.4.1.5-beta client and server with the jar CI built opened a family of three horses that 1.7.0 had saved on 26.4. A click on a browser row opened that horse's tree, a click on a card selected it, and a drag moved the canvas. The saved records didn't change.
- Client integrations, on 2026-12-25: the `-Pintegrations` scene passed on Fabric with Jade 26.4.3, JourneyMap 26.4.1-6.0.12, Xaero's Minimap 26.6.4, and Mod Menu 22.0.0-rc.3, and again with WTHIT 22.1.0 and Mod Menu. On NeoForge 26.4.1.5-beta it passed with Jade 26.4.3 and JourneyMap 26.4.1-6.0.12. WTHIT and Mod Menu have no NeoForge build for 26.4.1. The build files still list the older versions they compile against, so these runs changed the versions in `build.gradle` and `neoforge/build.gradle` locally.
- Xaero's Minimap on NeoForge: XaeroLib 1.9.0, which Xaero's Minimap 26.6.6 brings, implements the permission resolver with the old signature and calls it when a player joins. NeoForge 26.4.1.4-beta and newer then stop with an `AbstractMethodError`. A 26.4.1.5-beta server with only Xaero's Minimap crashed the same way. On 26.4.1.3-beta the scene passed with Jade, JourneyMap, and Xaero's Minimap.
- Server integrations, on 2026-12-25, with the jars CI built: `plugin_integrations_check.py` passed all 43 checks on Fabric with BlueMap 5.31 and LuckPerms 5.5.98, and all 52 on Paper build 90 with PlaceholderAPI 2.12.3 as well. The NeoForge wrapper passed the same 43 as Fabric with BlueMap 5.31 and LuckPerms 5.5.98.

Delete the whole run folder, not only the world, before a smoke run on another world. `frame-smoke.txt` beside the world names maps from the previous one, and the run fails with "Map 7 is missing".

## 1.5.0 release checks

These ran on 2026-12-15 with the 1.5.0 jars that `buildAll` produced.

- Server smokes passed on all 22 Fabric, NeoForge, and Forge targets. The Fabric 26.4 and NeoForge 26.4 runs started from fresh 26.3 smoke worlds with `-PsmokeHistory=18` and kept all 18 records.
- Saves: one world per Minecraft version, on Fabric 26.3 and 1.21.1, with 37 records that use every saved field. The published 1.4.0 and 1.4.1 jars, 1.5.0, 1.4.1 again, 1.4.0 again, and 1.5.0 again each started on it. Every build listed all 37, left them as it found them, and wrote no `familytree.dat.unreadable-*` copy.
- Protocol 4, on Fabric 26.3: 1.4.0 and 1.4.1 clients on a 1.5.0 server, and a 1.5.0 client on 1.4.0 and 1.4.1 servers. Each opened the browser and a tree, renamed a horse, and outlined its parents with the relatives key. Mount stats showed everywhere except on the 1.4.0 server, which doesn't have them.
- The plugin smoke passed on Paper 26.3 build 277 and Paper 1.20.1 build 196, each seeded with the same 37 records.

## 1.6.0 release checks

These ran on 2026-12-19 on commit 51b0859. It has the same source as the release commit `eb2f35a` except `mod_version`, which still read 1.5.0. `buildAll` then passed on `eb2f35a`, and `release_manifest.py` verified its 23 jars.

- Server smokes passed on all 22 Fabric, NeoForge, and Forge targets. Fabric 1.21.5 failed once with "Entity-load discovery failed" while other builds loaded the machine, and passed alone on a fresh world.
- Saves: one smoke world each on Fabric 26.3 and Forge 1.20.1, with 21 records that use every saved field and `parents_cleared` on one horse from `/familytree unpair`. This build, the published 1.5.0, this build, 1.4.1, 1.4.0, and this build again each started on it, listed all 21, and wrote no `familytree.dat.unreadable-*` copy. 1.5.0, 1.4.1, and 1.4.0 dropped `parents_cleared` when they saved and changed nothing else. They also warn about the three framed tree settings, which stay in the file.
- Protocol 4, on Fabric 26.3: a 1.5.0 client on a server with this build, and this build's client on a 1.5.0 server. Each opened the browser and a tree and renamed a wolf, and the server listed the new name. The 1.5.0 server showed no Frame button.
- The plugin smoke passed on Paper 26.3 build 277 and Paper 1.20.1 build 196, seeded with the 21 records from the save check. The plugin kept every record, `parents_cleared` included.
- Not run for this release: 1.4.x clients, NeoForge and Forge clients, and the SWEM runner on the merged code, because this machine has no SWEM jars.

## Crashes during a save

Measured on Linux with 1.7.1 and with the background writer that followed it. A scratch program loaded 5,000 records through Minecraft 26.1.1's own `SavedDataStorage`, saved them, and got `kill -9` at a random moment. A second start then read the file.

- 200 kills spread over the whole save: 1.7.1 lost the history 115 times, the new writer 0 times.
- `strace` killed the new writer at each of its 12 writes, fsyncs, and renames, on a healthy world and on one that had just recovered from `familytree.dat_old`. Every start read a whole save.
- `ulimit -f 300`, standing in for a full disk: 1.7.1 left 307,200 of 596,470 bytes and lost the history. The new writer left the old file as it was.
- A Fabric 1.21.1 server with 20,000 records, killed five times during `/save-all`: 1.7.1 lost 4, the new writer 0. A copy taken right after `/save-all flush` held the new save.
- `familytree.dat` cut in half beside a good `familytree.dat_old`, on Fabric 1.21.1 and Paper 1.21.1: both loaded 20,000 records, kept the broken file, and restarted cleanly. With `familytree.dat` deleted, both started empty.
- A Fabric 26.1.1 client left a world and opened it again at once, four times, with each write slowed by 2 seconds. Every visit found the records added before leaving. With the wait taken out, the first visit missed all 100.
- Going back and forth: the released 1.7.1, the new build again, and the plugin on Paper 1.21.1 each opened and saved the new writer's 20,008 records on 1.21.1. None lost a record or reported a read error.
- Server thread per save at 20,000 records, 20 saves after the first: Fabric 1.21.1 went from a median of 369 ms to 1.1 ms, the plugin from 186 ms to 2.7 ms. The first save after a start took up to 11 ms.

A power cut and Windows weren't tested. To repeat the kills, save from a separate JVM and kill that process. Killing a thread proves nothing.

## Page media

The Modrinth and CurseForge pages, the README, and the launch clips use media from two captures. `docs/media.json` lists every gallery item with its caption, and `python scripts/publish_modrinth.py --media docs/media.json --prune-gallery --update-page` uploads it, deletes gallery items missing from it, and fills the `media:<key>` links in `modrinth_description.md` with the gallery's CDN URLs. `python scripts/curseforge_description.py` writes the CurseForge copy with GitHub-hosted images and GIF animations.

### Singleplayer scene

Make a superflat Minecraft 26.3 world with the vanilla server (`level-type=minecraft\:flat`, `generate-structures=false`) and copy it to `build/demo-26.3/saves/Family Tree demo/`. Set `guiScale:2` in `build/demo-26.3/options.txt`; halving a 1600x1000 screenshot then keeps Minecraft's font at its sharp 1x size. Record the Xvfb display while the scene runs:

```sh
ffmpeg -f x11grab -draw_mouse 0 -framerate 20 -video_size 1600x1000 -i :61.0 -c:v libx264 -preset ultrafast -crf 12 -pix_fmt yuv444p build/media/rec.mkv &
date +%s%3N > build/media/rec.start
env -u WAYLAND_DISPLAY SDL_VIDEODRIVER=x11 DISPLAY=:61 ./gradlew :26.3:runDemo -Pdemo -Pmedia -Pintegrations=jade,journeymap -PdemoUser=Alex --no-parallel
```

`MediaCapture` tames and names eight horses, leads one pair at a time together, and feeds them golden carrots. Vanilla AI breeds every foal. Between generations it names each foal with a name tag, grows it up, and tames it, until four generations end in Nova. It then breeds sheep one pair at a time, because sheep in love pair with the nearest partner and breed through fences, and feeds pandas that carry the brown gene hidden. A blue axolotl is spawned blue. The browser, tree, export, Jade, and JourneyMap shots follow, and `media-timeline.txt` records when each shot starts. A brown cub is a 1 in 4 chance per birth, so `-PmediaOnly=pandas` repeats only the panda part. Then:

```sh
python scripts/build_media.py --page build/demo-26.3 --recording build/media/rec.mkv --recording-start $(cat build/media/rec.start)
```

### Two players on a server

`scripts/server_media.py` drives a Fabric 1.21.1 dedicated server in `build/server-media/server/` with the release jar, Fabric API, and `viewPolicy=EVERYONE_ALL`, plus two portablemc clients: Alex with Family Tree and Kai unmodded. Both windows share one 3200x1000 Xvfb screen on `:61`. A two-screen Xvfb crashed when a client closed, and GLFW then fell back to the desktop's Wayland session, so the script gives each client a private `XDG_RUNTIME_DIR` and `XDG_SESSION_TYPE=x11`.

The console summons three wild wolves with names. The players tame them with bones (`tame`), Alex feeds his pair beef, and vanilla AI breeds a puppy that Alex names with a name tag. The console grows it up, then Alex and Kai each feed one wolf and vanilla AI breeds Pepper, which Kai names. The screenshots cover Alex's tree screen, Kai's `/familytree` list, family, book, and a view-only page for Alex's wolf, and both views after `server stop`, `server start`, and both clients rejoining. `python scripts/build_media.py --server-shots build/server-media/shots --server-recording <Kai's recording> --server-start <seconds>` packages them, and `--showcase` with the singleplayer inputs renders the launch clips in `docs/launch/`.

## Paper and Spigot plugin

`./gradlew -p paper build` runs the plugin's tests, including the save-format checks against real mod-written files and the wire-format check against `WireFormatTest`. `scripts/plugin_server.py --smoke` runs real Paper or Spigot servers with a development plugin, and `scripts/plugin_client_check.py` drives an unmodded client through taming, breeding, the chest menus, inventory protection, a pet owned by someone else, mount stats, and a restart. [Family Tree for Paper and Spigot](plugin.md#testing) describes both and records the results.

`scripts/plugin_integrations_check.py` runs the same servers with PlaceholderAPI, BlueMap, and LuckPerms installed. It checks the placeholders, the web map markers before and after a player opts in, and all 17 permission nodes.

## Release packaging

After testing and committing source, run `python scripts/release_manifest.py`. It checks Minecraft metadata, Java class versions, license, icon, and development-class exclusions, then copies the tested artifacts and records hashes under `build/releases/<mod-version>/`. Publish those files with `scripts/publish_release.py --manifest <path-to-manifest>`, which reports what it would upload until `--publish` is added. [Distribution](distribution.md#publishing-a-release) covers each platform. Snapshot targets stay out of the manifest unless `--snapshots` is passed, which marks them alpha. The publisher rejects files whose hashes changed after verification.
