#version 450

// The way out for a frame that was marked for bloom and whose bloom pass failed. Nothing is smoothed and no glow is
// added. The marks the terrain wrote into alpha (below 0 for a light, above 1 for lava) sit on opaque pixels only, so
// their alpha is set back to 1; alpha inside 0 to 1 is left alone. Then the picture is rounded to 8 bits with the
// same noise as every other frame. Used by this mod's own small chain, bloom_cleanup, and by nothing else.

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 size = ivec2(InSize);
    vec4 color = texelFetch(InSampler, clamp(ivec2(texCoord * InSize), ivec2(0), size - 1), 0);
    if (color.a < 0.0 || color.a > 1.0) color.a = 1.0;
    vec3 c = clamp(color.rgb, 0.0, 1.0);
    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    fragColor = vec4(floor(c * 255.0 + noise) / 255.0, color.a);
}
