# Breeding rules for mods and data packs

The breeding planner knows Minecraft's own odds: sheep wool, axolotl colors, panda genes, horse coats, foal speed, jump, and health, and the rest. A mod that adds animals, or changes how vanilla ones breed, can give the planner its own odds in two ways:

- A data pack file at `data/<namespace>/familytree/breeding_rules/<name>.json`.
- A Java provider registered with `com.egakh.familytree.api.BreedingRuleRegistry`.

A rule changes what the planner predicts. It never changes what Minecraft does when two animals breed, so write rules that match the mod or data pack that changes breeding. Rules save nothing in `familytree.dat`.

Without any rule, the planner's output is the same as Family Tree 1.4.0's. A test pins it for horses, donkeys, mules, llamas, camels, sheep, axolotls, pandas, mooshrooms, rabbits, frogs, cats, wolves, and more.

## Where rules apply

- The planner and **Best pairs** screens in the client mod.
- `/familytree breed <a> <b>`.
- **Plan breeding** in the chest menu, and the book it opens.
- The same command and menu in the [Paper and Spigot plugin](plugin.md#breeding-rules).

The server sends its data pack rules to players with the client mod over the optional `familytree:breeding_rules_v1` channel, right before the browser's first snapshot. A client on a server without that channel, such as Family Tree 1.4.0, uses only the Java providers of mods installed on the client. When `/reload` changes a rule, the server sends the rules again to every player online with the client mod, and an open planner or **Best pairs** screen shows the new odds at once. A 1.4.1 client shows them the next time it opens the planner. The chest menu's book is a finished copy, so a player without the client mod chooses **Plan breeding** again.

## Data pack rules

Each file holds one rule. Its ID is the file's namespace and path, so `data/examplemod/familytree/breeding_rules/zebras.json` is `examplemod:zebras`. Data pack rules load when the server starts and again on `/reload`.

```json
{
  "species": ["examplemod:zebra", "examplemod:okapi"],
  "priority": 10,
  "description": "Zebra coats from Example Mod 2.3",
  "variants": [
    { "parents": ["striped", "striped"], "offspring": { "striped": 3, "spotted": 1 } },
    { "parents": ["striped", "*"], "offspring": { "$parents": 2, "$other": 1 } },
    { "parents": ["*", "*"], "offspring": { "$parents": 1 } }
  ],
  "stats": {
    "speed": { "type": "inherit", "min": 0.15, "max": 0.4 },
    "health": { "type": "uniform", "min": 20, "max": 40 }
  }
}
```

| Field | Required | Meaning |
| --- | --- | --- |
| `species` | yes | One entity ID or a list of them. An ID without a namespace means `minecraft:`. |
| `priority` | no | A whole number, 0 by default. Higher priorities are asked first. |
| `description` | no | Text for the file's readers. Family Tree ignores it. |
| `variants` | one of these two | A list of cases, described below. |
| `stats` | one of these two | Rules for `speed`, `jump`, and `health`, described below. |

Family Tree rejects any other field, so a typo shows up in the log instead of being ignored.

### Variants

A case has `parents` and `offspring`. `parents` lists two variant IDs in either order, and `*` matches any variant. When several cases in one rule match, the one with fewer `*` wins; among equals, the first in the file wins. When no case matches, the next rule gets the question.

`offspring` maps variants to weights. Family Tree divides each weight by the total, so `3` and `1` read as 75% and 25%. Two keys are special:

- `$parents` splits its weight between the two parents' variants, half each.
- `$other` is the share the rule can't name, such as a pick the biome makes at birth. The planner shows it as "decided another way".

One `offspring` object may name at most 64 variants. `$parents` counts as two, because it names both parents' variants, and `$other` counts as none.

Variant IDs are the strings Family Tree saves in `variant_id`:

- An enum name for sheep (`red`), axolotls (`blue`), rabbits, foxes, parrots, llamas, and mooshrooms.
- A registry key for cats, frogs, wolves, pigs, cows, and chickens, such as `minecraft:warm`.
- `coat/markings` for horses, such as `white/black_dots`.
- `main/hidden` for panda genes, such as `brown/normal`.
- Whatever a modded animal's variant returns, for modded species. Naturalist and Wilder Wild use registry keys such as `naturalist:white_tiger` and `wilderwild:poppy`. Critters and Companions and Alex's Mobs number their variants from 0, and Family Tree saves `0` and shows "Variant 1". A Friends&Foes moobloom saves its flower's name, such as `buttercup`.

A rule only answers for two parents of the same species whose variants Family Tree has read. Frogs have no built-in odds, because a frog's variant depends on where its tadpole grows up, so the planner shows frog odds only when a rule gives them.

### Stats

Stat rules use Minecraft's attribute units, the same units `horse_stats` saves. Vanilla horses range from 0.1125 to 0.3375 speed, 0.4 to 1.0 jump strength, and 15 to 30 health.

- `inherit` is Minecraft's horse rule: the parents' average plus a random spread, folded back inside `min` and `max`. With vanilla bounds it gives exactly the planner's built-in numbers.
- `uniform` means every value from `min` to `max` is equally likely, whatever the parents have.

`min` must be 0 or more and below `max`. Stat rules go by the foal's species, so a rule for `minecraft:mule` covers a horse and a donkey. A llama and a trader llama can have either kind of baby, so their pair uses a stat rule only when both species get the same one. Llama strength has no rule; it keeps its built-in odds. Family Tree reads speed, jump, and health only from animals built on Minecraft's horse classes, so a stat rule shows numbers only once both parents have recorded stats. Stats without a rule keep their built-in odds, and the planner adds a line saying that some stats follow a rule.

### Errors

Family Tree skips a file it can't use and logs why, with the data pack's name:

```
Skipped breeding rule examplemod:zebras from data pack file/zebras: variants[1].offspring.striped must be 0 or more
Loaded 3 breeding rules from data packs; skipped 1
```

Other files still load. A skipped file never stops the server or `/reload`.

### Animals from other mods

Family Tree 1.6.0 has built-in odds for the animals below. A data pack rule or a provider for the same species still answers first, so a rule you already use keeps working, and you can override any of these.

| Mod | Species | Baby's variant |
| --- | --- | --- |
| Wilder Wild | Moobloom | The table under [Example pack for Wilder Wild](#example-pack-for-wilder-wild) |
| Naturalist | Crab, giant isopod, hedgehog, rat, tiger, tortoise | One parent's variant, 50% each |
| Critters and Companions | Ferret, jumping spider, leaf insect, roly poly, sea bunny, snail, stag beetle, stick bug | One parent's variant, 50% each |
| Friends&Foes | Moobloom | One parent's flower, 50% each |
| Alex's Mobs | Mantis shrimp | One of its three variants at random |
| Alex's Mobs | Hummingbird, seal | Always the first variant |

For any other modded animal the planner says it can't predict variants, until a rule or provider gives odds. [Animals from other mods](testing.md#animals-from-other-mods) in the testing guide lists what was measured and which animals have no odds.

### Example pack for Wilder Wild

[`examples/wilder-wild-breeding-rules`](../examples/wilder-wild-breeding-rules) gives the planner the odds for moobloom calves in [Wilder Wild](https://github.com/FrozenBlock/WilderWild) by FrozenBlock. Family Tree 1.6.0 has the same odds built in, so you no longer need the pack. It stays here as a worked example of a rule, and for Family Tree 1.4.1 and 1.5.0 with Wilder Wild on Minecraft 26.1 to 26.3. Minecraft 1.21.8 and older can't load it.

If the pack is already in your world, leave it or delete it. With it, the planner uses its rule, which gives the same odds. Without it, 1.6.0 uses the built-in ones. `ExamplePackTest` compares the two for all 225 ordered pairs of the 15 flowers.

To install it on 1.4.1 or 1.5.0:

1. Download this repository from GitHub with **Code**, **Download ZIP**, and unpack it.
2. Copy the `wilder-wild-breeding-rules` folder from `examples/` into the `datapacks` folder of your world. On a server, players don't need a copy.
3. Run `/reload` or open the world again. If you have no other rules, the log says `Loaded 1 breeding rules from data packs; skipped 0`.

On 1.4.1 and 1.5.0 without the pack, the planner says it can't predict variants for animals from other mods. The pack and 1.6.0 give these odds:

| Parents' flowers | Calf's flower |
| --- | --- |
| Two of the same flower | The same flower |
| Dandelion with poppy or red tulip | Marigold 50%, orange tulip 50% |
| Lily of the valley with poppy or red tulip | Pink tulip |
| Cornflower with poppy or red tulip | Pasqueflower |
| Cornflower with lily of the valley | Blue orchid |
| Pasqueflower with pink tulip | Allium 50%, carnation 50% |
| Any other pair | Either parent's flower, 50% each |

Wilder Wild looks up the dye each parent's flower crafts into. When a recipe mixes the two dyes into a third, the calf gets a random one of the flowers that craft into that third dye. Otherwise it gets one parent's flower.

The odds come from Wilder Wild 4.3.3's source:

- [`FlowerCow.java`](https://github.com/FrozenBlock/WilderWild/blob/cd031362ab26b0a24cdc97442517f497f62a3918/common/src/main/java/net/frozenblock/wilderwild/entity/FlowerCow.java#L298-L354) picks the calf's variant.
- [`moobloom_variant/`](https://github.com/FrozenBlock/WilderWild/tree/cd031362ab26b0a24cdc97442517f497f62a3918/common/src/generated/resources/data/wilderwild/wilderwild/moobloom_variant) lists the 15 mooblooms and their flowers.
- [`orange_dye_from_marigold.json`](https://github.com/FrozenBlock/WilderWild/blob/cd031362ab26b0a24cdc97442517f497f62a3918/common/src/generated/resources/data/wilderwild/recipe/orange_dye_from_marigold.json), [`magenta_dye_from_carnation.json`](https://github.com/FrozenBlock/WilderWild/blob/cd031362ab26b0a24cdc97442517f497f62a3918/common/src/generated/resources/data/wilderwild/recipe/magenta_dye_from_carnation.json), and [`purple_dye_from_pasqueflower.json`](https://github.com/FrozenBlock/WilderWild/blob/cd031362ab26b0a24cdc97442517f497f62a3918/common/src/generated/resources/data/wilderwild/recipe/purple_dye_from_pasqueflower.json) give the dyes of Wilder Wild's own flowers. The other flowers and the mixes use Minecraft's recipes.

The game agrees with them. The [modded rules runner](testing.md#breeding-rules-for-a-modded-animal) bred 2,000 calves with the mod's own code for each of the 120 pairs of flowers, and every pair fit the planner's odds. With the pack it ran with Wilder Wild 4.3.3 on Fabric and NeoForge 26.2 and 26.3, and with 4.2.9 on Fabric 26.1.2. The testing guide lists the runs of the built-in odds without the pack.

A mod or data pack that adds mooblooms or changes dye recipes also changes what Wilder Wild breeds. Neither the built-in odds nor the example pack follow such changes. A moobloom with a flower Family Tree doesn't know gets one parent's flower in the planner, so write a rule to match. Wilder Wild's crabs, ostriches, and penguins need no rule, because their babies have no variants to choose from.

## Java API

The API lives in `com.egakh.familytree.api` and has no Minecraft classes in it. It works the same on Fabric, NeoForge, and Forge.

```java
public final class ZebraBreedingRules implements BreedingRuleProvider {
    @Override
    public OffspringVariants variants(String species, String parentA, String parentB) {
        if (!species.equals("examplemod:zebra")) return null;
        if ("striped".equals(parentA) && "striped".equals(parentB))
            return OffspringVariants.of(Map.of("striped", 3.0, "spotted", 1.0));
        return null;
    }

    @Override
    public StatRule stat(String species, String stat) {
        if (species.equals("examplemod:zebra") && stat.equals("speed")) return StatRule.inherit(0.15, 0.4);
        return null;
    }
}
```

Return null to pass the question to the next rule. `new OffspringVariants(weights, unpredictable)` takes the `$other` share as its second argument. A parent's variant is null when Family Tree hasn't read it.

Register the provider on both the client and the server, since the planner screen runs on the client. Keep Family Tree optional by touching its classes only after checking that it's loaded:

```java
final class FamilyTreeCompat {
    static void register() {
        BreedingRuleRegistry.register("examplemod:zebras", 0, new ZebraBreedingRules());
    }
}

// Fabric, in ModInitializer.onInitialize
if (FabricLoader.getInstance().isModLoaded("familytree")) FamilyTreeCompat.register();

// NeoForge and Forge, in the mod's constructor
if (ModList.get().isLoaded("familytree")) FamilyTreeCompat.register();
```

Compile against the Family Tree jar for your target with `compileOnly` (or `modCompileOnly` on Fabric Loom). Registering again with the same ID replaces the provider, and `BreedingRuleRegistry.unregister(id)` removes it.

Family Tree calls providers on the server thread for commands and menus and on the client thread for the screens. Answer quickly, change nothing, and expect either thread.

## Which rule wins

Family Tree asks the rules in this order and uses the first usable answer:

1. Data pack rules, by `priority`, highest first, then by rule ID.
2. Java providers, by priority, highest first, then by provider ID.
3. Family Tree's built-in odds.

Variants and each stat are separate questions. One rule can give the variant odds while another gives speed and a third gives nothing at all.

A provider that throws, or answers with weights that are negative, not finite, or all zero, is skipped for that question, and the next rule answers. Family Tree logs each kind of problem once per provider. An answer may name at most 64 variants. Family Tree divides weights by their total, so they don't need to add up to 1 or 100.

## Limits

- Rules don't change saves. A world that used rules opens in Family Tree 1.4.0 unchanged; that version just shows its built-in odds again.
- A server sends at most 262,144 characters of rule JSON to each client. Above that it logs a warning once and sends no rules. A client that already holds the server's earlier rules gets an empty rule set instead, so its screens drop them and fall back to their own Java providers. On Spigot 1.20.1 the plugin also has to fit the rules in one 32,766-byte plugin message, and the same fallback applies when they don't.
- A rule file may list at most 1,024 variant cases.
- Family Tree has no genetics system. A rule gives odds for one baby from two parents' current variants; it can't track hidden genes across generations, except through the variant string itself, as pandas do with `main/hidden`.
