#version 330

// Bloom: the mark of a creature's glowing part (the eyes of a spider or an enderman, a resource pack's emissive
// texture through Entity Texture Features).
//
// The creature and its glowing layer are drawn by whatever draws them. The model is then drawn once more with this
// shader and the glow texture, which writes no colour (the pipeline's colour mask lets only the alpha through) and
// no depth, only the bloom's mark. The vertex stage is the game's creature shader, so the part lands on the same
// pixels. From it this shader reads the two fog distances, the model's colour, the light map's colour and the
// texture coordinate, by the names the game gives them.
//
// Which texels glow: the bright and opaque ones of the glow texture (an eyes texture is black or see-through
// everywhere else), as strongly as the layer itself is drawn. A layer that fades in and out (the warden's heart and
// tendrils) is handed on with a changing alpha in its colour; the mark draw is handed the same colour. Where the
// layer's own pipeline draws nothing below a texture alpha, the mark stops at the same limit (PT_SOURCE_CUTOUT, set
// from that pipeline).

#moj_import <minecraft:fog.glsl>

uniform sampler2D Sampler0;

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
// The model's colour, of which only the alpha is read: the light changes its red, green and blue, never the alpha the
// model was handed on with. With per-face lighting the game has one colour for each side; their alphas are the same.
#ifdef PER_FACE_LIGHTING
in vec4 vertexPerFaceColorBack;
#define sourceColor vertexPerFaceColorBack
#else
in vec4 vertexColor;
#define sourceColor vertexColor
#endif
#ifdef PT_BLOOM_DARK
in vec4 lightMapColor;
#endif
in vec2 texCoord0;

out vec4 fragColor;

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
}
