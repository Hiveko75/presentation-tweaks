#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom: the mark of an item that is a light source (a torch or a lantern in the hand, dropped, in an item frame).
//
// The item itself is drawn by whatever draws it: the game's item shader or a resource pack's, solid or see-through.
// Its glowing faces are then drawn a second time with this shader, which writes no colour (the pipeline's colour
// mask lets only the alpha through) and no depth, only the bloom's mark where the picture keeps its alpha.
// Match the original vertex stage: core/entity for the frame itself and core/item for displayed items.
//
// Which texels glow: the brighter ones of the texture itself (the flame, not the handle). The two limits and the
// strength come from the pipeline's defines.

#include <minecraft:fog.glsl>
#ifdef PT_BLOOM_OIT
#include <minecraft:oit.glsl>
#endif

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
#ifdef PT_BLOOM_FRAME
layout(location = 6) in vec2 texCoord0;
#ifdef PT_BLOOM_DARK
layout(location = 4) in vec4 lightMapColor;
#endif
#else
layout(location = 5) in vec2 texCoord0;
#ifdef PT_BLOOM_DARK
layout(location = 12) in float pt_ItemAmbient;
#endif
#endif

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, texCoord0);
    if (texel.a < 0.1) {
        discard;
    }
    // The frame draw already selected just the backing. Mark its whole opaque area, including dark texels.
    float weight = PT_BLOOM_ITEM_GAIN;
#ifndef PT_BLOOM_FRAME
    weight *= smoothstep(PT_BLOOM_ITEM_LOW, PT_BLOOM_ITEM_HIGH, max(texel.r, max(texel.g, texel.b)));
#endif
    weight *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
#ifdef PT_BLOOM_DARK
    // only in the dark: the same limits as the terrain's
#ifdef PT_BLOOM_FRAME
    float ambient = max(lightMapColor.r, max(lightMapColor.g, lightMapColor.b));
#else
    float ambient = pt_ItemAmbient;
#endif
    weight *= 1.0 - smoothstep(0.60, 0.92, ambient);
#endif
    if (weight <= 0.002) {
        discard;
    }
    // The depth is left as the vertex stage gives it: the same stage and the same vertices drew the item, and the
    // pipeline's depth test lets an equal depth pass. (A nudge towards the camera was tried on paper and dropped:
    // far away its smallest step was hundreds of depth steps, enough to mark a face hidden just behind another.)
    fragColor = vec4(0.0, 0.0, 0.0, -8.0 * min(weight, 8.0));
#ifdef PT_BLOOM_OIT
    // The last step of Improved Transparency (26.4). The see-through things in front of this face, without the face
    // itself, fade the mark towards the 1 of an ordinary picture, as their blending does without that mode.
    float front = sampleTransmittance(normalizeDepth(gl_FragCoord.z), 1.0 - texel.a);
    fragColor.a = mix(1.0, fragColor.a, front);
#ifdef RENDERPEARL_EXPLICIT_DEPTH_INVARIANCE
    gl_FragDepth = gl_FragCoord.z;
#endif
#endif
}
