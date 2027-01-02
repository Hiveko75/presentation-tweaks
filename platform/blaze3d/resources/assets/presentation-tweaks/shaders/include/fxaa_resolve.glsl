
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

// Minecraft 1.21.1 writes the result into a picture as fine as the main one and lets the game draw the vignette
// itself. It sets PT_KEEP_PRECISION, which leaves out the vignette and the rounding here.
#ifndef PT_KEEP_PRECISION
// Presentation Tweaks: the game's vignette, taken over from the HUD (see FxaaVignette.java). VignetteSampler is the
// texture the game would have drawn it with and VignetteTint that draw's colour; the tint is all zero in a frame
// without a vignette, and the texture is not read then.
uniform sampler2D VignetteSampler;

layout(std140) uniform FxaaVignette {
    vec4 VignetteTint;
};
#endif

in vec2 texCoord;
out vec4 fragColor;

#ifdef PT_BLOOM
// The four blur levels, already added up at quarter size by bloom_combine.fsh.
uniform sampler2D GlowSampler;

vec3 ptFarHalo;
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
#define PT_CUBIC(level, off, part) mix(mix(textureLod(level, off.yw, 0.0).rgb, textureLod(level, off.xw, 0.0).rgb, part.x), mix(textureLod(level, off.yz, 0.0).rgb, textureLod(level, off.xz, 0.0).rgb, part.x), part.y)
// How much this pixel itself is brightened as a far light: 0 = not at all, 1 = twice as bright (one stop).
float ptFarSelf;

// Only pixels with a marker count, and only for those is the depth read. The sun and the moon are no far lights.
vec4 farEnergy(vec4 src, ivec2 p, ivec2 size, bool neighbour) {
    if (!isSource(src)) return vec4(0.0);
    float d = viewDistance(p, size);
    float farWeight = 1.0 - nearWeightAt(d);
    // Carry coverage with the halo. A faint or covered neighbour counts only in proportion to its mark.
    return vec4(energy(src) * (1.0 + farRamp(d) * BloomParams.x), neighbour ? min(sourceWeight(src), 1.0) : 0.0) * farWeight;
}
void farLight(vec4 src, ivec2 p, ivec2 size, vec4 vertical, vec4 horizontal) {
    ptFarHalo = vertical.rgb + horizontal.rgb;
    ptFarSelf = 0.0;
    if (!isSource(src)) return;
    // A narrow strip keeps its boost. When a second column appears, even the ends now have light on
    // both axes. Reduce the extra brightness and the halo falling back onto the strip together.
    // The outer halo, isolated dots and the underlying scene stay intact.
    float visibility = min(sourceWeight(src), 1.0);
    float overlap = min(1.0, min(vertical.a, horizontal.a)) * visibility;
    ptFarHalo *= 1.0 - 0.5 * overlap;
    ptFarSelf = visibility * farRamp(viewDistance(p, size)) * BloomParams.x * (1.0 - 0.75 * overlap);
}
vec3 withBloom(vec3 sharp) {
    // One read of the combined glow (near and wide levels, and the two coarse ones by the width setting; see
    // bloom_combine.fsh), where this pass used to read the four levels ten times per pixel. The far lights' compact
    // cross is at full resolution and already collected from FXAA's cardinal taps.
    // We never darken the sharp picture. Radius does not grow with render distance.
    vec3 glow;
    if ((texCoord.x < 0.5 ? BloomMore.y : BloomMore.z) > 5.5) {
        // Test chain 6: the quarter-size glow is stretched over the screen with the curve too (four reads, not one).
        vec4 off;
        vec2 part;
        ptCubicTaps(texCoord, vec2(textureSize(GlowSampler, 0)), off, part);
        glow = PT_CUBIC(GlowSampler, off, part);
    } else {
        glow = textureLod(GlowSampler, texCoord, 0.0).rgb;
    }
    glow += ptFarHalo * 0.15;
    glow *= BloomParams.x;
    // Against burning out, two things. A strong glow levels off instead of clipping, at three quarters of full
    // brightness, and it does so on its strongest channel, so the glow keeps the colour of its light and does not
    // turn white. And it is laid over the picture the way two slides are projected on one screen: a bright spot
    // takes little of it and nothing goes past white.
    // Every pixel takes the glow the same way, a light's own pixels too. With one rule for all, a light can never
    // be darker than the glow beside it, and smoothing the edges before or after the glow gives the same picture
    // (the sum is a straight-line change of the sharp colour, and the glow is the same for neighbouring pixels).
    float top = max(glow.r, max(glow.g, glow.b));
    if (top > 1e-5) glow *= 0.75 * (1.0 - exp(-top / 0.75)) / top;
    vec3 base = sharp * (1.0 + ptFarSelf);
    return base + glow * (1.0 - clamp(base, 0.0, 1.0));
}
#endif


#ifndef PT_KEEP_PRECISION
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
#endif

// Presentation Tweaks: the result goes into an 8-bit working copy. Rounding it with a small noise (less than one
// brightness step) keeps the smooth gradients of a main picture with more colour depth (cbbg's 16-bit one);
// plain rounding would bring back the colour bands there. A value that already sits on an 8-bit step stays
// exactly as it is, so with an 8-bit main picture only the pixels this pass changed can differ, by one step.
// The vignette comes first: a darkening added after this step would be rounded again, without the noise.
vec4 roundToEightBits(vec4 color) {
    #ifdef PT_BLOOM
    // Glow is already spatially smooth; AA the sharp image and compose the two before vignette/dither.
    color.rgb = withBloom(color.rgb);
    // The split view of the test setting: a thin line where the two blur chains meet.
    if (BloomMore.w > 0.5 && abs(texCoord.x - 0.5) * InSize.x < 1.0) color.rgb = mix(color.rgb, vec3(1.0), 0.6);
    if (color.a < 0.0 || color.a > 1.0) color.a = 1.0; // the private terrain markers must not escape to the HUD
#endif
    color.rgb = withHalo(color.rgb, texCoord);
#ifdef PT_KEEP_PRECISION
    return color;
#else
    vec3 c = clamp(withVignette(color.rgb), 0.0, 1.0);
    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    return vec4(floor(c * 255.0 + noise) / 255.0, color.a);
#endif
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
    // a marker is never interpolated with the alpha of neighbouring surfaces.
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
    // The dots of far lights have a switch of their own. Off: a light beyond about 60 blocks, where the wide glow
    // has faded out, is drawn as it is, and its depth is not read here.
    if (BloomMore.x > 0.5) {
        // Clamping at the edge repeats the centre colour. Only distinct texels count towards overlap.
        vec4 vertical = farEnergy(cn, pn, size, pn.y != p.y) + farEnergy(cs, ps, size, ps.y != p.y);
        vec4 horizontal = farEnergy(cw, pw, size, pw.x != p.x) + farEnergy(ce, pe, size, pe.x != p.x);
        // The pixel's own mark is read from its exact texel too, like the four neighbours': the sample FXAA uses is
        // a filtered one, and a mark mixed from two texels of different kinds would decode as something neither is.
        farLight(texelFetch(InSampler, p, 0), p, size, vertical, horizontal);
    } else {
        ptFarHalo = vec3(0.0);
        ptFarSelf = 0.0;
    }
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
