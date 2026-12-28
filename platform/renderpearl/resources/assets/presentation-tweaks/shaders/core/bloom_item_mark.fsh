#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom: the mark of an item that is a light source (a torch or a lantern in the hand, dropped, in an item frame).
//
// The item itself is drawn by whatever draws it: the game's item shader or a resource pack's, solid or see-through.
// Its glowing faces are then drawn a second time with this shader, which writes no colour (the pipeline's colour
// mask lets only the alpha through) and no depth, only the bloom's mark where the picture keeps its alpha.
// The vertex stage is the item's own, so the faces land on the same pixels as in the first draw. From it this
// shader reads only the two fog distances and the texture coordinate, at the locations the game gives them.
//
// Which texels glow: the brighter ones of the texture itself (the flame, not the handle). The two limits and the
// strength come from the pipeline's defines.

#include <minecraft:fog.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 5) in vec2 texCoord0;
#ifdef PT_BLOOM_DARK
layout(location = 12) in float pt_ItemAmbient;
#endif

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, texCoord0);
    if (texel.a < 0.1) {
        discard;
    }
    float weight = PT_BLOOM_ITEM_GAIN * smoothstep(PT_BLOOM_ITEM_LOW, PT_BLOOM_ITEM_HIGH, max(texel.r, max(texel.g, texel.b)));
    weight *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
#ifdef PT_BLOOM_DARK
    // only in the dark: the same limits as the terrain's
    weight *= 1.0 - smoothstep(0.60, 0.92, pt_ItemAmbient);
#endif
    if (weight <= 0.002) {
        discard;
    }
    // The same face drawn by another program can come out a hair behind the first draw. The depth is moved towards
    // the camera by a few steps of its precision, in the direction the pipeline's depth test passes
    // (PT_DEPTH_NUDGE: 1.0, -1.0, or 0.0 for a test this is not written for).
    gl_FragDepth = clamp(gl_FragCoord.z + PT_DEPTH_NUDGE * max(gl_FragCoord.z * 2.0e-6, 1.0e-7), 0.0, 1.0);
    fragColor = vec4(0.0, 0.0, 0.0, -8.0 * min(weight, 8.0));
}
