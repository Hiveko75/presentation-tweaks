# Changelog

## 1.0.0

### Since the 28 December 2026 GitHub release

Bloom and Explosion light first shipped on Minecraft 26.3 and 26.4 in that release.
The changes below still need in-game testing.

#### Settings

- The settings screen now has two columns and four groups called **Picture**, **Light**, **Bloom** and
  **Horizon fade**. The layout also works on 1.21.1. Updated the labels and tooltips in all 17 languages.
- **Horizon fade** replaces the separate Sky fade screen. One slider turns the fade off or sets its width
  to 8, 16, 24 or 32 blocks. The default is 8 blocks. Old “Game default” values now use 8, and widths
  above 32 are capped at 32. Opening and closing the screen preserves custom widths such as 12.
- On 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3, the horizon cover stays on by default. Its button is
  gone. Set `sky_fade_horizon_cover=false` in the settings file to turn it off. The 26.4 build,
  including on 26.4.1, has no horizon cover and ignores this setting.
- The settings file keeps spaces at the start and end of values.
- After you turn the fade back on, the controls for Voxy terrain, Sodium fog occlusion and Distant
  Horizons biome fog show your saved choices. The haze ring belongs to Atmosphere Tweaks on all six
  versions, so the Horizon fade tooltips no longer describe it.

#### Bloom on Minecraft 26.3 and 26.4

- **Bloom** starts at 50% when no strength is saved. An explicit 0 still turns it off. Removed the
  experimental label and shortened the switch names. The seven switches are on by default.
- The new **Mobs** switch (`bloom_creatures`) adds a halo to spider, enderman and phantom eyes.
  With **Emissive resource packs** on, it also covers mob textures that Entity Texture Features (ETF)
  allows to glow. It respects ETF's per-mob settings, layer overrides and fading textures.
- **Continuity** is now needed only for emissive block textures from resource packs. You can adjust
  Bloom with a supported Minecraft and Sodium combination and cbbg installed, unless another mod
  replaces the anti-aliasing. Up to 25% the slider increases brightness. Above 25% it widens the halo.
- The slider can stay available even when there is no visible glow. Bloom draws only when cbbg
  supplies a 16-bit or 32-bit floating-point image. An active Iris shader pack also pauses the glow, and
  so does Improved Transparency on 26.3.
- On 26.4 and 26.4.1 Bloom now works with **Improved Transparency**. Mob eyes, fireflies, sparks and the
  see-through parts of items glow there too, dimmed by glass, water and clouds in front of them.
- **Only in the dark** treats the End as dark even when the sky flashes. Emissive block textures use
  the sky light at the block's position. Glow lichen no longer gets a halo.
- A wider blur aims to reduce pulsing as you move and keeps the glow from darkening at screen edges.
  To compare filters, set `bloom_filter_test=0,6` in the settings file. A line separates the original
  filter on the left from the new default on the right. Values 0 through 6 select individual filters.
  The shortcut `9` shows the same split comparison.
- Mob glow supports Sodium's faster model drawing. If ETF fails, built-in glowing eyes still work.
  Incomplete models are discarded and a failed draw frees its buffers for the next one.
- On 26.3, reloading resources in a world or moving Bloom up from Off prepares the glow again, even
  between frames when FXAA skips cbbg's last step. This targets a stutter on the first glowing frame.

#### Bloom on Minecraft 1.21.1, 1.21.11, 26.1.2 and 26.2

- **Bloom** now also works on these versions, with the same slider and the same seven switches. It needs
  cbbg and Sodium 0.8.13, 0.8.14 or 0.8.15 on 1.21.1, 0.8.12, 0.8.14 or 0.8.15 on 1.21.11, and 0.9.1,
  0.9.2 or 0.9.4 on 26.1.2 and 26.2.
- On 1.21.1, 1.21.11 and 26.1.2 a see-through object in front of a glowing item or mob may not dim its
  halo. On 1.21.1 mobs that another mod draws in its own way have no halo.
- On 1.21.1 and 26.2 some glow shaders are made when they are first needed, which can cause a short
  stutter the first time.

#### Explosion light

- **Explosion light** now also works on 1.21.1, 1.21.11, 26.1.2 and 26.2 with LambDynamicLights.
  It is on by default. Nearby explosions share a light that starts at full brightness and dims in
  four steps. The Fade out switch is gone and the mod ignores `explosion_light_fade`.

#### Sun and moon halo

- New switch **Sun and moon halo** (`sun_moon_halo`, on by default) on all six Minecraft versions. A wide, soft light
  around the sun brightens the sky and the clouds. The moon has the same kind of halo, cooler and at most about a
  quarter as strong, by its phase. Blocks in front of the sun and rain fade it. It works without the bloom.
- While it is on, the bloom leaves the sun and the moon out. Switch it off to get their bloom back.
- Off with a shader pack and while Salt's Anti Aliasing is installed.

#### Horizon, clouds and fog

- With Atmospherics, its horizon haze no longer shows as a bright strip under water on 26.1.2, 26.2, 26.3, 26.4 and
  26.4.1. The view above the water is unchanged. It belongs to **Horizon fade**. Before 26.4 it does not work while
  Voxy draws.
- **Clouds show through** now offers Smooth, Pattern and Off on 1.21.1, 1.21.11, 26.1.2 and 26.2,
  as on 26.3. Smooth draws the clouds a second time and is the default unless you chose Pattern or Off.
  The pattern takes over if another mod draws the clouds or the extra draw fails.
- Restored **Clouds show through** on 26.4 and 26.4.1. Changing it while the fade is off no longer
  triggers an unnecessary reload on these versions.
- On 1.21.1 with Distant Horizons, **Biome fog with DH** and **At most** can extend Atmosphere Tweaks'
  biome and rain fog into the distance. The switch starts off. Thick fog, including Nether fog, can
  cover nearby and distant terrain without bringing back the fog at the render distance.
- Fixed normal fog when the camera follows a non-living entity. From 1.21.11 through 26.3, Distant
  Horizons resumes its own fog as soon as biome fog ends. Changing worlds resets the fade and releases
  the previous world.
- Sky and cloud draws restore the previous textures and drawing targets, even during nested draws
  or after a failure. On 26.2 and 26.3, resizing the window no longer fades terrain into an empty sky
  if the sky copy fails.
- Closing settings applies cloud and fog changes together. If another screen interrupts an edit, the
  change survives until a reload can run. When leaving a world, it waits until settings next close.
  Undoing an edit or reloading manually avoids a second reload unless a shader picked up an intermediate
  value. Failed, overlapping or delayed reloads keep any changes that still need to be applied.

#### Compatibility and rendering fixes

- Horizon fade adds support for Sodium 0.8.14 and 0.8.15 on 1.21.1, 0.8.15 on 1.21.11 and 0.9.4 on
  26.1.2, 26.2 and 26.3. On 26.3 this also restores fog at the edge of the render distance with 0.9.4.
- Bloom on 26.3 now accepts Sodium 0.9.2, 0.9.3 and 0.9.4 alongside 0.9.3-beta.1. The 26.4 build,
  also used on 26.4.1, supports Sodium 0.9.4.
- **No floating fire** now moves the flames and the selection outline together with Fabric API and
  no Sodium on 1.21.11 and later. The mod checks which renderer is active before moving the outline.
- Lit candles glow less, at a quarter of the full strength instead of three quarters. The flame on top
  still glows fully.
- With Weskerson's Torches 1.1, a soul torch in the hand no longer brightens a large square around it.
  Only its flame counts as light for the bloom.
- FXAA leaves the vignette to Minecraft if another mod draws on the HUD first. Resource packs that
  replace `fxaa.json` no longer cause a double vignette.
- Switching Iris packs or cbbg modes uses the current setting. Queries outside the render thread
  leave cbbg's answer unchanged. Removed an obsolete FXAA version check and message.

#### Maintenance

- Shared rendering code across Minecraft versions, reused sky, cloud and mob buffers, and made fire
  diagnostics safe when several chunk workers report at once.
- Added automated tests for rendering, settings, resource reloads, mod compatibility and Mixin
  registration. SonarQube checks the source and test files for all six targets and can run separately
  from a build. Updated the Gradle workflow setup and added release tag validation.

### Earlier 1.0.0 notes

First version (20 Dec 2026).

- **Atmosphere Tweaks** took over the haze ring, "Sun and moon in the rain" and "Black rain" on
  25 December. These features first moved over on 26.4.1 and are now available in Atmosphere Tweaks
  on all six supported versions. Presentation Tweaks stopped reading `sun_in_rain`, `black_rain`,
  `sky_fade_haze_ring` and `sky_fade_dh_fog_follows_ring`. Distant Horizons fog no longer takes
  the ring's colour.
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
- **Sky fade** (`sky_fade`, on by default) joined Presentation Tweaks on 23 December. It imports
  settings from Sky Fade 1.1.0 once and fades terrain into the sky at the edge of the render distance.
  Its controls now appear under **Horizon fade**. With Atmospherics it only fades terrain and pauses
  while Voxy draws. It needs Sodium and stays off when the separate Sky Fade mod is installed.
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
