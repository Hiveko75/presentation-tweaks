#version 450
uniform sampler2D InSampler;
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(std140) uniform BlurConfig { float Radius; };
// The same block as in bloom_source.glsl; only BloomMore.y is read here.
layout(std140) uniform BloomConfig {
    vec4 BloomParams;
    vec4 InvProjection0;
    vec4 InvProjection1;
    vec4 InvProjection2;
    vec4 InvProjection3;
    vec4 BloomMore; // y: which blur chain is used (the test setting bloom_filter_test, see BloomSettings)
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 tap(vec2 offset) { return textureLod(InSampler, texCoord + offset / InSize, 0.0).rgb; }

void main() {
    // 0: the chain as it was. 1: the halving passes without a gap. 2: also the wide level read softly in the
    // combine. 3: also the softer first blur. 9: left half of the screen 0, right half 3, to compare.
    float mode = BloomMore.y;
    if (mode > 8.5) mode = texCoord.x < 0.5 ? 0.0 : 3.0;
    bool halving = InSize.x > OutSize.x * 1.5;
    vec3 c = vec3(0.0);
    if (halving && mode > 0.5) {
        // A 2:1 step. The old four taps at +-2.25 input texels weigh an axis 3,1,0,0,1,3 (of 8): the two texels
        // under the output texel are not read, so a light's glow leans to one side or the other with its position
        // on this level's grid, and the glow pulses while the camera moves. These sixteen taps weigh an axis
        // 3,6,4,3,3,4,6,3 (of 32): the same width (variance 5.25), no gap, and the glow's centre stays on the light
        // for even and odd positions alike (Codex, review 0e0983d1).
        const float OFFSET[4] = float[4](-17.0 / 6.0, -15.0 / 14.0, 15.0 / 14.0, 17.0 / 6.0);
        const float WEIGHT[4] = float[4](9.0 / 32.0, 7.0 / 32.0, 7.0 / 32.0, 9.0 / 32.0);
        for (int y = 0; y < 4; ++y) {
            for (int x = 0; x < 4; ++x) c += tap(vec2(OFFSET[x], OFFSET[y])) * (WEIGHT[x] * WEIGHT[y]);
        }
    } else if (!halving && mode > 2.5) {
        // The first blur, at the size of its input. Nine taps that weigh an axis 0.225, 0.175, 0.2, 0.175, 0.225 in
        // place of 0.125, 0.375, 0, 0.375, 0.125: the centre is filled in and the blur is a little wider.
        const float OFFSET[3] = float[3](-1.5625, 0.0, 1.5625);
        const float WEIGHT[3] = float[3](0.4, 0.2, 0.4);
        for (int y = 0; y < 3; ++y) {
            for (int x = 0; x < 3; ++x) c += tap(vec2(OFFSET[x], OFFSET[y])) * (WEIGHT[x] * WEIGHT[y]);
        }
    } else {
        // Four hardware bilinear taps; pass one at 1/4, pass two at 1/8 resolution.
        c = 0.25 * (tap(vec2(Radius, Radius)) + tap(vec2(-Radius, Radius)) + tap(vec2(Radius, -Radius))
                + tap(vec2(-Radius, -Radius)));
    }
    fragColor = vec4(c, 1.0);
}
