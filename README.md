# Presentation Tweaks

Small changes to how Minecraft looks (Fabric, client side), each with its own switch. Made for the Vanilla Finest
modpacks. Versions: 26.4, 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1, one jar each. No other mod is needed besides
Fabric Loader.

Two parts need other mods: the bloom (every version; Sodium and cbbg; Continuity only for resource
packs' glow textures on blocks) and the explosion light (every version; LambDynamicLights). See [Bloom and explosion light](#bloom-and-explosion-light).

It is the sister mod of [Convenience Tweaks](https://github.com/Hiveko75/convenience-tweaks): that one holds the
tweaks that change how the game is used, this one the tweaks that only change how it looks.

State on 20 Dec 2026: a first test build with the glowing trims switch alone was tried in the game and worked. The
two switches that came over from Convenience Tweaks and the no floating fire switch are checked against the game
files of every version, but not tried in the game yet.

## Mouse focus and loading

With Fabric's screen API, buttons release focus after a mouse click and sliders after release.
Keyboard focus stays available. Button Fix or the earlier unconditional Modpack Patches hook
takes precedence. This preserves the always-on mouse fix without requiring Fabric API.

On 26.3 and 26.4 the FXAA chain is prepared alongside bloom. On 26.4.1 with the checked Sodium
0.9.4 build, Sky Fade prepares the same Improved Fog variants its draw selects, independently of
FXAA and the ordinary terrain preload. CBBG can prepare matching float variants. On 26.2 and
26.3 the terrain program already contains the fade.

Bloom prepares solid and cutout terrain when resources finish loading with bloom on and
when the slider leaves Off. Changing the strength while it is on adds no work. On 26.3 the
preload reads the actual 16-bit or 32-bit world colour format even when FXAA shows its result.
On 26.4.1 it asks CBBG for the float variants with each mask setting. When Improved Fog and
the built-in Sky Fade are enabled, it prepares bloom both with and without the fade so Voxy
can pause it. With the separate Sky Fade installed it prepares only the plain bloom variants.
When the glow of the sun and moon is on, both use one extra pipeline. Enabling just that
switch prepares it separately. The End flash still uses its ordinary pipeline.

Resource loads and switching bloom on also fetch the glow and cleanup chains. On 26.4.1
the first six passes use the actual post pipelines with a single 16-bit colour attachment
description. On 26.3 the updated Modpack Patches can ask the checked CBBG build for those
variants using the existing 16-bit world view. That step is skipped with a 32-bit world
or no suitable view. This does not affect the 32-bit sky and terrain variants.

On 26.2, 26.1.2 and 1.21.11 only the glow and cleanup chains are prepared. On 26.2 the glow variants
of the terrain and the sky are made when they are first drawn. On 1.21.1 all glow shaders are made
when they are first needed.

Nothing is drawn and no temporary render targets are created. The first marked frame
still creates the five real glow textures and checks the frame graph. Resizing can recreate
those textures. Any missed variant is left to the normal first draw.

Update Presentation Tweaks, CBBG and Modpack Patches together on 26.4.1. Older CBBG needs
the compatibility bridge in the updated Modpack Patches. The FXAA switch for preloading
also controls the six float post pipelines. Sky glow follows the terrain preload setting.
The combined terrain variant needs both terrain and fade enabled. The 26.3 post bridge
also requires the checked terrain path. Without a policy, known older 1.1.0 builds can
still report the global and FXAA settings through their settings reader. Other optional
preloads that require their policy stay off. Standalone installs need no pack policy.

## The tweaks

Every switch is on at first, anti-aliasing is on High, and the bloom is at 50.

| Switch | What it does |
|---|---|
| `glowing_trims` | Armor trims are drawn at full brightness, so they stay bright in the dark while the armor under them darkens as usual. For all worn armor: players, mobs and armor stands. |
| `clean_name_tags` | Name tags are drawn without their dark background, only the text. Chat and text displays keep the game's text background setting. |
| `hide_own_effect_particles` | Your own potion effect particles are not drawn while you look through your own eyes (first person). Others, and you in third person, still show them. |
| `tight_fire` | "No floating fire": fire on a low block (a slab, a carpet) or beside a thin one (a fence post) is drawn against that block instead of hanging in the air. The frame drawn around the fire you aim at moves with it; what the crosshair hits stays the game's. Only normal fire; soul fire only burns on full blocks. Changing the switch draws the world again, as F3 + A does. |
| `sky_fade` | "Horizon fade" (the sky fade): the terrain at the edge of the render distance fades into the sky that is behind it instead of one flat fog colour. Needs Sodium. Off while an Iris shader pack is in use; the terrain fade also pauses while Voxy draws. On Minecraft 26.4 the game's Improved Fog does the fading and this adds to it. On the settings screen it is the left end, Off, of the Horizon fade slider; its other settings are the rows under it. See "How the sky fade works". |
| `fxaa` | "Anti-aliasing (FXAA)": the jagged edges of the finished world picture are smoothed, after the world is drawn and before the HUD, so the HUD and the menus stay sharp. One button with three values: Off, Medium, High (`off`, `medium`, `high` in the file; High at first; a `low` from an older file counts as Medium). A higher level counts more contrasts as edges and smooths them. Nothing runs while an Iris shader pack is in use. Works with and without cbbg. On every supported Minecraft version. See "How anti-aliasing works". |
| `bloom_strength` | "Bloom", a slider from 0 (off) to 100, at 50 at first: light sources glow. Up to 25 the glow gets brighter, above that it reaches wider. Needs Sodium and cbbg, and is off with a shader pack. See [Bloom and explosion light](#bloom-and-explosion-light) for its seven switches. |
| `explosion_light` | "Explosion light": a big explosion (TNT, a Creeper) lights up its surroundings for a moment. Needs LambDynamicLights. The light dims in a few steps. |
| `sun_moon_halo` | "Sun and moon halo": a wide, soft light around the sun, over the sky and the clouds, and a much fainter one around the moon. Works with the bloom off too, and takes the place of the sun's and the moon's bloom. Off with a shader pack. See [Sun and moon halo](#sun-and-moon-halo). |

`clean_name_tags` and `hide_own_effect_particles` came over from Convenience Tweaks on 20 Dec 2026. The keys that hide all name tags and show your own
name tag stay in Convenience Tweaks.

## Settings

Mod Menu's Configure button opens the settings screen (Mod Menu is optional; without it there is no button). It is
the game's own options screen, the one Video Settings uses, with a tooltip on every setting that says what it does.
The settings are in four groups, each under a heading, in two columns:

- **Picture:** Anti-aliasing, No floating fire, Name tag background, Own effect particles.
- **Light:** Glowing armor trims, Explosion light, Sun and moon halo.
- **Bloom:** its strength slider, then its switches (Only in the dark, Distant lights, Sun and moon, Items,
  Particles, Mobs, Emissive resource packs). They are greyed out while the slider is at Off,
  and Sun and moon also while the Sun and moon halo is on.
- **Horizon fade:** one slider for the sky fade: Off, then how many blocks before the edge of the render distance
  the fade starts (8, 16, 24 or 32). Under it the sky fade's other settings, only those that exist for the game
  version and the installed mods, greyed out while the slider is at Off.

A change counts at once, except the Horizon fade slider: it is used when the screen closes, with one reload of the
resources where the change needs it. The rows under the slider show what is set also while the slider is at Off. Where a label is too long for a column in the game's language, that pair of
settings gets a full-width row each. Two buttons name what the tweak takes away and show OFF while the tweak is on:
Name tag background (`clean_name_tags`) and Own effect particles (`hide_own_effect_particles`).

The switches are also in `config/presentation-tweaks.properties`, written with every switch the first time the game
starts. A change made in the file by hand counts after a restart.

The two switches from Convenience Tweaks keep what was set there: the first time this mod writes them to its own
file, it takes their values from `config/convenience-tweaks.properties` if that file names them (so a switch that
was off stays off). After that only this mod's file counts. The other file is only read, never changed.

The sky fade's settings are in the same file, each name starting with `sky_fade_`. They take over the values of the
separate Sky Fade mod in the same way, from `config/sky-fade.properties`.

Texts in English, Hungarian, German, French, Spanish, Brazilian Portuguese, Italian, Polish, Czech, Dutch, Russian,
Ukrainian, Turkish, Japanese, Korean and Chinese (simplified and traditional), with the game's own words for its
things in each language.

## Bloom and explosion light

Both were added on 28 Dec 2026 and are in the files released that day. The last build tried in the game was an
earlier one of the same day; the item glow, the particle glow, "only in the dark", the explosion glow and the
explosion light have not been tried in the game yet. The explosion light came to Minecraft 26.2, 26.1.2, 1.21.11 and
1.21.1 on 29 Dec 2026 and the bloom on 30 Dec 2026; no released file has them there yet, and the bloom of these four
versions has not been tried in the game.

**Bloom** makes light sources glow: a soft halo around what is bright, and small bright dots for lights far away.

- **Bloom slider.** The slider requires cbbg and a supported combination of Minecraft and Sodium.
  For bloom on Minecraft 26.3, use Sodium 0.9.2, 0.9.3-beta.1, 0.9.3 or 0.9.4. On Minecraft 26.4 or 26.4.1,
  use Sodium 0.9.4. On 26.2 and 26.1.2 use 0.9.1, 0.9.2 or 0.9.4, on 1.21.11 use 0.8.12, 0.8.14 or 0.8.15 and
  on 1.21.1 use 0.8.13, 0.8.14 or 0.8.15.
  A conflicting anti-aliasing mod also greys out the slider.
- **When bloom appears.** Bloom needs a 16-bit or 32-bit floating-point picture from cbbg. With an 8-bit picture,
  you can still move the slider, but bloom stays off. It also stays off while an Iris shader pack is active and,
  except on Minecraft 26.4 and 26.4.1, while the game's Improved Transparency (Fabulous graphics on 1.21.1) is on. Since 29 December 2026, only block glow textures from resource packs need Continuity.
- **What glows.** The game's light sources: torches, lanterns, candles, glowstone, sea lanterns, shroomlight,
  froglights, end rods, lit furnaces, lava, amethyst and the like, each with a strength of its own. Glow lichen
  does not glow.
  Magma blocks and jack o'lanterns glow at half strength, lit candles at a quarter. The flame on a candle is a
  particle and glows fully.
- **Its switches**, all on at first, all without effect while the slider is at 0:

| Switch | What it does |
|---|---|
| `bloom_distant_lights` | Lights farther than about 60 blocks are drawn as small bright dots. Off: they do not glow. |
| `bloom_sun_moon` | The sun and the moon glow. Only while `sun_moon_halo` is off: the halo takes its place. |
| `bloom_dark_only` | Lights glow in caves, at night and in dim rooms, not in daylight. The End always counts as dark, also while its sky flashes. The sun and the moon are not affected. |
| `bloom_items` | A light source glows in the hand, on the ground and in an item frame. Items in the inventory stay unchanged. The entire exposed backing of a glow item frame glows at half strength. The wooden border emits no light. |
| `bloom_creatures` | The glowing parts of creatures glow: the eyes of spiders, endermen and phantoms, and the emissive creature textures of resource packs (through Entity Texture Features, and only where that mod's own emissive switch and per-mob list allow them; a pack's textures also need `bloom_pack_textures`). No mark for a mob that has a layer override in that mod. "Mobs" on the settings screen. Not tried in the game yet. |
| `bloom_particles` | Flames, lava sparks, glow and portal particles, fireflies, end rod particles, firework sparks and explosions glow. |
| `bloom_pack_textures` | "Emissive resource packs": glow textures that resource packs add glow too, on blocks through Continuity (glowing ores, for example) and on mobs through Entity Texture Features. Off: they do not. Changing it draws the world again. |

- **How.** While the world is drawn, glowing pixels leave a mark in a part of cbbg's picture that the game does not
  use. After the world and before the HUD, the marked pixels are blurred in a few small pictures and added back.
  Blocks get their mark in Sodium's terrain shader, items in a second draw of their faces, particles in the game's
  particle shader. More blocks, flames or fireflies do not make it slower; each glowing item adds one small draw.
- **Other mods.** AsyncParticles keeps working as it does, on its threads and on the GPU. More Culling's hidden
  faces of framed items are respected. A resource pack with its own item shader (Weskerson's Torches, Torches
  Reimagined) does not switch the item glow off. If a pack's particle or item shader does not fit, that part of
  the glow stays off and everything is drawn as usual.
- **The explosion** glows while it is a fireball, the first half of each puff's life, and is at full colour for
  that time. With the game's own white puffs that is a white flash; a resource pack can draw a fireball that turns
  into smoke (the Vanilla Finest packs' Vanilla Tweaks does).

**Explosion light** works without the bloom. LambDynamicLights makes the light; this mod tells it where and how
bright.

- One light per big explosion, the kind the game shows with many puffs (TNT, Creepers, beds, end crystals). Small
  single-puff explosions get none.
- The light is at the highest level while the puffs appear (8 ticks), then goes down in four steps and is gone at
  tick 13. LambDynamicLights draws the blocks around it again at each of these six changes.
- An explosion within 6 blocks of a light that is still on starts that light over, so a chain of TNT is one light.
  At most 16 lights are on at a time.
- Read against LambDynamicLights 4.14.1 (26.4), 4.13.1 (26.3), 4.12.5 (26.2), 4.11.3 (26.1.2), 4.9.1 (1.21.11) and
  4.8.12 (1.21.1). Its lights reach 7.75 blocks.
- On Minecraft 1.21 and 1.21.1 the server sends a small and a large particle with each explosion and the game picks
  one; the mod makes the same choice, so there too only the big kind gets a light.

## Sun and moon halo

Added on 2 January 2027, on every Minecraft version. A first version was tried on 26.4.1 that day: the moon's was fine,
the sun's burnt the sky around it to white. The softer sun here is not tried in the game yet.

- **The sun's** reaches much wider than its bloom did: half of the light is left 7 degrees from the sun, a tenth at 19,
  and nothing from 45. By day it is a warm white, near the horizon it turns orange. It fades as the sun sets.
- **The moon's** has the same shape, a cool colour and is much fainter. It follows the moon phase, with nothing at new
  moon, and comes up once the sun is gone.
- It lies over the finished picture, so the sky, the clouds and the terrain near the sun brighten together. The sun's
  only fills what a colour still lacks to white, so a bright sky keeps its colour. The blocky glow painted into the
  game's own sun picture stays faintly visible.
- **Behind blocks** it fades out within about a tenth of a second. The mod looks along one line per frame, at the
  middle of the sun and four places around it in turn. Glass lets it through. Terrain beyond the loaded chunks (Voxy,
  Distant Horizons) does not hide it.
- It fades with the rain. There is none in the Nether and the End, with the camera in water, lava or powder snow, with
  Blindness or Darkness, and with a shader pack.
- **How.** It is added in the step that does the anti-aliasing and the bloom, before the picture is rounded to 8 bits,
  so it gets the same noise against bands. With both of those off, that step runs for the halo alone and smooths
  nothing. While Salt's Anti Aliasing is installed that step is left out, and the halo with it.
- Atmospherics has a flare of its own (`celestialLensFlare`) that also brightens the sky around the sun. With both on,
  the two add up. Atmosphere Tweaks' light on the clouds is separate as well and stays as it is.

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

- Sky fade: the separate Sky Fade mod (`sky-fade`), which this switch replaces. While it is installed, that mod does
  the work.

The sky fade beside other sky and terrain mods:

| Installed | What the sky fade does |
|---|---|
| Voxy, drawing | The terrain fade pauses, because Voxy's distant terrain continues behind the edge. The horizon cover stays. |
| Atmospherics, switched on | Only the terrain fade and the horizon cover. Voxy's distant terrain is left to Atmospherics. Under water its horizon haze is hidden (not needed on 1.21.11). |
| Both | Sky Fade draws nothing. Fog occlusion stays off for Voxy. |
| Distant Horizons (not on 26.4) | On request (`sky_fade_dh_biome_fog`) the biome fog runs on into its terrain. Minecraft 1.21.1 has no biome fog of its own: there it is the fog Atmosphere Tweaks adds, and thick fog as in the Nether. |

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
| Fabric API's block renderer, which builds the chunks when Fabric API is installed and Sodium is not | the one it was handed: the chunk builder's copy |
| Sodium's chunk builder (`BlockRenderer.renderModel`) | its own copy of the chunk section and its neighbours |
| Anything else on the game's own thread | the live world, which is safe there |
| Anything else on another thread | none: fire keeps the game's height there, and the log says so once |

On 1.21 and 1.21.1 the game hands the world to the function, so the function is all that is needed.

The Sodium hook is only applied when Sodium is installed. It sits on the one call Sodium makes for blocks that have
an offset function (read in Sodium 0.8.12, 0.9.1, 0.9.3-beta.1 and 0.9.4), and it may find nothing: if a Sodium build has no such call, or its builder's world cannot be read, fire in the chunks
Sodium builds keeps the game's height and the frame around it stays there too. The log says why, as long as
that Sodium build still asks for the shift. Nothing else breaks. When the hook works, the log has the line
"Sodium's chunk builder is hooked" after the first fire it placed. The hook into Fabric API's renderer may find nothing
in the same way; fire and frame then keep the game's height.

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
builder's world cannot be read: frame and flames then both keep the game's height. Without Sodium it follows from
the first fire block the hook into the game's or Fabric API's renderer has placed. On 1.21.1 it always follows.

Not covered: fire that touches both a wall and a ceiling is not moved up, and fire between two opposite walls is
not moved sideways (one shift cannot serve both sides).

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

Sources: `src/main/java` (every version), `platform/mc26/java` (26.x and 1.21.11), `platform/renderpearl/` (26.3 and
26.4) and `platform/blaze3d/` (1.21.11, 26.1.2 and 26.2) for code that names the game's graphics classes, which moved
to another package in 26.3, `platform/gl/` (1.21.1, 1.21.11 and 26.1.2) for the sky fade and the bloom where Sodium
draws with its own OpenGL code, `platform/bloom*/` for the bloom (`bloomAll` every version, `bloom` all but 1.21.1,
`bloom26` 26.x, `bloomGl` 1.21.11 and 26.1.2, `bloomSubmit` 26.2 to 26.4), and `platform/mc<version>/` (that version only, with its mixin list). Some hooks use MixinExtras,
which Fabric Loader brings along. The build files, the
settings file code and the settings screen are taken over from Convenience Tweaks.

## How anti-aliasing works

FXAA looks at the finished picture of the world, finds places where the brightness jumps, and blends along those
edges. It runs once per frame. On Minecraft 1.21.11 and newer it goes through the game's own post effect system, so
it is the same on OpenGL and on Vulkan. The points below describe those versions; 1.21.1 follows at the end.

- **One pass.** FXAA reads the game's main picture and writes an 8-bit result into a picture of its own. That
  result then stands in for the main picture for the rest of the frame: the HUD, menus, the menu blur and
  screenshots are drawn onto it, and nothing is copied back. Before the next frame the main picture gets its own
  texture back.
- **The vignette goes first.** The game draws its vignette (the darker screen edges) as the first part of the HUD,
  which would put it after FXAA's rounding. A smooth darkening on a picture that is already rounded is rounded
  again, without noise, and shows as bands. So in a frame where FXAA runs and the HUD holds the game's one
  full-screen vignette, the FXAA pass multiplies the picture with that vignette's own texture and colour before it
  rounds, and the HUD leaves that one element out. Setting, resource pack texture, brightness and world border tint
  stay the game's. In any other case the game draws the vignette itself, also when another mod has put something into
  the HUD before the vignette, because the vignette has to darken that too.
- **With and without cbbg.** With cbbg the main picture has more colour depth than 8 bits, and the small noise
  FXAA rounds with is what keeps smooth gradients free of colour bands. Without cbbg the main picture is 8 bit
  already, and the rounding only touches the pixels FXAA changed. The code does not ask which of the two it is.
- **cbbg's last step.** cbbg normally rounds the finished frame itself, in a pass of its own when the frame is shown.
  After FXAA the frame has 8 bits already, so on 26.3, 26.2, 26.1.2 and 1.21.11 that pass is skipped, for the
  screen and for screenshots. On 26.4 Hiveko's build of cbbg skips it itself. With FXAA off, in cbbg's demo mode and
  on 1.21.1 cbbg does its last step as always.
- **The levels** set how much contrast counts as an edge, with NVIDIA's own steps for FXAA 3.11:

  | Level | Edge threshold | Lowest contrast |
  |---|---|---|
  | Medium | 0.166 | 0.0625 |
  | High | 0.125 | 0.0312 |

  How strongly fine detail is softened is 0.5 at every level. High is what the Vanilla Finest packs ran before.
- **What it cannot do.** FXAA sees one frame at a time. A line thinner than a pixel that is there in one frame and
  gone in the next keeps flickering at every level.
- If the pass fails, it switches itself off with an error in the log and is tried again when the setting changes
  or the resources are loaded again.

**Minecraft 1.21.1** draws with OpenGL directly, so the mod draws the pass itself there. The result has the same colour
format as the main picture and is copied back onto it. With cbbg the main picture therefore keeps its colour depth, the
HUD and the vignette are drawn onto that, and cbbg rounds the finished frame. Neither the noise nor the vignette step is
needed. The price is one copy of the picture per frame.

## How the sky fade works

This was the mod [Sky Fade](https://github.com/Hiveko75/sky-fade) until 23 Dec 2026. Right after the sky is drawn, and
before the terrain, the picture is copied. Sodium's terrain shader then applies the normal fog as before and, across the
fog at the edge of the render distance, fades from that result into the copied sky at the same place on screen. Closer
than that nothing changes. The sky is read without its stars, so they do not shine through faded terrain.

- **Sodium versions.** The change to Sodium's shader is made only for the Sodium versions listed in
  `platform/mc<version>/resources/presentation-tweaks.sky-fade.versions.properties`. With other versions the shader
  stays unchanged. The horizon cover still works. Fog occlusion is handled separately on any Sodium
  version that reads the same option when choosing which chunks to draw. As of 29 December 2026 each list ends with
  the newest Sodium release for that Minecraft version: 0.9.4 on 26.4 to 26.1.2, 0.8.15 on 1.21.11 and 1.21.1. The
  betas between the last releases are not all on it, nor are the oldest releases for 26.1.2, 1.21.11 and 1.21.1.
- **Horizon cover.** From 1° below the horizon down, the sky is covered in the fog colour, so sun, moon and stars do
  not show there. Under water and below the world the cover rises. Minecraft 26.4 does this itself.
- **Atmospherics under water.** Atmospherics draws its horizon haze after the cover, also while the camera is under
  water, where it showed as a bright strip wherever no terrain hides the sky. On 26.4 the haze is now drawn just before
  the game's cover, on 26.3, 26.2 and 26.1.2 the cover of this mod is drawn after the haze. Only under water, and not
  with a shader pack. On those three versions it needs the horizon cover, which is off while both Atmospherics
  and Voxy draw. On 1.21.11 the cover already came after the haze.
- **Haze ring: moved.** The band of haze around the horizon that resource packs describe in
  `assets/sky-fade/haze.json` was drawn here until 25 December 2026. The mod Atmosphere Tweaks draws it now, on
  all six Minecraft versions it is made for ("Haze ring" on its settings screen), together with "Sun and moon in
  the rain" and "Black rain", which moved there on the same day.
- **Minecraft 26.4.** The game fades the terrain by itself with the video setting Improved Fog. The sky fade adds the
  fade width, the sky without stars, and clouds that show through the fade while Improved Transparency
  is off.

| Setting | What it does |
|---|---|
| `sky_fade_width` | How many blocks before the edge of the render distance the fade starts: 1 to 32, 8 at first; the settings screen offers 8, 16, 24 and 32. A value in between set in the file is kept until the slider is moved to another step; the slider shows the nearest of its four. A file from before 29 December 2026 that has 0 (then "the game's own") is read as 8, one with more than 32 as 32. |
| `sky_fade_horizon_cover` | Switches the horizon cover. In the settings file only: it has no button (on at first). |
| `sky_fade_thick_fog_blend` | The last tenth of thick normal fog (rain, a foggy biome) fades into the sky as well. Needs the horizon cover. Not on 26.4 and 1.21.1. |
| `sky_fade_clouds_through_fade` | Clouds behind the fading terrain show through it: `smooth` (all versions but 26.4; draws the game's clouds a second time), `pattern` (leaves out pixels in a fine pattern) or `off`. On 26.4, and while another mod draws the clouds, `smooth` works as `pattern`. |
| `sky_fade_sodium_fog_occlusion_off` | Ignores Sodium's "Use Fog Occlusion" during the terrain fade so close fog does not leave chunks out. While Voxy renders, fog occlusion stays off even if the fade is paused or switched off. Sodium's saved preference stays unchanged. |
| `sky_fade_voxy_keep_distant_terrain` | Voxy draws its distant terrain also when the fog ends inside the render distance (Overworld, not in a fluid). Not on 26.4 and 1.21.1. |
| `sky_fade_voxy_pause` | When the terrain fade pauses with Voxy: `auto` (while Voxy draws), `always` or `never`. |
| `sky_fade_dh_biome_fog`, `sky_fade_dh_biome_fog_max` | The Distant Horizons parts: biome fog on its terrain (off at first), and how thick that may get (0 to 1). Not on 26.4. |

## Credits and Licences

Hiveko reserves all rights to the [original work](LICENSE).

The anti-aliasing shader uses NVIDIA FXAA 3.11 by Timothy Lottes, adapted by Salt and Fries for
[Salt's Anti Aliasing](https://modrinth.com/mod/salts-anti-aliasing).
The JAR includes NVIDIA's terms in the shader and the MIT licence for the adaptation in
[fxaa-LICENSE.txt](src/main/resources/assets/presentation-tweaks/fxaa-LICENSE.txt).

Bug reports and questions are welcome as issues.
