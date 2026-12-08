package id.zayi.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.KbPage
import id.zayi.keyboard.data.LETTER_ROWS
import id.zayi.keyboard.data.LONG_PRESS
import id.zayi.keyboard.data.NUMBER_ROW
import id.zayi.keyboard.data.SYMBOL_ROWS
import id.zayi.keyboard.data.SYMBOL2_ROWS
import id.zayi.keyboard.data.EMOJI_ROWS
import id.zayi.keyboard.data.arcOffset
import id.zayi.keyboard.data.boardSpan
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.splitHalf
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

sealed interface KeyAction {
    data class Text(val text: String) : KeyAction
    data object Delete : KeyAction
    data object DeleteWord : KeyAction
    data object Enter : KeyAction
    data object Shift : KeyAction
    data object Space : KeyAction
    data class CursorMove(val delta: Int) : KeyAction
    data class Page(val page: KbPage) : KeyAction
    data object CycleMode : KeyAction
    data class SetSplitVariant(val index: Int) : KeyAction
    data object CycleLanguage : KeyAction
    data object Hide : KeyAction
    data object OpenSettings : KeyAction
    data class Suggestion(val index: Int) : KeyAction
    data object Voice : KeyAction
    data class Glide(val path: String) : KeyAction
    data class Paste(val text: String) : KeyAction
    data object ClearClips : KeyAction
    data object Expand : KeyAction
}

private data class Key(
    val label: String,
    val action: KeyAction,
    val rect: RectF,
    val alt: String = "",
    val special: Boolean = false,
    val angle: Float = 0f,
)

/**
 * Custom-drawn ergonomic keyboard. Geometry follows the mode:
 * curved rows arc to the thumbs, split halves angle out with
 * a centre gap, one-hand boards shift to one thumb.
 */
class KeyboardView(context: Context) : View(context) {
    var listener: ((KeyAction) -> Unit)? = null
    var mode: KbMode = KbMode.CURVED
    var splitVariant: SplitVariant = SplitVariant.THUMB
    var page: KbPage = KbPage.LETTERS
    var shift: Int = 0 // 0 off, 1 once, 2 caps
    var numberRow: Boolean = true
    var keyScale: Float = 1f
    var suggestions: List<String> = emptyList()
    var langLabel: String = "EN+ID"
    var enterLabel: String = "↵"
    var keyPreview: Boolean = true
    var glideEnabled: Boolean = true
    var clips: List<String> = emptyList()

    private var keys: List<Key> = emptyList()
    private var toolbarHeightPx: Float = 0f
    private var pressed: Key? = null
    private var longPressKey: Key? = null
    private var altIndex: Int = 0
    private var downX = 0f
    private var downY = 0f
    private var swiped = false
    private val glidePath = mutableListOf<Char>()
    private val trail = mutableListOf<Pair<Float, Float>>()
    private var gliding = false
    private val handler = Handler(Looper.getMainLooper())
    private var repeatRunnable: Runnable? = null
    private var longRunnable: Runnable? = null

    // Palette follows system night mode. Measured WCAG pairs:
    // dark key text 11.47:1, alt hint 7.38:1, pressed 6.55:1;
    // light key text 15.78:1, alt hint 7.24:1, pressed 6.41:1.
    private val dark = (context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private fun paint(r: Int, g: Int, b: Int) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(r, g, b) }
    private val bg = if (dark) paint(20, 22, 26) else paint(232, 224, 208)
    private val keyPaint = if (dark) paint(44, 49, 58)
        else paint(255, 253, 248)
    private val specialPaint = if (dark) paint(28, 31, 37)
        else paint(226, 215, 194)
    private val pressedPaint = if (dark) paint(208, 138, 78)
        else paint(138, 75, 31)
    private val keyText = if (dark) Color.rgb(242, 240, 235)
        else Color.rgb(36, 33, 28)
    private val pressedText = if (dark) Color.rgb(26, 18, 8)
        else Color.rgb(255, 248, 238)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = keyText
        textAlign = Paint.Align.CENTER
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = if (dark) Color.rgb(58, 64, 74)
            else Color.rgb(214, 200, 174)
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = if (dark) Color.rgb(208, 138, 78)
            else Color.rgb(138, 75, 31)
        alpha = 170
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.rgb(201, 194, 180)
            else Color.rgb(92, 85, 74)
        textAlign = Paint.Align.CENTER
    }

    private fun rowCount(): Int {
        var n = when (page) {
            KbPage.LETTERS -> 3
            KbPage.SYMBOLS, KbPage.SYMBOLS2 -> 3
            KbPage.EMOJI -> 4
            KbPage.CLIPBOARD -> 4
        }
        if (page == KbPage.LETTERS && numberRow &&
            !(mode == KbMode.SPLIT &&
                splitVariant == SplitVariant.NUMPAD)) n++
        return n + 1 // bottom row
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val density = resources.displayMetrics.density
        val keyH = 52f * density * keyScale
        val toolbarH = if (mode == KbMode.SPLIT) 78f * density
            else 44f * density
        val shearPad = if (mode == KbMode.SPLIT)
            22f * density else 8f * density
        val h = (toolbarH + keyH * rowCount() + shearPad).toInt()
        setMeasuredDimension(w, h)
    }

    private fun layoutKeys() {
        val density = resources.displayMetrics.density
        val toolbarH = if (mode == KbMode.SPLIT) 78f * density
            else 44f * density
        toolbarHeightPx = toolbarH
        val keyH = 52f * density * keyScale
        val gap = 2.5f * density
        val (spanL, spanR) = boardSpan(mode)
        val boardL = width * spanL
        val boardW = width * (spanR - spanL)
        val out = mutableListOf<Key>()

        // Toolbar: mode | language | suggestions | clipboard,
        // voice, settings, hide. Fixed icon slots at right with
        // edge padding so nothing clips at 360px; suggestions
        // share the centre evenly.
        val pad = 6f * density
        val toolY = 5f * density
        val iconW = 38f * density
        val hideR = width - pad
        val gearR = hideR - iconW - gap
        val voiceR = gearR - iconW - gap
        val clipR = voiceR - iconW - gap
        if (mode == KbMode.SPLIT) {
            // Split toolbar, two clean rows: suggestions +
            // icons on top; mode / split-style picker /
            // language segmented row below. Nothing clips.
            val rowH = 34f * density
            val sugL = pad
            val sugR = clipR - iconW - gap * 2
            val sugW = (sugR - sugL) / 3f
            for (i in 0 until 3) {
                val label = suggestions.getOrNull(i).orEmpty()
                if (label.isNotEmpty()) {
                    out += Key(label, KeyAction.Suggestion(i),
                        RectF(sugL + sugW * i + gap, toolY,
                            sugL + sugW * (i + 1) - gap,
                            toolY + rowH), special = true)
                }
            }
            out += Key("📋", KeyAction.Page(
                if (page == KbPage.CLIPBOARD) KbPage.LETTERS
                else KbPage.CLIPBOARD),
                RectF(clipR - iconW, toolY, clipR, toolY + rowH),
                special = true)
            out += Key("🎤", KeyAction.Voice,
                RectF(voiceR - iconW, toolY, voiceR, toolY + rowH),
                special = true)
            out += Key("⚙", KeyAction.OpenSettings,
                RectF(gearR - iconW, toolY, gearR, toolY + rowH),
                special = true)
            out += Key("⌄", KeyAction.Hide,
                RectF(hideR - iconW, toolY, hideR, toolY + rowH),
                special = true)
            val pickY = toolY + rowH + gap * 2
            val pickH = 32f * density
            val segW = (width - pad * 2 - gap * 4) / 5f
            val segs: List<Pair<String, KeyAction>> = listOf(
                mode.short to KeyAction.CycleMode,
                "Thumb" to KeyAction.SetSplitVariant(0),
                "Docked" to KeyAction.SetSplitVariant(1),
                "Numpad" to KeyAction.SetSplitVariant(2),
                langLabel to KeyAction.CycleLanguage)
            segs.forEachIndexed { i, (label, action) ->
                val active = when (label) {
                    "Thumb" -> splitVariant == SplitVariant.THUMB
                    "Docked" -> splitVariant == SplitVariant.DOCKED
                    "Numpad" -> splitVariant == SplitVariant.NUMPAD
                    else -> false
                }
                out += Key(if (active) "● $label" else label,
                    action,
                    RectF(pad + i * (segW + gap), pickY,
                        pad + (i + 1) * segW + i * gap,
                        pickY + pickH), special = !active)
            }
        } else {
            val toolH = toolbarH - 8f * density
            val modeW = 62f * density
            val langW = 52f * density
            out += Key(mode.short, KeyAction.CycleMode,
                RectF(pad, toolY, pad + modeW, toolY + toolH),
                special = true)
            out += Key(langLabel, KeyAction.CycleLanguage,
                RectF(pad + modeW + gap, toolY,
                    pad + modeW + gap + langW, toolY + toolH),
                special = true)
            val sugL = pad + modeW + langW + gap * 3
            val sugR = clipR - iconW - gap * 2
            val sugW = (sugR - sugL) / 3f
            for (i in 0 until 3) {
                val label = suggestions.getOrNull(i).orEmpty()
                if (label.isNotEmpty()) {
                    out += Key(label, KeyAction.Suggestion(i),
                        RectF(sugL + sugW * i + gap, toolY,
                            sugL + sugW * (i + 1) - gap,
                            toolY + toolH), special = true)
                }
            }
            out += Key("📋", KeyAction.Page(
                if (page == KbPage.CLIPBOARD) KbPage.LETTERS
                else KbPage.CLIPBOARD),
                RectF(clipR - iconW, toolY, clipR, toolY + toolH),
                special = true)
            out += Key("🎤", KeyAction.Voice,
                RectF(voiceR - iconW, toolY, voiceR, toolY + toolH),
                special = true)
            out += Key("⚙", KeyAction.OpenSettings,
                RectF(gearR - iconW, toolY, gearR, toolY + toolH),
                special = true)
            out += Key("⌄", KeyAction.Hide,
                RectF(hideR - iconW, toolY, hideR, toolY + toolH),
                special = true)
        }

        // One-hand: expand arrow in the empty side strip.
        if (mode == KbMode.ONE_LEFT || mode == KbMode.ONE_RIGHT) {
            val stripL = if (mode == KbMode.ONE_LEFT) {
                width * 0.79f
            } else pad
            val stripR = if (mode == KbMode.ONE_LEFT) {
                width - pad
            } else width * 0.21f
            out += Key("⤢", KeyAction.Expand,
                RectF(stripL, toolbarH + 8f * density, stripR,
                    toolbarH + 52f * density), special = true)
        }

        val rows: List<List<Pair<String, KeyAction>>> = buildRows()
        rows.forEachIndexed { rowIdx, row ->
            val totalWeight = row.sumOf { weightOf(it.second) }
            var unit = 0.0
            val yBase = toolbarH + rowIdx * keyH
            for ((label, action) in row) {
                val wgt = weightOf(action)
                val x0f = (unit / totalWeight).toFloat()
                val x1f = ((unit + wgt) / totalWeight).toFloat()
                unit += wgt
                // True split: two independent halves anchored
                // to the left/right edges, clear empty centre
                // gap, each half sheared + keys rotated toward
                // its thumb. A key maps inside its own half
                // only; nothing stretches across the gap.
                val cx = (x0f + x1f) / 2f
                val isSplit = mode == KbMode.SPLIT &&
                    page != KbPage.CLIPBOARD
                var angle = 0f
                var shear = 0f
                val rect: RectF
                if (isSplit) {
                    val half = splitHalf(splitVariant)
                    val leftSide = cx < 0.5f
                    fun mapX(f: Float): Float = if (leftSide) {
                        (f / 0.5f) * half
                    } else {
                        1f - half + ((f - 0.5f) / 0.5f) * half
                    }
                    angle = if (leftSide) splitVariant.angleDeg
                        else -splitVariant.angleDeg
                    // Shear: inner edge sits lower, outer edge
                    // rises to the thumb (V shape, FLKB-style).
                    val inner = if (leftSide) mapX(cx) / half
                        else (1f - mapX(cx)) / half
                    shear = inner * boardW * half *
                        tan(Math.toRadians(
                            splitVariant.angleDeg.toDouble())
                            .toFloat())
                    rect = RectF(
                        boardL + boardW * mapX(x0f) + gap,
                        yBase + shear + gap,
                        boardL + boardW * mapX(x1f) - gap,
                        yBase + shear + keyH - gap,
                    )
                } else {
                    val arc = arcOffset(mode, cx) * keyH
                    rect = RectF(
                        boardL + boardW * x0f + gap,
                        yBase + arc + gap,
                        boardL + boardW * x1f - gap,
                        yBase + arc + keyH - gap,
                    )
                }
                val alt = if (label.length == 1) {
                    LONG_PRESS[label.lowercase()[0]].orEmpty()
                } else ""
                out += Key(label, action, rect, alt,
                    special = action !is KeyAction.Text &&
                        action !is KeyAction.Space,
                    angle = angle)
            }
        }
        // Numpad variant: number pad fills the centre gap.
        if (mode == KbMode.SPLIT &&
            splitVariant == SplitVariant.NUMPAD &&
            page == KbPage.LETTERS) {
            val half = splitHalf(splitVariant)
            val padL = boardL + boardW * half + gap * 2
            val padR = boardL + boardW * (1f - half) - gap * 2
            val colW = (padR - padL) / 3f
            val padRows = listOf("789", "456", "123", "0.,")
            padRows.forEachIndexed { r, row ->
                row.forEachIndexed { c, ch ->
                    val y = toolbarH + r * keyH
                    out += Key(ch.toString(),
                        KeyAction.Text(ch.toString()),
                        RectF(padL + c * colW + gap, y + gap,
                            padL + (c + 1) * colW - gap,
                            y + keyH - gap))
                }
            }
        }
        keys = out
    }

    private fun weightOf(action: KeyAction): Double = when (action) {
        is KeyAction.Space -> if (mode == KbMode.SPLIT) 2.1 else 4.2
        KeyAction.Shift, KeyAction.Delete -> 1.5
        KeyAction.Enter -> 1.8
        is KeyAction.Page -> 1.4
        else -> 1.0
    }

    private fun buildRows(): List<List<Pair<String, KeyAction>>> {
        val rows = mutableListOf<List<Pair<String, KeyAction>>>()
        when (page) {
            KbPage.CLIPBOARD -> { /* rows built below */ }
            KbPage.LETTERS -> {
                if (numberRow && !(mode == KbMode.SPLIT &&
                    splitVariant == SplitVariant.NUMPAD)) {
                    rows += NUMBER_ROW.map {
                        it.toString() to
                            KeyAction.Text(it.toString())
                    }
                }
                LETTER_ROWS.forEachIndexed { i, row ->
                    val keysRow = row.map { ch ->
                        val label = if (shift > 0) {
                            ch.uppercaseChar().toString()
                        } else ch.toString()
                        label to KeyAction.Text(label)
                    }.toMutableList<Pair<String, KeyAction>>()
                    if (i == 2) {
                        keysRow.add(0, (if (shift == 2) "⇪" else "⇧") to
                            KeyAction.Shift)
                        keysRow.add("⌫" to KeyAction.Delete)
                    }
                    rows += keysRow
                }
            }
            KbPage.SYMBOLS -> {
                SYMBOL_ROWS.forEachIndexed { i, row ->
                    val keysRow = row.map {
                        it.toString() to KeyAction.Text(it.toString())
                    }.toMutableList<Pair<String, KeyAction>>()
                    if (i == 2) {
                        keysRow.add(0, "=\\<" to
                            KeyAction.Page(KbPage.SYMBOLS2))
                        keysRow.add("⌫" to KeyAction.Delete)
                    }
                    rows += keysRow
                }
            }
            KbPage.SYMBOLS2 -> {
                SYMBOL2_ROWS.forEachIndexed { i, row ->
                    val keysRow = row.map {
                        it.toString() to KeyAction.Text(it.toString())
                    }.toMutableList<Pair<String, KeyAction>>()
                    if (i == 2) {
                        keysRow.add(0, "?123" to
                            KeyAction.Page(KbPage.SYMBOLS))
                        keysRow.add("⌫" to KeyAction.Delete)
                    }
                    rows += keysRow
                }
            }
            KbPage.EMOJI -> {
                EMOJI_ROWS.forEach { row ->
                    // Emoji are surrogate pairs; split by code point.
                    val items = mutableListOf<Pair<String, KeyAction>>()
                    var idx = 0
                    while (idx < row.length) {
                        val cp = row.codePointAt(idx)
                        val s = String(Character.toChars(cp))
                        items += s to KeyAction.Text(s)
                        idx += Character.charCount(cp)
                    }
                    rows += items
                }
            }
        }
        if (page == KbPage.CLIPBOARD) {
            val items = if (clips.isEmpty()) {
                listOf("Clipboard is empty. Copy text in any app, " +
                    "then tap it here to paste.")
            } else clips.take(8)
            items.chunked(2).forEach { pair ->
                rows += pair.map { clip ->
                    val label = if (clip.length > 22) {
                        clip.take(22) + "…"
                    } else clip
                    label to KeyAction.Paste(clip)
                }
            }
            while (rows.size < 4) rows += listOf(
                "" to KeyAction.Page(KbPage.CLIPBOARD))
            rows += listOf(
                "Clear clipboard" to KeyAction.ClearClips,
                "ABC" to KeyAction.Page(KbPage.LETTERS),
                "⌫" to KeyAction.Delete)
            return rows
        }
        // Bottom row.
        val bottom = mutableListOf<Pair<String, KeyAction>>()
        bottom += (if (page == KbPage.LETTERS) "?123" else "ABC") to
            KeyAction.Page(
                if (page == KbPage.LETTERS) KbPage.SYMBOLS
                else KbPage.LETTERS)
        bottom += "😊" to KeyAction.Page(
            if (page == KbPage.EMOJI) KbPage.LETTERS else KbPage.EMOJI)
        bottom += "," to KeyAction.Text(",")
        if (mode == KbMode.SPLIT) {
            // Split space: one space key per half.
            bottom += "space" to KeyAction.Space
            bottom += "space" to KeyAction.Space
        } else {
            bottom += "space" to KeyAction.Space
        }
        bottom += "." to KeyAction.Text(".")
        bottom += enterLabel to KeyAction.Enter
        rows += bottom
        return rows
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layoutKeys()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
        val density = resources.displayMetrics.density
        for (key in keys) {
            val rotated = key.angle != 0f
            if (rotated) {
                canvas.save()
                canvas.rotate(key.angle, key.rect.centerX(),
                    key.rect.centerY())
            }
            val paint = when {
                key == pressed -> pressedPaint
                key.special -> specialPaint
                else -> keyPaint
            }
            canvas.drawRoundRect(key.rect, 10f * density,
                10f * density, paint)
            if (key != pressed) {
                canvas.drawRoundRect(key.rect, 10f * density,
                    10f * density, borderPaint)
            }
            val isToolbar = key.rect.top < toolbarHeightPx
            textPaint.textSize = when {
                isToolbar && key.label.length > 6 -> 11f * density
                isToolbar -> 13f * density
                key.label.length > 3 -> 13f * density
                key.label.length > 1 -> 16f * density
                else -> 20f * density
            }
            val ty = key.rect.centerY() -
                (textPaint.descent() + textPaint.ascent()) / 2f
            textPaint.color = if (key == pressed) pressedText else keyText
            canvas.drawText(key.label, key.rect.centerX(), ty, textPaint)
            if (key.alt.isNotEmpty() && !isToolbar) {
                smallPaint.textSize = 9f * density
                canvas.drawText(key.alt.take(1),
                    key.rect.right - 9f * density,
                    key.rect.top + 12f * density, smallPaint)
            }
            if (rotated) canvas.restore()
        }
        // Glide trail.
        if (trail.size > 1) {
            trailPaint.strokeWidth = 5f * density
            for (i in 1 until trail.size) {
                canvas.drawLine(trail[i - 1].first,
                    trail[i - 1].second, trail[i].first,
                    trail[i].second, trailPaint)
            }
        }
        // Key press preview bubble (Gboard-style), toggleable.
        pressed?.let { key ->
            if (keyPreview && !gliding && longPressKey == null &&
                key.label.length == 1 &&
                key.rect.top >= toolbarHeightPx) {
                val pw = key.rect.width() * 1.35f
                val ph = 58f * density
                val left = (key.rect.centerX() - pw / 2f)
                    .coerceIn(4f, width - pw - 4f)
                val top = (key.rect.top - ph - 6f * density)
                    .coerceAtLeast(2f)
                val rect = RectF(left, top, left + pw, top + ph)
                canvas.drawRoundRect(rect, 12f * density,
                    12f * density, pressedPaint)
                textPaint.textSize = 28f * density
                textPaint.color = pressedText
                val ty = rect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(key.label, rect.centerX(), ty,
                    textPaint)
            }
        }
        // Long-press alternatives popup.
        longPressKey?.let { key ->
            if (key.alt.isEmpty()) return@let
            val alts = key.alt.map { it.toString() }
            val pw = 44f * density
            val totalW = pw * alts.size
            var left = (key.rect.centerX() - totalW / 2f)
                .coerceIn(4f, width - totalW - 4f)
            val top = (key.rect.top - 56f * density).coerceAtLeast(4f)
            alts.forEachIndexed { i, alt ->
                val rect = RectF(left, top, left + pw, top + 50f * density)
                canvas.drawRoundRect(rect, 8f * density, 8f * density,
                    if (i == altIndex) pressedPaint else keyPaint)
                textPaint.textSize = 20f * density
                textPaint.color = if (i == altIndex) pressedText
                    else keyText
                val ty = rect.centerY() -
                    (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(alt, rect.centerX(), ty, textPaint)
                left += pw
            }
        }
    }

    private fun keyAt(x: Float, y: Float): Key? =
        keys.lastOrNull { key ->
            if (key.angle == 0f) {
                key.rect.contains(x, y)
            } else {
                val rad = Math.toRadians(-key.angle.toDouble())
                val dx = x - key.rect.centerX()
                val dy = y - key.rect.centerY()
                val rx = key.rect.centerX() +
                    dx * cos(rad).toFloat() -
                    dy * sin(rad).toFloat()
                val ry = key.rect.centerY() +
                    dx * sin(rad).toFloat() +
                    dy * cos(rad).toFloat()
                key.rect.contains(rx, ry)
            }
        }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val density = resources.displayMetrics.density
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; swiped = false
                glidePath.clear(); trail.clear(); gliding = false
                keyAt(event.x, event.y)?.let { k ->
                    if (k.label.length == 1 &&
                        k.label[0].isLetter() &&
                        page == KbPage.LETTERS) {
                        glidePath += k.label[0].lowercaseChar()
                    }
                }
                pressed = keyAt(event.x, event.y)
                longPressKey = null; altIndex = 0
                pressed?.let { key ->
                    if (key.action == KeyAction.Delete) {
                        repeatRunnable = object : Runnable {
                            override fun run() {
                                listener?.invoke(KeyAction.Delete)
                                handler.postDelayed(this, 60)
                            }
                        }
                        handler.postDelayed(repeatRunnable!!, 450)
                    }
                    if (key.alt.isNotEmpty()) {
                        longRunnable = Runnable {
                            longPressKey = key
                            altIndex = 0
                            invalidate()
                        }
                        handler.postDelayed(longRunnable!!, 350)
                    }
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                longPressKey?.let { key ->
                    val pw = 44f * density
                    val totalW = pw * key.alt.length
                    val left = (key.rect.centerX() - totalW / 2f)
                        .coerceIn(4f, width - totalW - 4f)
                    altIndex = ((event.x - left) / pw).toInt()
                        .coerceIn(0, key.alt.length - 1)
                    invalidate()
                    return true
                }
                val key = pressed
                if (key != null && !swiped) {
                    when (key.action) {
                        KeyAction.Space -> {
                            if (abs(dx) > 36f * density) {
                                swiped = true
                                listener?.invoke(KeyAction.CursorMove(
                                    if (dx > 0) 1 else -1))
                                downX = event.x
                                swiped = false
                            }
                        }
                        KeyAction.Delete -> {
                            if (dx < -48f * density) {
                                swiped = true
                                stopTimers()
                                listener?.invoke(KeyAction.DeleteWord)
                            }
                        }
                        else -> {
                            if (glideEnabled &&
                                page == KbPage.LETTERS &&
                                key.label.length == 1 &&
                                key.label[0].isLetter()) {
                                val over = keyAt(event.x, event.y)
                                if (over != null &&
                                    over.label.length == 1 &&
                                    over.label[0].isLetter()) {
                                    val ch = over.label[0]
                                        .lowercaseChar()
                                    if (glidePath.lastOrNull() != ch) {
                                        glidePath += ch
                                    }
                                    if (glidePath.size >= 3) {
                                        if (!gliding) {
                                            gliding = true
                                            stopTimers()
                                        }
                                        trail += event.x to event.y
                                        pressed = over
                                        invalidate()
                                    }
                                }
                            } else if (abs(dx) > 60f * density ||
                                abs(dy) > 60f * density) {
                                pressed = keyAt(event.x, event.y)
                                invalidate()
                            }
                        }
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                stopTimers()
                val lp = longPressKey
                if (lp != null && event.actionMasked ==
                    MotionEvent.ACTION_UP) {
                    val alt = lp.alt.getOrNull(altIndex)?.toString()
                    if (alt != null) listener?.invoke(KeyAction.Text(alt))
                } else if (gliding &&
                    event.actionMasked == MotionEvent.ACTION_UP) {
                    listener?.invoke(KeyAction.Glide(
                        glidePath.joinToString("")))
                } else if (!swiped &&
                    event.actionMasked == MotionEvent.ACTION_UP) {
                    pressed?.let { listener?.invoke(it.action) }
                }
                glidePath.clear(); trail.clear(); gliding = false
                pressed = null; longPressKey = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun stopTimers() {
        repeatRunnable?.let { handler.removeCallbacks(it) }
        longRunnable?.let { handler.removeCallbacks(it) }
        repeatRunnable = null; longRunnable = null
    }

    override fun onDetachedFromWindow() {
        stopTimers()
        super.onDetachedFromWindow()
    }
}
