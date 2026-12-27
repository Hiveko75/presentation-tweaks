
/*
 * NVIDIA FXAA 3.11 by Timothy Lottes
 * Adapted for Salt's Anti Aliasing from the NVIDIA GameWorks reference (Salt and Fries, MIT), and taken
 * from there into Presentation Tweaks with the rounding step below (Hiveko). See fxaa-LICENSE.txt.
 *
 * Copyright (c) 2014-2015, NVIDIA CORPORATION. All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *  * Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 *  * Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in the
 *    documentation and/or other materials provided with the distribution.
 *  * Neither the name of NVIDIA CORPORATION nor the names of its
 *    contributors may be used to endorse or promote products derived
 *    from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS ``AS IS'' AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR
 * PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY
 * OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

/*
 * FXAA Quality 3.11-style resolve.
 *
 * This follows NVIDIA's reference algorithm: local-contrast rejection, 3x3
 * edge classification, a bidirectional end-of-edge search, and a final
 * subpixel-sized sample perpendicular to the edge.  Preset 28's search
 * schedule is used for high quality without the wide convolution blur that
 * the old pass introduced.
 */

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform FxaaConfig {
    float SubpixelBlend;
    float EdgeThreshold;
    float EdgeThresholdMin;
};

// Presentation Tweaks: the game's vignette, taken over from the HUD (see FxaaVignette.java). VignetteSampler is the
// texture the game would have drawn it with and VignetteTint that draw's colour; the tint is all zero in a frame
// without a vignette, and the texture is not read then.
uniform sampler2D VignetteSampler;

layout(std140) uniform FxaaVignette {
    vec4 VignetteTint;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

#ifdef PT_BLOOM
uniform sampler2D NearSampler;
uniform sampler2D WideSampler;
uniform sampler2D WiderSampler;
uniform sampler2D WidestSampler;
#include <presentation-tweaks:bloom_source.glsl>

vec3 ptFarHalo;
// How much this pixel itself is brightened as a far light: 0 = not at all, 1 = twice as bright (one stop).
float ptFarSelf;
// How much of a light this pixel itself is, 0 to 1 (the terrain marker's weight).
float ptSelf;
// The same for lava alone: lava's own texture is made brighter, the other lights keep theirs.
float ptLava;

// Only pixels with the terrain marker count, and only for those is the depth read.
vec3 farEnergy(vec4 src, ivec2 p, ivec2 size) {
    if (src.a >= -0.015625) return vec3(0.0);
    float d = viewDistance(p, size);
    return energy(src) * (1.0 - nearWeightAt(d)) * (1.0 + farRamp(d) * BloomParams.x);
}
float farSelf(vec4 src, ivec2 p, ivec2 size) {
    if (src.a >= -0.015625) return 0.0;
    return sourceWeight(src) * farRamp(viewDistance(p, size)) * BloomParams.x;
}
// A coarse glow level read with four taps half a texel apart: a smooth blob in place of the squares a single
// tap would show when a picture this small is stretched over the screen. A macro, so that no sampler is handed
// to a function (h = half a texel of that level).
#define PT_COARSE(level, h) (0.25 * (textureLod(level, texCoord + vec2( h.x,  h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2(-h.x,  h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2( h.x, -h.y), 0.0).rgb \
                                   + textureLod(level, texCoord + vec2(-h.x, -h.y), 0.0).rgb))
vec3 withBloom(vec3 sharp) {
    // The full-resolution compact cross is already collected from FXAA's cardinal taps.
    // We never darken the sharp picture. Radius does not grow with render distance.
    vec3 glow = textureLod(NearSampler, texCoord, 0.0).rgb * 0.65 + textureLod(WideSampler, texCoord, 0.0).rgb * 0.65
              + ptFarHalo * 0.15;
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
    glow *= BloomParams.x;
    // Against burning out, three things. A strong glow levels off instead of clipping (1 - e^-x is x for small x
    // and never passes 1). The light itself keeps its own look: most of the glow is left off the pixels that are
    // the light. And the glow is laid over the picture the way two slides are projected on one screen, so a bright
    // spot takes little of it and nothing goes past white.
    glow = 1.0 - exp(-glow);
    glow *= 1.0 - 0.8 * ptSelf;
    vec3 base = sharp * (1.0 + ptFarSelf);
    if (ptLava > 0.0) {
        // Lava glows by itself: up to three times as bright where it is dark, bending off towards white so that
        // the texture's pattern stays (c*g / (1 + c*(g-1)) is c for g = 1 and never passes 1).
        float g = 1.0 + 2.0 * ptLava * BloomParams.x;
        base = clamp(base, 0.0, 1.0);
        base = base * g / (1.0 + base * (g - 1.0));
    }
    return base + glow * (1.0 - clamp(base, 0.0, 1.0));
}
#endif


// The same sum as the game's vignette draw: the picture is multiplied by (1 - texture * colour), and a texel with
// no alpha changes nothing. The HUD has its top at the first row of the texture, the scene has its bottom at
// texCoord.y = 0, hence the turned y. Done before the rounding below, so the darkening is rounded once, with noise.
vec3 withVignette(vec3 color) {
    if (VignetteTint.a <= 0.0) {
        return color;
    }
    vec4 shade = textureLod(VignetteSampler, vec2(texCoord.x, 1.0 - texCoord.y), 0.0) * VignetteTint;
    if (shade.a == 0.0) {
        return color;
    }
    return color * (1.0 - clamp(shade.rgb, 0.0, 1.0));
}

// Presentation Tweaks: the result goes into an 8-bit working copy. Rounding it with a small noise (less than one
// brightness step) keeps the smooth gradients of a main picture with more colour depth (cbbg's 16-bit one);
// plain rounding would bring back the colour bands there. A value that already sits on an 8-bit step stays
// exactly as it is, so with an 8-bit main picture only the pixels this pass changed can differ, by one step.
// The vignette comes first: a darkening added after this step would be rounded again, without the noise.
vec4 roundToEightBits(vec4 color) {
    #ifdef PT_BLOOM
    // Glow is already spatially smooth; AA the sharp image and compose the two before vignette/dither.
    color.rgb = withBloom(color.rgb);
    if (color.a < 0.0) color.a = 1.0; // the private terrain marker must not escape to the HUD
#endif
    vec3 c = clamp(withVignette(color.rgb), 0.0, 1.0);
    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    return vec4(floor(c * 255.0 + noise) / 255.0, color.a);
}

const int FXAA_SEARCH_STEP_COUNT = 11;
const float FXAA_SEARCH_STEPS[FXAA_SEARCH_STEP_COUNT] = float[](
    1.0, 1.5,
    2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0,
    4.0, 8.0
);

vec2 clampUv(vec2 uv, vec2 texel) {
    vec2 halfTexel = texel * 0.5;
    return clamp(uv, halfTexel, vec2(1.0) - halfTexel);
}

vec4 sampleScene(vec2 uv, vec2 texel) {
    // Explicit LOD keeps every search tap in the same full-resolution image.
    return textureLod(InSampler, clampUv(uv, texel), 0.0);
}

float fxaaLuma(vec3 color) {
    // FXAA expects perceptually encoded display RGB, which Minecraft's final
    // scene target provides at this point in the frame.
    return dot(color, vec3(0.299, 0.587, 0.114));
}

float sampleLuma(vec2 uv, vec2 texel) {
    return fxaaLuma(sampleScene(uv, texel).rgb);
}

void main() {
    vec2 texel = 1.0 / max(InSize, vec2(1.0));
    vec2 posM = texCoord;

    vec4 colorM = sampleScene(posM, texel);
    float lumaM = fxaaLuma(colorM.rgb);
#ifdef PT_BLOOM
    // Reuse the four original FXAA cardinal taps for the bokeh. Fetch exact texels so
    // the negative marker is never interpolated with the alpha of neighbouring surfaces.
    ivec2 size = ivec2(InSize);
    ivec2 p = clamp(ivec2(texCoord * InSize), ivec2(0), size - 1);
    ivec2 pn = max(p - ivec2(0, 1), ivec2(0));
    ivec2 ps = min(p + ivec2(0, 1), size - 1);
    ivec2 pw = max(p - ivec2(1, 0), ivec2(0));
    ivec2 pe = min(p + ivec2(1, 0), size - 1);
    vec4 cn = texelFetch(InSampler, pn, 0);
    vec4 cs = texelFetch(InSampler, ps, 0);
    vec4 cw = texelFetch(InSampler, pw, 0);
    vec4 ce = texelFetch(InSampler, pe, 0);
    ptFarHalo = farEnergy(cn, pn, size) + farEnergy(cs, ps, size)
              + farEnergy(cw, pw, size) + farEnergy(ce, pe, size);
    // The pixel's own texel was read above for FXAA (a sample at the pixel centre), so this costs one depth read,
    // and only where the pixel is a tagged light.
    ptFarSelf = farSelf(colorM, p, size);
    ptSelf = colorM.a < -0.015625 ? sourceWeight(colorM) : 0.0;
    ptLava = isLava(colorM) ? ptSelf : 0.0;
    if (BloomParams.y < 0.5) {
        fragColor = roundToEightBits(colorM);
        return;
    }
    float lumaN = fxaaLuma(cn.rgb);
    float lumaS = fxaaLuma(cs.rgb);
    float lumaW = fxaaLuma(cw.rgb);
    float lumaE = fxaaLuma(ce.rgb);
#else
    float lumaN = sampleLuma(posM + vec2(0.0, -texel.y), texel);
    float lumaS = sampleLuma(posM + vec2(0.0, texel.y), texel);
    float lumaW = sampleLuma(posM + vec2(-texel.x, 0.0), texel);
    float lumaE = sampleLuma(posM + vec2(texel.x, 0.0), texel);
#endif

    float rangeMax = max(lumaM, max(max(lumaN, lumaS), max(lumaW, lumaE)));
    float rangeMin = min(lumaM, min(min(lumaN, lumaS), min(lumaW, lumaE)));
    float lumaRange = rangeMax - rangeMin;
    if (lumaRange < max(EdgeThresholdMin, rangeMax * EdgeThreshold)) {
        fragColor = roundToEightBits(colorM);
        return;
    }

    float lumaNW = sampleLuma(posM + vec2(-texel.x, -texel.y), texel);
    float lumaNE = sampleLuma(posM + vec2(texel.x, -texel.y), texel);
    float lumaSW = sampleLuma(posM + vec2(-texel.x, texel.y), texel);
    float lumaSE = sampleLuma(posM + vec2(texel.x, texel.y), texel);

    float lumaNS = lumaN + lumaS;
    float lumaWE = lumaW + lumaE;
    float edgeHorz1 = (-2.0 * lumaM) + lumaNS;
    float edgeVert1 = (-2.0 * lumaM) + lumaWE;
    float edgeHorz2 = (-2.0 * lumaE) + lumaNE + lumaSE;
    float edgeVert2 = (-2.0 * lumaN) + lumaNW + lumaNE;
    float edgeHorz3 = (-2.0 * lumaW) + lumaNW + lumaSW;
    float edgeVert3 = (-2.0 * lumaS) + lumaSW + lumaSE;
    float edgeHorz = abs(edgeHorz3) + 2.0 * abs(edgeHorz1) + abs(edgeHorz2);
    float edgeVert = abs(edgeVert3) + 2.0 * abs(edgeVert1) + abs(edgeVert2);
    bool horzSpan = edgeHorz >= edgeVert;

    // Estimate isolated subpixel aliasing with the reference 3x3 low-pass
    // polynomial.  The result remains in [0, 1], unlike the old overdriven
    // blend, so fine texture detail is retained.
    float subpixA = (lumaNS + lumaWE) * 2.0
        + lumaNW + lumaNE + lumaSW + lumaSE;
    float subpixB = (subpixA / 12.0) - lumaM;
    float subpixC = clamp(abs(subpixB) / max(lumaRange, 1e-6), 0.0, 1.0);
    float subpixD = (-2.0 * subpixC) + 3.0;
    float subpixE = subpixC * subpixC;
    float subpixF = subpixD * subpixE;
    float subpixelOffset = subpixF * subpixF * clamp(SubpixelBlend, 0.0, 1.0);

    // Choose the highest-contrast pair perpendicular to the edge.
    float pairLumaN = horzSpan ? lumaN : lumaW;
    float pairLumaS = horzSpan ? lumaS : lumaE;
    float gradientN = pairLumaN - lumaM;
    float gradientS = pairLumaS - lumaM;
    bool pairN = abs(gradientN) >= abs(gradientS);
    float gradient = max(abs(gradientN), abs(gradientS));
    float pairedLuma = pairN ? pairLumaN : pairLumaS;
    float pairAverage = 0.5 * (lumaM + pairedLuma);

    float lengthSign = horzSpan ? texel.y : texel.x;
    if (pairN) {
        lengthSign = -lengthSign;
    }

    vec2 posB = posM;
    if (horzSpan) {
        posB.y += 0.5 * lengthSign;
    } else {
        posB.x += 0.5 * lengthSign;
    }

    // Search along the edge using FXAA Quality preset 28. Bilinear sampling
    // at the pair midpoint is intentional and part of the reference method.
    vec2 edgeStep = horzSpan ? vec2(texel.x, 0.0) : vec2(0.0, texel.y);
    vec2 posN = posB - edgeStep * FXAA_SEARCH_STEPS[0];
    vec2 posP = posB + edgeStep * FXAA_SEARCH_STEPS[0];
    float gradientThreshold = gradient * 0.25;
    float lumaEndN = 0.0;
    float lumaEndP = 0.0;
    bool doneN = false;
    bool doneP = false;

    // The reference preset samples P0..P9 and, if still unfinished, advances
    // by the final P10 distance before measuring the bounded span.
    for (int i = 0; i < FXAA_SEARCH_STEP_COUNT - 1; ++i) {
        if (!doneN) {
            lumaEndN = sampleLuma(posN, texel) - pairAverage;
            doneN = abs(lumaEndN) >= gradientThreshold;
        }
        if (!doneP) {
            lumaEndP = sampleLuma(posP, texel) - pairAverage;
            doneP = abs(lumaEndP) >= gradientThreshold;
        }
        if (doneN && doneP) {
            break;
        }
        float nextStep = FXAA_SEARCH_STEPS[i + 1];
        if (!doneN) {
            posN -= edgeStep * nextStep;
        }
        if (!doneP) {
            posP += edgeStep * nextStep;
        }
    }

    float distanceN = horzSpan ? (posM.x - posN.x) : (posM.y - posN.y);
    float distanceP = horzSpan ? (posP.x - posM.x) : (posP.y - posM.y);
    float spanLength = max(distanceN + distanceP, 1e-6);
    bool directionN = distanceN < distanceP;
    bool centerBelowPair = (lumaM - pairAverage) < 0.0;
    bool goodSpanN = (lumaEndN < 0.0) != centerBelowPair;
    bool goodSpanP = (lumaEndP < 0.0) != centerBelowPair;
    bool goodSpan = directionN ? goodSpanN : goodSpanP;
    float edgeOffset = goodSpan
        ? 0.5 - min(distanceN, distanceP) / spanLength
        : 0.0;

    // The geometric edge resolve is bounded to half a pixel. The standard
    // subpixel term may reach the configured 0.75-pixel quality default for
    // isolated single-pixel aliasing, exactly as in FXAA Quality 3.11.
    float pixelOffset = max(edgeOffset, subpixelOffset);
    if (horzSpan) {
        posM.y += pixelOffset * lengthSign;
    } else {
        posM.x += pixelOffset * lengthSign;
    }

    vec4 resolved = sampleScene(posM, texel);
    fragColor = roundToEightBits(vec4(resolved.rgb, colorM.a));
}
