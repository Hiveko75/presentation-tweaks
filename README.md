# Presentation Tweaks

Small changes to how Minecraft looks (Fabric, client side), each with its own switch. Made for the Vanilla Finest
modpacks. Versions: 26.4, 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1, one jar each. No other mod is needed besides
Fabric Loader.

It is the sister mod of [Convenience Tweaks](https://github.com/Hiveko75/convenience-tweaks): that one holds the
tweaks that change how the game is used, this one the tweaks that only change how it looks.

State on 20 Dec 2026: a first test build with the glowing trims switch alone was tried in the game and worked. The
two switches that came over from Convenience Tweaks and the no floating fire switch are checked against the game
files of every version, but not built and not tried in the game yet.

## The tweaks

Every switch is on at first, and anti-aliasing is on High.

| Switch | What it does |
|---|---|
| `glowing_trims` | Armor trims are drawn at full brightness, so they stay bright in the dark while the armor under them darkens as usual. For all worn armor: players, mobs and armor stands. |
| `clean_name_tags` | Name tags are drawn without their dark background, only the text. Chat and text displays keep the game's text background setting. |
| `hide_own_effect_particles` | Your own potion effect particles are not drawn while you look through your own eyes (first person). Others, and you in third person, still show them. |
| `tight_fire` | "No floating fire": fire on a low block (a slab, a carpet) or beside a thin one (a fence post) is drawn against that block instead of hanging in the air. The frame drawn around the fire you aim at moves with it; what the crosshair hits stays the game's. Only normal fire; soul fire only burns on full blocks. Changing the switch draws the world again, as F3 + A does. |
| `fxaa` | "Anti-aliasing (FXAA)": the jagged edges of the finished world picture are smoothed, after the world is drawn and before the HUD, so the HUD and the menus stay sharp. One button with four values: Off, Low, Medium, High (`off`, `low`, `medium`, `high` in the file; High at first). A higher level counts more contrasts as edges and smooths them. Nothing runs while an Iris shader pack is in use. Works with and without cbbg. **Only on Minecraft 26.4 so far**; on the other versions the button is greyed out. See "How anti-aliasing works". |

`clean_name_tags` and `hide_own_effect_particles` came over from Convenience Tweaks on 20 Dec 2026. The keys that hide all name tags and show your own
name tag stay in Convenience Tweaks.

## Settings

Mod Menu's Configure button opens the settings screen (Mod Menu is optional; without it there is no button). It is
the game's own options screen, the one Video Settings uses, with one button per switch and a tooltip that says what
the switch does. A change there counts at once. Two buttons name what the tweak takes away and show OFF while the
tweak is on: Name tag background (`clean_name_tags`) and Own effect particles (`hide_own_effect_particles`).

The switches are also in `config/presentation-tweaks.properties`, written with every switch the first time the game
starts. A change made in the file by hand counts after a restart.

The two switches from Convenience Tweaks keep what was set there: the first time this mod writes them to its own
file, it takes their values from `config/convenience-tweaks.properties` if that file names them (so a switch that
was off stays off). After that only this mod's file counts. The other file is only read, never changed.

Texts in English, Hungarian, German, French, Spanish, Brazilian Portuguese, Italian, Polish, Czech, Dutch, Russian,
Ukrainian, Turkish, Japanese, Korean and Chinese (simplified and traditional), with the game's own words for its
things in each language.

## Together with other mods

A tweak stays off while a mod is installed that does the same: its switch is greyed out on the settings screen,
with the reason in the tooltip. Checked by mod id (read from each mod's own files on 20 Dec 2026):

- Glowing trims: Glowing Trims by MinionDude19 (`glowing-trims`) and Glowing Trims Mod by terex-mint
  (`glowing_trims`). Both change the same light value, so with two of them the one applied last would overrule the
  other's setting.

- No floating fire: Tightfire by AmyMialee (`tightfire`). It gives the fire block its own shift when the game
  registers its blocks; this mod would replace that, and take it away with the switch off.

- Anti-aliasing: Salt's Anti Aliasing (`salts_anti_aliasing`), the original and Hiveko's OpenGL build. Both would
  smooth the same picture.

The two switches from Convenience Tweaks have no such list. Next to an older Convenience Tweaks build that still has the two
switches, both mods hook the same place and the tweak is on while either mod has it on.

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

## How no floating fire works

The game can shift a block's model by an "offset function"; it does so for grass and flowers, and every renderer
asks each block whether it has one. While the switch is on, every state of the fire block has such a function, and
while it is off the states are as the game made them. The function looks at the block the fire burns on and returns
the room between that block and the fire:

- fire on the ground: down to the top of the block below (half a block on a bottom slab);
- fire on walls: toward the wall block, on each horizontal axis that has a wall on exactly one side;
- fire under a ceiling only: up to the underside of the block above.

**Which world it looks in.** From 1.21.11 on the game does not tell the function which world to look in. Chunks are
built on other threads from their own copy of the world, and the live world may already be a step ahead of that
copy, so it must not be read from there. The world therefore comes from the renderer that asks:

| Who asks | World used |
|---|---|
| The game's block renderer (`ModelBlockRenderer.tesselateBlock`) | the one it was handed: the chunk builder's copy while a chunk is built |
| Sodium's chunk builder (`BlockRenderer.renderModel`) | its own copy of the chunk section and its neighbours |
| Anything else on the game's own thread | the live world, which is safe there |
| Anything else on another thread | none: fire keeps the game's height there, and the log says so once |

On 1.21 and 1.21.1 the game hands the world to the function, so the function is all that is needed.

The Sodium hook is only applied when Sodium is installed. It sits on the one call Sodium makes for blocks that have
an offset function (read in Sodium 0.8.12, 0.9.1, 0.9.3-beta.1 and 0.9.4), and it is the one hook of this mod that
may find nothing: if a Sodium build has no such call, or its builder's world cannot be read, fire in the chunks
Sodium builds keeps the game's height and the frame around it stays there too. The log says why, as long as
that Sodium build still asks for the shift. Nothing else breaks. When the hook works, the log has the line
"Sodium's chunk builder is hooked" after the first fire it placed.

What it costs:

- Blocks without an offset function pay nothing with Sodium: the hook is inside the branch they never enter.
  Without Sodium the game's renderer makes one block comparison per drawn block while a chunk is built.
- Grass, flowers and the like pay one block comparison.
- A fire block: one neighbour is looked at for fire on the ground, up to four for fire on walls; a full block ends
  the check at once. This runs when its chunk section is built again, not per frame.
- Nothing runs per frame, except one block comparison while the crosshair is on a block.

**The frame around the fire.** Only the frame that is drawn moves with the flames. The fire's shape itself is not
changed, so what the crosshair hits, clicks, and everything the game's rules ask stay the game's, in singleplayer
and on servers. You therefore aim at the game's own spot, which on a slab lies half a block above the foot of the
flames, and the frame shows at the flames. With Sodium on 1.21.11 and later, the frame follows from the
first fire block Sodium's hook has placed, and not at all when the hook does not fit that Sodium build or the
builder's world cannot be read: frame and flames then both keep the game's height. Without Sodium, and on 1.21.1,
the frame always follows.

Not covered: fire that touches both a wall and a ceiling is not moved up, and fire between two opposite walls is
not moved sideways (one shift cannot serve both sides).

The idea comes from the [Tightfire](https://modrinth.com/mod/tightfire) mod by AmyMialee; the code here is written
anew and works differently (Tightfire sets its function once at block registration, has no switch, and reads the
live world from every thread).

## Where the other two hook in

| Switch | Minecraft | Where |
|---|---|---|
| `clean_name_tags` | 26.4, 26.3, 26.2 | `SubmitNodeCollection.submitNameTag`: the background opacity it reads becomes 0 |
| | 26.1.2, 1.21.11 | `NameTagFeatureRenderer.Storage.add`: the same read |
| | 1.21, 1.21.1 | `EntityRenderer.renderNameTag`: the same read |
| `hide_own_effect_particles` | all | `LivingEntity.tickEffects`: the particle is not added for your own player in first person |

Both are the code Convenience Tweaks had, moved over unchanged.

## Building

GitHub Actions: *Build* builds every jar; *Release* builds them and publishes a release with the version's
`CHANGELOG.md` section as notes. Locally (Java 25 and 21):

```
./gradlew build -Pmc=26.3        # or 26.2, 26.1.2 -> build/libs
bash .github/mc-gradle.sh 26.4 build -Pmc=26.4   # 26.4 needs a newer Loom and Gradle
./gradlew -p mc1.21.11 build     # -> mc1.21.11/build/libs
./gradlew -p mc1.21.1 build      # -> mc1.21.1/build/libs
```

Sources: `src/main/java` (every version), `platform/mc26/java` (26.x and 1.21.11) and `platform/mc<version>/` (that
version only, with its mixin list). Some hooks use MixinExtras,
which Fabric Loader brings along. The build files, the
settings file code and the settings screen are taken over from Convenience Tweaks.

## How anti-aliasing works

FXAA looks at the finished picture of the world, finds places where the brightness jumps, and blends along those
edges. It runs once per frame through the game's own post effect system, so it is the same on OpenGL and on
Vulkan.

- **One pass.** FXAA reads the game's main picture and writes an 8-bit result into a picture of its own. That
  result then stands in for the main picture for the rest of the frame: the HUD, menus, the menu blur and
  screenshots are drawn onto it, and nothing is copied back. Before the next frame the main picture gets its own
  texture back.
- **With and without cbbg.** With cbbg the main picture has more colour depth than 8 bits, and the small noise
  FXAA rounds with is what keeps smooth gradients free of colour bands. Without cbbg the main picture is 8 bit
  already, and the rounding only touches the pixels FXAA changed. The code does not ask which of the two it is.
- **The levels** set how much contrast counts as an edge, with NVIDIA's own steps for FXAA 3.11:

  | Level | Edge threshold | Lowest contrast |
  |---|---|---|
  | Low | 0.250 | 0.0833 |
  | Medium | 0.166 | 0.0625 |
  | High | 0.125 | 0.0312 |

  How strongly fine detail is softened is 0.5 at every level. High is what the Vanilla Finest packs ran before.
- **What it cannot do.** FXAA sees one frame at a time. A line thinner than a pixel that is there in one frame and
  gone in the next keeps flickering at every level.
- If the pass fails, it switches itself off with an error in the log and is tried again when the setting changes
  or the resources are loaded again.

Only Minecraft 26.4 has it so far. The older 26.x versions draw the picture differently and need their own code.

Where it comes from: the shader is NVIDIA FXAA 3.11 as adapted in
[Salt's Anti Aliasing](https://modrinth.com/mod/salts-anti-aliasing) by Salt and Fries, with the rounding step
added. The code that runs it was written for Hiveko's OpenGL build of that mod and moved here. The notices are in
the jar as `assets/presentation-tweaks/fxaa-LICENSE.txt`.

## How MSAA works (experimental, branch `msaa-vulkan`)

Setting `msaa` in the settings file: `off`, `2`, `4` or `8`. Minecraft 26.4 with Vulkan only, no button yet, and a
restart is needed after changing it from or to `off`.

The game's drawing layer knows only pictures with one sample per pixel, so this goes below it:

- A second scene picture is made with the sample count, in the main picture's own colour and depth formats.
- While the world is drawn, the main target hands out that picture's textures, so the game, Sodium and other mods
  draw into it without knowing.
- A Vulkan pipeline and a render pass are built for one sample count. Each pipeline set in a multisampled pass is
  swapped for a copy of itself built for that count, and the render pass cache gets a child cache per count.
- Right after the world, Vulkan's resolve command averages the samples into the real main picture. The hand, the
  HUD, FXAA and cbbg then work on that as always.

It stays off with Improved Transparency (later passes would read a multisampled depth), while a shader pack is in
use, on OpenGL, and beside Salt's Anti Aliasing. Depth copies from or to the main target are skipped while the
world is drawn. All ten hooks must have gone in, otherwise it is not used and the log names the missing ones. A
failure switches it off until the game is restarted.

It follows the Vulkan MSAA of Salt's Anti Aliasing (Salt and Fries); the notice is in
`assets/presentation-tweaks/msaa-LICENSE.txt` of the 26.4 build.

## Licence

All rights reserved, see [LICENSE](LICENSE). The FXAA shader keeps its own terms (NVIDIA's notice in the file,
and MIT for Salt's Anti Aliasing), see `fxaa-LICENSE.txt`. Bug reports and questions are welcome as issues.
