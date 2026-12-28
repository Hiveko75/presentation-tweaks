#version 330
#extension GL_ARB_separate_shader_objects : require

// The game's sun and moon shader (core/position_tex.fsh) with the bloom's mark.
//
// The game adds the sun and the moon to the sky: the picture takes colour times alpha on top of what is there, and
// its alpha becomes the drawn alpha (blend SRC_ALPHA, ONE for the colour and ONE, ZERO for the alpha). So the mark
// can go where the game puts the alpha, and the colour is divided by it first: colour / mark times mark is the
// colour the game would have added, and the sky looks the same with and without the mark. Both numbers are
// negative, which a high-precision picture keeps; this shader is only used when the picture is one.
//
// How strongly a texel glows follows how much light it adds, with the ramp the list textures use, so the dark
// corners of the texture and a sun dimmed by rain carry little or nothing.

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

// A first guess, to be judged in the game: the sun covers thousands of pixels where a torch flame covers a few.
// The moon: half. The sun (its own pipeline variant sets PT_SUN): two and a half times that, which mostly shows as
// a halo that reaches farther, because a strong glow levels off in the resolve and does not burn out.
#ifdef PT_SUN
const float STRENGTH = 1.25;
#else
const float STRENGTH = 0.5;
#endif

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    if (color.a == 0.0) {
        discard;
    }
    color *= ColorModulator;
    vec3 added = color.rgb * color.a;
    float weight = STRENGTH * smoothstep(0.18, 0.60, max(added.r, max(added.g, added.b)));
    if (weight > 0.03125) {
        float mark = -8.0 * weight;
        fragColor = vec4(added / mark, mark);
    } else {
        fragColor = color;
    }
}
