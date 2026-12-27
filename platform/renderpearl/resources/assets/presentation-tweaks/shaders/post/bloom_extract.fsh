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
    // Read each source pixel exactly once. Never bilinearly average the marker with ordinary opaque pixels.
    for (int y = start.y; y < end.y; ++y) {
        for (int x = start.x; x < end.x; ++x) {
            ivec2 p = ivec2(x, y);
            vec4 source = texelFetch(InSampler, p, 0);
            if (source.a < -0.015625) sum += energy(source) * nearWeight(p, size);
        }
    }
    fragColor = vec4(sum / float(max(1, (end.x-start.x)*(end.y-start.y))), 1.0);
}
