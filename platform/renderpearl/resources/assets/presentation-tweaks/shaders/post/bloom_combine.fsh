#version 450
// Adds the four blur levels up at quarter size, so that the full-size resolve reads the glow once per pixel.
// Written into the picture the extract pass used; the first blur was its only reader.
uniform sampler2D NearSampler;
uniform sampler2D WideSampler;
uniform sampler2D WiderSampler;
uniform sampler2D WidestSampler;
// The same block as in bloom_source.glsl, which is not included here because it also declares the depth sampler.
layout(std140) uniform BloomConfig {
    vec4 BloomParams; // brightness (0 to 1), FXAA enabled, device depth is zero-to-one, width of the glow (0 to 1)
    vec4 InvProjection0;
    vec4 InvProjection1;
    vec4 InvProjection2;
    vec4 InvProjection3;
    vec4 BloomMore; // x: far lights (1: small bright dots beyond about 60 blocks, 0: no glow there); y: the blur
                    // chain under test (see bloom_blur.fsh)
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// A coarse glow level read with four taps half a texel apart: a smooth blob in place of the squares a single
// tap would show when a picture this small is stretched over the screen. A macro, so that no sampler is handed
// to a function (h = half a texel of that level).
#define PT_COARSE(level, h) (0.25 * (textureLod(level, texCoord + vec2( h.x,  h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2(-h.x,  h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2( h.x, -h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2(-h.x, -h.y), 0.0).rgb))

void main() {
    float mode = BloomMore.y;
    if (mode > 8.5) mode = texCoord.x < 0.5 ? 0.0 : 3.0;
    vec3 glow = textureLod(NearSampler, texCoord, 0.0).rgb * 0.65;
    // From mode 2 on the wide level (1/8) is read like the coarser ones, with four taps half a texel apart.
    if (mode > 1.5) {
        vec2 h8 = 0.5 / vec2(textureSize(WideSampler, 0));
        glow += PT_COARSE(WideSampler, h8) * 0.65;
    } else {
        glow += textureLod(WideSampler, texCoord, 0.0).rgb * 0.65;
    }
    // A wider glow, not a brighter one: the two coarse levels (1/16 and 1/32 of the screen) come in one after the
    // other as the width setting rises. A small light is faint when spread that far, hence their larger factors.
    float width = BloomParams.w;
    if (width > 0.0) {
        vec2 h16 = 0.5 / vec2(textureSize(WiderSampler, 0));
        glow += PT_COARSE(WiderSampler, h16) * (1.3 * smoothstep(0.0, 0.6, width));
        if (width > 0.4) {
            vec2 h32 = 0.5 / vec2(textureSize(WidestSampler, 0));
            glow += PT_COARSE(WidestSampler, h32) * (2.0 * smoothstep(0.4, 1.0, width));
        }
    }
    fragColor = vec4(glow, 1.0);
}
