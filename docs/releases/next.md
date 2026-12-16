# Family Tree, next release

These are draft notes for the release after 1.4.1. Rename the file to `<version>.md` before publishing, because the publish scripts read `docs/releases/<mod_version>.md`.

## Other mods on Minecraft 26.4

WTHIT works on 26.4 again. Look at a recorded animal, and WTHIT's tooltip shows its Family Tree name, parents, and generation, a horse's health beside its parents', and a variant such as a sheep's wool color. WTHIT already shows a horse's speed and jump on lines of its own.

1.4.1 left WTHIT out of the 26.4 file, because WTHIT only had builds for 26.4 previews. With WTHIT installed, 1.4.1 also hid its own action bar stats for a mount you look at, since the tooltip normally shows them. So WTHIT players on 26.4 saw no Family Tree stats until they rode the horse.

The rest of these needed no changes. 1.4.1 called most of them untested on 26.4, and now they have been checked on it:

| Mod or server | Result on 26.4 |
| --- | --- |
| WTHIT 22.1.0 | Pass |
| Jade 26.4.2 | Pass |
| Mod Menu 22.0.0-rc.1 | Pass |
| JourneyMap 6.0.12 | Pass |
| Xaero's Minimap 26.6.4 | Pass |
| LuckPerms 5.5.95 | Pass, all 17 `familytree.*` nodes on Fabric, Paper, and Purpur |
| BlueMap 5.31 | Pass on Fabric, Paper, and Purpur |
| PlaceholderAPI 2.12.3 | Pass on Paper and Purpur |
| Paper 26.4 build 70, still an alpha | Pass |
| Purpur 26.4 build 2665, still experimental | Pass |
| Quilt Loader 0.30.2 and 0.31.0-beta.6 | Fail. Quilt can't load the 26.4 file yet |
| Spigot 26.4 | Not tested |

Quilt fails because both loaders report themselves as Fabric Loader 0.19.5, and Fabric API for 26.4 and Family Tree need 0.20 or newer. A Quilt Loader update has to fix that.

[Testing](../testing.md#integrations-on-264) describes each check.

## An example breeding data pack

The breeding planner can show the odds for Wilder Wild's mooblooms on Minecraft 26.1 to 26.3 if you add an optional data pack. The pack isn't in the Family Tree files, and it also works with 1.4.1. [Breeding rules](../breeding-rules.md#example-pack-for-wilder-wild) says where to get it and lists the odds. Wilder Wild is by FrozenBlock, https://github.com/FrozenBlock/WilderWild.

## Compatibility

- The changes above add no fields to `familytree.dat`, so 1.4.0 and 1.4.1 read what this release writes.
- They leave the network protocol at `4` with the same channels, so 1.4.0 and 1.4.1 clients and servers still join this release.
