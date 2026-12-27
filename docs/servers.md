# Family Tree on servers

Install Family Tree on the server for tracking. Players with the client mod get the screens; players without it type `/familytree` for chest menus. This page is for server owners and modpack authors: permission nodes, every server setting, datapack tags, and the setups Family Tree was tested with.

## Admin commands

| Command | Node | What it does |
| --- | --- | --- |
| `/familytree reload` | `familytree.reload` | Reads `config/familytree-server.properties` again. Reports each value it can't use, in the log and to the admin who ran it, and uses the default for that value. |
| `/familytree settings` | `familytree.settings` | Lists the settings that differ from their defaults, which permission API Family Tree uses, and the species in the `familytree:tracked` and `familytree:ignored` tags. |
| `/familytree settings all` | `familytree.settings` | Lists every setting. |

The console can always run both.

## Permission nodes

Family Tree checks these nodes through fabric-permissions-api on Fabric and through PermissionAPI on NeoForge and Forge. LuckPerms hooks into both. Without a permission mod, or when a node is unset, each node falls back to the default in the table, which is what Family Tree 1.3.0 did with operator levels. An operator is a player with permission level 2 or higher, or the level in `operatorLevel`.

| Node | Default | Covers |
| --- | --- | --- |
| `familytree.use` | everyone | `/familytree`, `help`, `list`, `info`, the Family Tree screens, and Jade and WTHIT tooltips |
| `familytree.menu` | everyone | The chest menu: `/familytree` without the client mod, and `/familytree menu` |
| `familytree.scan` | everyone | `/familytree scan`, and **Find existing pets** in the screens and the chest menu |
| `familytree.locate` | everyone, or operators with `ownersCanLocate=false` | `/familytree locate`, **Locate pet**, map waypoints, and the last known positions the screens receive |
| `familytree.rename` | everyone, or operators with `ownersCanRename=false` | Tree names from the screens and the chest menu |
| `familytree.parents` | everyone, or operators with `ownersCanEditParents=false` | `pair`, `unpair`, **Add parents**, and confirming links with the linking stick |
| `familytree.age` | everyone, or operators with `ownersCanSetAge=false` | `setage`, `setbirth` |
| `familytree.linkingstick` | everyone | Clicking animals with the linking stick, which also adds animals other than pets |
| `familytree.relatives` | everyone | The relatives key and **Show relatives nearby** in the chest menu. Without it the key shows the permission message and nothing lights up. |
| `familytree.appraise` | everyone, or nobody with `mountAppraisal=false` | A mount's stats in the action bar when the player looks at or rides it, the client mod's request for them, and `/familytree appraise`. Without it nothing shows and nothing is sent. |
| `familytree.breed` | everyone | `/familytree breed` and **Plan breeding** in the chest menu. The breeding planner screen works from the client's own family list, so it needs no node. |
| `familytree.map` | everyone, or operators with `ownersCanLocate=false` | `/familytree map on`, which puts the player's pets on the web map. It also needs `familytree.locate`. `/familytree map off` needs no node. |
| `familytree.frame` | everyone, or nobody with `framedTrees=false` | The client mod's **Frame** button, which turns a tree into maps, and hanging a framed tree on a wall. Taking one down needs no node. See [Framed family trees](#framed-family-trees). |
| `familytree.others.view` | set by `viewPolicy`: operators, everyone, or nobody | Browsing every player's pets |
| `familytree.others.manage` | operators | Locating, renaming, and editing other players' pets. Each action also needs its own node. |
| `familytree.prune` | operators | `/familytree prune deceased`, `farm`, and `species` |
| `familytree.reload` | operators | `/familytree reload` |
| `familytree.settings` | operators | `/familytree settings` |

A player who owns a pet needs only the action's node to act on it. Acting on someone else's pet needs the action's node and `familytree.others.manage`. Browsing never grants editing or coordinates. A player whose nodes deny a subcommand still sees it in tab completion, and running it names the missing node. Denying `familytree.use` goes further and removes `/familytree` from the player's commands. NeoForge 26.4 can't do that: Minecraft 26.4 stopped telling a command's requirement which player is asking, and NeoForge had no replacement until 26.4.1.4-beta, which Family Tree doesn't use yet. On NeoForge 26.4 and 26.4.1 a denied player still sees `/familytree` in tab completion and `/help`, and running it names the node. `/familytree reload` resends the command list to everyone online. The command list that `/familytree` and `/familytree help` print shows only the subcommands the player may run.

With LuckPerms, for example:

```
lp group default permission set familytree.others.view true
lp group helper permission set familytree.others.manage true
lp group helper permission set familytree.prune true
lp user Steve permission set familytree.menu false
```

![A helper group with Family Tree nodes in the LuckPerms web editor](media/luckperms-nodes.webp)

On Fabric, fabric-permissions-api is optional. Family Tree doesn't bundle it. LuckPerms and most other permission mods include it, and without it Family Tree uses the defaults above.

## Settings

Family Tree writes `config/familytree-server.properties` on first start, with a comment above every setting that gives its default and allowed values. Edit it, then run `/familytree reload` or restart. A 1.3.0 file loads unchanged and gains the new settings with their defaults.

When a value can't be used, Family Tree uses the default, or the nearest allowed number, and keeps your text in the file so you can fix it. Settings it doesn't recognize, such as a misspelled key, stay at the end of the file under "Not recognized". Family Tree rewrites the file to add missing settings and comments, so comments you add yourself are not kept.

![/familytree reload naming a misspelled key, a number out of range, and an unknown species](media/server-reload.webp)

| Setting | Default | Allowed | What it does |
| --- | --- | --- | --- |
| `viewPolicy` | `OP_ONLY_ALL` | `OP_ONLY_ALL`, `EVERYONE_ALL`, `OWN_ONLY` | Who may browse every player's pets: operators, everyone, or nobody. Default for `familytree.others.view`. |
| `operatorLevel` | `2` | 1 to 4 | The permission level Family Tree treats as an operator |
| `ownersCanLocate` | `true` | `true`, `false` | `false` leaves locating and waypoints to operators. Default for `familytree.locate`. |
| `ownersCanRename` | `true` | `true`, `false` | `false` leaves renaming to operators. Default for `familytree.rename`. |
| `ownersCanEditParents` | `true` | `true`, `false` | `false` leaves parent edits to operators. Default for `familytree.parents`. |
| `ownersCanSetAge` | `true` | `true`, `false` | `false` leaves age corrections to operators. Default for `familytree.age`. |
| `vanillaMenu` | `true` | `true`, `false` | `false` turns the chest menu off for everyone |
| `commandAliases` | empty | comma-separated names | Extra names for `/familytree`, such as `pets,ft`. Takes effect after `/reload` or a restart. |
| `listLimit` | `100` | 1 to 1000 | Lines `/familytree list` prints |
| `openCooldownMillis` | `500` | 0 to 60000 | Per player: opening the screens or chest menu |
| `scanCooldownMillis` | `2000` | 0 to 60000 | Per player: `/familytree scan` and **Find existing pets** |
| `serverScanCooldownMillis` | `2000` | 0 to 60000 | Shared by all players: time between any two scans |
| `locateCooldownMillis` | `250` | 0 to 60000 | Per player: `/familytree locate`, **Locate pet**, and waypoints |
| `editCooldownMillis` | `250` | 0 to 60000 | Per player: renames, parent and age edits by command or screen, confirming the linking stick, `/familytree map on`, and `/familytree appraise on` and `off` |
| `relativesCooldownMillis` | `200` | 0 to 60000 | Per player: the relatives key and **Show relatives nearby**. The client mod's mount stat requests have their own cooldown of the same length. |
| `frameCooldownMillis` | `5000` | 0 to 60000 | Per player: time between two framed trees |
| `linkingStick` | `true` | `true`, `false` | `false` turns the linking stick off |
| `linkingStickName` | `familytree` | 1 to 50 characters | The anvil name that makes a stick the linking stick, ignoring case |
| `linkingSelectionSeconds` | `120` | 10 to 3600 | How long the linking stick keeps a selection |
| `serverLanguage` | `auto` | `auto` or a language code | `auto` uses each player's language for chat and chest menus. A code such as `en_us` uses one language for everyone, with or without the client mod. Minecraft's own words, such as species names and death messages, stay in each player's language, and the client mod's screens follow the player's language. |
| `farmLimitMessage` | `true` | `true`, `false` | Whether a breeder hears once when `farmRecordLimit` stops recording |
| `locateTeleportLink` | `true` | `true`, `false` | Whether operators can click Locate's coordinates to fill in a teleport command |
| `mountAppraisal` | `true` | `true`, `false` | Whether players see a [mount's stats](#mount-stats) when they look at or ride a horse, donkey, mule, llama, or camel. Default for `familytree.appraise`. |
| `discoverPetsOnLoad` | `true` | `true`, `false` | Whether tamed pets missing from the history join it when their chunk loads |
| `trackFarmAnimals` | `true` | `true`, `false` | Cows, mooshrooms, sheep, pigs, chickens, rabbits, and goats |
| `trackWildlife` | `true` | `true`, `false` | Foxes, axolotls, frogs, bees, turtles, pandas, and other vanilla animals |
| `trackModdedAnimals` | `true` | `true`, `false` | Breedable animals from other mods |
| `trackedSpecies` | empty | species ids | Species to record even when their category is off |
| `ignoredSpecies` | empty | species ids | Species to never record, including new pets |
| `farmRecordLimit` | `5000` | 0 to 50000 | Unnamed animals other than pets the history keeps |
| `autoPruneFarmRecords` | `false` | `true`, `false` | Back up, then delete the oldest deceased unnamed animals other than pets at the limit |
| `framedTrees` | `true` | `true`, `false` | Whether players can make [framed family trees](#framed-family-trees). Default for `familytree.frame`. |
| `framedTreeCost` | `true` | `true`, `false` | Whether a framed tree costs one empty map per tile in survival and adventure mode. Creative players never pay. |
| `mapMarkers` | `false` | `true`, `false` | Whether BlueMap shows the pets of owners who ran `/familytree map on`. See [Web map markers](#web-map-markers). |
| `mapMarkerSeconds` | `60` | 10 to 3600 | How often the web map markers move to the pets' latest positions |

Locate and edit commands from the console or a command block have no cooldown. Every cooldown accepts 0, which turns it off. The server-wide scan cooldown protects busy servers, so keep it unless scans are rare.

## Datapack tags

Two entity type tags choose species from a datapack or KubeJS: `familytree:tracked` records a species even when its category is off, and `familytree:ignored` never records it. Family Tree ships both empty, so other tags can reference them.

```json
{
  "replace": false,
  "values": ["minecraft:bee", "naturalist:snail"]
}
```

Put that file at `data/familytree/tags/entity_type/ignored.json` in a datapack. Minecraft 1.20.1 uses `tags/entity_types/` instead. With KubeJS: `ServerEvents.tags('entity_type', event => event.add('familytree:ignored', 'minecraft:bee'))`. Tags change with `/reload`.

When they disagree, Family Tree decides in this order and stops at the first match:

1. `ignoredSpecies` in the settings file: not recorded.
2. `trackedSpecies` in the settings file: recorded.
3. The `familytree:ignored` tag: not recorded.
4. The `familytree:tracked` tag: recorded.
5. Pets are recorded. Other animals follow `trackFarmAnimals`, `trackWildlife`, and `trackModdedAnimals`.

The settings file is the server owner's, so it wins over a modpack's tags. Like the settings, tags only decide which new animals join. They never remove history.

A datapack can also give the breeding planner its own variant and stat odds from `data/<namespace>/familytree/breeding_rules/*.json`. [Breeding rules](breeding-rules.md) describes the format.

## Mount stats

Every player sees a mount's stats in the action bar by default. `mountAppraisal=false` turns them off for the whole server, and the `familytree.appraise` node decides for single players.

Players can also hide the line for themselves. The client mod has a setting for it. Players without the mod run `/familytree appraise off`, and `/familytree appraise on` brings the line back. `/familytree appraise` says which one applies. The command needs the `familytree.appraise` node, so it can't turn the line on where the server turned it off. A change waits for the player's `editCooldownMillis`, which limits how often the file below gets written. The 1.4.0 client mod has no such setting and gets its line from the server, so its players use the command too.

Family Tree keeps the list of players who turned the line off at `familytree-appraisal-off.txt` in the world folder, one UUID per line, outside `familytree.dat`. There is no file until somebody turns it off. Deleting a line and restarting shows that player the stats again. The file moves with the world between the mod and the plugin.

## Framed family trees

A player with the client mod clicks **Frame** in a tree and gets one item, a map that shows the whole picture. Using it on a wall hangs the tree as a grid of glow item frames with one map each, up to 8 wide and 6 tall. The clicked block holds the bottom row's middle map. When the tree doesn't fit there, the server tries spots up to 2 blocks lower or to either side, nearest first, that still cover the clicked block. A shifted spot needs a flat, solid face behind every map, an empty block in front of it, and no entity such as an armor stand in the way. Glow frames show their maps at full light, so a tree stays readable in a dark room. They are free, like the frames 1.6.0 hung: the server never drops a frame item when a tree comes down. Punching any of them takes the whole tree down as the same item. So does anything else that knocks one frame off: a broken wall, a piston, or an explosion. With the `doEntityDrops` game rule off the tree comes down and drops nothing, as any item frame does. A survival player with a full inventory finds the new item at their feet. A full creative inventory deletes any item it is given, so there the tree takes the player's hand and the server throws the item it replaced in front of them.

The frames and maps are vanilla. Players without the mod see the tree, can hang one they were given, and can take it down. Nothing about it goes into `familytree.dat`. The world saves each map as `data/map_<number>.dat`, like a map a player locked on a cartography table, plus one more for the picture on the item. A 4 by 3 tree uses 13 map numbers. Maps stay in the world after the tree is gone, as vanilla maps do.

The player's client draws the picture, and the server can't check that it shows a family tree. That makes a framed tree as open as a sign or a banner, so the limits are yours:

- `framedTrees=false` refuses uploads and stops new trees from being hung. Trees already on a wall stay. Deny `familytree.frame` to single players or groups for the same effect.
- `frameCooldownMillis` spaces out a player's trees. A refused upload stores nothing.
- `framedTreeCost` charges one empty map per tile on the wall in survival and adventure mode.
- The server accepts only map colors the game has, at most 48 maps per tree, and one unfinished upload per player.

Hanging a tree asks the same questions as placing an item frame on each block, so spawn protection and adventure mode stop it. A claim mod that only watches block and entity placement events doesn't see these frames. If your claims work that way, deny `familytree.frame` outside the groups you trust.

A framed tree item copies like any map, with one empty map on a crafting table or a cartography table. On a server without Family Tree, or with the plugin, the maps and frames still show. There a punch drops one map, a second punch drops its empty glow item frame, and the rest stay, and those maps hang the whole tree again once the mod is back. Trees hung by 1.6.0 stay in plain item frames, and 1.6.0 takes down trees in glow frames the same way.

## Web map markers

Family Tree can put pets on [BlueMap](https://bluemap.bluecolored.de/), on the plugin and on the mod's Fabric, NeoForge, and Forge servers. It is off by default. Family Tree doesn't bundle BlueMap, and a server without it starts as usual.

A web map has no login, so anyone who can open its address sees every marker on it, and Family Tree can't check a permission node for them. That is why a pet shows only when two things are true:

1. The server sets `mapMarkers=true`.
2. The pet's owner ran `/familytree map on`. That needs the `familytree.map` and `familytree.locate` nodes, so `ownersCanLocate=false` leaves it to operators. It also waits for the player's `editCooldownMillis`, which limits how often the opt-in file gets written.

Then the map shows the owner's living pets and named animals, at the position Family Tree last saw them. Unnamed farm animals, dead animals, animals without an owner, and every pet of an owner who didn't opt in stay off the map. Each marker shows the pet's name, species, and owner name. Markers sit in a "Pets" layer that viewers can hide. Family Tree shows at most 2,000 markers.

Players change their mind with `/familytree map off`, which needs no node, has no cooldown, and takes their pets off the map at the next update, within five seconds. `/familytree map` says whether their pets show. An owner who is online and loses `familytree.map` or `familytree.locate` drops off the map until they get it back. Bukkit and the loaders can't check nodes for offline players, so an offline owner's choice stays as it was. Setting `mapMarkers=false` and running `/familytree reload` takes every marker off at once.

Family Tree keeps the list of owners who opted in at `familytree-map-owners.txt` in the world folder, one UUID per line, outside `familytree.dat`. Deleting a line and restarting takes that owner's pets off the map. The file moves with the world between the mod and the plugin.

Markers update every `mapMarkerSeconds`, 60 by default. A loaded animal's marker follows it. Any other animal stays at the position saved when its chunk last unloaded, and Family Tree never loads a chunk for the map. It also updates right after a player opts in or out, after `/familytree reload`, and when BlueMap reloads. If BlueMap rejects the markers, Family Tree logs one warning and tries again at the next update. A BlueMap whose API no longer matches stops getting markers until the server restarts.

To set it up, install BlueMap, set it up as its documentation says, then set `mapMarkers=true` and run `/familytree reload`. BlueMap 5 needs Java 21, also on Minecraft 1.20.1. Family Tree compiles against BlueMap API 2.6.2 and calls only methods that API 2.8.3, the newest, still has.

## History files and crashes

Family Tree writes its history on its own thread and replaces `familytree.dat` in one step, so a killed server or a full disk leaves the last complete save. `docs/plugin.md` lists where the file is. These can sit beside it:

| File | What it is |
|---|---|
| `familytree.dat_old` | The save before the current one. If `familytree.dat` is damaged, the next start loads this one, keeps the damaged file as `familytree.dat.unreadable-<date>_<time>`, and writes both names to the log. |
| `familytree.dat.tmp` | A save that a crash cut short. The next save overwrites it. |
| `familytree.dat_old-<date>_<time>` | An older history that Family Tree set aside because `familytree.dat` was gone. |

Deleting `familytree.dat` while the server is stopped starts an empty history, even with `familytree.dat_old` still there. A 26.x world upgraded from an older version imports its old `data/familytree.dat` again if that file is still there. To go back one save, stop the server and copy `familytree.dat_old` over `familytree.dat`. `/save-all flush` returns after the write finishes, so a backup can copy the world then. Check the log for a failed write, because the command doesn't report one. On the plugin only a server stop waits for it.

If a write fails, the log says so and the next save tries again. If the write at a server stop fails, the save before it can be the one you start with.

Family Tree 1.7.1 and older never update `familytree.dat_old`. After a downgrade it keeps its old date until a newer version saves again.

## Tested servers

Each loader ran a real dedicated server with two offline clients joined at once: Alice with the client mod and Bob with an unmodded client. The server console summoned owned wolves and horses, set two animals in love for each player, and let vanilla AI breed them. LuckPerms nodes were set from the console while both players were online.

![Alice's tree screen shows both of Sprout's parents; Bob's chest menu shows one as an unknown parent](media/multiplayer-hidden-parent.webp)

Alice, an operator with the client mod, and Bob, on an unmodded client, look at the same foal on the Fabric 1.21.11 test server. Bob owns Sprout, but its other parent is Alice's, so his menu shows it as unknown.

| Server | Clients | Other mods on the server | Result |
| --- | --- | --- | --- |
| Fabric 1.21.11, Loader 0.19.3, Fabric API 0.141.6 | Fabric with Family Tree, vanilla 1.21.11 | LuckPerms 5.5.21, spark 1.10.170, Lithium 0.21.4, FerriteCore 8.2.0, C2ME 0.3.6.0.0, Krypton 0.2.10, Chunky 1.4.55, ServerCore 1.5.15, No Chat Reports 2.18.0, Clumps 29.0.0.1 | Passed |
| Fabric 26.3, Loader 0.19.3, Fabric API 0.165.0 | vanilla 26.3 | LuckPerms 5.5.85 | Passed the node grant and deny checks |
| Fabric 26.4, Loader 0.20.1, Fabric API 0.169.4 | Fabric with Family Tree, vanilla 26.4 | LuckPerms 5.5.95, BlueMap 5.31, WTHIT 22.1.0 | Passed the checks of every node, the web map markers, and the tooltip |
| NeoForge 1.21.1, 21.1.252 | NeoForge with Family Tree, vanilla 1.21.1 | spark 1.10.124, Lithium 0.15.4, FerriteCore 7.0.3, ModernFix 5.27.27, Chunky 1.4.23, C2ME 0.4.0-alpha.0.124, No Chat Reports 2.9.1, Clumps 19.0.0.1 | Passed. LuckPerms and ServerCore could not run, as described below. |
| NeoForge 1.21.11, 21.11.48 | NeoForge with Family Tree, vanilla 1.21.11 | LuckPerms 5.5.21, spark 1.10.170 | Passed |
| NeoForge 26.3, 26.3.0.100 | NeoForge with Family Tree, vanilla 26.3 | LuckPerms 5.5.87 | Passed the node grant and deny checks |
| NeoForge 26.4, 26.4.0.34-beta | NeoForge with Family Tree, vanilla 26.4, one after the other | LuckPerms 5.5.95 | Passed the node grant and deny checks |
| NeoForge 26.4.1, 26.4.1.5-beta | vanilla 26.4.1 | LuckPerms 5.5.98 | Passed the node grant and deny checks |
| Forge 1.20.1, 47.4.28, Java 17 | Forge with Family Tree, vanilla 1.20.1 | LuckPerms 5.4.102, spark 1.10.53, Canary 0.3.3, FerriteCore 6.0.1, ModernFix 5.27.91, Chunky 1.3.146, ServerCore 1.5.2, No Chat Reports 2.2.3, Clumps 12.0.0.4 | Passed |

Every full run on Fabric 1.21.11, NeoForge 1.21.1, and Forge 1.20.1 checked:

- breeding between animals of different players. A wolf of Bob's and a wolf of Alice's had a puppy that both families show, and each player sees the other's animal as an unknown parent under the default `viewPolicy`. When Alice fed one cow and Bob fed its mate, each parent went to the player who fed it.
- the chest menu on the unmodded client, a family with a hidden parent, renaming through the anvil, and the player's inventory staying unchanged.
- the screens on the modded client, for the player's own pets and, as an operator, for everyone's.
- that a player can't locate or edit another player's pet by command.
- the scan cooldown, and `/familytree reload` reporting a bad value while players were online.
- the same history after stopping and starting the server, including a menu rename.
- a Chunky pregeneration of about 1,500 to 2,600 chunks with no errors.

Some checks ran on fewer loaders:

- After `op`, the operator located and relinked another player's pet by command, on Fabric 1.21.11 and NeoForge 1.21.1.
- `viewPolicy=EVERYONE_ALL` applied with `/familytree reload` while players were online, on Fabric 1.21.11 and NeoForge 1.21.1. A 60-second scan cooldown applied the same way on Fabric.
- The linking stick added a wild cow and selected it, on Fabric 1.21.11 and on Forge 1.20.1's item names.
- LuckPerms on Fabric 1.21.11, NeoForge 1.21.11, and Forge 1.20.1: denying `familytree.menu` and `familytree.parents` for one player, and granting `familytree.prune` and `familytree.others.view` to a player who isn't an operator. Fabric 1.21.11 also denied `familytree.rename` and `familytree.linkingstick`, and Rename and Add parents disappeared from that player's chest menu. NeoForge 1.21.11 refused a rename from the modded screen with `familytree.rename` denied. Fabric 26.3 granted `familytree.prune` and denied `familytree.locate`. Fabric 26.4 denied all 12 nodes a player has by default and granted the five that only operators have. NeoForge 26.3 denied `familytree.locate`, `familytree.menu`, and `familytree.rename` and granted `familytree.others.view` and `familytree.prune` to a player who isn't an operator, without a relog; an unset node fell back to the operator default. NeoForge 26.4 denied `familytree.use`, `familytree.locate`, and `familytree.rename` and granted `familytree.reload` to a player who isn't an operator, also without a relog. Without `familytree.use` the server refused `/familytree`, its subcommands, and two names from `commandAliases`, and the modded browser got no list.

### Known problems with other mods

- LuckPerms 5.4.140, the last LuckPerms build for NeoForge 1.21.1, disconnects every player at login with "Invalid player data" on NeoForge 21.1.252 and 21.1.265, with or without Family Tree. Its player data isn't ready when NeoForge asks for it. Family Tree needs NeoForge 21.1.252 or newer on 1.21.1, so its nodes can't use LuckPerms there yet; it falls back to operator levels. LuckPerms works on NeoForge 1.21.11 and 26.x.
- ServerCore 1.5.19 with that LuckPerms build on NeoForge 1.21.1 fails the same way, also without Family Tree.
- ServerCore's breeding cap is off by default. When a server turns it on, babies it prevents are never born, so Family Tree has nothing to record.
- C2ME for NeoForge 1.21.1 is an alpha. It worked in these tests.

## Performance

Measured with spark on the Fabric 1.21.11 server above, with LuckPerms and spark, 5,022 records in the history (5,000 of them synthetic unnamed farm animals in families), 300 farm animals loaded near two players, and both players online. Other jobs kept the host's CPU 80 to 90% busy, so absolute tick times run high.

- Idle: 20 TPS, a median tick of 12.8 ms, and 20.6 ms at the 95th percentile.
- A 94-second profile while both players opened the screens and the chest menu three times, three saves ran, `/familytree list` and `/familytree scan` ran, and a player teleported to load new chunks: Family Tree used 0.40% of the server thread. Entity loading, unloading, and breeding never showed up at spark's 4 ms sampling interval.
- Per action with 5,022 records: opening the screens with every pet visible took about 41 ms of server time, most of it measuring records to split the snapshot into pages; a save took about 30 ms; `/familytree list` took about 25 ms; opening the chest menu took about 21 ms; and a scan took about 3 ms. These run once per action, and the open and scan cooldowns limit how often one player can trigger them. The snapshot cost grows with the number of visible records.
- Memory: the server heap held 261 MB, and Family Tree's own objects took 0.8 MB for 5,022 records.
- With the other server mods added, Chunky generated 2,601 chunks in 7 seconds, and ticks then ran at a 8.5 ms median.

