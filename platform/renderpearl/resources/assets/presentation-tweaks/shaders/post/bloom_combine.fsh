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
    vec4 BloomMore; // x: far lights (1: small bright dots beyond about 60 blocks, 0: no glow there). y, z: the blur
                    // chain under test in the left and in the right half of the screen (see BloomSettings).
                    // w: 1 when the two halves differ, and a line is drawn between them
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

// A cubic B-spline read of a small picture with four bilinear taps: where a straight-line (bilinear) read shows the
// picture's grid as kinks that move when a light moves, this curve has none. Returns the four tap positions (off: x
// of the left and right pair, y of the two rows) and the share of the left pair and of the first row (part).
vec4 ptCubicWeights(float f) {
    vec4 n = vec4(1.0, 2.0, 3.0, 4.0) - f;
    vec4 s = n * n * n;
    float x = s.x;
    float y = s.y - 4.0 * s.x;
    float z = s.z - 4.0 * s.y + 6.0 * s.x;
    return vec4(x, y, z, 6.0 - x - y - z) / 6.0;
}
void ptCubicTaps(vec2 uv, vec2 size, out vec4 off, out vec2 part) {
    vec2 st = uv * size - 0.5;
    vec2 f = fract(st);
    st -= f;
    vec4 xw = ptCubicWeights(f.x);
    vec4 yw = ptCubicWeights(f.y);
    vec4 sums = vec4(xw.x + xw.y, xw.z + xw.w, yw.x + yw.y, yw.z + yw.w);
    off = (st.xxyy + vec4(-0.5, 1.5, -0.5, 1.5) + vec4(xw.y, xw.w, yw.y, yw.w) / sums) / size.xxyy;
    part = vec2(sums.x, sums.z);
}
// A macro, so that no sampler is handed to a function.
#define PT_CUBIC(level, off, part) mix(mix(textureLod(level, off.yw, 0.0).rgb, textureLod(level, off.xw, 0.0).rgb, part.x), \
                                       mix(textureLod(level, off.yz, 0.0).rgb, textureLod(level, off.xz, 0.0).rgb, part.x), part.y)

void main() {
    float mode = texCoord.x < 0.5 ? BloomMore.y : BloomMore.z;
    vec3 glow = textureLod(NearSampler, texCoord, 0.0).rgb * 0.65;
    float width = BloomParams.w;
    if (mode > 3.5) {
        // From test chain 4 on the three coarse levels are read with the curve: the same four taps a level as the
        // half-texel read below, and nearly as steady as bringing the levels up one step at a time would be.
        vec4 off;
        vec2 part;
        ptCubicTaps(texCoord, vec2(textureSize(WideSampler, 0)), off, part);
        glow += PT_CUBIC(WideSampler, off, part) * 0.65;
        if (width > 0.0) {
            ptCubicTaps(texCoord, vec2(textureSize(WiderSampler, 0)), off, part);
            glow += PT_CUBIC(WiderSampler, off, part) * (1.3 * smoothstep(0.0, 0.6, width));
            if (width > 0.4) {
                ptCubicTaps(texCoord, vec2(textureSize(WidestSampler, 0)), off, part);
                glow += PT_CUBIC(WidestSampler, off, part) * (2.0 * smoothstep(0.4, 1.0, width));
            }
        }
        fragColor = vec4(glow, 1.0);
        return;
    }
    // From mode 2 on the wide level (1/8) is read like the coarser ones, with four taps half a texel apart.
    if (mode > 1.5) {
        vec2 h8 = 0.5 / vec2(textureSize(WideSampler, 0));
        glow += PT_COARSE(WideSampler, h8) * 0.65;
    } else {
        glow += textureLod(WideSampler, texCoord, 0.0).rgb * 0.65;
    }
    // A wider glow, not a brighter one: the two coarse levels (1/16 and 1/32 of the screen) come in one after the
    // other as the width setting rises. A small light is faint when spread that far, hence their larger factors.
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
