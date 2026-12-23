# Changelog

## 1.0.0

First version (20 Dec 2026).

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
- **Sun in the rain** (`sun_in_rain`, on at first; 23 Dec, not built, not tried in the game yet): in rain the sun
  stays faintly visible instead of disappearing. In a thunderstorm it goes out as in the game, and so does the moon in
  any rain. Off while an Iris shader pack is in use.
- **Black rain** (`black_rain`, on at first; 23 Dec, not built, not tried in the game yet): in the pale garden the rain
  and its splashes on the ground are a very dark grey, with a soft change of about eight blocks at the edge of the biome.
  Needs no resource pack. Not on Minecraft 1.21.1, which has no pale garden: the button is greyed out there.
- **Sky fade** (`sky_fade`, on at first; 23 Dec, not built, not tried in the game yet): the separate mod Sky Fade 1.1.0 is
  part of this mod now. The terrain at the edge of the render distance fades into the sky behind it, and resource packs
  can add a band of haze at the horizon (`assets/sky-fade/haze.json`, as before). Its settings screen opens from the
  button beside the switch, and the values set for Sky Fade are taken over once. With Atmospherics it only fades the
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
