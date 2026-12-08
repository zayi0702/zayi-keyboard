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
import android.view.WindowInsets
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.KbTheme
import id.zayi.keyboard.data.KeyShape
import id.zayi.keyboard.data.SuggestionShape
import id.zayi.keyboard.data.ToolbarStyle
import android.graphics.Path
import id.zayi.keyboard.data.KbPage
import id.zayi.keyboard.data.LETTER_ROWS
import id.zayi.keyboard.data.LONG_PRESS
import id.zayi.keyboard.data.NUMBER_ROW
import id.zayi.keyboard.data.SYMBOL_ROWS
import id.zayi.keyboard.data.SYMBOL2_ROWS
import id.zayi.keyboard.data.EMOJI_ROWS
import id.zayi.keyboard.data.arcOffsetDp
import id.zayi.keyboard.data.keyAngleDeg
import id.zayi.keyboard.data.boardSpan
import id.zayi.keyboard.data.SplitVariant
import id.zayi.keyboard.data.splitHalf
import id.zayi.keyboard.data.splitMapX
import id.zayi.keyboard.data.KEY_H_DP
import id.zayi.keyboard.data.ToolbarKind
import id.zayi.keyboard.data.splitBottomPadDp
import id.zayi.keyboard.data.toolbarChips
import id.zayi.keyboard.data.preKeyHeightDp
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
    data object CycleSplitVariant : KeyAction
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
    val highlight: Boolean = false,
    val isSuggestion: Boolean = false,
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
    var numberRow: Boolean = false
    var keyScale: Float = 1f
    var suggestions: List<String> = emptyList()
    var langLabel: String = "EN+ID"
    var enterLabel: String = "↵"
    var keyPreview: Boolean = true
    var glideEnabled: Boolean = true
    var clips: List<String> = emptyList()
    var theme: KbTheme = KbTheme.SYSTEM
    var keyShape: KeyShape = KeyShape.ELLIPSE
    var suggestionShape: SuggestionShape = SuggestionShape.PILL
    var toolbarStyle: ToolbarStyle = ToolbarStyle.PILL
    var keyBorders: Boolean = true
    var fontScale: Float = 1f

    private var keys: List<Key> = emptyList()
    /** System gesture/navigation bar inset (px). */
    private var bottomInsetPx: Int = 0

    override fun onApplyWindowInsets(insets: WindowInsets):
        WindowInsets {
        @Suppress("DEPRECATION")
        val navBottom = if (android.os.Build.VERSION.SDK_INT >= 30)
            insets.getInsets(
                WindowInsets.Type.navigationBars()).bottom
            else insets.systemWindowInsetBottom
        if (navBottom != bottomInsetPx) {
            bottomInsetPx = navBottom
            requestLayout()
        }
        return super.onApplyWindowInsets(insets)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestApplyInsets()
    }
    private var toolbarHeightPx: Float = 0f
    private var toolbarKeyCount: Int = 0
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
    private val systemDark =
        (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bg = paint()
    private val keyPaint = paint()
    private val specialPaint = paint()
    private val pressedPaint = paint()
    private var keyText = Color.rgb(242, 240, 235)
    private var pressedText = Color.rgb(26, 18, 8)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        alpha = 170
    }
    private val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    /** Theme palettes. Text pairs keep >=4.5:1 contrast. */
    private fun applyPalette() {
        // bg, key, special, accent, text, onAccent, border, muted
        val c = when (theme) {
            KbTheme.LIGHT -> listOf(
                Triple(232,224,208), Triple(255,253,248),
                Triple(226,215,194), Triple(138,75,31),
                Triple(36,33,28), Triple(255,248,238),
                Triple(214,200,174), Triple(92,85,74))
            KbTheme.OCEAN -> listOf(
                Triple(10,25,47), Triple(27,52,84),
                Triple(16,38,64), Triple(56,189,248),
                Triple(240,249,255), Triple(8,47,73),
                Triple(51,85,124), Triple(186,230,253))
            KbTheme.FOREST -> listOf(
                Triple(16,32,24), Triple(34,56,42),
                Triple(24,44,32), Triple(74,222,128),
                Triple(240,253,244), Triple(20,83,45),
                Triple(52,84,62), Triple(187,247,208))
            KbTheme.SUNSET -> listOf(
                Triple(38,20,32), Triple(66,36,54),
                Triple(50,28,42), Triple(251,146,60),
                Triple(255,247,237), Triple(67,20,7),
                Triple(96,56,76), Triple(254,215,170))
            KbTheme.DARK -> darkPalette()
            KbTheme.SYSTEM -> if (systemDark) darkPalette()
                else applyPaletteLight()
        }
        fun col(t: Triple<Int,Int,Int>) =
            Color.rgb(t.first, t.second, t.third)
        bg.color = col(c[0]); keyPaint.color = col(c[1])
        specialPaint.color = col(c[2])
        pressedPaint.color = col(c[3])
        keyText = col(c[4]); pressedText = col(c[5])
        borderPaint.color = col(c[6])
        smallPaint.color = col(c[7])
        trailPaint.color = col(c[3])
    }
    private fun darkPalette() = listOf(
        Triple(20,22,26), Triple(44,49,58),
        Triple(28,31,37), Triple(208,138,78),
        Triple(242,240,235), Triple(26,18,8),
        Triple(58,64,74), Triple(201,194,180))
    private fun applyPaletteLight() = listOf(
        Triple(232,224,208), Triple(255,253,248),
        Triple(226,215,194), Triple(138,75,31),
        Triple(36,33,28), Triple(255,248,238),
        Triple(214,200,174), Triple(92,85,74))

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
        val keyHdp = KEY_H_DP * keyScale
        // Suggestions sit in the arc bowl (v1.1.5): pre-key
        // height is controls + suggestions minus the bowl
        // space reused, about 50dp shorter in curved mode.
        val bottomPad = if (mode == KbMode.SPLIT)
            splitBottomPadDp(w / density, splitVariant) else 4f
        val (mSpanL, mSpanR) = boardSpan(mode)
        val hDp = preKeyHeightDp(mode, splitVariant,
            w / density * (mSpanR - mSpanL), keyHdp) +
            keyHdp * rowCount() +
            bottomPad
        // Reserve gesture-bar space below the bottom row so
        // space/enter never sit under the system bar
        // (Zen screenshot 2026-12-08 13:41 WIB).
        setMeasuredDimension(w,
            (hDp * density).toInt() + bottomInsetPx)
    }

    private fun layoutKeys() {
        val density = resources.displayMetrics.density
        val (spanL0, spanR0) = boardSpan(mode)
        val keyH = KEY_H_DP * density * keyScale
        val toolbarH = preKeyHeightDp(mode, splitVariant,
            width / density * (spanR0 - spanL0),
            KEY_H_DP * keyScale) * density
        // Preview/long-press popups may rise into the
        // suggestion bowl, but not over the control row.
        toolbarHeightPx = 44f * density
        val gap = 2.5f * density
        val (spanL, spanR) = boardSpan(mode)
        val boardL = width * spanL
        val boardW = width * (spanR - spanL)
        val out = mutableListOf<Key>()

        // Toolbar: compact controls at the edges, suggestion
        // chips in the empty arc bowl above the centre keys
        // (v1.1.5). Geometry is pure + unit-tested (Logic.kt):
        // chips never overlap each other or the key rows.
        val pad = 6f * density
        for (chip in toolbarChips(boardW / density, mode,
            splitVariant, langLabel, suggestions,
            leftDp = boardL / density,
            keyHeightDp = KEY_H_DP * keyScale)) {
            val action = when (chip.kind) {
                ToolbarKind.SUGGESTION ->
                    KeyAction.Suggestion(chip.index)
                ToolbarKind.MODE -> KeyAction.CycleMode
                ToolbarKind.VARIANT -> KeyAction.CycleSplitVariant
                ToolbarKind.LANG -> KeyAction.CycleLanguage
                ToolbarKind.CLIPBOARD -> KeyAction.Page(
                    if (page == KbPage.CLIPBOARD) KbPage.LETTERS
                    else KbPage.CLIPBOARD)
                ToolbarKind.VOICE -> KeyAction.Voice
                ToolbarKind.SETTINGS -> KeyAction.OpenSettings
                ToolbarKind.HIDE -> KeyAction.Hide
            }
            out += Key(chip.label, action,
                RectF(chip.left * density, chip.top * density,
                    chip.right * density, chip.bottom * density),
                special = true, highlight = chip.highlighted,
                isSuggestion = chip.kind == ToolbarKind.SUGGESTION,
                angle = chip.angleDeg)
        }

        toolbarKeyCount = out.size
        // One-hand: expand arrow in the empty side strip.
        if (mode == KbMode.ONE_LEFT || mode == KbMode.ONE_RIGHT) {
            val stripL = if (mode == KbMode.ONE_LEFT) {
                width * 0.79f
            } else pad
            val stripR = if (mode == KbMode.ONE_LEFT) {
                width - pad
            } else width * 0.21f
            out += Key("⤢", KeyAction.Expand,
                RectF(stripL, toolbarH + 6f * density, stripR,
                    toolbarH + 54f * density), special = true)
        }

        val rows: List<List<Pair<String, KeyAction>>> = buildRows()
        rows.forEachIndexed { rowIdx, row ->
            val totalWeight = row.sumOf { weightOf(it.first, it.second) }
            var unit = 0.0
            val yBase = toolbarH + rowIdx * keyH
            // Bottom row: reserve both bottom corners for
            // the system hide chevron (left) and keyboard
            // switch icon (right) so ABC/enter never sit
            // under them (Zen screenshot 13:41 WIB).
            val cornerF = if (rowIdx == rows.lastIndex &&
                page != KbPage.CLIPBOARD)
                (40f * density / boardW).coerceAtMost(0.12f)
                else 0f
            for ((label, action) in row) {
                val wgt = weightOf(label, action)
                val raw0 = (unit / totalWeight).toFloat()
                val raw1 = ((unit + wgt) / totalWeight).toFloat()
                val x0f = cornerF + raw0 * (1f - 2f * cornerF)
                val x1f = cornerF + raw1 * (1f - 2f * cornerF)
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
                    fun mapX(f: Float): Float =
                        splitMapX(f, leftSide, half)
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
                    // Curved/one-hand: dip scales with board
                    // width and keys rotate to the arc
                    // tangent (v1.1.6, Zen Realme photo).
                    val arc = arcOffsetDp(mode, cx,
                        boardW / density,
                        KEY_H_DP * keyScale) * density
                    angle = keyAngleDeg(mode, cx,
                        boardW / density,
                        KEY_H_DP * keyScale)
                    // Extra vertical inset in arc modes so
                    // rotated diagonal neighbours never touch.
                    val vGap = if (angle != 0f) gap + 2f * density
                        else gap
                    rect = RectF(
                        boardL + boardW * x0f + gap,
                        yBase + arc + vGap,
                        boardL + boardW * x1f - gap,
                        yBase + arc + keyH - vGap,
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
            // Inset past rotated half-key corners so the pad
            // never overlaps g/v/space (v1.1.4 Realme).
            val padL = boardL + boardW * half + 7f * density
            val padR = boardL + boardW * (1f - half) -
                7f * density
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

    private fun weightOf(label: String,
        action: KeyAction): Double {
        // Split rows weighted so each half totals exactly
        // half the row: g/v/space never cross into the gap.
        if (mode == KbMode.SPLIT) return when {
            action is KeyAction.Space -> 2.0
            action == KeyAction.Shift -> 1.0
            action == KeyAction.Delete ->
                if (page == KbPage.LETTERS) 2.0 else 1.5
            action == KeyAction.Enter -> 2.2
            label in listOf("h", "j", "k", "l",
                "H", "J", "K", "L") -> 1.25
            label == "," || label == "." -> 0.8
            action is KeyAction.Page -> 1.2
            else -> 1.0
        }
        return when (action) {
            is KeyAction.Space -> 4.2
            KeyAction.Shift, KeyAction.Delete -> 1.5
            KeyAction.Enter -> 1.8
            is KeyAction.Page -> 1.4
            else -> 1.0
        }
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
        applyPalette()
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
                key == pressed || key.highlight -> pressedPaint
                key.special -> specialPaint
                else -> keyPaint
            }
            // Shapes follow the curve (Zen: ellipse or
            // trapezium, just make it look good). Suggestion
            // and toolbar chips default to ellipse pills;
            // key shape is a Settings > Look choice.
            val isToolbar = keys.indexOf(key) < toolbarKeyCount
            val shape = when {
                key.isSuggestion -> when (suggestionShape) {
                    SuggestionShape.PILL -> KeyShape.ELLIPSE
                    SuggestionShape.ROUNDED -> KeyShape.ROUNDED
                    SuggestionShape.TRAPEZIUM ->
                        KeyShape.TRAPEZIUM
                }
                isToolbar -> when (toolbarStyle) {
                    ToolbarStyle.PILL -> KeyShape.ELLIPSE
                    ToolbarStyle.FLAT -> KeyShape.FLAT
                }
                else -> keyShape
            }
            drawKeyShape(canvas, key.rect, shape, paint)
            if (key != pressed && keyBorders &&
                shape != KeyShape.FLAT) {
                drawKeyShape(canvas, key.rect, shape, borderPaint)
            }
            textPaint.textSize = fontScale * when {
                isToolbar && key.rect.height() >= 48f * density ->
                    16f * density
                isToolbar -> 13f * density
                key.label.length > 3 -> 13f * density
                key.label.length > 1 -> 16f * density
                else -> 20f * density
            }
            // Shrink long labels to fit their chip: text is
            // never clipped by a neighbouring chip or key.
            while (key.label.isNotEmpty() &&
                textPaint.measureText(key.label) >
                key.rect.width() - 10f * density &&
                textPaint.textSize > 9f * density) {
                textPaint.textSize -= 1f * density
            }
            val ty = key.rect.centerY() -
                (textPaint.descent() + textPaint.ascent()) / 2f
            textPaint.color = if (key == pressed || key.highlight)
                pressedText else keyText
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
                    .coerceAtLeast(toolbarHeightPx + 2f)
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
            val top = (key.rect.top - 56f * density)
                .coerceAtLeast(toolbarHeightPx + 2f)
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

    private fun drawKeyShape(canvas: Canvas, rect: RectF,
        shape: KeyShape, paint: Paint) {
        val density = resources.displayMetrics.density
        when (shape) {
            KeyShape.ROUNDED -> canvas.drawRoundRect(rect,
                10f * density, 10f * density, paint)
            KeyShape.ELLIPSE -> {
                val r = rect.height() / 2f
                canvas.drawRoundRect(rect, r, r, paint)
            }
            KeyShape.FLAT -> canvas.drawRoundRect(rect,
                2f * density, 2f * density, paint)
            KeyShape.TRAPEZIUM -> {
                // Wedge segment along the arc: top edge
                // narrower than bottom edge.
                val inset = rect.width() * 0.14f
                val path = Path().apply {
                    moveTo(rect.left + inset, rect.top)
                    lineTo(rect.right - inset, rect.top)
                    lineTo(rect.right, rect.bottom)
                    lineTo(rect.left, rect.bottom)
                    close()
                }
                canvas.drawPath(path, paint)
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
