#version 450
uniform sampler2D InSampler;
layout(std140) uniform SamplerInfo { vec2 OutSize; vec2 InSize; };
layout(std140) uniform BlurConfig { float Radius; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    // Four hardware bilinear taps; pass one at 1/4, pass two at 1/8 resolution.
    vec2 r = vec2(Radius) / InSize;
    vec3 c = textureLod(InSampler, texCoord + vec2( r.x, r.y), 0.0).rgb;
    c += textureLod(InSampler, texCoord + vec2(-r.x, r.y), 0.0).rgb;
    c += textureLod(InSampler, texCoord + vec2( r.x,-r.y), 0.0).rgb;
    c += textureLod(InSampler, texCoord + vec2(-r.x,-r.y), 0.0).rgb;
    fragColor = vec4(c * 0.25, 1.0);
}
