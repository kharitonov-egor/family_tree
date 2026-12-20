# Distribution and download target

The target is 10,000 cumulative Modrinth downloads. The audit baseline was 480. Platform totals include repeat downloads and upgrades. On October 2, Modrinth had 566 downloads and CurseForge had 98. Keep the platform totals separate.

The 1.1.0 work addresses release reliability, current game support, known-family onboarding, page clarity, and PNG sharing. Public daily counters live in `docs/metrics/`; a scheduled GitHub workflow updates them. Review the seven-day change after releases and page changes. The first dated page experiment uses the promise "Keep your first wolf in the family tree after it's gone" and shows an actual exported family before explaining controls.

## Publishing a release

`scripts/publish_release.py` publishes one release folder to Modrinth, CurseForge, and Hangar. Build, test, and commit first, then run `python scripts/release_manifest.py`, which writes `build/releases/<version>/manifest.json`.

```sh
python scripts/publish_release.py --manifest build/releases/<version>/manifest.json --quilt --first-upload
python scripts/publish_release.py --manifest build/releases/<version>/manifest.json --quilt --first-upload --publish
```

The first command is a dry run. It uploads nothing and writes no file. It hashes every jar against the manifest's SHA-512, asks each platform which versions it already has, and prints what a real run would upload. With `--publish` the script repeats those checks on every platform and uploads only after all of them pass. A missing Hangar project or a missing token stops the run before Modrinth gets a file.

`--targets modrinth curseforge` limits a run to the platforms it names, and `--skip hangar` leaves one out. `--quilt` lists the Fabric files for Quilt, except the targets in `NO_QUILT` in `scripts/release_manifest.py`, which Quilt can't load. That is 26.4 today.

| Platform | Files | How a rerun finds an earlier upload | Secret |
| --- | --- | --- | --- |
| Modrinth | Every mod jar and the plugin | The version number, then its SHA-512, game versions, and loaders | `MODRINTH_TOKEN` |
| CurseForge | The mod jars | `curseforge-published.json` next to the manifest | `CURSEFORGE_TOKEN` |
| Hangar | The plugin | The version name, then the file's SHA-256 | `HANGAR_API_KEY` |

A rerun uploads only what is missing. If a platform holds a version under the same name with another file, the script stops, and the jars need a new `mod_version`. Each platform's uploads are recorded in `modrinth-published.json`, `curseforge-published.json`, and `hangar-published.json` next to the manifest.

### Secrets

The scripts read `MODRINTH_TOKEN`, `CURSEFORGE_TOKEN`, and `HANGAR_API_KEY` from the environment, then from `.env` at the repository root, which git ignores. `FAMILYTREE_ENV` names another file for a worktree that has no `.env`. `.env.example` lists the names with placeholders. The scripts never print a value, and Hangar errors have the key and session token replaced before they are shown.

A dry run works with no secrets set and says which checks it skipped. With them it also confirms the Modrinth token, resolves CurseForge's version tags for every file, and checks the Hangar key's permission.

- `MODRINTH_TOKEN` is a personal access token from <https://modrinth.com/settings/pats>. [MODRINTH_API.md](MODRINTH_API.md) lists its scopes.
- `CURSEFORGE_TOKEN` is an upload API token from <https://authors.curseforge.com/#/settings/api-tokens>.
- `HANGAR_API_KEY` is a Hangar API key with the `create_version` permission. The steps are under Hangar below.

### Modrinth

Nothing needs creating. Each jar becomes one version of project `CVQKDAe7`, and the plugin version lists the Paper, Spigot, and Purpur loaders. `scripts/publish_modrinth.py` still updates the page, gallery, and icon.

`--update-page` replaces the live page body with `modrinth_description.md`, so that file must match the live page before every run. Anything edited on the site and never copied back is deleted. To check, fetch `body` from `https://api.modrinth.com/v2/project/familytree` and compare it with the file. The two differ only in the six image links, where the file has `media:<key>` and the live body has that gallery item's CDN URL. Keep the keys in the file, because `scripts/curseforge_description.py` turns them into GitHub links for `docs/curseforge-description.md`. On December 20, 2026 the live page matched the file except for PR #47's Send feedback line. The file was then rewritten for 1.7.0, and the CurseForge copies were regenerated from it.

### CurseForge

The mod jars go to project `1718788`. The plugin stays off it because CurseForge lists Bukkit plugins in a separate project. The upload token can't list a project's files, so the script knows only the uploads in `curseforge-published.json`. For a version with no record yet, check the project's Files page, then pass `--first-upload`. Drop the flag on a retry. Files go public after CurseForge's review, and the description still has to be pasted by hand.

### Hangar

[Hangar](https://hangar.papermc.io) is PaperMC's plugin repository. Its platforms are Paper, Velocity, and Waterfall, so the plugin jar goes up as a Paper file with the game versions in `PLUGIN_GAME_VERSIONS`. Purpur runs Paper plugins and has no platform of its own, so Purpur admins use the Paper file. Hangar doesn't list Spigot, and Spigot admins get the same jar from Modrinth.

The version keeps the manifest's name, such as `1.5.0+plugin`, which is also what `plugin.yml` and Modrinth show. Its description is `docs/releases/<version>.md`. A release goes to the Release channel, a beta to Beta, and an alpha to Alpha.

On December 19, 2026 Hangar had no Family Tree project, and the script stops with "Hangar has no project named FamilyTree" until one exists. To set it up:

1. Sign in at <https://hangar.papermc.io> and create a project named `FamilyTree`. Hangar accepts 3 to 28 letters, digits, hyphens, and underscores, and the name becomes the slug the script uploads to. If the name is taken, pick another and add `HANGAR_PROJECT=<name>` to `.env`.
2. Give it a summary of at most 120 characters, such as the `description` in `plugin.yml`, a category, the MIT license, and links to the source and the issue tracker. The main page needs at least 15 characters.
3. Open the profile menu, then Settings, then API keys. Tick `create_version`, name the key, and create it. Hangar shows the key once. Add it to `.env` as `HANGAR_API_KEY`.
4. Hangar creates the Release channel. Before publishing a beta or an alpha, add a Beta or Alpha channel on the project's Channels page. Channel names take letters and digits only, and a project holds five.
5. Run `python scripts/publish_release.py --manifest <manifest> --targets hangar`. It prints the project's owner, checks that the key can create versions there, and checks every game version against the Paper versions Hangar lists.

Without `HANGAR_API_KEY` the dry run sees only public projects, so it can report a project nobody else can see yet as missing. With the key it signs in first. If Hangar hasn't added a new Paper version yet, the script stops before uploading. Pass `--skip hangar`, and publish there with `--targets hangar` once Hangar lists it. Hangar takes files up to 10 MB, and the 1.5.0 plugin jar is 0.8 MB.

## Available media

The current page media are in `docs/media/`, listed with their captions in `docs/media.json`, and the launch clips are in `docs/launch/`. [testing.md](testing.md#page-media) describes how they were captured. The horse, sheep, and panda scenes are automated with vanilla AI breeding; the server scene used two real clients. Captions and page copy must preserve that distinction. The older wolf clips and images stay in `docs/` because earlier pages and the v1.1.0 release link to them.

## CurseForge listing

The [Family Tree project](https://www.curseforge.com/minecraft/mc-mods/family-tree) is project `1718788`. The project and all eight 1.1.0 files were submitted on September 30 UTC. On October 2, the public listing and all eight files were available, with 98 total downloads. ModDex also has a [merged listing](https://moddex.gg/mod/familytree) for the Modrinth and CurseForge projects.

The listing has the saved logo, MIT license, Utility & QoL and Mobs categories, GitHub source and documentation links, and a bug-report link in the description. Comments and third-party distribution are enabled. Four gallery images have captions that distinguish actual automated vanilla breeding from staged pet records. The animated gameplay scene also renders in the description. The media dialog supports YouTube videos, so the MP4 clips remain on the GitHub release.

| Minecraft | Loader | File ID | Release type |
| --- | --- | --- | --- |
| 1.21.1 | Fabric | 9015237 | Release |
| 26.1.1 | Fabric | 9015261 | Release |
| 26.1.2 | Fabric | 9015267 | Release |
| 26.2 | Fabric | 9015268 | Release |
| 26.3 | Fabric | 9015269 | Release |
| 1.21.1 | NeoForge | 9015270 | Release |
| 26.2 | NeoForge | 9015271 | Release |
| 26.3 | NeoForge | 9015272 | Beta |

Each file has exact Minecraft, loader, and Java tags, both Client and Server tags, and automatic publication after approval. All five Fabric files require Fabric API, project `306612`. NeoForge files have no dependency on Fabric API. The uploaded filenames, sizes, tags, release types, and dependencies were checked through the author API. All eight CDN jars were downloaded and matched the release manifest's SHA-512 hashes.

## Publication record

On September 30 UTC, the tested source was committed as `425356c6826b851948c377162a690a4ed9f1de71` and tagged `v1.1.0`. The [GitHub release](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.1.0) contains eight mod jars, eight source jars, the SHA-512 manifest, and both gameplay clips. The [Modrinth page](https://modrinth.com/mod/familytree) has all eight matching releases, the revised description, and the new gallery. NeoForge 26.3 is beta. The archived Fabric releases now declare Fabric API.

The main and tag build workflows passed all eight Linux jobs. The manually dispatched download-count workflow passed and committed its sample. Public-file verification downloaded and hashed 27 files across GitHub and Modrinth. That check downloaded each of the eight new Modrinth jars once. Those downloads are release verification, not evidence of new players. The audit baseline remains 480 downloads.

CurseForge publication is complete. The `curseforge-upload-kit.zip` on the GitHub release contains the eight verified jars, manifest, listing copy, a logo below the 100 KiB limit, media, changelog, and the existing project's URL. Do not upload duplicate files from the kit. Distribution uploads fetched seven more jars from Modrinth, and CurseForge CDN verification fetched eight jars. These are verification downloads, not evidence of new players. Keep CurseForge counts separate from the 10,000-download Modrinth target.

## 1.2.0 publication

On October 29, 2026 UTC, commit `94ea9e7` was tagged `v1.2.0`. The [GitHub release](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.2.0) has twelve jars, their source jars, and the manifest. Modrinth had 1,023 downloads when it went out.

Modrinth has twelve matching versions. The seven Fabric versions also list Quilt, after a Quilt Loader 0.30.1 server started on every Fabric target and 1.21.1 and 26.3 clients joined it and opened the browser. The page summary now mentions horse breeding stats, and the gallery has the horse export and tree images. Version metadata and SHA-512 hashes were checked through the API without downloading the files.

CurseForge received the same twelve files through the upload API, file IDs 9365774 to 9365785. Each has its Minecraft version, loader, Java version, Client, and Server tags. Fabric files also carry Quilt and require Fabric API. They go public after CurseForge's review. The upload API cannot edit the project description, which still describes 1.1.0. `scripts/publish_curseforge.py` reads `CURSEFORGE_TOKEN` from the ignored `.env`.

## 1.3.0 publication

On October 31, 2026 UTC, commit `976d03a` was tagged `v1.3.0`. The [GitHub release](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.3.0) has twenty jars, their source jars, and the manifest. Modrinth had 1,113 downloads and 11 followers the day before.

The release adds Fabric and NeoForge builds for 1.21.4, 1.21.5, 1.21.8, and 1.21.10. It also fixes left clicks on Minecraft 26.3, which numbers mouse buttons from 1 instead of 0. Since 1.1.0, clicking a browser row or tree card there did nothing, and dragging didn't pan. A real 26.3 client clicked a browser row, opened the tree, and panned it with the 1.3.0 jar.

Modrinth has twenty matching versions, checked by version ID for hash, game versions, loaders, and release type without downloading files. The eleven Fabric versions also list Quilt, after a Quilt Loader 0.30.1 server started with Family Tree on each of them. The page body describes 1.3.0, and the gallery adds the sheep export and the blue axolotl images.

CurseForge received the same twenty files through the upload API, file IDs 9380487 to 9380506, with Quilt on the Fabric files. They go public after CurseForge's review. The project description there still describes 1.1.0.

The Send feedback form works from this release on. The Vercel endpoint has its Resend key and sends from `feedback@hawksconnect.com`, and a test message reached the developer's Gmail.

## Page refresh after 1.3.0

The page used to lead with "Keep your first wolf in the family tree after it's gone", which sold the mod as a memorial. The refresh leads with seeing who bred whom: lineages across generations, foal stats against both parents, inherited colors, and servers. Death history stays on the page as a feature.

Modrinth search ranks matches in the title above matches in the summary, then sorts by downloads. On October 31 Family Tree had 1,133 downloads. A public search API check that day found:

| Query | Results | Family Tree before | Strongest results |
| --- | --- | --- | --- |
| family tree | 1 | 1st | none |
| horse breeding | 3 | not listed | Horse Breeding Fix, 68k |
| animal breeding | 14 | not listed | none above 9k |
| breeding stats | 3 | not listed | none above 1k |
| horse stats | 6 | not listed | Horse Stats Vanilla, 393k |
| breeding | 78 | not listed | Just Enough Breeding, 8.6M |
| lineage | 1 | not listed | a bee mod, 158 |
| pedigree | 0 | | |
| genetics | 19 | not listed | Realistic Horse Genetics, 114k |
| pets | 169 | 46th | Adorable Hamster Pets, 5.7M |
| animals | 250 | not listed | Respawning Animals, 674k |

The new title is "Family Tree: Animal Breeding & Lineage". "Breeding" in the title should place Family Tree about 12th of 78 for "breeding", near the top for "animal breeding", and first for "lineage". The summary carries "pets", "horses", "farm animals", "horse breeding stats", "foal", and "servers", which brings "horse breeding", "horse stats", and "breeding stats" onto the first page. "Pets" moved from the title to the summary; at 46th it was on the third page anyway. Modrinth's rules ask for titles that are the project's name "without any other unnecessary filler data" and enforce that loosely, so the title stays short. Categories stay Mobs and Utility, with Management added as an additional category, as Just Enough Breeding uses it.

The gallery was rebuilt from `docs/media.json`: 15 items led by the four-generation tree, with the 1.0.0, 1.0.1, 1.1.0, and "Previous release" items removed. The icon stays: a pixel-art replacement drawn on a 48-pixel grid read more clearly as two parents and a foal at 48 px, but it looked flatter and less like a tree, so it did not clearly beat the current one.

CurseForge's description can't be edited through the upload API, and its site blocks automated browsers. To update it by hand, paste `docs/curseforge-description.md` into the Markdown editor, or `docs/curseforge-description.html` into the WYSIWYG one. Its images load from GitHub, with GIFs for animations. Then upload the gallery items in `docs/media.json` with their captions, and remove the 1.1.0 images.

## 1.4.0 publication

On October 31, 2026, commit `930a89e` was tagged `v1.4.0`. The [GitHub release](https://github.com/kharitonov-egor/family_tree/releases/tag/v1.4.0) has 21 jars, their source jars, and the manifest: eleven Fabric, eight NeoForge, one Forge, and the Paper plugin. Modrinth had 1,266 downloads and 11 followers just before.

The release adds the breeding planner, the relatives key, the Paper, Purpur, and Spigot plugin, permission nodes, and commented server settings. Before it shipped, a play-test and a code review by two models found 55 problems. Nine fix PRs (#14 to #22) addressed them, each read by a second model before merging. A final play-test on every loader found no release blockers, and #24 fixed its five smaller findings.

Modrinth has 21 matching versions, checked by version ID for hash, loaders, game versions, and status. The eleven Fabric versions also list Quilt, after a Quilt Loader 0.30.1 server started with each jar without errors. The plugin version lists Paper, Purpur, and Spigot for ten game versions. NeoForge 26.3 stays beta. The page body describes 1.4.0, and the gallery has 27 items, including the planner, relatives, and plugin images. For several minutes after the update, Modrinth's public API still served the 1.3.0 body. An authenticated request showed the new one.

CurseForge received the twenty mod files through the upload API, file IDs 9388183 to 9388214, with Quilt on the Fabric files. They go public after CurseForge's review. The plugin isn't on CurseForge, which lists Bukkit plugins in a separate project. The project description there still needs `docs/curseforge-description.md` pasted by hand.

## Page trim, November 2

The page now leads with "Track your pets' families" instead of "See who bred whom", which read as awkward. The body went from 2,777 words to 576: one image and a short paragraph per feature, a loader table, and links to the server, command, and release docs for the detail. Gallery captions are one sentence each. The page says "baby" or "baby horse" instead of "foal". The title stays "Family Tree: Animal Breeding & Lineage" for search. The summary keeps "pets", "horse", "farm animal", "horse breeding stats", and "servers".

Modrinth was updated the same day. CurseForge still needs `docs/curseforge-description.md` pasted by hand, and its summary set to the one in `docs/modrinth_page.json`.

## Measurement decisions

At 30 days, compare the actual download rate with the remaining target. The audit's 180-day deadline requires roughly 53 additional downloads a day from the baseline. If the rate stays below that, broader distribution is still needed. More code alone cannot establish that the target will be reached.

Keep a dated record of releases, published page changes, download totals, and support issues. Public counters do not expose visitor conversion or unique active players. No in-game telemetry is used. The optional Send feedback form sends only what a player writes, when they press Send.
