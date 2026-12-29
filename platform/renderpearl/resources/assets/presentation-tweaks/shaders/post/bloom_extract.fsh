#version 450
uniform sampler2D InSampler;
#include <presentation-tweaks:bloom_source.glsl>
layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec2 size = ivec2(InSize);
    ivec2 start = clamp(ivec2(texCoord * OutSize), ivec2(0), ivec2(OutSize)-1) * 4;
    ivec2 end = min(start + 4, size);
    vec3 sum = vec3(0.0);
    if ((texCoord.x < 0.5 ? BloomMore.y : BloomMore.z) > 5.5) {
        // Test chain 6: each texel collects 8 x 8 pixels around its own 4 x 4, weighted 1,3,5,7,7,5,3,1 per axis, so
        // that a light sliding from one texel to the next passes over smoothly instead of all at once. Every pixel
        // still counts once in all (its weights over the texels that read it add up to the same as before).
        // At the picture's border part of the 8 x 8 lies outside. The sum is divided by the weights that were
        // inside (1024 everywhere else), so an even glow keeps its brightness up to the border instead of fading
        // (by up to 23/32 in the last column of a width that is one more than a multiple of four).
        const float W[8] = float[8](1.0, 3.0, 5.0, 7.0, 7.0, 5.0, 3.0, 1.0);
        float inside = 0.0;
        for (int j = 0; j < 8; ++j) {
            int y = start.y - 2 + j;
            if (y < 0 || y >= size.y) continue;
            for (int i = 0; i < 8; ++i) {
                int x = start.x - 2 + i;
                if (x < 0 || x >= size.x) continue;
                float weight = W[i] * W[j];
                inside += weight;
                ivec2 p = ivec2(x, y);
                vec4 source = texelFetch(InSampler, p, 0);
                if (isSource(source)) sum += energy(source) * nearWeight(p, size) * weight;
            }
        }
        fragColor = vec4(sum / max(inside, 1.0), 1.0);
        return;
    }
    // Read each source pixel exactly once. Never bilinearly average the marker with ordinary opaque pixels.
    for (int y = start.y; y < end.y; ++y) {
        for (int x = start.x; x < end.x; ++x) {
            ivec2 p = ivec2(x, y);
            vec4 source = texelFetch(InSampler, p, 0);
            if (isSource(source)) sum += energy(source) * nearWeight(p, size);
        }
    }
    fragColor = vec4(sum / float(max(1, (end.x-start.x)*(end.y-start.y))), 1.0);
}
