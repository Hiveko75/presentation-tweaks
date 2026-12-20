# Presentation Tweaks

Small changes to how Minecraft looks (Fabric, client side), each with its own switch. Made for the Vanilla Finest
modpacks. Versions: 26.4, 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1, one jar each. No other mod is needed besides
Fabric Loader.

It is the sister mod of [Convenience Tweaks](https://github.com/Hiveko75/convenience-tweaks): that one holds the
tweaks that change how the game is used, this one the tweaks that only change how it looks.

State on 20 Dec 2026: the code is written and checked against the game files of every version, but no jar has
been built and nothing has been tried in the game yet.

## The tweaks

Every switch is on at first.

| Switch | What it does |
|---|---|
| `glowing_trims` | Armor trims are drawn at full brightness, so they stay bright in the dark while the armor under them darkens as usual. For all worn armor: players, mobs and armor stands. |

## Settings

Mod Menu's Configure button opens the settings screen (Mod Menu is optional; without it there is no button). It is
the game's own options screen, the one Video Settings uses, with one button per switch and a tooltip that says what
the switch does. A change there counts at once.

The switches are also in `config/presentation-tweaks.properties`, written with every switch the first time the game
starts. A change made in the file by hand counts after a restart.

Texts in English, Hungarian, German, French, Spanish, Brazilian Portuguese, Italian, Polish, Czech, Dutch, Russian,
Ukrainian, Turkish, Japanese, Korean and Chinese (simplified and traditional), with the game's own words for its
things in each language.

## Together with other mods

A tweak stays off while a mod is installed that does the same: its switch is greyed out on the settings screen,
with the reason in the tooltip. Checked by mod id (read from each mod's own files on 20 Dec 2026):

- Glowing trims: Glowing Trims by MinionDude19 (`glowing-trims`) and Glowing Trims Mod by terex-mint
  (`glowing_trims`). Both change the same light value, so with two of them the one applied last would overrule the
  other's setting.

With shaders the trim is handed to the shader pack with the full light value; how the pack shows it has not been
looked at in the game yet.

## How glowing trims works

The game draws worn armor layer by layer and the trim after the armor's own layers, each with the light value of
the place the wearer stands in. The mod replaces that value with the game's "full bright" value (15 block light,
15 sky light) for the trim's draw call only.

| Minecraft | Where |
|---|---|
| 26.4, 26.3 | `EquipmentLayerRenderer.renderLayers`: the first `submitModel` after `RenderTypes.armorTrim` |
| 26.2, 26.1.2, 1.21.11 | `EquipmentLayerRenderer.renderLayers`: the first `submitModel` after `Sheets.armorTrimsSheet` |
| 1.21, 1.21.1 | `HumanoidArmorLayer.renderTrim`: its `renderToBuffer` call |

The idea comes from the [Glowing Trims](https://modrinth.com/mod/glowingtrims) mod by MinionDude19; the code here
is written anew.

## Building

GitHub Actions: *Build* builds every jar; *Release* builds them and publishes a release with the version's
`CHANGELOG.md` section as notes. Locally (Java 25 and 21):

```
./gradlew build -Pmc=26.3        # or 26.2, 26.1.2 -> build/libs
bash .github/mc-gradle.sh 26.4 build -Pmc=26.4   # 26.4 needs a newer Loom and Gradle
./gradlew -p mc1.21.11 build     # -> mc1.21.11/build/libs
./gradlew -p mc1.21.1 build      # -> mc1.21.1/build/libs
```

Sources: `src/main/java` (every version) and `platform/mc<version>/` (that version only). The build files, the
settings file code and the settings screen are taken over from Convenience Tweaks.

## Licence

All rights reserved, see [LICENSE](LICENSE). Bug reports and questions are welcome as issues.
