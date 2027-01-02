#version 330
#define PT_BLOOM
// Imported here and not in fxaa_resolve.glsl: the game reads everything in front of an import with a pattern that
// needs stack for each letter of a block comment, and the licence at the top of that file is too long for it.
#moj_import <presentation-tweaks:bloom_source.glsl>
#moj_import <presentation-tweaks:sky_halo.glsl>
#moj_import <presentation-tweaks:fxaa_resolve.glsl>
