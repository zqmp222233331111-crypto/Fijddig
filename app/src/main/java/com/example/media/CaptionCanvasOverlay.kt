package com.example.media

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.CanvasOverlay
import com.example.model.AutoCaptionItem
import com.example.model.CaptionAnimationStyle
import com.example.model.CaptionOverlayConfig
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
class CaptionCanvasOverlay(
    private val configRef: AtomicReference<CaptionOverlayConfig>,
    private val baseOffsetMs: Long
) : CanvasOverlay(/* useInputFrameSize = */ true) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val config = configRef.get()
        val width = canvas.width.toFloat().coerceAtLeast(1f)
        val height = canvas.height.toFloat().coerceAtLeast(1f)
        val minDim = minOf(width, height)

        // 1. Optional Custom Title / Hook / Watermark Text
        val customText = config.customTextOverlay.text.trim()
        if (customText.isNotEmpty()) {
            drawCustomBannerText(
                canvas = canvas,
                width = width,
                height = height,
                minDim = minDim,
                text = customText,
                colorArgb = config.customTextOverlay.color.argb,
                posYNorm = config.customTextOverlay.positionYNormalized,
                scale = config.customTextOverlay.scale
            )
        }

        // 2. Animated Auto Captions
        if (!config.captionsEnabled || config.captions.isEmpty()) return

        val currentMs = baseOffsetMs + (presentationTimeUs / 1000L)
        val activeCaption = config.captions.firstOrNull {
            currentMs >= it.startMs && currentMs <= it.endMs
        } ?: return

        drawAnimatedCaption(
            canvas = canvas,
            width = width,
            height = height,
            minDim = minDim,
            caption = activeCaption,
            currentMs = currentMs,
            style = config.style,
            captionScale = config.captionScale,
            captionPosY = config.captionPositionY
        )
    }

    private fun drawCustomBannerText(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        text: String,
        colorArgb: Int,
        posYNorm: Float,
        scale: Float
    ) {
        val textSize = (minDim * 0.048f * scale).coerceIn(20f, 110f)
        fillPaint.shader = null
        fillPaint.clearShadowLayer()
        fillPaint.textSize = textSize
        fillPaint.color = colorArgb

        strokePaint.textSize = textSize
        strokePaint.strokeWidth = textSize * 0.16f
        strokePaint.color = Color.argb(225, 10, 12, 18)

        val lines = wrapText(text, fillPaint, width * 0.86f)
        val lineHeight = textSize * 1.25f
        val startY = (height * posYNorm) - ((lines.size - 1) * lineHeight * 0.5f)

        lines.forEachIndexed { idx, line ->
            val lineW = fillPaint.measureText(line)
            val x = (width - lineW) * 0.5f
            val y = startY + idx * lineHeight
            canvas.drawText(line, x, y, strokePaint)
            canvas.drawText(line, x, y, fillPaint)
        }
    }

    private fun drawAnimatedCaption(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        caption: AutoCaptionItem,
        currentMs: Long,
        style: CaptionAnimationStyle,
        captionScale: Float,
        captionPosY: Float
    ) {
        val words = caption.text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return

        val durationMs = (caption.endMs - caption.startMs).coerceAtLeast(1L).toFloat()
        val elapsedMs = (currentMs - caption.startMs).coerceAtLeast(0L).toFloat()
        val progress = (elapsedMs / durationMs).coerceIn(0f, 1f)
        val enterProgress = (elapsedMs / 150f).coerceIn(0f, 1f)
        val bounceScale = 0.78f + 0.22f * sin(enterProgress * Math.PI * 0.65).toFloat()
            .coerceIn(0f, 1.08f)

        val baseTextSize = (minDim * 0.058f * captionScale).coerceIn(22f, 132f)
        fillPaint.shader = null
        fillPaint.clearShadowLayer()
        fillPaint.textSize = baseTextSize
        strokePaint.textSize = baseTextSize
        strokePaint.strokeWidth = baseTextSize * 0.18f

        val activeWordIdx = (progress * words.size).toInt().coerceIn(0, words.lastIndex)

        // Typewriter only reveals words up to current progress
        val visibleWords = if (style == CaptionAnimationStyle.DARK_PILL_TYPEWRITER) {
            val revealCount = ((progress * words.size) + 1f).toInt().coerceIn(1, words.size)
            words.take(revealCount)
        } else {
            words
        }

        val maxLineWidth = width * 0.86f
        val wrappedLines = wrapWords(visibleWords, fillPaint, maxLineWidth)
        val lineHeight = baseTextSize * 1.28f
        val blockHeight = wrappedLines.size * lineHeight

        var centerY = height * captionPosY
        if (style == CaptionAnimationStyle.CYBER_BOX_SLIDE) {
            val slideOffset = (1f - enterProgress) * (minDim * 0.045f)
            centerY += slideOffset
        }

        val maxMeasuredWidth = wrappedLines.maxOfOrNull { lineWords ->
            fillPaint.measureText(lineWords.joinToString(" ") { it.second })
        } ?: 0f

        canvas.save()
        if (style == CaptionAnimationStyle.HORMOZI_KARAOKE ||
            style == CaptionAnimationStyle.NEON_GLOW_POP ||
            style == CaptionAnimationStyle.FIRE_GRADIENT_BOUNCE ||
            style == CaptionAnimationStyle.YELLOW_COMIC_BOLD ||
            style == CaptionAnimationStyle.RAINBOW_WORD_BURST
        ) {
            canvas.scale(bounceScale, bounceScale, width * 0.5f, centerY)
        }

        val padX = baseTextSize * 0.55f
        val padY = baseTextSize * 0.36f
        val topY = centerY - blockHeight * 0.5f

        when (style) {
            CaptionAnimationStyle.DARK_PILL_TYPEWRITER -> {
                val rect = RectF(
                    width * 0.5f - maxMeasuredWidth * 0.5f - padX,
                    topY - baseTextSize * 0.25f,
                    width * 0.5f + maxMeasuredWidth * 0.5f + padX,
                    topY + blockHeight + padY * 0.6f
                )
                boxPaint.color = Color.argb(208, 12, 16, 26)
                canvas.drawRoundRect(rect, baseTextSize * 0.48f, baseTextSize * 0.48f, boxPaint)
            }
            CaptionAnimationStyle.CYBER_BOX_SLIDE -> {
                val alpha = (enterProgress * 225).roundToInt().coerceIn(0, 225)
                val rect = RectF(
                    width * 0.5f - maxMeasuredWidth * 0.5f - padX,
                    topY - baseTextSize * 0.25f,
                    width * 0.5f + maxMeasuredWidth * 0.5f + padX,
                    topY + blockHeight + padY * 0.6f
                )
                boxPaint.color = Color.argb(alpha, 10, 20, 34)
                canvas.drawRoundRect(rect, baseTextSize * 0.32f, baseTextSize * 0.32f, boxPaint)
                borderPaint.strokeWidth = (baseTextSize * 0.08f).coerceAtLeast(3f)
                borderPaint.color = Color.argb(245, 34, 211, 238)
                canvas.drawRoundRect(rect, baseTextSize * 0.32f, baseTextSize * 0.32f, borderPaint)
            }
            CaptionAnimationStyle.NEON_GLOW_POP -> {
                fillPaint.setShadowLayer(baseTextSize * 0.38f, 0f, 0f, Color.rgb(34, 211, 238))
            }
            CaptionAnimationStyle.MINIMAL_WHITE_FADE -> {
                val alpha = (enterProgress * 255).roundToInt().coerceIn(0, 255)
                fillPaint.setShadowLayer(baseTextSize * 0.22f, 0f, baseTextSize * 0.08f, Color.argb(alpha, 0, 0, 0))
            }
            else -> Unit
        }

        val rainbowColors = intArrayOf(
            Color.rgb(250, 204, 21),
            Color.rgb(34, 211, 238),
            Color.rgb(251, 113, 133),
            Color.rgb(52, 211, 153)
        )

        wrappedLines.forEachIndexed { lineIdx, indexedWords ->
            val lineText = indexedWords.joinToString(" ") { it.second }
            val lineWidth = fillPaint.measureText(lineText)
            var cursorX = (width - lineWidth) * 0.5f
            val baselineY = topY + (lineIdx + 0.85f) * lineHeight
            val spaceW = fillPaint.measureText(" ")

            indexedWords.forEach { (wordIdx, word) ->
                val wordW = fillPaint.measureText(word)
                val isActive = wordIdx == activeWordIdx

                when (style) {
                    CaptionAnimationStyle.HORMOZI_KARAOKE -> {
                        if (isActive) {
                            val pillRect = RectF(
                                cursorX - baseTextSize * 0.14f,
                                baselineY - baseTextSize * 0.92f,
                                cursorX + wordW + baseTextSize * 0.14f,
                                baselineY + baseTextSize * 0.22f
                            )
                            boxPaint.color = Color.rgb(250, 204, 21)
                            canvas.drawRoundRect(pillRect, baseTextSize * 0.22f, baseTextSize * 0.22f, boxPaint)
                            fillPaint.color = Color.rgb(15, 23, 42)
                            canvas.drawText(word, cursorX, baselineY, fillPaint)
                        } else {
                            strokePaint.color = Color.rgb(10, 12, 18)
                            fillPaint.color = Color.WHITE
                            canvas.drawText(word, cursorX, baselineY, strokePaint)
                            canvas.drawText(word, cursorX, baselineY, fillPaint)
                        }
                    }

                    CaptionAnimationStyle.RAINBOW_WORD_BURST -> {
                        strokePaint.color = Color.rgb(10, 12, 18)
                        fillPaint.color = if (isActive) {
                            rainbowColors[wordIdx % rainbowColors.size]
                        } else {
                            Color.WHITE
                        }
                        if (isActive) {
                            canvas.save()
                            canvas.scale(1.12f, 1.12f, cursorX + wordW * 0.5f, baselineY - baseTextSize * 0.35f)
                            canvas.drawText(word, cursorX, baselineY, strokePaint)
                            canvas.drawText(word, cursorX, baselineY, fillPaint)
                            canvas.restore()
                        } else {
                            canvas.drawText(word, cursorX, baselineY, strokePaint)
                            canvas.drawText(word, cursorX, baselineY, fillPaint)
                        }
                    }

                    CaptionAnimationStyle.YELLOW_COMIC_BOLD -> {
                        strokePaint.color = Color.BLACK
                        fillPaint.color = if (isActive) Color.rgb(253, 224, 71) else Color.rgb(250, 204, 21)
                        canvas.drawText(word, cursorX, baselineY, strokePaint)
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                    }

                    CaptionAnimationStyle.NEON_GLOW_POP -> {
                        strokePaint.color = Color.rgb(6, 18, 32)
                        fillPaint.color = if (isActive) Color.rgb(103, 232, 249) else Color.WHITE
                        canvas.drawText(word, cursorX, baselineY, strokePaint)
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                    }

                    CaptionAnimationStyle.FIRE_GRADIENT_BOUNCE -> {
                        strokePaint.color = Color.rgb(18, 8, 12)
                        fillPaint.shader = LinearGradient(
                            cursorX,
                            baselineY - baseTextSize,
                            cursorX,
                            baselineY,
                            Color.rgb(253, 224, 71),
                            Color.rgb(244, 63, 94),
                            Shader.TileMode.CLAMP
                        )
                        canvas.drawText(word, cursorX, baselineY, strokePaint)
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                        fillPaint.shader = null
                    }

                    CaptionAnimationStyle.DARK_PILL_TYPEWRITER -> {
                        fillPaint.color = if (isActive) Color.rgb(56, 189, 248) else Color.WHITE
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                    }

                    CaptionAnimationStyle.CYBER_BOX_SLIDE -> {
                        fillPaint.color = if (isActive) Color.rgb(34, 211, 238) else Color.rgb(241, 245, 249)
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                    }

                    CaptionAnimationStyle.MINIMAL_WHITE_FADE -> {
                        val alpha = (enterProgress * 255).roundToInt().coerceIn(0, 255)
                        fillPaint.color = Color.argb(alpha, 255, 255, 255)
                        canvas.drawText(word, cursorX, baselineY, fillPaint)
                    }
                }

                cursorX += wordW + spaceW
            }
        }

        canvas.restore()
    }

    private fun wrapWords(
        words: List<String>,
        paint: Paint,
        maxWidth: Float
    ): List<List<Pair<Int, String>>> {
        val lines = mutableListOf<MutableList<Pair<Int, String>>>()
        var currentLine = mutableListOf<Pair<Int, String>>()
        words.forEachIndexed { idx, word ->
            val candidate = (currentLine.map { it.second } + word).joinToString(" ")
            if (currentLine.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                lines.add(currentLine)
                currentLine = mutableListOf(idx to word)
            } else {
                currentLine.add(idx to word)
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = ""
        for (w in words) {
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (current.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                lines.add(current)
                current = w
            } else {
                current = candidate
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }
}
