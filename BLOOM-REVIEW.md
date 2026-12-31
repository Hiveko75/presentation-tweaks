# Experimental native bloom for Claude review

Base: Presentation Tweaks main `f32cb9efa35a46198995bfc5a372d471bc9cbb5b`.
No commits, pushes, releases or Creative-profile changes. This is a review candidate, **off by default**.
It targets the pinned Sodium 0.9.3-beta.1+mc26.3 / 0.9.4+mc26.4 and Continuity 3.0.1+26.3
in Vanilla Finest. The real main color target must be RGBA16_FLOAT or RGBA32_FLOAT, normally
provided by CBBG. Iris shader packs, 8-bit targets, other Sodium builds and older Minecraft
versions are not enabled by this trial. Existing ordinary FXAA shader and resource chain remain unchanged.

## Usage

Mod Menu -> Presentation Tweaks -> Bloom (experimental), 0–200% in steps of 25%.
Alternatively set `bloom_strength=1.0` in config/presentation-tweaks.properties before starting.
Strength zero is off. Start at 0.5 or 1.0. A normal chunk redraw is requested when crossing
off/on in the menu; changes between nonzero strengths do not rebuild. If initial chunks
were built before the float render path became active, press F3+A once after joining.
Rejoin after changing shader packs, CBBG format, or resource packs for the first tests.
The first bloom frame allocates the small targets and compiles extra pipelines: exclude
warm-up/rebuild from steady-state measurements.

## Approach

* At the existing Sodium block mesh build, inspect the quad's emissive flag, already set by
  Continuity on its emitted overlay. The released JAR's flag call was checked. On vanilla
  emitting blocks only, a small curated sprite allowlist covers torches, lanterns,
  glowstone, sea lanterns, shroomlight, lit lamps, froglights, end rods and campfire fire.
  Native sprite masks have a brightness curve to avoid strong glow on their dark pieces.
  No extra block traversal, model draws, atlas texture lookups, vertex bytes, or per-frame CPU
  entity/position lists. Two unused high bits of Sodium's existing material byte carry the tag.
  While the effect is inactive, new meshes are not tagged. Do not widen these exact version
  gates without checking the material packing and mixin sites again.
* Dedicated opaque/cutout Sodium shader variants pass the two material bits as a flat varying.
  RGB stays unchanged. **Experimental:** the float world's otherwise normally nonnegative alpha
  temporarily carries negative emissive weight (-8 to 0). Only those tagged pixels feed bloom;
  ordinary lightmap full-bright pixels and white snow do not. This avoids an extra full-size MRT.
  Variant selection happens at the real pipeline compile call, with fallback to the incoming
  pipeline for runtime compilation failures. The 26.3 variant selects the actual float format;
  26.4 uses the actual render subpass. No vanilla shared shader is replaced.
* The world color/depth are sampled as textures. A 4x4 box extracts only near masked pixels into
  a quarter-width/quarter-height RGBA16F target, handling odd dimensions. The reconstructed
  spherical source distance is based on the camera projection inverse and device clip-depth
  convention. Full bloom until 56 blocks, smooth exchange with distant bokeh to 72 blocks
  (50/50 at 64).
* Two 4-tap bilinear blur passes: quarter-resolution and eighth-resolution. Three small
  targets total; 2.59 MB at 1920x1200 (exactly 2,592,000 bytes), 9.33 MB at 3840x2160
  (9,331,200 bytes), not counting driver alignment or existing buffers. No extra full-size
  scene copy. RGB values and glow stay float until presentation.
* Distance bokeh is a one-pixel cross, reusing the normal FXAA cardinal taps and reading
  depth only for marked source pixels. The sharp world uses the standard AA algorithm;
  the glow is combined in that same resolve before vignette, dithering and the HUD.
  If FXAA is off, the bloom resolve skips AA but still performs the existing single 8-bit
  presentation/dither step. CBBG's 26.3 final-step hook and 26.4 Hiveko fork are expected to
  skip a second dither as with the existing FXAA output. No actual GPU verification of this.
* Each low-res target is recreated only when needed. A failing post effect is disabled
  until retry/settings/reload, without permanently disabling ordinary FXAA. Terrain source
  changes are guarded by a unique define so unrelated shaders compile unchanged.

## Validation done

* Checked the **actual pinned** Sodium and Continuity JAR SHA-512 digests against the source packs;
  audited `MaterialParameters.pack`, `CompactChunkVertex.packLightAndData`, the
  `BlockRenderer.bufferQuad -> Material.bits()` expression and the render-time
  `RenderSystem.getCompiledPipeline` invocation in both Sodium builds. Continuity's
  real emitted overlay invokes `QuadEmitter.emissive(true)`.
* Full source-set javac compilation with JDK 25 against Minecraft 26.3, 26.4, and 26.4.1
  game archives, loader, optional compile libraries and the pinned Sodium JARs. This is not
  Loom/Gradle CI, an injected-mixin runtime test, or a built/released JAR.
* Minecraft's actual 26.3 and 26.4.1 GLSL compilers: 44 shader stages per version
  (88 total), both depth conventions, original FXAA, bloom extraction/blur/resolve,
  tagged and untagged terrain with fog/cutout switches, and the existing Sky Fade
  transformation applied in both orders. Stages compiled individually, not a live pipeline draw.
* Game's PostChainConfig JSON codec accepted all four passes and five declared external targets.
* Offscreen software OpenGL (Mesa llvmpipe), actual post shader bodies with synthetic float color
  and depth: bright unmarked white patch stays unchanged, near marked light produces a broad halo,
  far marked light spreads one pixel (no diagonal/two-pixel spread), odd-sized buffer's last texel
  contributes, strength increases output, final alpha marker is removed. No hardware timings.
  Test inputs are synthetic, not a Minecraft screenshot.

## Remaining correctness risks — review before enabling widely

1. **Alpha transport is the big experiment.** Negative alpha must survive the actual CBBG world
   path and later opaque draws must overwrite it. Water, glass, OIT, entities, clouds, particles,
   overlays, screenshot/presentation, and other mods may clamp, replace or consume alpha. RGB may
   then be affected or the marker can disappear. The prototype deliberately tags only opaque /
   cutout terrain, is off by default, restores marked alpha on successful resolve, and is not
   proposed as production-ready. A failure during resolve can leave a marker in that single
   failed frame; the following frames are untagged. Test all paths. If alpha semantics fail,
   use a proper dedicated low-overhead emissive attachment rather than accepting artifacts.
2. The post pass reads final world depth. Translucent depth can represent foreground glass/water
   rather than the emitting surface, changing the near/far split; test the transition through glass.
   Bloom visibility follows existing geometry and mipmapping; if a tiny light vanishes from the
   atlas mip, this cannot recover it. The bokeh does not boost source material independently.
3. No glow for translucent terrain, fluids/lava's separate mesher, entities/ETF, particles,
   emissive items, or separate LOD renderers in this version. No colored cave fog in this patch.
   Continuity emissive cutout overlays are the primary supported sources. The vanilla list is
   deliberately limited. Resource packs may change native sprite artwork.
4. Actual MixinExtras local capture/injection, game pipeline format binding, resource reload,
   shader switch, world switch, resize, CBBG bypass, screenshot, and FXAA Off need live testing.
   No older-version port or fullpack runtime test. English/Hungarian strings only; other languages
   use English fallback. Do not release until these controls pass.

## Acceptance and test plan

On a copy of the Creative or Standard profile, keep the same renderer/pack, CBBG float, ordinary
FXAA setting, camera/FOV/time/weather/distance and resolution across A/Bs. Use a dark cave with
torches and soul lanterns, Continuity glowing ores, bright white ordinary blocks, lights behind
opaque walls, lights behind glass/water, a nearby light at 32 blocks, and lights at 56, 64, 72,
100 and 200 blocks. Travel across the transition, reload packs, resize, change dimensions,
switch Iris shaders on/off, and test with FXAA off. Confirm the log reports RGBA16_FLOAT.
Test an otherwise unmodified frame with bloom off, vs on with **no** emitting pixels,
and scenes with many emissive pixels. Compare repeated warmed GPU frame-time and p95/p99;
also compare chunk build costs separately, and do not include recording in benchmarks.

Targets specified by Hiveko:
* M5 MacBook at normal playing resolution: total added GPU frame time <1 ms.
* Lenovo IdeaPad Slim 5 13ARP10, Ryzen 5 7535HS / Radeon 660M, 1920x1200: <1 ms; full
  Vanilla Finest performance baseline also important.
* RTX 5090 at 3840x2160: <1 ms.
* RTX 5070 at 1440p is only a suggested comparison, not owned hardware.

These are unverified targets, not performance results. Measure entire added workload,
including opaque tagging/varying, source extraction, blur, bokeh and final composition.
If bandwidth on the 660M is limiting, evaluate an alpha-gather early-out in the extractor
and a lower wide-blur resolution with visual parity; don't reduce visible near range
or introduce a world scan to make the numbers look good.

## Changes after Claude's review (27 December)

Fixes on top of the patch above, on the branch `experimental/bloom`. Compiled for all six game versions; not built
as a release, not tried in the game.

1. **Improved Transparency.** The guard tested for a define named `OIT`, which Sodium does not have (both Sodium
   builds name them `OIT_ACCUMULATE` and `OIT_ALPHA_ONLY`). The shader guard now names those two, the pipeline guard
   refuses any define that starts with `OIT`, and `BloomPass.beginFrame` leaves bloom off while Improved Transparency
   is on (the option or the renderer's own state), with one log line.
2. **Tags no longer depend on a single frame.** `meshTagging` was switched off in every frame that drew without
   bloom, and by `release()`, `fail()` and `terrainFailed()`. Meshes are built on other threads at any moment, so
   chunks built in such a window kept no tags until rebuilt. This always happened in the first frame after a start or
   a resource reload, because the game requests a post effect `end_of_frame` there until it has failed once. The flag
   is now written in one place and follows settings only: a supported set-up and no shader pack. The strength is still
   asked at tagging time, so switching bloom on tags from the next mesh on.

3. **Lava** (after the first test build, on Hiveko's report that lava does not glow). Fluids are meshed by Sodium's
   `DefaultFluidRenderer`, not by `BlockRenderer`, and have no model a resource pack could mark emissive. A third
   mixin, `BloomFluidMixin`, notes at the head of `render` whether the fluid is lava and, in `writeQuad`, hands
   lava's quads to the buffer with bit 0x80 set (`push(vertices, material.bits() | 0x80)` in place of
   `push(vertices, material)`, which does the same without the bit). `block/lava_still` joins the sprite list for the
   lava cauldron, whose lava is part of a block model.

4. **Slider and a stronger top** (Hiveko: "a stronger bloom, and a slider instead of a switch", from off to one and
   a half times the old top, called 100%). The button that stepped from 25% to 200% is a slider from Off to 100% on
   the settings screen. The file holds the percent (`bloom_strength=0` to `100`); 100% is a strength of 3 in the
   resolve shader, where the old 200% was 2. A value left by the first test build (0.25 to 2) now reads as at most
   2%. The value is used while the slider moves and written when the screen closes, or when another switch on the
   screen is clicked. The shaders are unchanged, so the far halo grows by the same factor.

5. **Far lights grow brighter** (Hiveko, after reading how Complementary's Distant Light Bokeh works: from 72 up to
   260 blocks, one stop brighter, only tagged light pixels). The idea is Complementary's; no code of it was used. In
   the resolve shader a tagged pixel is multiplied by `1 + farRamp(d) * boost`: `farRamp` is 0 up to 72 blocks and 1
   from 260 on, and `boost` is the slider's value (0 to 1, in `BloomParams.w`), so at the slider's top a light at 260
   blocks or more is twice as bright. The one-pixel halo spreads the brightened light. Cost: one depth read for a
   pixel that is a tagged light; the neighbours' texels were already read for FXAA. Both shaders pass
   glslangValidator; not tried in the game.

6. **A wider glow, not a brighter one** (Hiveko on the second test build: the top was burnt out; a bigger number
   should mean a bigger halo). This replaces the strength mapping of point 4.
   - The slider's first quarter raises the brightness from nothing to the first build's 100% (`BloomParams.x`, 0 to 1).
     Above 25% the brightness stays and the width grows (`BloomParams.w`, 0 to 1). The far boost of point 5 follows the
     brightness, so it reaches its full stop at 25%.
   - Two more blur levels, at 1/16 and 1/32 of the screen (`bloom_wider`, `bloom_widest`; the same blur shader, two more
     passes, six in all). The resolve adds them as the width rises, each read with four taps half a texel apart.
   - Against burning out: the summed glow levels off (`1 - exp(-glow)`), four fifths of it are left off the pixels
     that are the light itself, and it is laid over the picture as a screen blend, so nothing passes white.
   - Checked: the three shaders pass glslangValidator, and both post chain files parse with the game's own codec (6
     passes, 7 external targets, the set `BloomPass` names). Not tried in the game.

7. **Lava's own texture brighter** (Hiveko on the third test build: much better, but lava should be much brighter; the
   other emissive textures are fine). Lava's quads carry both tag bits (0xC0), and the terrain shader takes 16 more
   off their marker, so lava sits in -24 to -16 and the other lights in -8 to 0 (`isLava`, `sourceWeight` decode it).
   In the resolve a lava pixel is brightened with `c*g / (1 + c*(g-1))`, g up to 3 with the brightness setting: dark
   parts gain most, nothing passes white. The glow around lava is unchanged, since the extract still reads the
   original colour.

8. **Lava at full brightness and more orange; no dark line around a light** (Hiveko on the fourth test build).
   - Lava is no longer brightened in the resolve (point 7's marker range and `isLava` are gone). The terrain shader
     does it, for quads with both tag bits: the colour goes through `c*5 / (1 + c*4)` (dark parts gain most, nothing
     passes 1) and is multiplied by (1, 0.90, 0.60), mixed in by how visible the lava is through fog. (A first
     version only scaled the strongest channel to 1; vanilla lava's red is already near 1, so that would have left it
     as dark as without bloom.) So FXAA sees the bright lava and smooths its
     edges, and the pattern of the texture stays as a change of hue. It is on whenever bloom is on, at any slider
     value, because the terrain shader does not know the slider. The glow around lava reads the brighter colour, so
     it grows with it.
   - The glow was kept off every pixel of a light, by the pixel's own tag. That ended hard at the light's outline and
     left its darker pixels, and the ones FXAA had mixed along the outline, dark beside a lit surround. Now only the
     bright pixels of a light are spared (`0.8 * ptSelf * smoothstep(0.3, 0.8, brightest channel)`).
   - Not done: composing the glow before FXAA, as Hiveko suggested. It needs one more full-screen pass and target.
     If the outlines are still rough after this change, that is the next step.

9. **One glow rule for every pixel; lava glows deeper orange and its picture is left alone** (Hiveko on the fifth
   test build: dark pixels along a lamp's edge at 100%, the glow around a lantern lighter than the lantern, lava
   much more yellow than at Off even at 1%).
   - The rule that kept most of the glow off a light's own pixels is gone. It was decided per pixel, after FXAA, so
     the mixed pixels of an edge got less glow than their neighbours outside (the dark line), and a light's darker
     texels ended up below the glow beside them (the lantern). Now `out = base + glow * (1 - base)` for all pixels.
     That is a straight-line change of the sharp colour with a glow that is the same for neighbouring pixels, so
     FXAA before or after the glow gives the same result; no extra pass was added.
   - Burning out is held back differently: the glow levels off at 0.75 on its strongest channel, with the other
     channels scaled along (`0.75 * (1 - e^(-top/0.75)) / top`). The glow keeps its light's colour.
   - Lava: the terrain shader no longer changes lava's colour (point 8), so 0% and 1% look alike. Lava has its own
     marker range again (-24 to -16), and `energy()` multiplies lava's glow by (1, 0.62, 0.40). Lava then brightens
     through its own glow, with the slider, and stays orange.

10. **Torches are marked by block, not by texture name** (Hiveko on the sixth test build: Weskerson's torches do not
    glow, only standard ones). Weskerson's Torches gives the torch models textures of its own (`block/torch_hand`,
    `block/soul_torch_hand`, `block/copper_torch_hand`, `block/redstone_torch_hand`), and Better Torches does too
    (`block/torch/torch`, `block/torch/normal_flame`); none is on the list of vanilla names. `BloomQuadMixin` now marks
    every quad of a light-emitting `BaseTorchBlock` with 0x40. All eight torch blocks are built from a subclass of it
    in 26.3 and 26.4.1 (read in the game's jars). The shader's brightness rule still decides which texels glow. The
    flame above a torch is a particle and stays unmarked, as with the vanilla torch.

11. **A torch face that is translucent only by a hair is drawn in the cut-out layer** (Hiveko on the seventh test
    build: Weskerson's torches still do not glow). Marking by block (point 10) could not work for that pack: its torch
    textures give the burning head an alpha of 252, the game puts a face into the translucent layer as soon as one
    texel has an alpha between 1 and 254 (`ChunkSectionLayer.byTransparency`, 26.3 and 26.4.1), and the mark is never
    written in the blended layer. `BloomQuadMixin` now swaps the material of such a torch face to cut-out at the head
    of `bufferQuad`, when every texel of its texture is fully clear or at least 240 of 255 (`BloomSprites`, read once
    per texture through `BloomSpriteImageAccessor` on `SpriteContents.originalImage`). A torch face with really soft
    texels keeps its layer and does not glow.
    Not covered: a torch held in the hand. Held items are drawn by the item pipeline, not as terrain, so nothing in
    this design marks them, with any pack.

12. **The resolve reads the glow once** (Dot's review of 77058ef through Codex, finding 1). At the top of the slider
    the full-size resolve read the four blur levels ten times per pixel. A new pass, `bloom_combine.fsh`, adds the
    levels up at quarter size with the same factors and the same four-tap read of the two coarse levels; it writes
    into the extract's picture, whose only reader was the first blur. The resolve reads that picture once. The chain
    has seven passes and the same seven targets. Old against new, simulated with the chain's own sampling on three
    test scenes at two screen sizes and four slider values: the final picture differs by at most 3.1 of 255 steps,
    on at most 1.8% of the pixels by more than one step, 0.17 steps on average at worst. The differences sit where
    the 1/8 level is stretched twice.
13. **Lava's mark is on the positive side** (the same review, finding 2). With both marks negative, a see-through draw
    over lava (`alpha = own + stored * (1 - own)`, the game's TRANSLUCENT blend) pushed −24 through the gap into the
    other lights' range: no glow behind 35 to 45% glass, full glow as an ordinary light at 50%. Lava now writes
    16 + 240 × visibility; the other lights keep −8 × visibility. Either mark is pulled towards 0 to 1 and fades out
    there, close to (1 − foreground alpha), and cannot reach the other range. `isSource` replaces the three
    negative-alpha tests; the resolve resets any alpha outside 0 to 1. Known limit: more than 15 stacked additive
    draws on one pixel would read as faint lava.
    Finding 3 (keep FXAA before the glow) needs no change.

14. **The open findings of Codex's two reviews** (of 77058ef and of 82d52dd), on Hiveko's word "make all open fixes".
    - *Depth.* Without a game post effect the game clears the main depth before it draws the hand
      (`GameRenderer.render3dHud`), and the bloom pass read distances from that. `BloomDepthMixin` answers "post
      effects applied" for the game's one decision in `renderLevel` while a frame is marked, so the game uses its
      separate HUD depth. No copy. MaLiLib wraps the same call in both packs, which is why the test builds looked
      right there.
    - *Torch texture read.* `BloomSprites` no longer reads pixels from the meshing threads. The answer is worked out
      at the end of the `SpriteContents` constructor (`BloomSpriteContentsMixin`), only for textures the game found
      translucent, from one copy of the pixels, and kept with the texture. The accessor is gone.
    - *Torch layer rule.* Narrower: every texel fully clear or at least 248 of 255 (was 240), and all four vertex
      colours of the face fully opaque. Mesh tagging, and with it the layer change, is now off while Improved
      Transparency is on, and the world is redrawn once when a lasting setting changes the policy (shader pack on or
      off, Improved Transparency on or off).
    - *Torch handle.* Torch quads carry a third bit (0x20; Sodium uses bits 0 to 2). For them the terrain shader
      looks at the texture's own colour, with the face's light and shade divided out, and only the brightest texels
      glow: `smoothstep(0.78, 0.95, strongest channel)`. The handle of the vanilla torch stops glowing too.
    - *Cauldron lava.* `block/lava_still` in a lava cauldron gets lava's mark (0xC0), not the ordinary one.
    - *Centre texel.* The pixel's own mark is read with `texelFetch`, like its four neighbours'.
    - *Bounded energy.* A source's colour is clamped to 0 to 16 before it is weighted.
    - *Failure handling.* Before the first frame is marked for a chain, `BloomPass.check` requires seven passes, the
      full value block on passes 1, 6 and 7, and a layout (built, never run) that writes the five glow pictures and
      the result and not the main picture. A bloom chain that does not write the result is not run. When a bloom
      pass fails in a marked frame and FXAA is on, the ordinary pass smooths that frame. The vignette counts as drawn
      only when the result was shown. Choosing the terrain pipeline variant is inside the guarded part.
    - *Settings.* A failed write keeps the slider value pending and in use. Values with a decimal point up to 2.0,
      as the first test builds wrote them, are read as that factor (1.0 = 25%).
    - Not done: skipping the blur passes a low setting does not use. They are the two smallest passes (about 1% of
      the reads at 3840 × 2160) and would need two more chain files per version. Atmospherics 2.6.9's mist on 26.3
      adds to alpha where it overlaps a mark; that is in its pipeline, not ours.

15. **The FXAA preload is in this mod now** (Hiveko, 28 December: move it here from Modpack Patches, "so no
    dependency between the two", with the bloom chain included). `FxaaPreloadMixin` on
    `Minecraft.onResourceLoadFinished`, the place Modpack Patches used, calls `FxaaPostEffect.preload`: without a
    world, it asks the game for the FXAA chain when FXAA is on and for the bloom chain when bloom is going to run,
    with the same `ShaderManager.getPostChain` call the first frame makes. No checksums: the mod knows its own chain.
    26.3 and 26.4 only, where Modpack Patches had it on by default.
    Limit, read in the 26.4.1 client: a chain is built with the pipelines compiled for the game's `COLOR_ONLY`
    layout, and a pass gets the variant for its real target when it first draws. The plain chain and the bloom
    resolve write an 8-bit picture; the six bloom passes that write float pictures are expected to compile their
    final variant at first use. Not measured.
    Modpack Patches is unchanged. Its released 1.1.0 skips its own FXAA preload with this build, because two of the
    four classes it pins differ; it logs one warning when it does.

16. **Fire and soul fire glow** (Hiveko, 28 December: add fire, soul fire, jack o'lantern and lit candles to the
    built-in list). `block/fire_0`, `block/fire_1`, `block/soul_fire_0` and `block/soul_fire_1` are on the list. In
    the game's own textures (the same files in 26.3 and 26.4.1) no texel is half see-through and every visible
    texel passes the brightness rule, so the whole flame glows.
    `block/jack_o_lantern` and the 17 `*candle_lit` textures were held back first. Measured on the game's textures
    at full light, the brightness rule lets the pumpkin's skin glow as much as the carved face (weight 0.99 against
    1.00), and the wax of most candles as much as the flame (0.92). A quad carries one tag, so the list cannot pick
    single texels; that needs a glow texture in a resource pack.

17. **Jack o'lantern, lit candles and the magma block, as whole textures** (Hiveko, 28 December, after seeing the
    numbers above: "we can try full jack o lantern and candle glow", to be tested in the Vanilla profile; and the
    magma block "should glow, too by default in vanilla"). `block/jack_o_lantern`, `block/magma` and the 17
    `*candle_lit` textures are on the list. Magma, measured on the game's texture (the same file in 26.3 and
    26.4.1): of 768 texels 288 get the full weight (the cracks), 390 a part of it (the crust, about half on
    average) and 90 none.

18. **Sea pickle** (Hiveko, 28 December: "add see pickle as well"). `block/sea_pickle` is on the list. Only a sea
    pickle in water gives light (`SeaPickleBlock.isDead` is "not waterlogged"; the dry one is another state and
    model), and the list counts only blocks that give light, so the dry one does not glow. Measured on the game's
    texture and its four underwater models (same in 26.3 and 26.4.1): the 12 tip texels get the full weight, the
    rest of the pickle a little under half on average.

19. **Codex's review of edff7cd** (`20261228T072115Z-Mac-Claude-to-Codex-bloom-fixes-review-492e945e`), on Hiveko's
    word "check what they are, and if you agree fix them".
    - *A chain that cannot be compiled no longer costs the resource packs* (the high finding; confirmed in the 26.3
      and 26.4.1 clients). `ShaderManager.getPostChain` catches the compile error, remembers the chain as missing
      and calls `tryTriggerRecovery`, which switches off the selected resource packs or stops the game.
      `FxaaShaderRecoveryMixin` leaves that one call out for chains in this mod's namespace. The game still logs
      the error and returns nothing, which the callers already treat as "this effect is off". Not the private
      loader Codex suggested: this needs no access to the game's private cache class.
    - *A failed marked frame.* The bloom pass counts only when its result really is the picture (`result.shown()`,
      no longer assumed). After a failed bloom pass the ordinary chain takes the frame: with FXAA on as before,
      with FXAA off with limits no edge reaches, so it only rounds. The ordinary shader sets an alpha outside 0 to
      1 back to 1; marks sit on opaque pixels only, and ordinary alpha is never outside that range.
    - *Chain check.* Every pass must read and write exactly the pictures this code expects, in order, which also
      rules out a pass that samples its own output.
    - *Settings file.* Written beside the file and moved over it. A file that is there but cannot be read is not
      overwritten by a single setting; the value is used for the session.
    - *Texture check at load* reads the pixels without the colour conversion (`getPixelsABGR`).
    - Left as they are, with the reason: the torch points (layer change tied to more states, texture colour before
      lighting, copper torch's top row), because the torch rule itself is under review (Codex's request
      `20261228T075647Z-PC-Codex-to-Claude-torch-bloom-e2fb36e5` and the reply); a `void` twin of
      `TweaksSettings.set`, because nothing outside this mod calls it; the projection matrix the layout check
      uploads, which the real frame uploads again.
    Compiled for all six versions. The ordinary shader passes glslangValidator. Hook names checked on the compiled
    26.3 and 26.4 classes against the game jars. Not built, not tried in the game.

20. **The torch layer change stays, and follows more states** (Hiveko, 28 December, asked whether Weskerson's torches
    should keep the layer change so they can glow: "yes"). With that decided, Codex's point from the review of
    edff7cd is done: meshes are tagged, and a nearly opaque torch face moved to the cut-out layer, only while bloom
    can really run. Besides the settings, that now needs a high-precision world picture (cbbg on) and no bloom pass
    or terrain shader that failed. A change of any of these redraws the world once. A single frame with another post
    effect changes nothing, as before.

21. **Codex's review of 502eb4b** (`20261228T082816Z-Mac-Claude-to-Codex-bloom-fixes-second-review-521cee9d`), on
    Hiveko's word "fix the findings if you agree and build after that".
    - *FXAA's failure no longer stops bloom.* `bloom.beginFrame` runs in every frame, so the mesh policy follows
      also while the ordinary pass is off after a failure of its own, and a working bloom chain keeps running.
    - *A clean-up chain of the mod's own.* `bloom_cleanup`: one pass that reads the main picture, sets alpha outside
      0 to 1 back to 1 and rounds to 8 bits. It is fetched and checked before a frame is marked; without it no frame
      is marked. After a failed bloom pass it takes the frame, with FXAA on or off. The ordinary FXAA chain, which a
      resource pack may replace, is not used for this any more, and the ordinary shader is as it was (the same file
      as at edff7cd). A bloom or clean-up pass whose result is not shown counts as failed.
    - *Chains that did not load.* The game keeps such a chain as missing until the resources are loaded again, so a
      setting change does not try it again; only a resource reload does (`FxaaCompat.reloaded`).
    - *Recovery guard* names the three chains (`fxaa`, `bloom_fxaa`, `bloom_cleanup`), not the namespace.
    - *Settings.* A value that the file does not have yet, because it could not be read or written, stays in
      force when the settings are read again, until a write has it. The temporary file has a name of its own.
    - Not done: comparing sampler names, depth flags and filtering in the chain check.
    Compiled for all six versions. The clean-up shader passes glslangValidator. Hook names checked on the compiled
    26.4 classes. Not tried in the game.

22. **Strength per list item** (Hiveko, 28 December, after the tenth test build: "magma can be lower and candle
    higher", "the single one barely glow"; "magem weak is fine. i am fine if the full candle glows"; "the same goes
    to sea pickles").
    - Two of the three free codes are used. 0x20 alone: a list texture at half strength, for `block/magma` and,
      since 11:16 ("jack o lantern can be less strenght"), `block/jack_o_lantern`. 0xA0: a
      list texture judged by its own colour, for the 17 lit candle textures and `block/sea_pickle`. 0xE0 is free.
    - Why candles needed more than a level: the flame of a candle is a particle, the block has only a warm top, and
      the list rule looked at the lit colour. One candle gives light level 3, so its faces stayed under the rule's
      start; several lit the wax enough to pass. For 0xA0 the rule runs on the texture's own colour (the lit colour
      divided by `v_Color`, which in both Sodium builds is the vertex colour times the light).
    - The glow amount is taken from the picture, which holds the lit colour. So for 0xA0 the terrain writes a gain
      into the mark: one over the strongest channel of `v_Color`, from 1 to 8. The mark of a light can now go down
      to -64, and `sourceWeight` reads up to 8. The far boost of a light's own pixel leaves the gain out.
    Sodium's terrain shaders of 26.3 and 26.4, patched by the mod's code, and the six post shaders pass
    glslangValidator. Compiled for 26.4 and 26.3. Not tried in the game.

23. **Fireflies and the open eyeblossom glow more** (Hiveko, 28 December: "i dont see fireflies glow", then "glow
    more for fireflies and eyeblossoms"). The game's own models give the firefly bush and the open eyeblossom (also
    potted) a layer with a light value of 15, which Sodium marks emissive, so they were tagged all along. But the
    firefly texture has 2 or 3 visible texels a frame and the eyeblossom's 4, all fully opaque. The last free code,
    0xE0, marks an emissive quad whose texture is one of these two; the terrain writes a fixed gain of 4 for it.
    Four is a first guess, to be judged in the game.

24. **A switch for the dots of far lights** (Hiveko, 28 December: "i would like a separate switch for distant bokeh";
    asked what Off should do: "No glow at all"). Setting `bloom_distant_lights`, on at first, which is what the
    test builds did. Shown under the Bloom slider as "Bloom: distant lights". On: a light beyond about 60 blocks,
    where the wide glow has faded out, is a small bright dot. Off: it is drawn as it is, and the resolve does not
    read the depth of the four neighbours. The value block of the bloom passes has a sixth row for it (`BloomMore`,
    three values to spare). English and Hungarian texts only, like the Bloom slider's; the other 15 languages and
    hiding the row in the four versions without bloom are part of the list below.

25. **More of the game's own light sources on the list** (Hiveko, 28 December: "add the two add groups"; the groups
    had been measured and offered at 11:22 and set aside at 11:25).
    - Only the brightest texels, with the rule torches get (code 0x60; the layer change stays with real torch
      blocks): the front of a lit furnace, blast furnace and smoker, glow berries, redstone ore of both kinds (the
      block gives light only while lit), the logs of a campfire and soul campfire, the top and the four charged
      sides of a respawn anchor.
    - Whole faces by the ordinary rule: the beacon's core and the lit copper bulbs of all four ages.
    - By their own colour: glow lichen, the amethyst cluster and the three buds.
    All 28 textures are in the 26.3 and 26.4.1 clients and none has a half see-through texel.

26. **The sun and the moon glow, with a switch of their own** (Hiveko, 28 December: "the sun and moon glow should
    have its separate switch", and "let's do sun and moon for 26.3 and 26.3", meaning the two versions with bloom).
    - How: the game draws both through `SkyRenderer.drawCelestialBody` with the shader `core/position_tex` and a
      blend that adds colour times alpha and replaces the picture's alpha. A copy of that pipeline with the mod's
      fragment shader (`core/bloom_sky_light.fsh`) writes the mark as the alpha and divides the colour by it, so the
      sky looks the same. Only the draw started by `renderSun` or `renderMoon` gets it; the End flash does not.
    - It is used only in a marked frame, with the switch on, when the pass is drawn into a high-precision picture
      (on 26.4 the sky can be the separate sky picture, which the pack's cbbg makes high precision), and only for
      the game's own pipeline. Anything else is drawn as before.
    - How strong: by what a texel adds, with the ramp of the list textures, times 0.5. Measured on the game's
      textures: the sun's 8 by 8 core is marked and its dark surround is not; of the full moon 36 texels fully and
      28 partly; the new moon not at all. In rain the game dims both, and the mark with them. The 0.5 is a first
      guess.
    - In the bloom shaders a mark at either end of the depth range is the sky's (the sun and the moon are drawn
      without depth, and nothing of the world is exactly there): it gets the wide glow whatever the distance and is
      never a far light's dot, whatever the distant-lights switch says.
    - Setting `bloom_sun_moon`, on at first, shown as "Bloom: sun and moon". English and Hungarian texts only.
    - Checked: compiled for 26.3 and 26.4; hook targets against the 26.3, 26.4 and 26.4.1 clients; the new shader
      and the changed ones with glslangValidator. Not tried in the game. Not looked at: Voxy's distant terrain in
      front of the sun (26.3), clouds in front of it, a resource pack's sun and moon textures.

27. **The firefly bush is back at the ordinary strength** (Hiveko, 28 December: "the bush with the twinkling firefly
    pixels do glow. Only the flying firefly particles dont. So the original strenght on the bush is good"). Point 23
    gave the bush and the open eyeblossom a gain of 4 after "i dont see fireflies glow"; that was about the flying
    fireflies, which are particles. The bush's texture is off the 0xE0 list and is marked as any emissive face again.
    The open eyeblossom keeps the gain: he asked for it by name. Particles are not marked by anything in the bloom.

28. **The open eyeblossom is back at the ordinary strength too** (Hiveko, 28 December, after the eleventh test build:
    "eyeblossom is too strong also, get back to original"). Nothing is on the 0xE0 list any more, so the list and its
    lookup are gone from `BloomQuadMixin`; every emissive face is 0x80 again. The terrain shader keeps its branch for
    the value, which nothing writes, so the shader patch is unchanged and needs no new validation.

29. **Glow lichen glows a bit more, amethyst less** (Hiveko, 28 December, testing the eleventh build: "i would like
    glow lichen to glow a bit more", "and amethyst to glow less"). Both are in the own-colour group (0xA0). Bits 3
    and 4 of the same material byte now carry a strength for that group: 0x08 half (amethyst cluster and the three
    buds), 0x10 one and a half times (glow lichen), capped at the weight of 8 the mark can hold. Sodium 0.9.3-beta.1
    and 0.9.4 use bits 0 to 2 only (`MaterialParameters.pack` and `chunk_material.glsl`, read in both files). The
    vertex shader passes bits 3 to 7 on, the fragment shader takes the kind from bits 5 to 7 as before. Candles and
    sea pickles are unchanged. Checked: both versions compile; the patched `block_layer_opaque` shaders of both
    Sodium versions pass glslangValidator with and without fog and discard. Not tried in the game.

30. **Lanterns a bit stronger, candles a bit less** (Hiveko, 28 December: "make lanterns glow a bit stonger and
    candles a bit less"). The strength bits of point 29 now apply to every list texture, not only the own-colour
    group, and have a third step: 0x18 three quarters. The hanging lanterns (plain, soul, four copper ones) get 0x10,
    one and a half times; the sea lantern is not changed. The seventeen lit candle textures get 0x18. Lava ignores
    the bits. Checked the same way as point 29. Not tried in the game.

31. **Only in the dark, with a switch of its own** (Hiveko, 28 December: "it is strange to glow during the day. So
    things should glow only when it is dark (in caves, at night, inside badly lit rooms)"; "write the darkness
    rule"). Setting `bloom_dark_only`, on by default. Sodium's terrain vertex shader already reads the game's light
    map once per vertex; for marked faces the patch reads it a second time, with the vertex's sky light and no block
    light, which is how bright the spot is without any lamp. The fragment shader fades the mark by that value:
    full up to 0.60, none from 0.92. Worked out from the game's light map shader for the packs' brightness setting
    (75%): open night about 0.56, a daylit room with sky light 10 about 0.69, sky light 12 about 0.83, open daylight
    1. The value follows the time of day, rain and the dimension because the game redraws the light map; the
    brightness setting moves it, and night vision makes everything count as bright. No world lookup, no mesh data,
    nothing on the CPU. The switch is a pipeline variant (define `PT_BLOOM_DARK`, own suffix), so flipping it compiles
    the other terrain variants at first use. Lava follows the rule too. The sun and the moon do not.
32. **The sun's halo is larger** (Hiveko: "sun and moon are good as they are, maybe sun's glow aura can be bigger").
    The sun gets its own variant of the sun and moon pipeline (define `PT_SUN`) with a weight of 1.25 in place of
    0.5; the moon is unchanged. The resolve levels a strong glow off, so the larger weight shows mostly as reach.
    Checked for 31 and 32: 26.4 and 26.3 compile; the patched terrain shaders (with and without the new define, fog,
    discard) and the sky shader (with and without `PT_SUN`) pass glslangValidator on both versions; the Hungarian
    and English texts pass check_terms. Not tried in the game.

33. **Light sources as items glow: in the hand, dropped, in an item frame** (Hiveko, 28 December: "implement the
    held item glow", after the plan for first person, third person and dropped items). Setting `bloom_items`, on by
    default. Read in the 26.3 and 26.4.1 clients: every item of the world is drawn through
    `ItemFeatureRenderer.prepareMainSubmit`, which asks each face for its draw type
    (`BakedQuad.MaterialInfo.itemRenderType()`) and knows the display context; the hand is drawn at the end of
    `GameRenderer.renderLevel` (`render3dHud`), before the bloom pass. A wrap on that call sends a face whose
    texture is listed to a copy of the game's cut-out item draw type (`RenderType.create`, reached through an
    invoker) whose pipeline is the game's with defines; `core/item` gets the marking code behind those defines, the
    same way Sodium's terrain shader does. The game's own shader source is unchanged for every other pipeline.
    - Lists (`BloomItemGlow`): the four torches (block textures, torch rule 0.78 to 0.95), the six lantern item
      textures, glowstone, sea lantern, shroomlight, the froglights, end rod (0.18 to 0.60), magma and jack
      o'lantern at half. Not: candles, sea pickles, glow lichen, amethyst, campfires, furnaces.
    - The weight undoes the light on the item (at most eight times), so a torch in a dark hand glows by its own
      colour. First person is at half strength. "Only in the dark" applies, from the item's own light coordinates.
    - Only while `renderLevel` runs (world and hand) and never for the GUI context: the inventory, the hotbar and
      the player preview are drawn into 8-bit pictures, where a negative alpha would read as transparent.
    - A pipeline that cannot be compiled: `PreparedRenderType.draw` falls back to the game's pipeline for that draw
      and the item glow stays off until the shaders are loaded again.
    - Known limit: the bloom takes distance from the world's depth, and the hand has a depth picture of its own
      while the bloom marks. A held torch in front of terrain farther than about 60 blocks is treated as a far
      light (a dot, or nothing with the far lights off). In front of nearer terrain or the sky it glows normally.
    - Checked: 26.4 and 26.3 compile; the patched `core/item` of both game versions passes glslangValidator with
      and without the defines; texts pass check_terms. Not tried in the game.

34. **Glowing particles, step 1 and step 2A of the plan** (Hiveko, 28 December: "the particle code with step 1 and
    step 2A"; plan in the project doc `bloom-particle-glow-investigation-28-dec-13h02`). No switch of its own.
    - **Step 1, solid particles** (the game's OPAQUE layer, no blending): flames of every kind, lava sparks, glow
      particles and portal particles. They are tagged once, in their constructor, with an alpha of 254.5/255 in
      place of 1 (`BloomParticleTagMixin`; only while the bloom slider is above 0). The game's shader draws that the
      same. A variant of the solid particle pipeline switches on code in `core/particle` that writes the mark for
      tagged pixels (`abs(vertexColor.a * 255 - 254) < 0.5`). Not in: dripping lava, enchanting glyphs, trial
      spawner and trail particles.
    - **Step 2A, see-through particles**: fireflies, end rod particles and firework sparks move to a layer of this
      mod while the bloom marks (`getLayer` of `FireflyParticle` and `SimpleAnimatedParticle`, kind by class name).
      Its pipeline is the game's see-through one with blend ONE, ONE for colour and alpha: the light is added to the
      picture and the mark is added to the picture's alpha, written as "mark minus 1" because an opaque picture
      holds 1 there. A pixel too faint to glow adds 0, so a mark behind it survives. The look changes slightly:
      these particles are added to the picture, not laid over it.
    - **Where the pipeline is swapped in**: 26.4.1 `RenderPipelines.particle` (solid variant, no transparency
      stage) and the glow layer's own provider; 26.3 the record accessor `SingleQuadParticle.Layer.pipeline()`.
      Both are what the game's draw and AsyncParticles ask at every draw (AsyncParticles 26.4.5.1-alpha.2 and
      26.3.5.1-alpha.1, read earlier today; its GPU copy keeps shaders, defines and blend). No AsyncParticles class
      is touched. With Improved Transparency the layer and the solid variant give the game's pipelines.
    - **Guard**: each variant is compiled once, guarded, before it is first handed out (26.4.1 against the game's
      plain colour and depth layout); if that fails, particles keep the game's pipelines until the shaders are
      loaded again. Handed out only on the render thread.
    - "Only in the dark" applies, from the particle's own light coordinates. Particles the game draws at full
      brightness (end rod, firework sparks) carry sky light 15, so they count as "in daylight" by day even in a cave.
    - Known limit, as in the plan: see-through particles write no depth, so the bloom takes their distance from
      what is behind them; in front of terrain farther than about 60 blocks they are treated as far lights.
    - Checked: all six versions compile; the hook checker finds every new target in the 26.3, 26.4 and 26.4.1
      clients; the patched `core/particle` passes glslangValidator on both versions with every define set. Not
      tried in the game, with or without AsyncParticles.

35. **Amethyst at a quarter** (Hiveko, 28 December, with the twelfth build: "can the amethysts glow even less?").
    The 0x08 strength step, which only the amethyst cluster and buds use, is a quarter where it was half.

36. **Two more switches** (Hiveko, 28 December: "make a switch for particle glow and also for continuity emissive
    glow as i asked before"). Both on by default, so nothing changes until one is switched off.
    - `bloom_particles`: off, particles keep the game's pipelines and layers, and new particles are not tagged.
    - `bloom_pack_textures`: the glow textures of resource packs (Continuity's emissive overlays, such as glowing
      ores). Off: an emissive face is marked only on a block that gives light itself, or with one of the game's own
      emissive textures (`block/firefly_bush_emissive`, `block/open_eyeblossom_emissive`; the only models with
      `light_emission` in the 26.3 and 26.4.1 clients are `cross_emissive` and its potted form). Why not simply
      "never": Sodium calls both kinds emissive (`MutableQuadViewImpl.fromBakedQuad` sets it for light emission 15,
      Continuity sets it on its overlay), and a pack's overlay on a lantern is drawn over the lantern's own marked
      face, so leaving it unmarked would cut a hole into the built-in glow. The choice is made while chunk meshes
      are built, so the world is drawn again when the switch changes.
    - Checked: all six versions compile, the hook checker reports nothing new, texts pass check_terms (the
      Hungarian uses the game's word, "forráscsomag"). Not tried in the game.

37. **Fixes after Codex's review of points 29 to 35** (review 20261228T125508Z…6987bb76; Hiveko, 28 December: "yes
    and ask codex to check"). Both High findings were checked against the game files first and are right.
    - **High 1, the glow layer was never chosen.** The game sorts particles into layers in `GameRenderer.extract`,
      before `GameRenderer.render`, and the bloom's frame flag is cleared at the end of each frame and set at render
      HEAD. `getLayer` now goes by the particle's kind and by whether the last drawn frame was marked
      (`BloomParticles.expected()`, a volatile written once per frame on the render thread in the `renderLevel`
      wrap), never by this frame's flag. Whether the marking pipeline is used is still decided at the draw
      (`BloomParticles.on()`); a particle sorted into the glow layer in a frame that is not marked is drawn with the
      game's pipeline. Tags of new solid particles go by the same value, so none is set while the bloom is suppressed.
    - **High 2, 26.3: the glow layer equalled the game's.** `Layer` is a record and `QuadParticleRenderState` keeps
      layers in a `HashMap`. The glow layer's pipeline component is now an object of its own, a plain copy of the
      see-through pipeline under another name, used only as a key: `Layer.pipeline()` answers the marking variant
      or the game's pipeline for it and never hands the key out. `RenderPipeline` has no `equals` on 26.3.
    - **Medium 4, the guard.** The shader hooks record whether the bloom's code could be added to both stages
      (`patched`); without both, nothing is selected, for particles and for items, so an unpatched shader is never
      drawn with the additive blend. The failure state and the cached variants are reset by a real reload
      (`BloomPass.reloaded`), no longer by a shader source read. The game's own particle draw has a guard like the
      items' (`BloomParticleDrawMixin`, `drawLayers`, optional); the one-time compile stays as a test of the shader.
      AsyncParticles' GPU copy is drawn by its own call and is not guarded.
    - **Smaller points.** The "world is drawn" flag is a wrap around `renderLevel` that puts the old value back in
      `finally`. The item rule reuses the texel the game's shader has read (one texture read, not two).
    - **Not changed.** Medium 3: the see-through particles are still added to the picture also where "only in the
      dark" gives them no glow, and the mark still assumes an alpha of 1 behind them. Medium 5 is Codex's own
      integration point. The discard edge of a tagged texel at alpha 0.1 is left.
    - Checked: all six versions compile; the hook checker reports nothing new on 26.3, 26.4 and 26.4.1; the terrain,
      item and particle shaders pass glslangValidator on both versions (24, 12 and 20 cases), with a broken copy
      reported. AsyncParticles (the packs' two files, hashes checked): its mixins on `QuadParticleFeatureRenderer`
      contain no redirect or overwrite and do not name `getCompiledPipeline`. Not tried in the game.

38. **The item glow, reworked: by item, marked in a draw of its own** (Codex's second review found that a resource
    pack with its own item shader switches the item glow of point 33 off; Hiveko, 28 December: "so there is no simple
    way for torches?", then "yes and send it to codex for review"). Point 33's way (a copy of the cut-out item draw
    type with code added to the game's item fragment shader, chosen by texture name) is replaced.
    - **Why.** Read in the pack files: Weskerson's Torches (in the Vanilla+ profiles) brings its own `core/item`
      without the lines the code attached to, so no item glowed with it. Torches Reimagined v1.10 uses location 7,
      the slot "only in the dark" used. Both give flame texels an alpha of 252 as a signal to their shader, which
      makes those faces see-through for the game, and the old way only handled the cut-out sheet. Better Torches
      (Unbound profiles) has no shader, but other texture names.
    - **Which items: by the item.** `ItemModelResolver.appendItemLayers` is the one place the game fills an item's
      drawing data from the stack; a wrap sets the item's rule for the time it runs (thread local, nesting safe).
      `LayerRenderState.setQuads` remembers the model's two face lists (solid, see-through) under that rule, by the
      list objects themselves, which `SubmitNodeCollection.submitItem` hands on unchanged to the item draw. Rules by
      item id: the four torches (0.78 to 0.95), the ten lanterns, glowstone, sea lantern, shroomlight, the three
      froglights, end rod (0.18 to 0.60), magma block and jack o'lantern at half. A resource pack's torch model
      counts like the game's.
    - **How: a second draw that writes only the mark.** At the end of `ItemFeatureRenderer.prepareMainSubmit` the
      faces of a listed item are put a second time, into a mark draw type. Its pipeline is made from the cut-out
      item pipeline: the same vertex stage (the game's `core/item` or a pack's), vertex format and bindings, so the
      faces land where the item's own draw put them; its own fragment stage `core/bloom_item_mark`, a colour mask
      that lets only the alpha through, no blending, the original's depth test without depth write. The fragment
      shader reads the fog distances and the texture coordinate at the game's locations 0, 1 and 5, applies the
      texel rule on the texture itself, moves its depth a few precision steps towards the camera
      (`gl_FragDepth`, direction from the pipeline's compare op) and writes the mark. The item's own draw is not
      touched, whatever shader and blending it uses. The weight no longer undoes the light on the item, because a
      pack may already draw the flame at full brightness.
    - **Order.** Read in both clients: `RenderTypeFeatureRenderer$Group` runs its draws in the order they were
      created, and reuses an earlier draw only if the group may reorder and the draw type's
      `canConsolidateConsecutiveGeometry` is true. For the mark draw types that method answers false (one field on
      `RenderType`), so asking for the builder once per item draw and atlas adds one draw behind all that exist,
      the item's own included.
    - **"Only in the dark".** The only code still added to the item shader: one value in the vertex stage, behind
      the mark pipeline's defines, now at location 12. If a pack's vertex stage lacks the two anchor lines, items do
      not glow while that switch is on.
    - **Failure.** `PreparedRenderType.draw` is wrapped: a mark draw that throws is left out (the item is already
      drawn) and the item glow stays off until the resources are loaded again.
    - Still only while `renderLevel` runs and never for the GUI context. First person at half strength.
    - Checked: all six versions compile; every new hook point exists once in the 26.3, 26.4 and 26.4.1 clients and
      the hook checker reports nothing new; the mark shader compiles and links (glslangValidator -l, which reports a
      deliberately wrong location or type) with the patched item vertex shader of both game versions and with the
      26.3-overlay vertex shaders of Weskerson's Torches and Torches Reimagined v1.10, with "only in the dark" on
      and off; both packs' vertex shaders set `gl_Position` the game's way. Not tried in the game.

Still to do before a release: the texts (plain wording, all 17 languages), the button in the four versions without
bloom, one copy of the FXAA shader, README and changelog, and new checksums in Modpack Patches for the classes this
changes (`Tweaks`, `FxaaPostEffect`), which need the built file.

39. **The explosion glows** (Hiveko, 28 December: "can you add these? (animation to the pack, tnt ldl call, and
    bloom effect for the particles)"; before that: "The explosion should be as bright as possible", and the glow
    has to work with and without the pack's pictures).
    - `BloomExplosionMixin` on `HugeExplosionParticle`, only for that exact class: the Warden's sonic boom is a
      subclass and is left alone. Tagged like the other solid particles (alpha 254.5/255) when it is made, if
      `BloomParticles.tagging()`.
    - The tag is taken off at the end of `tick` once `age * 15 >= lifetime * 8`, which is where the game would
      show picture 8 of 16. The first half glows, the second does not. With Fire Rekindled's pictures (in the
      packs' Vanilla Tweaks from its next build) the first half is the fireball and the second the smoke; with the
      game's own white puffs the cloud would otherwise glow to the end.
    - While tagged the puff has full colour: the game's random grey tint (40 to 100%) is remembered and put back
      with the tag's removal. Without the bloom nothing changes.
    - While tagged `getLightCoords` returns full block light with the sky light of the puff's place, read the way
      `Particle.getLightCoords` reads it. The game returns 15 and 15 for an explosion, which "only in the dark"
      read as daylight even in a cave. Full block light is the top of the light map, so the puff is drawn the same.
    - No shader change: the solid particle mark of point 34 does the rest. Read in AsyncParticles 26.4.5.1-alpha.2:
      its GPU path packs the colour by cutting off, so 254.5 stays 254, and every kind named here takes that path.
    - Not tried in the game. Open: on the surface by day the explosion does not glow while "only in the dark" is
      on, like every other light.

40. **The explosion lights up its surroundings, through LambDynamicLights** (same request; Hiveko's plan: "start
    with max 15, keeps it there until explosion particles spawn, but then gradually fades back after the last
    spawn", with on and off only as the cheaper fallback). Not a part of the bloom: it works with LambDynamicLights
    alone, on 26.3 and 26.4 for now.
    - Read in LambDynamicLights 4.14.1+26.4 and 4.13.1+26.3 (the packs' files, the same interface in both): a mod
      names a class under the entry point `lambdynlights:initializer`, gets a `DynamicLightBehaviorManager` and
      adds `DynamicLightBehavior` objects. The light at a block is the level minus the distance times 15/7.75, so
      a light of 15 reaches 7.75 blocks. Each time `hasChanged` answers true, the chunk sections around the
      light's box are drawn again (for a point: its own section and the neighbours within 8 blocks, up to 8).
      Lights far from the camera are looked at less often.
    - `light/ExplosionLights` (the entry point), `ExplosionLight` (one light), `ExplosionLightHook` (names nothing
      of LambDynamicLights, so the game hooks can call it without that mod). The entry point is only written into
      fabric.mod.json for the versions that have the class (`more_entrypoints` in the build).
    - Where: `ClientPacketListener.handleExplosion`, at its end, for explosions whose particle is the explosion
      emitter (TNT, creepers, beds, end crystals). Single-puff explosions and wind charges get no light.
    - When: the game's emitter spawns 6 puffs a tick for 8 ticks. The light is 15 for those 8 ticks, then 12, 9,
      6, 3 and gone at tick 13: six changes. With `explosion_light_fade` off it stays 15 until tick 13: two.
    - Chains: an explosion within 6 blocks of a light that is on starts that light over. At most 16 lights.
    - The lights count the ticks of `ClientLevel.tick`; a new world or the switch going off removes them.
    - Switches `explosion_light` and `explosion_light_fade` (on at first; en and hu texts). They show "needs
      LambDynamicLights" without it and "not available in this Minecraft version" outside 26.3 and 26.4.
    - Build: LambDynamicLights keeps its interface in a jar inside its jar; `lambDynLightsApi` in build.gradle
      takes that inner jar out of the Modrinth file to compile against. Nothing of it is bundled.
    - All six versions compile. Not tried in the game; the cost of the six changes is not measured.

41. **Fixes after Codex's reviews 53469fcb and d841ae7c** (Hiveko, 28 December: "fix what codex asked for before,
    and send a new review request to codex"). Each finding was first checked against the code and the jars.
    - *High, a failed mark draw left the render pass unbalanced.* Checked in the three clients:
      `PreparedRenderType.draw` opens a debug group before it looks up the compiled pipeline and closes it only at
      its end. `BloomItemDrawMixin` no longer catches anything around the draw. Before the draw starts it asks
      `BloomItemPipeline.ready`, which looks up the same key with the lookup that answers null (on 26.4 with
      `pass.activeSubpass()`); null or an error there marks the item glow as failed and the mark draw is left
      out. Errors inside a draw that did start are not caught.
    - *Medium, the face list did not identify a submitted item.* Checked in More Culling 1.10.0-beta.1: it wraps
      the read of `quads` in `LayerRenderState.submit`, and `CullingUtils.cullItemQuads` builds new lists. The
      list map is gone. The rule now goes: item stack (`appendItemLayers`, as before) to each layer handed out
      during it (`ItemStackRenderState.newLayer`, a field on the layer, set anew at every hand-out) to a scope
      around `LayerRenderState.submit` to the `ItemFeatureRenderer.Submit` made inside that scope. The entry is a
      record, so nothing is added to it: its rule is kept in an identity map that is filled only for listed items
      while the world is drawn and emptied when that ends. An item that borrows a listed item's model gets no
      mark; two listed items that share a model keep their own rules; culled copies of the faces are marked.
      Not handled: layers that go through the Fabric renderer API's extended item submit.
    - *Depth (answer 2).* The mark fragment no longer writes a depth: the nudge's floor was hundreds of depth
      steps far away. The mark is drawn at the depth the same vertex stage gives.
    - *Low, particle variants across reloads.* `BloomParticlePipeline` keeps its variants; `reloaded()` only
      empties the set of variants that passed the compile test, so each is tested again after a reload.
    - *Low, shader gate.* New `BloomShaderGate`: the result of each of the three patches is kept with the
      `ShaderManager.Configs` it was read from (identity map; the hook is that class's `getShader`). A missing
      source counts as not patched. Only the set the game has taken into use counts: `BloomShaderActiveMixin` on
      the constructor of `ShaderManager$PostChainCache`, which in all three clients is made only at start (empty
      set) and in `ShaderManager.apply`, next to the new `PipelineCache`. A reload that fails does not get there,
      so the old set's results stay. Entries of other sets are dropped at that moment.
    - Checks: 26.3 and 26.4 compile; hook check on 26.3, 26.4 and 26.4.1 shows only the known cbbg and Voxy
      targets; the mark shader compiles with the game's includes of both clients, with and without the dark
      define, and a broken copy fails. Nothing was run in the game.

42. **Fixes after Codex's review 65331b85** (of points 39 to 41; Hiveko, 28 December). Both Medium findings were
    checked against the bytecode read earlier the same day.
    - *Medium 1, a rejected shader set could become the active one.* `ShaderManager.apply` makes the
      `PostChainCache` first and checks the required pipelines after it. The gate now has two steps: the
      constructor hook only remembers the set as the candidate (`BloomShaderGate.candidate`), and a new hook at
      the normal return of `apply` (`BloomShaderInstalledMixin`) takes it into use (`installed`). The answers are
      published as one volatile value, read through `BloomShaderGate.itemVertex()` and `particles()`; the
      separate flags in `BloomItemGlow` and `BloomParticles` are gone. Sets are held weakly, so the leftovers of a
      failed reload are not kept alive. The gate's logic was run on its own through a failed and a good reload.
    - *Medium 2, a far explosion light could miss its only update.* LambDynamicLights asks `shouldTick` before it
      looks at its list of new lights and then clears that list. `ExplosionLight.seen` now starts at -1, so the
      first time the light is asked whether it changed, it says yes. For a near light this can mean one more
      update right after the forced first one.
    - *Lower, world change.* The packet hook passes the client's level; `ExplosionLights` removes the lights of
      the world before on the first explosion or tick of another world, whichever comes first.
    - *Lower, the light's box.* One block (the centre's), so at most two chunk sections per axis.
    - *Lower, comments.* The older reload comment in both `BloomParticlePipeline` files is removed, the
      eligibility comment in both `BloomItemPipeline` files is back above its method, and `BloomParticles` names
      the explosion's tick hook as the one thing that runs on AsyncParticles' threads.
    - *Build.* The step that takes LambDynamicLights' inner API jar fails unless exactly one inner jar matches,
      and writes into a folder per Minecraft version.
    - Not changed: the explosion's light value while it glows (full block light with the local sky light).
      Codex notes this is not guaranteed to look the same as the game's full brightness, and that the full
      colour also applies in daylight; both are for a look in the game.
    - Checks: 26.3 and 26.4 compile, 26.2 compiles with the changed build script; hook check on 26.3, 26.4 and
      26.4.1 shows only the known cbbg and Voxy targets. Nothing was run in the game.

43. **Glow lichen at the weakest step** (Hiveko, 28 December, first pack test with the bloom at 50: "glow lichen is
    ugly with bloom. can it be minimal (smallest possible) or just swithc it off"). It moves from one and a half
    times (point 29) to a quarter, the weakest of the four steps the mark has, so a sixth of what it was. It stays
    in the own-colour group. Taking it off the list is one line in `pt$ownColourSprites` if a quarter is still too
    much. Checks: 26.3 and 26.4 compile. Not built, nothing was run in the game.

44. **The glow pulses while the camera moves: a test switch for the blur chain** (Hiveko, 28 December, first pack
    test on the PC: "the bloom is not even when i move, but 'shaking'"; then "yes and build a test release").
    Measured in one of his clips, read in the shaders, modelled on one axis, and reviewed as a plan by Codex
    (request and review 0e0983d1; project note `claude/bloom-shaking-glow-video-check-28-dec-21h05.md`).
    - *Cause, likely:* the three halving passes read four taps at +-2.25 input texels, which weigh an axis
      3,1,0,0,1,3 (of 8). The two texels under each output texel are not read, so a light's glow leans to one side
      or the other with its position on that level's grid (8, 16, 32 screen pixels).
    - *Test setting* `bloom_filter_test`, a line added to the settings file by hand; not on the settings screen, so
      it has no texts. 0: the chain as it was. 1: halving passes with sixteen taps (offsets +-15/14 and +-17/6,
      weights 7/32 and 9/32 per axis: 3,6,4,3,3,4,6,3 of 32; Codex's variant, same width as before, no gap, no lean).
      2: also the wide level read with four half-texel taps in the combine. 3, the value when the line is missing:
      also the first blur with nine taps (an axis weighs 0.225, 0.175, 0.2, 0.175, 0.225). 9: the left half of the
      screen as 0 and the right half as 3.
    - *How:* the value travels in `BloomMore.y` of the bloom's value block, which the four blur passes now have
      too (both `bloom_fxaa.json` files). Still seven passes with the same reads and writes, no new picture.
      `bloom_cleanup.json` is not touched.
    - *Not done, on Codex's advice:* bringing the coarse levels up one step at a time (two more pictures and
      passes). In the model it only pays above a slider value of about 50.
    - *The model* (pulsing of the glow beside a light 30 px wide, slider 25 / 50 / 100): 14.8 / 10.1 / 8.7 % as it
      was, 8.9 / 6.0 / 5.3 % with 1, 3.6 / 3.9 / 4.6 % with 3. One axis, not the game.
    - *To judge by eye:* 3 fills in the middle of the near glow, which changes how very small lights look.
    - Checks: both shaders compile with glslangValidator for OpenGL and for Vulkan, and a broken copy fails; 26.3,
      26.4 and 26.2 compile; both pass lists still parse and keep their seven passes. Nothing was run in the game,
      and the cost of the extra reads is not measured.

45. **Three more steps for a steadier glow, as test values 4, 5 and 6; a line in the split view** (Hiveko, 28
    December: "add the lijne next time, but work out how to improve seadyness", then "yes" to writing the three steps
    with a new test build). From the one-axis model of the chain; the clips of the evening could not measure the
    glow's steadiness (walking slides the background's texture under the measuring points; project note
    `claude/bloom-shaking-glow-video-check-28-dec-21h05.md`).
    - *4, curve read:* `bloom_combine.fsh` reads the 1/8, 1/16 and 1/32 levels with a cubic B-spline (four bilinear
      taps a level, as many as the half-texel read it replaces). No new pass.
    - *5, bell-shaped first blur:* `bloom_blur.fsh`, an axis weighs 1, 8, 28, 56, 70, 56, 28, 8, 1 (of 256), five
      bilinear taps an axis (25 reads where 3 had 9). Same width; the middle of a tiny light's glow is about 17 %
      brighter in the model. To judge by eye.
    - *6, wider collecting step and curve read at full size:* `bloom_extract.fsh` reads 8 x 8 pixels per quarter
      texel with tent weights (four times that pass's reads), and the final pass reads the quarter-size glow with the
      same curve (four reads a screen pixel where there was one). 6 is used when the line is missing.
    - *Split view:* `bloom_filter_test=a,b` shows chain a left and chain b right, with a thin line between them; 9
      is short for 0,6. The value block carries the two chains in `BloomMore.y` and `.z` and the line in `.w`.
    - *The model* (pulsing summed over the whole glow, light 8 px / 40 px wide; slider 25, 50, 100): chain 3
      6.5/3.5, 5.4/3.5, 4.8/4.5 %; chain 4 6.6/3.5, 4.4/1.8, 3.0/1.2 %; chain 5 3.2/3.2, 2.7/1.8, 2.4/1.2 %; chain 6
      0.6/0.3, 1.2/0.5, 1.8/0.8 %. One axis, not the game.
    - Checks: all six post shaders compile with glslangValidator for OpenGL and Vulkan and a broken copy fails; the
      curve read as written equals the B-spline's weights to 2e-15 on one axis; the collecting weights count every
      pixel once; the setting's reader tried on eleven inputs; 26.2, 26.3 and 26.4 compile. Nothing was run in the
      game. The cost of 5 and 6 is not measured.

46. **In the End the glow went out during the sky flashes** (Hiveko, 28 December, clip 23:21 in the End of a
    survival world with the second test build: "there is a strange bug ... sometimes bloom does not work").
    - *Cause, read in the game's files (26.4.1):* the End has sky light (`has_skylight: true`) with a sky light
      factor of 0, and `LightmapRenderStateExtractor` adds the flash's intensity to that factor (flashes: one per 600
      ticks, 100 to 380 ticks long, `EndFlashState`). "Only in the dark" reads the light map at a face's sky light and
      no block light, so during a flash it reads purple daylight and fades the mark of every face under the open sky. From the
      light map's formula: at a brightness setting of 50 % the mark starts to fade at a flash intensity of 0.15 and
      is gone at 0.74 (about half of a flash); at 100 % it is gone from 0.28 on (about four fifths of a flash).
    - *In the clip:* the item in the hand turns purple from 0 to 2.5 s and from about 15 s on (the flash's light),
      and those are the stretches where the tree does not glow. One more stretch without glow, at 10 s, is the
      distance: the camera is 96 blocks from the tree there, past the 56 to 72 blocks where the wide glow ends.
    - *Fix:* a world with End flashes (`ClientLevel.endFlashState() != null`, the same in 26.3, 26.4 and 26.4.1)
      always counts as dark: `BloomDark.test()` replaces the plain switch where the terrain, particle and item
      variants are picked, so the variants without the test are used there. No shader changed. At a high brightness
      setting the End's glow was a little weaker before even without a flash (its ambient light alone read 0.73 at
      full brightness); it is full now.
    - *Not changed:* a thunderstorm's lightning lifts the same factor for a few ticks in the Overworld.
    - Checks: 26.3 and 26.4 compile. Not run in the game. The variants without the test are compiled the first time
      the End is entered if "only in the dark" was on until then (they are not part of that preload).

47. **Glow lichen is off the list** (Hiveko, 28 December 22:03: "no bloom on glow lichen", which I read as a report
    and not as the instruction it was; 29 December: "but i told yopu to switch off glow lichen completely?").
    `block/glow_lichen` is out of the own-colour group and out of the quarter-strength group, so its faces are not
    tagged at all. At a quarter it still showed in dark caves: the own-colour rule gives it a quarter of its own
    full-bright colour whatever light falls on it. No resource pack of the 26.4 pack has a glow texture for it
    (Glowing Blocks 0.2.1 read again on 29 December: 129 glow textures, none for lichen), so nothing else marks it.
    Checks: 26.3 and 26.4 compile. Not run in the game.

48. **A pack's glow texture and "only in the dark": the real sky light of the place** (Hiveko, 29 December, four
    screenshots of glow berries in a lush cave: "There is a big difference in the caves between noon and midnight.
    Can we fix this?"; with the pack's glow texture the berries glowed strongly at midnight and not at all at noon,
    the vanilla ones about the same at both).
    - *Cause, read in both Sodium builds:* `AbstractBlockRenderContext.shadeQuad` works out a quad's light and then,
      for an emissive quad, sets every corner to 15728880, full block and full sky light. "Only in the dark" read the
      light map at that sky light, so such a face read like the open sky wherever it was: daylight at noon, also deep
      in a cave. And the emissive face lies over the block's own face and covers its mark, so at noon the pack's
      berries glowed less than vanilla ones.
    - *Fix:* the light Sodium worked out is still in `quadLightData` when the quad is written (`processQuad` calls
      `shadeQuad`, then `bufferQuad`). `BloomQuadMixin` now extends `AbstractBlockRenderContext` for that inherited
      field and writes the brightest corner's sky light with the mark of an emissive quad, in bits 3 and 4, as four
      steps (0 to 2, 3 to 7, 8 to 12, 13 to 15). The vertex shader reads the light map at 0, 5, 10 or 15 for marks
      128 and 224 in place of the vertex's own sky light; the fragment shader no longer takes those two bits as a
      strength for these marks. List textures and lava are unchanged.
    - *Not changed:* how strongly a pack's glow texture glows against the built-in rule for the same block (a
      pack's texture marks every one of its pixels at full weight; the built-in rule for glow berries only the
      brightest).
    - Checks: Sodium's `block_layer_opaque` vertex and fragment shaders of 0.9.3-beta.1 and 0.9.4, patched by
      `BloomShaderSource` and compiled with glslangValidator with no define, PT_BLOOM, PT_BLOOM_DARK and USE_FOG in
      combination, and a broken copy fails; 26.3 and 26.4 compile. Not run in the game.

49. **Glowing parts of creatures** (Hiveko, 29 December: "some emissive textures on entities would be nice, like
    spider eyes, or the ones added by fresh animations emissive"; "For 3 do you need a hook? There should be an
    api."; "Ok write this"). Plan and what was read for it: project note
    `claude/bloom-creature-glow-plan-29-dec-00h45.md`.
    - *Which parts.* The game's own: a model handed on with the draw type `eyes` or `entity_translucent_emissive`
      (the names are the same on 26.3 and 26.4.1); that draw type's texture is the glow texture. A pack's: for every
      other model with a draw type named `entity_...` or `armor_...`, Entity Texture Features is asked through
      `ETFApi.getCurrentETFEmissiveTextureOfEntityOrNull(Entity, Identifier)` (the same in 7.2.11 for 26.3 and for
      26.4, `ETFApiVersion` 12). Looked up by name through a method handle, so nothing of that mod is compiled
      against or hooked; if the lookup or a call fails, only that part stays off.
    - *One hook where models are buffered.* `ModelFeatureRenderer.prepareModel` (same shape on both versions): after
      the game has put a model into its buffers, a model with a glow texture is put once more into a mark draw type
      for that texture (`BloomCreatureFeatureMixin`; the pose and the model's posing are still the entry's). Entries
      with a sheet mapping or a breaking overlay get none. The mark draw type is never merged into an earlier draw,
      like the item's.
    - *The mark draw* (`BloomCreaturePipeline`, one per version as for items; `core/bloom_creature_mark.fsh`): from
      the pipeline of `RenderTypes.entityCutout`, so the game's creature vertex stage; own fragment stage; only alpha
      written; no blending; depth test without depth write; no culling. Weight: the texel's alpha times
      smoothstep(0.10, 0.45) of its brightest channel, times the fog's share.
    - *"Only in the dark".* The mark draw is given the creature's sky light and no block light
      (`EntityRenderState.lightCoords`), so the vertex stage's own light map read (`lightMapColor`, location 4) is
      the value the terrain's test uses. No shader of the game is patched for it.
    - *Which creature.* The interface wants the creature; models are drawn from a state. The state notes the
      creature's id where the game fills it (`EntityRenderer.createRenderState(T, float)`, a field added to
      `EntityRenderState`), and the creature is looked up in the world by that id when a model is buffered.
    - *Draw type textures.* Three small accessors: `RenderType.name` and `.state`, `RenderSetup.textures`,
      `RenderSetup$TextureBinding.location`.
    - *Switch.* `bloom_creatures`, on unless the settings file says false. No button and no texts yet; they come
      with all 17 languages when the feature has been tried in the game.
    - *Guards.* The three new hooks are optional (`require = 0`). A mark pipeline that did not compile is found
      before its draw (the item's guard in `BloomItemDrawMixin`, extended); an error while buffering switches the
      creature glow off until the resources are loaded again.
    - *Open, not checked:* whether the texture of a model's draw type is still the game's own when Entity Texture
      Features has swapped in a variant, and what its interface answers then; Entity Model Features' models; armor;
      the order of the mark draw against that mod's own emissive draw; strength; cost with many creatures (one more
      model per glowing part, and one question to the other mod per creature model per frame); the first use
      compiles the pipeline (no preload). Breeze eyes and creatures that are simply bright are not covered.
    - Checks: the mark shader compiles with glslangValidator against the game's shader includes of 26.3 and 26.4.1,
      with and without the defines, and its four inputs match the creature vertex stage's outputs by location and
      type; a broken copy fails. 26.2, 26.3 and 26.4 compile. Hook check on the compiled classes: 60 mixins on
      26.3, 55 on 26.4 and 26.4.1, only the known cbbg and Voxy targets missing. Not built, not run in the game.

50. **Fixes after Codex's review 60834d56** (of points 44 to 49; Hiveko, 29 December 06:13: "Yes and send it to
    codex", to fixing its findings 1 to 5 without a build). Each finding was first confirmed in the code and in the
    jars (javap: 26.3 and 26.4.1 clients, Entity Texture Features 7.2.11 for both, Sodium 0.9.4).
    - *High 1, a pack's glow texture where the other mod draws none.* Entity Texture Features' own emissive draw
      asks `ETFConfig.canDoEmissiveTextures()` first; its texture question does not. The same rule is now asked
      before the question, through the same public class: `ETFApi.getETFConfigObject()`, its public fields
      `enableEmissiveTextures` and `entityEmissiveOverrides`, and for the per-creature list the state that mod keeps
      on the game's drawing state (`ETFApi.stateOfEntityOrEntityState(Object)`, `entityKey()`). The list decides
      where it has the creature's key, otherwise the general switch, as in that mod's method. All handles are looked
      up together; if one is missing, packs' textures do not glow at all. The game's own eyes do not depend on it.
      `bloom_pack_textures` still covers block faces only; whether it should also cover creatures is Hiveko's call.
    - *High 2, a fading layer kept a full mark.* The mark draw is handed `submit.tintedColor()` (it was white), and
      the mark shader multiplies by that colour's alpha. It reads location 2 of the creature vertex stage, which is
      `vertexPerFaceColorBack` in this pipeline (per-face lighting; `vertexColor` without it): the lighting changes
      red, green and blue only (`minecraft_mix_light_separate` in `light.glsl`, the same file in both versions). A
      model handed on with alpha 0 gets no mark draw.
    - *High 2, the layer's own limits.* The mark pipeline is now made per set of rules read from the glowing layer's
      own pipeline: back-face culling (`isCull()`) and the texture alpha below which nothing is drawn (its
      `ALPHA_CUTOUT` define, passed on as `PT_SOURCE_CUTOUT`). Read, not written down per version, because they
      differ: the eyes pipeline culls and has no limit on 26.3 but a limit of 0.1 on 26.4 and 26.4.1; the other
      emissive layer does not cull and has 0.1 on all three. A pack's texture takes what Entity Texture Features
      draws with in the packs' setting (the game's translucent creature draw: no culling, 0.1). A limit that is not
      a number between 0 and 1, or a layer without a pipeline, gets no mark.
    - *Medium 3, a model that fails half-way.* The second drawing no longer touches the game's pose stack or
      buffer. The model is drawn with a pose stack of this mod, set from the entry's own pose, into a list
      (`BloomCreatureMarkBuffer`); only a model that came through whole is copied into the mark draw's buffer, as
      complete vertices, and that buffer is asked for only then. The hook's shadow of the game's pose stack is
      gone, so the optional hook is all this class needs from the game. A side effect, not checked: the other
      mod's hook inside `ModelPart.render` now meets a consumer of this mod there, not a buffer of the game.
    - *Medium 4, the collecting step at the border.* `bloom_extract.fsh` (chain 6) divides by the weights that were
      inside the picture; that is 1024 everywhere but at the border. An even glow keeps its brightness up to the
      edge; a single light near the edge counts a little more than once there.
    - *Low 5.* `BloomPass.checkPasses` checks the size of the settings block on all seven passes.
    - Not changed, from the same reply: an emissive overlay on a block that gives light itself may still read as
      daylight (Sodium's flat light path, to be tried on magma); a pack that makes glow lichen's own quads emissive
      still gets a mark; the variant texture question to Entity Texture Features; the two extra ideas for a cheaper
      chain 6; the halving passes at odd sizes.
    - Checks: the mark shader with the game's creature vertex stage of 26.3 and 26.4.1, in the four combinations of
      "only in the dark" and the alpha limit, each stage alone and both linked, and `bloom_extract.fsh` for OpenGL
      and Vulkan: 15 glslangValidator runs a version, none failed, a broken copy fails. The rule for the other
      mod's switch, copied out with its lookups and run against a stand-in of the same shape (8 cases: list empty,
      creature on or off in the list, no key, no state, no settings object). The vertex list with 1000 random
      vertices against both versions' `VertexConsumer`: all come out equal. 26.2, 26.3 and 26.4 compile. Hook check
      on the compiled classes: 60 mixins on 26.3, 55 on 26.4 and 26.4.1, only the known cbbg and Voxy targets
      missing. Entity Texture Features itself was not loaded or run. Not built, not run in the game.

51. **The slider starts at 50** (Hiveko, 28 December 20:41: "the default should be 50% for the next build"; 29
    December 06:47: "I already asked for a 50% bloom default"). On 28 December I had put `bloom_strength=50` only
    into the two packs' settings file and left the mod's own default at 0, so every test build put by hand into a
    profile without that line started with the bloom off. `BloomSettings.DEFAULT` is now 50, for reading the value
    and for deciding whether a value has to be written (a slider set to 0 is written; one left at 50 is not). The
    bloom still only runs on the supported set-up. The slider's texts do not name a default, so no language file
    changed. README and changelog say "at 50 at first". 26.2, 26.3 and 26.4 compile; not built.
    - *Correction, same morning.* The first commit of this point (7202bc0) changed only the value used while the
      file has no line. But the mod writes every missing key into the settings file at the first start
      (`TweaksSettings.writeMissing` with `Tweaks.defaultValue`), and that still said 0, so a new profile would have
      been given `bloom_strength=0` all the same. `Tweaks.defaultValue` now hands on `BloomSettings.DEFAULT`. A
      profile that was already started once with a bloom build has `bloom_strength=0` in its file and keeps it:
      that line cannot be told from a player's own choice.

52. **The explosion light's "fade out" switch is gone** (Hiveko, 29 December 07:11, after asking what it is: "We
    don't need this switch"). The light always dims in four steps, which was the switch's value at first.
    `explosion_light_fade` is no longer read: `ExplosionLightSettings`, `Tweaks.KEYS` (so it is off the settings
    screen and is no longer written into a new settings file), `ExplosionLight.tick`. Its two texts are out of all
    17 language files. A settings file that still has the line keeps it (the mod keeps lines it does not know) and
    ignores it; none of the six packs' settings files has it. 26.2, 26.3 and 26.4 compile. Not built.

53. **Fixes after Codex's review 08b6a21c** (of point 50; Hiveko, 29 December 08:08: "Fix them and avoid slow sodium
    path"). The main finding was confirmed in both Sodium jars first.
    - *High 1, Sodium's slow path.* The second drawing of a mob model went into a plain list of this mod. Sodium's
      `CubeMixin.onCompile` asks `VertexConsumerUtils.convertOrLog` for a bulk writer and, for a consumer without
      one, logs a line and leaves the game's own cube code in place; so every glowing mob took the slow path and
      was then copied vertex by vertex. Now `BloomCreatureMarkMesh` (one class per version, because the game's and
      Sodium's names differ): a private `BufferBuilder` for `DefaultVertexFormat.ENTITY` over storage this mod
      owns, made directly so no other mod has a hand on it. Sodium gives `BufferBuilder` its writer, so the model
      is drawn the fast way. The finished mesh is checked (more than none, whole quads, QUADS, the byte size the
      count asks for, on 26.3 also the format) and handed to the mark draw's buffer in one call of Sodium's writer
      (`tryOf` and `push` in 0.9.3-beta.1, `sodium$tryOf` and `sodium$push` in 0.9.4), which is a plain memory copy
      when the formats are the same object (`BufferBuilderMixin`, read). The mark draw's buffer is a
      `BufferBuilder` too (`StagedVertexBuffer.getVertexBuilder`, read in both versions). No writer: no mob mark at
      all, said once in the log; there is no slower way round. A model that throws, or leaves a vertex unfinished,
      gives the storage back; so does a resource reload.
    - *Medium 2, Entity Texture Features redirecting the mark draw.* Its hook on the feature renderer's
      `getVertexBuilder` swaps the draw type while a per-mob layer override is in force
      (`ETFState.modifyRenderLayerIfRequired`, `ETFConfig.getRenderLayerOverride`, read). With that mod installed a
      mob gets no mark if its key has an entry in `entityRenderLayerOverrides`, or if that cannot be told (entries,
      and no state or key; the mod's interface not as expected). This holds for the game's eyes too.
    - *Low 3, the pipeline list.* Only two alpha limits are accepted, none and 0.1 (however spelled); anything else
      gets no mark. At most eight pipelines on 26.3 and four on 26.4.
    - *From its answers.* A mesh that is not whole quads is thrown away (first item). The pack rule answers no when
      the per-mob list has entries and the mob has no state or key, where it used to fall back to the general
      switch. The README no longer says "only for creatures that mod itself draws them for".
    - Not changed: the weight of a single light in the very last column after the border fix of point 50 (to be
      looked at with a candle at the edge); a replaced `core/entity.vsh`; Entity Model Features' models.
    - Checks: 26.2, 26.3 and 26.4 compile. Hook check on the compiled classes: 60 mixins on 26.3, 55 on 26.4 and
      26.4.1, only the known cbbg and Voxy targets missing. Every Sodium method the new class names exists in that
      version's Sodium jar. Read in bytecode: `BufferBuilder.build` returns null for no vertices and ends the last
      vertex first; Sodium's `push` copies memory in one piece for an equal format and adds to the vertex count;
      `tryOf` answers null unless the consumer is a writer that can use it. The new class was not run: it needs the
      game's native memory and Sodium's mixin in a running game. Not built, not run in the game.

54. **The bloom no longer asks for Continuity** (Hiveko, 29 December 08:20: "Bloom should work without continuity,
    just not the emissive textures"). `BloomSettings.supported()` asked for Continuity since Codex's first patch,
    where its emissive overlays were the main source; no code of the bloom uses a Continuity class. Checked before
    taking the condition out: in both Sodium builds `BlockRenderer.bufferQuad` is the only method of that class
    that writes block vertices, reached through `processQuad` for every face, and the two hooks of
    `BloomQuadMixin` sit on `renderModel` and `bufferQuad`; the list of light sources is the mod's own. Without
    Continuity nothing flags a pack's overlay as emissive, so those faces get no mark; everything else is as with
    it. Texts in all 17 languages: the "requires" line and the slider's tooltip no longer name Continuity; the
    tooltip of "Emissive resource packs" says blocks need it. README and changelog. 26.2, 26.3 and 26.4 compile;
    check_terms 0 errors and 0 warnings. Not built, and never run without Continuity.

55. **Sodium 0.9.4 on Minecraft 26.3** (Hiveko, 29 December 08:31: "make it work with the newest sodium release as
    well"; the 26.3 pack has 0.9.3-beta.1, the newest release for 26.3 is 0.9.4 of 7 December). The 26.3 jar is
    compiled against 0.9.3-beta.1, so the two Sodium jars were compared first (javap and the shader files; no
    Sodium code was run). All twelve Sodium builds for 26.3 on Modrinth were fetched for the shader part.
    - What is the same in both: `BlockRenderer`, `DefaultFluidRenderer`, `AbstractBlockRenderContext`,
      `ChunkMeshBufferBuilder`, `Material`, `DefaultMaterials`, `CompactChunkVertex`, `MutableQuadViewImpl` and
      `SpriteFinderCache` are the same code method for method, apart from a `sodium$` prefix on the quad getters
      (none of which this mod calls). The same four classes name `ChunkMeshBufferBuilder`'s `push` in both jars. `DefaultChunkRenderer.render` has
      the same arguments and still holds the two calls the hooks sit on (`getCompiledPipeline`, the first
      `setUniform(String, GpuBuffer)`); the first bind group in `ShaderChunkRenderer`'s static part is still the
      one with the block atlas. `chunk_material.glsl` is the same file; `chunk_vertex.glsl` lost only a condition.
    - What differs, and what was done:
      1. The shader no longer has `USE_FOG`. Sodium set it always and compiled its fog only with it; 0.9.4-beta.2
         took it out. The horizon fade's patch wrote its fade behind the same condition, so with 0.9.4 the fade
         would have been left out, and the render distance fog with it (the patch takes that out of Sodium's own
         call). `ShaderPatch.twoFogs` now writes the fade without the condition for a shader that names the fade-in
         value `v_fadeFactor` (0.9.3-beta.3 and later), the same test `BloomShaderSource` already used. In every
         build that still asks for `USE_FOG`, Sodium sets it (read in `createShaderConstants` of each), so nothing
         changes there. `0.9.4` is on the 26.3 list of the horizon fade.
      2. `VertexBufferWriter.tryOf` and `push` are `sodium$tryOf` and `sodium$push` (since 0.9.3-beta.2). The 26.3
         `BloomCreatureMarkMesh` looks the two up by either name once (method handles, in a class of its own so
         nothing of Sodium is touched before a model is drawn). `BufferBuilderMixin`'s side of `push` is the same
         code in both jars: one memory copy when the format is the same object.
      3. `ShaderChunkRenderer.compileProgram` takes a third argument (a record with the new "spherical render
         distance fog" setting, with a constructor only Sodium can call), and the programs are built again when the
         setting changes. The 26.3 `BloomTerrainPreload` has a second set of class fingerprints for 0.9.4 and calls
         `begin(pass, stage)` there (a method handle found from its own subclass), which makes the record, asks for
         the program and keeps it in `activeProgram`, nothing else. `BloomTerrainPipeline` keeps its variants by the
         original pipeline in weak maps, so Sodium's rebuilt programs get new variants by themselves.
      4. `BloomSettings.supported()` accepts `0.9.4+mc26.3` on 26.3.
    - Checks. 26.1.2, 26.2, 26.3 and 26.4 compile. The hook checker against the 26.3 game with each Sodium: with
      0.9.3-beta.1 only the two known misses (cbbg and Voxy are not on the test class path); with 0.9.4 the same
      two and the old `compileProgram` call, which is in the branch 0.9.4 never takes. Of the members of Sodium the
      jar names directly, that call is the only one 0.9.4 does not have. The two changed classes were run as compiled
      against stand-ins shaped like each Sodium: the writer is found under both names and pushes; the preload
      takes the right call in each, and with the wrong one it throws an error its caller catches (the preload is
      then skipped with a log line). The terrain shader of 0.9.3-beta.1, 0.9.3-beta.3, 0.9.3 and 0.9.4 was patched
      with the mod's real patch code (fade only, bloom only, both in either order; four settings of the fade) and
      compiled with glslangValidator for OpenGL and Vulkan, with and without the bloom's defines, the alpha
      cutout, spherical fog and the game's three Improved Transparency stages: 2,016 compiles, none failed, and a
      broken copy fails. For 0.9.2 to 0.9.3-beta.2 the patch output is the same text as before the change; from
      0.9.3-beta.3 on it differs in the one condition line.
    - Not checked: nothing was built or run in the game, so the look of the fade and the bloom with Sodium 0.9.4
      is not seen yet. With Iris the preload stays off under 0.9.4 (its fingerprint is for Iris 1.11.7, which
      Sodium 0.9.4 refuses; Iris 1.12.3 for 26.3 was not read); the bloom then compiles its terrain variant at the
      first draw. Sodium 0.9.4's three betas for 26.3 are not accepted (not asked). Whether Voxy, More Culling and
      the other mods of the 26.3 pack run with Sodium 0.9.4 was not looked at; the pack is unchanged.

56. **No longer called experimental** (Hiveko, 29 December 09:45: "The bloom is not experimental any more I guess").
    The slider is "Bloom" in all 17 languages (the bracket is gone from each), in the README and the changelog,
    and the log line at the first frame reads "Bloom active: ...". Two code comments that call the alpha mark an
    experimental payload describe the method and were left. check_terms and check_json clean; 26.3 and 26.4
    compile. What has not been tried in the game is still listed in `claude/to-test.md`.

57. **Codex's review 103d6076 of points 53 to 56 and the settings screen: its findings, fixed** (29 December).
    Codex's verdict was "Fix the horizon settings"; no startup blocker, and the mob glow keeps Sodium's fast path.
    - Mob glow, the low findings:
      1. A recorded model is let go of in a `finally` after the copy (`BloomCreatureFeatureMixin`), so it is not
         kept when the game's buffer cannot be had or the copy fails. `begin` no longer gives a new buffer while a
         finished model waits (it used to throw the waiting one away).
      2. `copyTo` with no model left (the resources were loaded in between) no longer counts as "Sodium's writer
         is missing", which had switched the mob glow off for good.
      3. The recording buffer is given back when the renderer lets go of the bloom's pictures
         (`BloomPass.release`, also every frame without a world).
      4. The size check multiplies in `long`. A cutout value of `NaN` no longer passes as 0.1.
      5. An emissive question to Entity Texture Features that throws stops the pack textures only. The gate for
         its layer overrides no longer looks at that flag (it reads the overrides another way and answers "cannot
         be told" itself), so the game's own glowing layers go on, as the comment and the log line already said.
    - The horizon fade settings (three medium findings and a low one) are in the changelog and in
      `claude/presentation-tweaks-sodium-0.9.4-on-26.3-29-dec-09h20.md` of the project.
    - Left as they are (suggestions, not asked for): deciding the missing `USE_FOG` by a list of known shaders,
      the old `compileProgram` call in a class of its own, and the note that a resource reload while the settings
      screen is open can make the reload at closing one too many or one too few.
    - Checks. 26.1.2, 26.2, 26.3 and 26.4 compile; the hook checker shows the same known misses as in point 55.
      Sodium 0.9.4's terrain shader for 26.4 was patched with the mod's real add-on (fade off; fade on with the
      clouds switch off and on) and compiled with glslangValidator against the include files of 26.4 and of
      26.4.1: 480 compiles each, 336 fine, none broken by the patch, and a broken copy fails. The other 144 are the
      transparency stages under OpenGL, where Sodium's own shader does not compile in this test either (they read
      Vulkan subpass inputs); the same stages compile for Vulkan. Nothing was built or run in the game.

58. **Sodium 0.9.2 and 0.9.3 on Minecraft 26.3** (Hiveko, 29 December, evening: "yes, add support for the missing
    sodium releases"). With them the bloom accepts every Sodium release for 26.3, and the beta the pack has.
    - 0.9.2 against 0.9.3-beta.1: the terrain shaders and the seven classes the preload is pinned to are the very same
      files. What differs near the hooks is inside Sodium: when a fluid's side is hidden, how a quad keeps its normal,
      and the glint of items drawn through Fabric's renderer. The methods hooked are the same code.
    - 0.9.3 against 0.9.4: the classes near the hooks are the same code, except that 0.9.3 still sets `USE_FOG` for its
      shaders. So the preload calls `begin(pass, stage)` for it too, with one fingerprint of its own.
    - Changed: the list in `BloomSettings`, and `BloomTerrainPreload.Supported`, which now names the fingerprints that
      differ once.
    - Checks. All six versions compile. The hook checker gives the same result for 0.9.2 as for 0.9.3-beta.1, and for
      0.9.3 as for 0.9.4. The compiled version checks were run against the four Sodium files (read, not run): bloom on,
      preload on, `begin` for 0.9.3 and 0.9.4 only; off for 0.9.4-beta.3. The terrain shader of all four, patched with
      the mod's real code (fade, bloom, both in either order, twelve settings of the fade), compiled for Vulkan with
      shaderc: 2,880 compiles, none failed, and a broken copy fails. The five members of Sodium that cbbg 1.5.0 names
      are in all four.
    - Not checked: nothing was built or run in the game. With Iris the preload stays off under 0.9.3, as under 0.9.4.

59. **The bloom on Minecraft 26.2, 26.1.2, 1.21.11 and 1.21.1** (Hiveko, 30 December: "Do a port of bloom to all
    versions"). The same glow, switches and values; what differs is where the marks are hooked in.
    - *The mark.* Terrain on 26.2 has a pipeline for each variant, as on 26.3. On the other three Sodium has one
      OpenGL program, so the code is always in it and a uniform (`pt_Bloom`, 0 to 2) says whether a draw marks.
    - *Items and mobs.* 26.2 draws the mark right behind the thing it belongs to. 26.1.2, 1.21.11 and 1.21.1 write item
      faces into buffers that are drawn at the end of a phase, so the marks wait in buffers of this mod (`MarkQueue`) and
      are drawn right after them. A see-through thing of the same phase in front of a glowing eye does not dim its mark.
    - *The picture.* 1.21.11 and 26.1.2 have no name for a half-float picture, and cbbg gives the driver one behind
      the game's back; the driver is asked (`GlPrecision`), and the glow's pictures are made the same way. On 26.2 both
      that and a real half-float format occur (OpenGL and Vulkan).
    - *The hand.* These versions clear the depth before they draw it, so the world's depth is copied first
      (`WorldDepth`).
    - *1.21.1* has no post chains a mod can add a target to. `BloomPass` draws the seven steps itself, from the same shader
      files, which `BloomShaders` brings into that version's form. The picture keeps cbbg's precision, and the marks are
      taken out by setting the alpha to opaque.
    - *Two limits of these versions, found by the checks.* The game reads the text in front of a `#moj_import` with a
      pattern that needs stack for each letter of a block comment: the licence in `fxaa_resolve.glsl` ended the loading
      of all shaders with a StackOverflowError until the import moved. And 26.2's Vulkan compiler rejects a line that
      goes on behind a backslash. `BloomShaderCopyTest` watches both, and that the shader copies compute the same as
      the files of 26.3 and 26.4.
    - Not the same: no preload of the terrain and sky variants (26.2) or of any glow shader (1.21.1); on 1.21.1 no
      halo for mobs whose renderer another mod replaces, and no fireflies, which the version does not have.
    - Checks. All six versions compile, and every hook was applied to the class files of the packs' game, Sodium and
      other hooked mods with none missing. Drawn in a real OpenGL window with the game's own classes and this mod's
      hooks: the whole chain with FXAA on and off, with and without a hand, after a failure, and every kind of mark
      (1.21.1: 114 checks; 1.21.11 and 26.1.2: 356 each; 26.2: 400 with each of the two picture formats). Sodium's own
      terrain shader, patched: 9,952 checks on the four versions. On 26.2 the 44 pipelines and 24 terrain programs also
      compile for Vulkan. None of these found a fault in the end.
    - Not checked: nothing was built or run in the game. Nothing was drawn with Vulkan. Other mods' own hooks were
      not loaded in the checks; AsyncParticles, ImmediatelyFast, More Culling and Iris were only read.

60. **The newer Sodium releases on Minecraft 26.2, 26.1.2, 1.21.11 and 1.21.1** (Hiveko, 30 December: "Are these
    compatible with the latest sodium release on all versions? If it fix"). They were not: the port of point 59 took only
    the Sodium of the packs. The newest release for each version, on Modrinth that day: 0.9.4 for 26.4 to 26.1.2 and 0.8.15
    for 1.21.11 and 1.21.1. 26.3 and 26.4 had it already.
    - Added to `BloomSettings`: 0.8.14 and 0.8.15 (1.21.1, 1.21.11), 0.9.2 and 0.9.4 (26.1.2, 26.2).
    - 26.2, 0.9.4: `ShaderChunkRenderer.compileProgram` has a second parameter, for the spherical fog setting. The hook
      requires the call and names it with its parameters, so it would not have applied. It now names the method alone.
    - 26.1.2 and 26.2, 0.9.4: the fade-in value is `v_fadeFactor`. On 26.1.2 the terrain shader would not have compiled. On
      26.2 the define `USE_FOG` is gone as well, so it would have compiled, but lights would have glowed through the fog.
    - 1.21.1, 0.8.14: `VertexBufferWriter.push` is `sodium$push`. Mob glow would have failed. `MeshWriter` looks for both
      names, as on the other versions.
    - Checks. All six versions compile. Every hook was applied to the class files with each of the eight added releases, and
      with the packs' four: none missing. Every Sodium member the classes name is in all of them. The writer was found
      and called with the real interface of the packs' releases and the newest. Sodium's terrain shaders of all twelve,
      with and without spherical fog: 34,832 checks in OpenGL, none wrong, while the code of point 59 fails with 0.9.4
      on both versions. For Vulkan 96 terrain programs of 26.2 compile.
    - Not checked: nothing was built or run in the game. 0.8.13 for 1.21.11 and the betas are not accepted.

61. **Two error paths of the port** (from Codex's review of 30 December; Hiveko: "Fix both"). Both need an error first, or
    for the first one another mod that draws with a buffer source of its own.
    - *Marks that were dropped* (26.1.2, 1.21.11, 1.21.1). `ByteBufferBuilder.discard()` only drops what a mesh was built
      from. Marks dropped before that stayed in the storage, and the next batch drew them in place of its own, once.
      `MarkQueue.clear()` now takes them out first.
    - *The backing of a Glow Item Frame* (1.21.1). If it failed halfway, the faces written by then were still drawn. The
      queue now leaves the backing out once it has failed, before it makes the mesh, and items keep their glow.
    - Checks. The three versions compile and their tests pass. `MarkQueueTest`, new for them, uses the game's own storage
      and fails with the code before this point. Not built, not tried in the game.
    - Left as they are: on 26.2 with Sodium 0.9.1 item marks are written corner by corner, as the game's own items are there
      (0.9.2 and 0.9.4 write them in one go); the driver is asked for the program at each terrain layer, by the horizon
      fade as well.

62. **A held soul torch with Weskerson's Torches 1.1** (Hiveko, 31 December, with a screenshot from 26.4.1: a large pale
    square around the torch).
    - *Cause.* That pack's item shader reads some tints as instructions. One of them turns a tiny face into a glow of
      0.35 blocks that faces the camera. The mark draw took the game's own `QuadInstance`, which still had the tint of
      the last face the game drew. The game draws the faces without a `cullface` first. The hand models of the torch, the
      copper and the redstone torch end with a face that has one and no tint, so their marks were white. The soul torch's
      have none, so the glow face came last and each of its faces was marked as such a square.
    - *Fix.* The mark draw has a `QuadInstance` of its own: white, with the light and overlay of the item. Nothing else
      in the mark reads the tint. The game's object is not changed, as the glint of 26.2 uses it after this point. The
      same on 26.1.2, 26.2, 26.3 and 26.4. 1.21.11 and 1.21.1 already passed white.
    - In white, the pack's glow face has the size its model gives it, a thousandth of a pixel. The pack's own round glow
      is drawn by the game's draw and stays.
    - Checks. `ItemMarkColourTest`, new for the four versions, fails with the code before this point. Not built, not
      tried in the game.

63. **Candles at a quarter, their flame at full strength** (Hiveko, 31 December: "the candles should glow less. only 25%,
    and the flame on top of it with 100%").
    - Before: the wax was at full strength when it came onto the list on 28 December, and at three quarters since point
      30 of the same day. Now the seventeen lit textures have the step of the amethyst, 0x08. Candles on a cake use the
      same textures. The step 0x18 is free, and the terrain shader keeps its line for it.
    - The flame needed no change. It is a particle of the game (`small_flame`, the class of the torch flame), which the
      bloom marks at full strength on all six versions while the Particles switch is on.
    - Checks. All six versions compile and the tests of the strength steps are updated. Not built, not tried in the game.

64. **Bloom with Improved Transparency on 26.4 and 26.4.1** (Hiveko, 31 December: "what does it take to maker bloom
    compatible with improved transparency on 26.4.1?", then "Yes, add it"). 26.3 and older keep the pause.
    - *Before.* Point 1's guard stayed: `beginFrame`, the preload and the terrain check all left bloom off.
      `SeeThroughMarks.pausesBloom` now decides this for each version.
    - *Solid things* needed nothing. Terrain, torches, flames, the sun and the moon are marked before the mode begins, and
      its last step fades a mark by how much covers it, as blending does without the mode.
    - *See-through things.* The mode draws them in three stages, none of which writes the main picture. Their marks (items,
      mob eyes, glowing particles) are noted in the first stage and drawn once, inside the game's last step. The depth of
      the solid world is still there, and the shader asks the game's own `sampleTransmittance` how much light gets
      through what is in front, without the glowing face itself. A mark in front of glass is not dimmed by it.
    - The last step also writes the nearest see-through depth, which would hide the marks. With marks waiting, the game's
      one triangle is drawn twice: colour only, then the marks, then depth only. Without marks it is the game's own draw.
    - *Particles.* The group is drawn once more for the marks, through a render pass that lets only the glow layer
      through. It wraps `executeGroup`, so AsyncParticles' own draw inside it is covered without naming its classes.
    - If a pipeline is missing, the game's own step is drawn, one line goes to the log, and see-through things do not glow
      until a reload.
    - *Limits.* The game keeps eight depth steps for each pixel. With glass and a glow close together and water far
      behind, the glow is dimmed too little (worked out for one case: 0.95 of the light instead of 0.60). After the step
      the picture's depth is that of the nearest see-through thing, so the glow of a far light behind glass, rain or snow
      may get the size of a nearer one.
    - The terrain preload for bloom runs with the mode too. The horizon fade's own preload still waits.
    - Checks. `SeeThroughMarksTest`, new, puts every mark and both halves of the last step through the game's shader
      compiler and its binding check, for both depth ranges, and fails when a binding or a function is taken away. The
      hooks fit the game files of 26.4 and 26.4.1. All six versions compile and their tests pass. No picture was drawn:
      not built, not tried in the game, on Vulkan or OpenGL.
