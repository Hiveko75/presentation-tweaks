# Changelog

## 1.0.0

First version (20 Dec 2026).

- **Bloom is prepared again after a reload inside a world on Minecraft 26.3** (29 Dec; not tried in the game yet): with
  cbbg installed and anti-aliasing or bloom on, reloading the resources in a world, or moving the bloom slider up from
  Off, left that step out. The picture was right, but the first glowing frame could stutter.
- **More Sodium releases** (29 Dec; not tried in the game yet): the horizon fade also works with the newest Sodium
  releases for the older versions, 0.9.4 on Minecraft 26.2 and 26.1.2, 0.8.15 on 1.21.11, and 0.8.14 and 0.8.15 on
  1.21.1. Before, the terrain did not fade into the sky with them. On 26.3 the bloom also works with Sodium 0.9.2 and
  0.9.3, so it now accepts every release for that version, as the horizon fade does.
- **Biome fog with Distant Horizons on Minecraft 1.21.1** (29 Dec; not tried in the game yet): the switch "Biome fog
  with DH" and its slider "At most" are there too when Distant Horizons is installed; off at first, as on the other
  versions. Minecraft 1.21.1 has no biome fog of its own, so it hands on the fog that Atmosphere Tweaks adds for
  biomes and rain. Thick fog as in the Nether, which Distant Horizons removes, comes back on the near terrain and goes
  on into the distant terrain.
- **Smooth clouds in the horizon fade on Minecraft 26.2, 26.1.2, 1.21.11 and 1.21.1** (29 Dec; not tried in the game
  yet): "Clouds show through" has the values Smooth, Pattern and Off there too. Until now Smooth worked on 26.3 only
  and the others used the pattern. Smooth is the default, so these versions change to it unless Pattern or Off was
  chosen. It draws the game's clouds a second time. While another mod draws the clouds (Better Clouds, for example) it
  uses the pattern, as on 26.3.
- **Fixes after a review of the whole mod** (29 Dec; not tried in the game yet):
  - No floating fire works without Sodium too when Fabric API is installed (Minecraft 1.21.11 and later). Before, only
    the frame around the fire moved and the flames stayed where they were.
  - Anti-aliasing: when another mod draws something into the HUD before the vignette, the game draws the vignette
    itself, so that it darkens that as well. A resource pack with its own `fxaa.json` no longer gets the vignette
    twice.
  - Horizon fade: a world you have left is no longer kept in memory (all versions but 26.4). After a window resize the
    terrain no longer fades into an empty picture if the sky could not be copied (26.2, 26.3). The normal fog is
    recognised when the camera follows something that is not a living creature, and Distant Horizons gets its own fog
    back at once when the biome fog ends (1.21.11 to 26.3).
  - Spaces at the start or end of a value in the settings file are kept.
- **Horizon fade settings, fixes after Codex's review** (29 Dec; not tried in the game yet):
  - "Clouds show through" works again on Minecraft 26.4 and 26.4.1. It had done nothing there since 25 Dec.
  - A change of the fade is no longer left half done when the settings screen is replaced by another screen
    without Done or Esc (the player dies, the server ends the connection): the resources are loaded again
    afterwards. While a world is being left that waits until a settings screen is next closed.
  - With the slider moved up from Off, the rows for Voxy's terrain, Sodium's fog occlusion and the Distant Horizons
    biome fog switch what they show. Before, each click wrote "on" and the row went on showing off.
  - A fade width set in the file that is none of the slider's four (12, say) is no longer rounded by opening and
    closing the screen.
  - Mob glow: an error from Entity Texture Features stops only the resource packs' mob textures, and the eyes of
    spiders, endermen and phantoms go on glowing; three rare error paths were tidied.
- **Sodium 0.9.4 on Minecraft 26.3** (29 Dec; not tried in the game yet): the horizon fade and the bloom also work
  with the newest Sodium release for 26.3, next to the versions they worked with before (the 26.3 pack still has
  0.9.3-beta.1). Without this change the horizon fade would have done nothing with it, and the terrain would have
  lost its fog at the edge of the render distance.
- **Settings screen in groups** (29 Dec; not tried in the game yet): four headings (Picture, Light, Bloom, Horizon
  fade), two columns. The sky fade is called "Horizon fade" on the screen and has no screen of its own any more: one
  slider (Off, 8, 16, 24 or 32 blocks) stands for its switch and its fade width, and its other settings are rows
  under it. The fade width goes up to 32 blocks, 8 at first; "Game default" is gone. The bloom's switches lost
  their "Bloom:" prefix; new on the screen: "Mobs" (`bloom_creatures`). "Emissive resource packs"
  (`bloom_pack_textures`) now also covers packs' glow textures on mobs. The horizon cover and the explosion light's
  fade no longer have a button. The names of the settings in the file did not change.
- **Bloom** (`bloom_strength`, at 50 at first; 28 Dec; Minecraft 26.4 and 26.3 only; called "Bloom (experimental)"
  until 29 Dec): light sources
  glow, with a halo around what is bright and small bright dots for far lights. Needs the packs' Sodium (0.9.4 on
  26.4, 0.9.3-beta.1 on 26.3; on 26.3 also Sodium 0.9.2, 0.9.3 and 0.9.4) and cbbg with its 16-bit picture (Continuity only for resource packs' glow textures
  on blocks); off with a shader pack and with
  Improved Transparency. Seven switches, all on at first: distant lights, sun and moon, only in the dark, held and
  dropped items, particles, mobs, and resource pack glow textures. The explosion glows while it is a fireball. The
  twelfth test build was tried in the game; what came after it (the items, the particles, only in the dark, the
  explosion) has not been tried yet.
- **Explosion light** (`explosion_light`, on at first; 28 Dec for Minecraft 26.4 and 26.3, 29 Dec for 26.2, 26.1.2,
  1.21.11 and 1.21.1; needs LambDynamicLights): a big explosion lights up its surroundings for a moment. One light per explosion at the
  highest level, which then dims in four steps. Close
  explosions share a light. Not tried in the game yet.
- Texts of both in all 17 languages (28 Dec).
- **Moved to the mod Atmosphere** (25 Dec; in a test build only, not in the released files yet): the haze ring of
  the sky fade, "Sun and moon in the rain" and "Black rain". They are gone from every Minecraft version here;
  Atmosphere has them for Minecraft 26.4.1 only so far, so on the other versions they are gone for now. The
  settings `sun_in_rain`, `black_rain`, `sky_fade_haze_ring` and `sky_fade_dh_fog_follows_ring` are no longer
  read, and with Distant Horizons the fog no longer takes the ring's colour. The sky fade keeps the terrain fade,
  the horizon cover and its other parts.
- **Glowing armor trims** (`glowing_trims`, on at first): armor trims are drawn at full brightness, so they stay
  bright in the dark. For all worn armor: players, mobs and armor stands. Left out while Glowing Trims
  (MinionDude19) or Glowing Trims Mod (terex-mint) is installed.
- **Name tag background** (`clean_name_tags`, on at first): name tags are drawn without their dark background.
  Moved here from Convenience Tweaks; the keys that hide name tags stay there.
- **Own effect particles** (`hide_own_effect_particles`, on at first): your own potion effect particles are not
  drawn in first person. Moved here from Convenience Tweaks.
- **No floating fire** (`tight_fire`, on at first): fire on a low block such as a slab, or beside a thin one such
  as a fence post, is drawn against that block instead of hanging in the air. Done with the game's own offset for
  block models, set on the fire block only, so nothing runs per frame. The chunk builders (the game's and Sodium's)
  work out the shift from their own copy of the world, not from the live one. The frame drawn around the fire you
  aim at moves with the flames; what the crosshair hits is unchanged. Changing the switch draws the world again.
  With a Sodium build the hook does not fit, fire in chunks and its frame keep the game's height, and the game
  starts as usual.
  Left out while Tightfire is installed.
- **Sky fade** (`sky_fade`, on at first; 23 Dec, not tried in the game yet): the separate mod Sky Fade 1.1.0 is
  part of this mod now. The terrain at the edge of the render distance fades into the sky behind it. Its settings screen
  opens from the button beside the switch, and the values set for Sky Fade are taken over once. With Atmospherics it only fades the
  terrain, and it pauses while Voxy draws. Needs Sodium. Left out while Sky Fade itself is installed.
- A value set for the name tag and particle switches in Convenience Tweaks is taken over the first time the game
  starts with this mod.
- **Anti-aliasing (FXAA)** (`fxaa`, High at first; 20 Dec): the jagged edges
  of the world picture are smoothed before the HUD is drawn. One button with Off, Medium and High. Off while
  an Iris shader pack is in use; works with and without cbbg.
  It is the FXAA of Hiveko's OpenGL build of Salt's Anti Aliasing, moved here with its one-pass method; High
  equals what the packs ran with that build. Left out while Salt's Anti Aliasing is installed.
  The game's vignette is applied in the same step, before the picture is rounded to 8 bits (21 Dec). The game draws
  it as part of the HUD, after FXAA; rounded a second time there, it left grey bands on dark, flat surfaces with
  cbbg. The Vignette setting, the resource pack's texture and the world border's red tint are unchanged, and with
  FXAA off the game draws the vignette itself as before.
  First written for Minecraft 26.4; 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1 have it since 22 Dec
  (tried by Hiveko in a test build). 1.21.11 and newer run the same pass as 26.4. 1.21.1 has a pass of its own that writes the
  main picture's own colour format, so nothing is rounded there and the vignette needs no special step.
  With cbbg on 26.3, 26.2, 26.1.2 and 1.21.11, cbbg's own rounding pass is skipped for frames FXAA has already
  rounded, on the screen and in screenshots (22 Dec).
- Settings screen behind Mod Menu's Configure button, and `config/presentation-tweaks.properties`.
- **Mod icon:** a paintbrush on purple, own pixel drawing in the style of the Sky Fade icon, matching Convenience Tweaks
  and Keycaps (22 Dec).
- Texts in 17 languages.
- Minecraft 26.4, 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1.
