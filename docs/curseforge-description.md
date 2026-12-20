# Track your pets' families

![Panning and zooming across four generations of horses in the Family Tree screen](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/tree-tour.gif)

Family Tree records the parents of every animal you breed. Press **H** to open the tree and follow any family back through the generations. Tamed pets join on their own. Farm animals join when you breed or name them.

*Vanilla Minecraft bred every baby on this page. Scripts set up the scenes.*

## Breed better horses

![A baby horse's stats beside both parents, with a green triangle for jump and a red one for health](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/foal-stats.webp)

Every horse shows its speed, jump height, and health. A green ▲ marks a stat higher than both parents, a red ▼ one lower than both. Sort your herd by any stat to pick the next pair. Works for horses, donkeys, mules, llamas, and camels.

Look at a mount or ride it, and the same stats show in your action bar.

## Plan the next baby

![The breeding planner for two horses: half siblings, each stat's range, and the chance to beat both parents](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/breeding-planner.webp)

Pick two animals before you feed them. The planner shows each stat's range, the chance the baby beats both parents, the odds of each color, and how closely the pair is related. **Best pairs** ranks every pair in your herd.

## See relatives in the world

![A horse glows white, with its parents in orange, siblings in green, and children in blue, each labeled](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/relatives-in-world.webp)

Hold the `` ` `` key, left of 1, and look at an animal. Its parents, siblings, children, and grandparents nearby glow in their own colors, with labels. Only you see them.

## Colors and genes

![A pink lamb's tree: a white and a red parent, and a note that their wool colors mixed](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/sheep-variant.webp)

Find out why a lamb came out pink or a panda brown. Rare colors, like a blue axolotl or a brown mooshroom, get a gold ★.

## Works on servers

![One player's tree screen above another player's chest menu, both showing the same family on one server](https://raw.githubusercontent.com/kharitonov-egor/family_tree/main/docs/media/server-two-players.webp)

Install Family Tree on the server and it saves every player's animals with the world. Players with the mod press **H**. Players without it type `/familytree` and get chest menus.

Only an animal's owner or an operator can rename it, change its parents, or locate it. By default players see their own animals. A server can let everyone browse every family, with other players' animals view-only and their coordinates hidden.

Server owners get a commented settings file, `familytree.*` permission nodes for LuckPerms, and a plugin for Paper, Purpur, and Spigot. The [server guide](https://github.com/kharitonov-egor/family_tree/blob/main/docs/servers.md) lists every setting and node.

A server can also put pets on BlueMap for owners who opt in, and the plugin adds PlaceholderAPI placeholders for scoreboards and chat. Both are off by default.

## Also

- Export any family as a PNG. Exports leave out player names and coordinates.
- **Locate pet** puts a pet's coordinates in chat.
- Add parents to pets you tamed before installing the mod.
- New players get an **Example family** of six made-up horses to open and look around.
- Works with Jade, WTHIT, JourneyMap, Xaero's Minimap, and Mod Menu. All optional.
- Machine-translated into 14 languages.
- **Send feedback** on the Getting started and Settings screens sends nothing until you press Send.

## New in 1.5.0

- Minecraft 26.4 on NeoForge. It's a beta, because NeoForge only has beta builds for 26.4. Fabric and the Paper and Purpur plugin run on 26.4 too.
- `/familytree appraise off` hides the mount stats in your action bar, and `/familytree appraise on` brings them back. It's for players without the client mod, which has its own setting.
- **Show example family** in Settings hides the example horses.
- BlueMap markers passed their checks on Fabric, Paper, and Purpur 26.4, and PlaceholderAPI on Paper and Purpur 26.4. WTHIT tooltips work on Fabric 26.4 again.
- An optional [example data pack](https://github.com/kharitonov-egor/family_tree/blob/main/docs/breeding-rules.md#example-pack-for-wilder-wild) gives the planner the calf odds for Wilder Wild's mooblooms on Minecraft 26.1 to 26.3.

## Versions

| Loader | Minecraft |
| --- | --- |
| Fabric or Quilt, with Fabric API | 1.20.1, 1.21.1, 1.21.4 to 1.21.11, 26.1.1 to 26.4 |
| NeoForge | 1.21.1, 1.21.4, 1.21.5, 1.21.8, 1.21.10, 1.21.11, 26.2, 26.3 beta, 26.4 beta |
| Forge | 1.20.1 |
| Paper, Purpur, or Spigot plugin | 1.20.1 to 26.4 |

Quilt can't load the 26.4 file yet. The plugin hasn't been tested on Spigot 26.4.

Use the same Family Tree version on the server and on modded clients.

## AI disclosure

AI coding assistants, mainly Claude, wrote most of Family Tree's code, directed by the author. Releases pass automated tests on every supported Minecraft version, and checks in real clients and on real servers, before they go out.

[Commands](https://github.com/kharitonov-egor/family_tree/blob/main/docs/commands.md) · [Release notes](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.5.0) · [Report a bug](https://github.com/kharitonov-egor/family_tree/issues) · [Source](https://github.com/kharitonov-egor/family_tree) · MIT licensed
