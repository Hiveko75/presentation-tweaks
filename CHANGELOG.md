# Changelog

## 1.0.0

First version. (20 Dec 2026. A test build with glowing trims alone was tried in the game and worked; the two
switches from Convenience Tweaks and no floating fire are not built yet.)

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
- A value set for the name tag and particle switches in Convenience Tweaks is taken over the first time the game
  starts with this mod.
- **Anti-aliasing (FXAA)** (`fxaa`, High at first; 20 Dec, not built yet, not tried in the game): the jagged edges
  of the world picture are smoothed before the HUD is drawn. One button with Off, Low, Medium and High. Off while
  an Iris shader pack is in use; works with and without cbbg. Only on Minecraft 26.4 so far, greyed out elsewhere.
  It is the FXAA of Hiveko's OpenGL build of Salt's Anti Aliasing, moved here with its one-pass method; High
  equals what the packs ran with that build. Left out while Salt's Anti Aliasing is installed.
- **MSAA, experimental** (`msaa`, off at first; 20 Dec, not built yet, not tried in the game; on the branch
  `msaa-vulkan`): the world is drawn with 2, 4 or 8 samples per pixel, which also calms thin lines that flash in
  the distance. Only on Minecraft 26.4 with the Vulkan graphics API. No button yet: write `msaa=4` (or 2, 8) into
  the settings file and restart the game; with it off none of its hooks are in the game. The multisampled picture
  takes the main picture's format, so it is meant to work with cbbg. Not used with Improved Transparency or while
  a shader pack is in use; the hand is not smoothed. If anything fails it switches itself off until the next start
  and says so in the log. Left out while Salt's Anti Aliasing is installed. After that mod's Vulkan MSAA.
- Settings screen behind Mod Menu's Configure button, and `config/presentation-tweaks.properties`.
- Texts in 17 languages.
- Minecraft 26.4, 26.3, 26.2, 26.1.2, 1.21.11 and 1.21.1.
