package isdm.app.ui.components

import isdm.app.utils.px
import java.awt.*
import java.awt.image.BufferedImage
import javax.swing.JComponent
import javax.swing.Timer
import javax.swing.UIManager

/**
 * Ring + percentage label used by the progress window.
 *
 * The dashed, antialiased background ring never changes, so it is rendered once into [ringCache] and
 * blitted afterwards: redrawing it on every update was the bulk of the Marlin (Java2D) work this
 * component showed in profiles. The setter also ignores repeats, so a progress event that reports the
 * same whole percent costs no paint at all.
 *
 * Unknown-size downloads have no percent to show; [tick] puts the ring into a sweeping
 * indeterminate mode instead of freezing it at 0%. The sweep stops by itself a moment after
 * the ticks do (pause, finish, error, close), so callers never manage its lifetime.
 */
class CircularProgress : JComponent() {
    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val padding = 4.px
        val g2 = g as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.drawImage(ring(), 0, 0, null)
        if (indeterminate) {
            g2.color = UIManager.getColor("ProgressBar.foreground")
            g2.stroke = stroke
            g2.drawArc(
                padding, padding, width - 2 * padding, height - 2 * padding, 90 - sweepAngle, -120
            )
        } else if (_value > 0) {
            val sweepAngle = ((_value.toFloat() * 360) / 100).toInt()
            val fg = UIManager.getColor("ProgressBar.foreground") ?: Color.ORANGE
            // The disc itself fills up behind the percentage, inside the dashed ring.
            g2.color = Color(fg.red, fg.green, fg.blue, 110)
            val inset = padding + 2.px
            g2.fillArc(inset, inset, width - 2 * inset, height - 2 * inset, 90, -sweepAngle)
            g2.color = fg
            g2.stroke = stroke
            g2.drawArc(
                padding, padding, width - 2 * padding, height - 2 * padding, 90, -sweepAngle
            )
        }
        val fm = g2.fontMetrics
        val str = if (indeterminate) "…" else "$_value%"
        val w = fm.getStringBounds(str, g2).width.toInt()
        val lm = fm.getLineMetrics(str, g2)
        val h = (lm.ascent + lm.descent).toInt()
        g2.color = UIManager.getColor("Label.foreground")
        g2.drawString(str, ((width - w) / 2).toFloat(), ((height + h) / 2) - lm.descent)
    }

    /**
     * Feeds one progress tick: sweeps while [active] with an unknown size ([sized] false),
     * rests otherwise. Call it from every progress update; staleness stops the sweep.
     */
    fun tick(sized: Boolean, active: Boolean) {
        lastTick = System.currentTimeMillis()
        setIndeterminate(active && !sized)
    }

    private fun setIndeterminate(on: Boolean) {
        if (on == indeterminate) return
        indeterminate = on
        if (on) sweepTimer.start() else sweepTimer.stop()
        repaint()
    }

    override fun removeNotify() {
        sweepTimer.stop()
        super.removeNotify()
    }

    /** The static background ring, re-rendered only when the size or the theme colour changes. */
    private fun ring(): BufferedImage {
        val colour = UIManager.getColor("ProgressBar.background")
        ringCache?.let { if (width == it.width && height == it.height && colour == ringColour) return it }
        val padding = 4.px
        val image = BufferedImage(width.coerceAtLeast(1), height.coerceAtLeast(1), BufferedImage.TYPE_INT_ARGB)
        val g2 = image.createGraphics()
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = colour
            g2.stroke = stroke
            g2.drawArc(padding, padding, width - 2 * padding, height - 2 * padding, 90, -360)
        } finally {
            g2.dispose()
        }
        ringCache = image
        ringColour = colour
        return image
    }

    private var ringCache: BufferedImage? = null
    private var ringColour: Color? = null

    val stroke: Stroke = BasicStroke(
        4f.px, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER, 1.0f, floatArrayOf(4.0f.px, 5.0f.px), 1.0f
    )
    private var _value = 0

    var value: Int
        get() = _value
        set(value) {
            val clamped = value.coerceIn(0, 100)
            if (clamped == _value) return
            _value = clamped
            repaint()
        }

    private var indeterminate = false
    private var sweepAngle = 0
    private var lastTick = 0L
    private val sweepTimer = Timer(50) {
        if (System.currentTimeMillis() - lastTick > 1500) {
            setIndeterminate(false)
        } else {
            sweepAngle = (sweepAngle + 12) % 360
            repaint()
        }
    }
}
