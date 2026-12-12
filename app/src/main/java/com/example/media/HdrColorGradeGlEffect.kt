package com.example.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.model.ColorGradeSettings
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

@OptIn(UnstableApi::class)
class HdrColorGradeGlEffect(
    private val settingsRef: AtomicReference<ColorGradeSettings>,
    private val alwaysKeepPipelineActive: Boolean
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return HdrColorGradeShaderProgram(useHdr, settingsRef)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        if (alwaysKeepPipelineActive) return false
        val s = settingsRef.get()
        return abs(s.brightness) < 0.005f &&
            abs(s.contrast) < 0.005f &&
            abs(s.saturation) < 0.005f &&
            s.sharpness < 0.01f &&
            s.hdrDepth < 0.01f &&
            s.blueTealTone < 0.01f &&
            s.crimsonGlow < 0.01f &&
            s.vignette < 0.01f
    }
}

@OptIn(UnstableApi::class)
private class HdrColorGradeShaderProgram(
    useHdr: Boolean,
    private val settingsRef: AtomicReference<ColorGradeSettings>
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private val glProgram: GlProgram
    private var videoWidth = 1280
    private var videoHeight = 720

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        videoWidth = inputWidth.coerceAtLeast(1)
        videoHeight = inputHeight.coerceAtLeast(1)
        return Size(videoWidth, videoHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val s = settingsRef.get()
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1.25f / videoWidth.toFloat(), 1.25f / videoHeight.toFloat())
            )
            glProgram.setFloatUniform("uBrightness", s.brightness)
            glProgram.setFloatUniform("uContrast", s.contrast)
            glProgram.setFloatUniform("uSaturation", s.saturation)
            glProgram.setFloatUniform("uSharpness", s.sharpness)
            glProgram.setFloatUniform("uHdrDepth", s.hdrDepth)
            glProgram.setFloatUniform("uBlueTeal", s.blueTealTone)
            glProgram.setFloatUniform("uCrimsonGlow", s.crimsonGlow)
            glProgram.setFloatUniform("uVignette", s.vignette)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uSharpness;
            uniform float uHdrDepth;
            uniform float uBlueTeal;
            uniform float uCrimsonGlow;
            uniform float uVignette;
            varying vec2 vTexCoord;

            float luminance(vec3 c) {
                return dot(c, vec3(0.2126, 0.7152, 0.0722));
            }

            void main() {
                vec2 uv = clamp(vTexCoord, vec2(0.001), vec2(0.999));
                vec4 centerSample = texture2D(uTexSampler, uv);
                vec3 col = centerSample.rgb;

                // 1. 4K Clarity / Unsharp Mask + Soft Skin Highlight Protection
                if (uSharpness > 0.01 || uHdrDepth > 0.01) {
                    vec2 dx = vec2(uTexelSize.x, 0.0);
                    vec2 dy = vec2(0.0, uTexelSize.y);
                    vec3 n = texture2D(uTexSampler, clamp(uv + dy, vec2(0.001), vec2(0.999))).rgb;
                    vec3 s = texture2D(uTexSampler, clamp(uv - dy, vec2(0.001), vec2(0.999))).rgb;
                    vec3 e = texture2D(uTexSampler, clamp(uv + dx, vec2(0.001), vec2(0.999))).rgb;
                    vec3 w = texture2D(uTexSampler, clamp(uv - dx, vec2(0.001), vec2(0.999))).rgb;
                    vec3 d1 = texture2D(uTexSampler, clamp(uv + dx * 2.0 + dy * 2.0, vec2(0.001), vec2(0.999))).rgb;
                    vec3 d2 = texture2D(uTexSampler, clamp(uv - dx * 2.0 - dy * 2.0, vec2(0.001), vec2(0.999))).rgb;

                    vec3 blurFine = (n + s + e + w) * 0.25;
                    vec3 detail = col - blurFine;

                    // Crisp 4K unsharp boost (stronger on eyes/hair edges)
                    float detailEnergy = length(detail);
                    float edgeBoost = smoothstep(0.015, 0.14, detailEnergy);
                    col = col + detail * (uSharpness * (0.65 + 0.75 * edgeBoost));

                    // Wide local HDR contrast (Alight Motion HDR CC crisp pop)
                    vec3 blurWide = (n + s + e + w + d1 + d2) / 6.0;
                    float lumaCenter = luminance(col);
                    float lumaWide = luminance(blurWide);
                    float localContrast = (lumaCenter - lumaWide) * (uHdrDepth * 0.85);
                    col += vec3(localContrast);
                }

                // 2. HDR Tone Curve (Shadow recovery + glossy highlights + deep blacks)
                if (uHdrDepth > 0.01) {
                    float l = luminance(clamp(col, 0.0, 1.0));
                    float shadowLift = pow(max(1.0 - l, 0.0001), 2.4) * 0.14 * uHdrDepth;
                    float highlightGloss = pow(max(l, 0.0001), 2.2) * 0.12 * uHdrDepth;
                    vec3 sCurve = col * col * (3.0 - 2.0 * clamp(col, 0.0, 1.0));
                    col = mix(col, sCurve, clamp(uHdrDepth * 0.42, 0.0, 0.65));
                    col = col + vec3(shadowLift) + vec3(highlightGloss);
                }

                // 3. Alight Motion HDR & Blue Split-Tone
                if (uBlueTeal > 0.01) {
                    float l = luminance(clamp(col, 0.0, 1.0));
                    float shadowMask = smoothstep(0.68, 0.04, l);
                    vec3 tealShadowTint = vec3(-0.08, 0.05, 0.19) * (uBlueTeal * shadowMask);
                    vec3 coolHighlight = vec3(-0.04, 0.02, 0.08) * (uBlueTeal * (1.0 - shadowMask));
                    col += tealShadowTint + coolHighlight;
                    // Dampen muddy yellows toward cool cyan-teal
                    float greenDominance = max(col.g - col.r, 0.0);
                    col.b += greenDominance * 0.35 * uBlueTeal;
                }

                // 4. Alight Motion HDR Red/Crimson Glow Pop
                if (uCrimsonGlow > 0.01) {
                    float l = luminance(clamp(col, 0.0, 1.0));
                    float redDominance = clamp((col.r - max(col.g, col.b)) * 2.4, 0.0, 1.0);
                    // Boost lips/red accents & warm skin luminance
                    col.r += redDominance * 0.24 * uCrimsonGlow;
                    col.g -= redDominance * 0.06 * uCrimsonGlow;
                    // Desaturate non-red greens/backgrounds into cool teal mood
                    float bgMask = (1.0 - redDominance) * smoothstep(0.85, 0.15, l);
                    float bgLuma = luminance(col);
                    vec3 coolBg = mix(vec3(bgLuma), vec3(bgLuma * 0.85, bgLuma * 1.04, bgLuma * 1.08), 0.72);
                    col = mix(col, coolBg, bgMask * uCrimsonGlow * 0.58);
                    // Luminous highlight bloom feel
                    float glowMask = pow(max(l, 0.0001), 2.5);
                    col += vec3(0.16, 0.12, 0.13) * (glowMask * uCrimsonGlow);
                }

                // 5. Brightness, Contrast & Saturation
                col += vec3(uBrightness);
                float contrastFactor = 1.0 + uContrast;
                col = (col - 0.5) * contrastFactor + 0.5;
                float finalLuma = luminance(clamp(col, 0.0, 1.0));
                col = mix(vec3(finalLuma), col, 1.0 + uSaturation);

                // 6. Subtle Dark Cinematic Vignette
                if (uVignette > 0.01) {
                    vec2 centered = uv - vec2(0.5);
                    float dist = dot(centered, centered);
                    float vig = clamp(1.0 - dist * (uVignette * 2.15), 0.22, 1.0);
                    col *= vig;
                }

                gl_FragColor = vec4(clamp(col, 0.0, 1.0), centerSample.a);
            }
        """
    }
}
