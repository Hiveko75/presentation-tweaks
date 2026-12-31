#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom: the mark of a creature's glowing part (the eyes of a spider or an enderman, a resource pack's emissive
// texture through Entity Texture Features).
//
// The creature and its glowing layer are drawn by whatever draws them. The model is then drawn once more with this
// shader and the glow texture, which writes no colour (the pipeline's colour mask lets only the alpha through) and
// no depth, only the bloom's mark. The vertex stage is the game's creature shader, so the part lands on the same
// pixels. From it this shader reads the two fog distances, the model's colour, the light map's colour and the
// texture coordinate, at the locations the game gives them.
//
// Which texels glow: the bright and opaque ones of the glow texture (an eyes texture is black or see-through
// everywhere else), as strongly as the layer itself is drawn. A layer that fades in and out (the warden's heart and
// tendrils) is handed on with a changing alpha in its colour; the mark draw is handed the same colour. Where the
// layer's own pipeline draws nothing below a texture alpha, the mark stops at the same limit (PT_SOURCE_CUTOUT, set
// from that pipeline).

#include <minecraft:fog.glsl>
#ifdef PT_BLOOM_OIT
#include <minecraft:oit.glsl>
#endif

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
// The model's colour. This pipeline lights per face, so location 2 is the game's vertexPerFaceColorBack (without
// per-face lighting it would be vertexColor): the light changes its red, green and blue, never its alpha, which is
// the alpha the model was handed on with. Only the alpha is read.
layout(location = 2) in vec4 sourceColor;
layout(location = 4) in vec4 lightMapColor;
layout(location = 6) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, texCoord0);
#ifdef PT_SOURCE_CUTOUT
    if (texel.a < PT_SOURCE_CUTOUT) {
        discard;
    }
#endif
    float weight = texel.a * clamp(sourceColor.a, 0.0, 1.0) * smoothstep(0.10, 0.45, max(texel.r, max(texel.g, texel.b)));
    weight *= 1.0 - total_fog_value(sphericalVertexDistance, cylindricalVertexDistance,
            FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
#ifdef PT_BLOOM_DARK
    // Only in the dark, with the terrain's limits. The mark draw is given the creature's sky light and no block
    // light, so the light map's colour here is how bright the place is without any lamp.
    weight *= 1.0 - smoothstep(0.60, 0.92, max(lightMapColor.r, max(lightMapColor.g, lightMapColor.b)));
#endif
    if (weight <= 0.002) {
        discard;
    }
    // The depth is the vertex stage's: the same stage and vertices drew the creature, and an equal depth passes.
    fragColor = vec4(0.0, 0.0, 0.0, -8.0 * min(weight, 8.0));
#ifdef PT_BLOOM_OIT
    // The last step of Improved Transparency (26.4). The see-through things in front of this part, without the
    // glowing layer itself, fade the mark towards the 1 of an ordinary picture.
    float front = sampleTransmittance(normalizeDepth(gl_FragCoord.z), 1.0 - texel.a * clamp(sourceColor.a, 0.0, 1.0));
    fragColor.a = mix(1.0, fragColor.a, front);
    // Faded out: no longer a mark for the bloom (isSource in bloom_source.glsl). What is there already stays.
    if (fragColor.a >= -0.015625) {
        discard;
    }
#ifdef RENDERPEARL_EXPLICIT_DEPTH_INVARIANCE
    gl_FragDepth = gl_FragCoord.z;
#endif
#endif
}
