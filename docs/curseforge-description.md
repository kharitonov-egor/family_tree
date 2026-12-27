# Track your pets' families

![Panning and zooming across four generations of horses in the Family Tree screen](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/tree-tour.gif)

Family Tree records the parents of the animals you breed. Press **H** to open the tree and follow any family back through the generations. Tamed pets join on their own. Farm animals join when you breed or name them.

*Vanilla Minecraft bred every baby on this page. Scripts set up the scenes.*

## Breed better horses

![A baby horse's stats beside both parents, with a green triangle for jump and a red one for health](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/foal-stats.webp)

Every horse shows its speed, jump height, and health. A green ▲ marks a stat higher than both parents, a red ▼ one lower than both. Sort your herd by any stat to pick the next pair. Works for horses, donkeys, mules, llamas, and camels.

Star Worm Equestrian (SWEM) foals join with both parents on Forge 1.20.1 and NeoForge 1.21.1, and Realistic Horse Genetics foals on Forge 1.20.1, once either parent has a record. SWEM horses have no stats here, because SWEM changes them with gait and training.

Look at a mount or ride it, and the same stats show in your action bar.

## Plan the next baby

![The breeding planner for two horses: half siblings, each stat's range, and the chance to beat both parents](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/breeding-planner.webp)

Pick two animals before you feed them. For horses, donkeys, mules, and llamas, the planner shows each stat's range and the chance the baby beats both parents. It also shows how closely the pair is related and, for many species, the odds of each color. **Best pairs** ranks pairs of horses, donkeys, or llamas, and horse and donkey pairs for mules.

## See relatives in the world

![A horse glows white, with its parents in orange, siblings in green, and children in blue, each labeled](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/relatives-in-world.webp)

Hold the `` ` `` key, left of 1, and look at an animal. Its parents, siblings, children, and grandparents nearby glow in their own colors, with labels. Only you see them.

## Colors and genes

![A pink lamb's tree: a white and a red parent, and a note that their wool colors mixed](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/sheep-variant.webp)

Find out why a lamb came out pink or a panda brown. Rare colors, like a blue axolotl or a brown mooshroom, get a gold ★.

Family Tree also reads the looks of animals from Naturalist, Critters and Companions, Friends&Foes, and Alex's Mobs, and the planner has odds for some of them. The last three were tested on Forge 1.20.1 only.

## Hang a tree on a wall

**Frame** turns a tree into a map item. Use it on a wall and the tree hangs as maps in glow item frames, readable at night and visible to players without the mod. In survival it costs one empty map per block by default, and the tooltip tells you how many first. The plugin can't make framed trees.

## Works on servers

![One player's tree screen above another player's chest menu, both showing the same family on one server](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/server-two-players.webp)

Install Family Tree on the server and it saves every player's animals with the world. Players with the mod press **H**. Players without it type `/familytree` for chest menus, or `/familytree help` for the commands they may run.

By default, only an animal's owner or an operator can rename it, change its parents, or locate it, and players see only their own animals. A server can let everyone browse every family, with other players' animals view-only and their coordinates hidden.

Server owners get a commented settings file, `familytree.*` permission nodes for LuckPerms, and optional BlueMap markers. The [server guide](https://github.com/kharitonov-egor/family_tree/blob/main/docs/servers.md) lists every mod setting and permission node. The [plugin for Paper, Purpur, and Spigot](https://github.com/kharitonov-egor/family_tree/blob/main/docs/plugin.md) also adds PlaceholderAPI placeholders.

## Also

- Export a family as a PNG. Exports leave out player names and coordinates.
- **Locate pet** puts a pet's coordinates in chat.
- Add parents to pets you tamed before installing the mod.
- New players get an **Example family** of six made-up horses to open and look around.
- Works with Jade, WTHIT, JourneyMap, Xaero's Minimap, and Mod Menu. All optional.
- Machine-translated into 14 languages.
- **Send feedback** on the Getting started and Settings screens sends nothing until you press Send.

## New in 1.7

- The tree screen fits the default GUI scale, with a **More...** drawer for tools that don't fit.
- A shorter browser header, horse coats, and a search box that starts unfocused, so **H** closes the browser.
- `/familytree help` lists the commands you may run. Getting started and Settings are split into sections.
- Mount stats you can read against grass and dark coats.
- Framed trees shift up to 2 blocks to find room, and hang in glow frames.
- 1.7.1 runs on Minecraft 26.4.1.
- 1.7.2 protects your history when the game or server dies during a save, brings back living pets that showed as dead, and is faster with thousands of animals.

## Versions

| Loader | Minecraft |
| --- | --- |
| Fabric or Quilt, with Fabric API | 1.20.1, 1.21.1, 1.21.4 to 1.21.11, 26.1.1 to 26.4.1 |
| NeoForge | 1.21.1, 1.21.4, 1.21.5, 1.21.8, 1.21.10, 1.21.11, 26.2, 26.3 beta, 26.4 and 26.4.1 beta |
| Forge | 1.20.1 |
| Paper, Purpur, or Spigot plugin | 12 tested versions from 1.20.1 to 26.4.1 |

Quilt can't load the 26.4 file yet. The [plugin guide](https://github.com/kharitonov-egor/family_tree/blob/main/docs/plugin.md#supported-servers) lists which server versions passed its checks.

Use the same Family Tree version on the server and on modded clients.

## AI disclosure

AI coding assistants, mainly Claude, wrote most of Family Tree's code, directed by the author. Releases pass automated tests on every supported Minecraft version, and checks in real clients and on real servers, before they go out.

[Commands](https://github.com/kharitonov-egor/family_tree/blob/main/docs/commands.md) · [Release notes](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.7.2) · [Report a bug](https://github.com/kharitonov-egor/family_tree/issues) · [Source](https://github.com/kharitonov-egor/family_tree) · MIT licensed
