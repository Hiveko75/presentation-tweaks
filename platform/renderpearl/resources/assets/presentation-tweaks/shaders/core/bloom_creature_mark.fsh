#version 330
#extension GL_ARB_separate_shader_objects : require

// Bloom: the mark of a creature's glowing part (the eyes of a spider or an enderman, a resource pack's emissive
// texture through Entity Texture Features).
//
// The creature and its glowing layer are drawn by whatever draws them. The model is then drawn once more with this
// shader and the glow texture, which writes no colour (the pipeline's colour mask lets only the alpha through) and
// no depth, only the bloom's mark. The vertex stage is the game's creature shader, so the part lands on the same
// pixels. From it this shader reads the two fog distances, the light map's colour and the texture coordinate, at
// the locations the game gives them.
//
// Which texels glow: the bright and opaque ones of the glow texture (an eyes texture is black or see-through
// everywhere else).

#include <minecraft:fog.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 4) in vec4 lightMapColor;
layout(location = 6) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, texCoord0);
    float weight = texel.a * smoothstep(0.10, 0.45, max(texel.r, max(texel.g, texel.b)));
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
}
