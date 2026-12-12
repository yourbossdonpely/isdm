package isdm.app.ui.components

import isdm.app.I8N
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.px
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.Frame
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsDevice
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.Window
import java.awt.AWTEvent
import java.awt.event.AWTEventListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.geom.RoundRectangle2D
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.border.EmptyBorder

/**
 * The frameless frosted-glass main window (NetMonitor theme-design: "Glass, not chrome.
 * Panels are translucent material over the desktop; the window is frameless and transparent;
 * the panel is the window shape", panel inset from the window edge, 24px corners).
 *
 * [installGlassFrame] undecorates the frame and selects a per-pixel translucency mode so the
 * [GlassPanel] material can paint with alpha over the desktop. Where the platform cannot do
 * per-pixel translucency (some Wayland setups), it returns null and the caller keeps the
 * decorated frame — the app must never be left in a broken frameless window.
 */
object GlassFrame {

    /** Transparent margin between the window edge and the painted panel (shadow room). */
    const val PANEL_INSET_PX = 6

    /** Outer corner radius of the glass panel (theme-design --nm-radius-window). */
    const val CORNER_RADIUS_PX = 24

    fun isSupported(): Boolean {
        if (GraphicsEnvironment.isHeadless()) return false
        val gd = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
        return gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT) ||
            gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)
    }

    /**
     * Undecorates [frame] for per-pixel glass painting and installs edge/corner resizing plus
     * rounded-corner shaping. Returns null (frame untouched, still decorated) when unsupported.
     * Call before the frame is first shown.
     */
    fun install(frame: JFrame): GlassHandle? {
        if (!isSupported()) return null
        val gd = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
        val perPixelTransparent =
            gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)
        frame.isUndecorated = true
        // The first translucency call chooses the mode; do it now, before the peer exists.
        if (perPixelTransparent) {
            frame.background = Color(0, 0, 0, 0)
        } else {
            frame.opacity = 1.0f
        }
        val handle = GlassHandle(frame)
        handle.start()
        return handle
    }
}

/** Live handle of an installed glass frame: shape upkeep and resize handling. */
class GlassHandle(private val frame: JFrame) {

    private val resizeHandler = ResizeHandler(frame)
    private val toolkit = Toolkit.getDefaultToolkit()

    /** Set by the title bar so the green light's glyph/tooltip can follow zoom state. */
    var onZoomStateChanged: ((zoomed: Boolean) -> Unit)? = null

    fun start() {
        toolkit.addAWTEventListener(resizeHandler, AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK)
        frame.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = applyShape()
        })
        frame.addWindowStateListener { applyShape(); notifyZoom() }
        frame.addWindowListener(object : WindowAdapter() {
            override fun windowOpened(e: WindowEvent) { applyShape(); notifyZoom() }
            override fun windowClosed(e: WindowEvent) {
                toolkit.removeAWTEventListener(resizeHandler)
            }
        })
        applyShape()
    }

    private fun notifyZoom() {
        onZoomStateChanged?.invoke(isMaximized())
    }

    fun isMaximized(): Boolean =
        frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH

    /** Rounded corners follow the panel; maximized windows are square and fill the work area. */
    fun applyShape() {
        val w = frame.width
        val h = frame.height
        try {
            frame.shape = if (w <= 0 || h <= 0 || isMaximized()) {
                null
            } else {
                val inset = GlassFrame.PANEL_INSET_PX.px.toDouble()
                val arc = (GlassFrame.CORNER_RADIUS_PX * 2).px.toDouble()
                RoundRectangle2D.Double(inset, inset, (w - 2 * inset).coerceAtLeast(1.0), (h - 2 * inset).coerceAtLeast(1.0), arc, arc)
            }
        } catch (e: Exception) {
            // Some platforms reject shapes in the chosen translucency mode; the panel still
            // paints rounded over transparency, so the look survives without the shape.
            frame.shape = null
        }
    }
}

/**
 * Edge/corner resizing for the undecorated frame, via a global AWT listener (the only way to
 * see pointer positions over all children). Presses inside the edge zone are consumed and
 * turned into a resize drag; the pointer cursor follows the zone. Decorated-window behaviors
 * we must preserve: minimum size, and no resizing while maximized.
 */
private class ResizeHandler(private val frame: JFrame) : AWTEventListener {

    private var dragEdges = 0
    private var startBounds = Rectangle()
    private var startPointer = Point()

    private var cursorComp: Component? = null
    private var cursorSaved: Cursor? = null

    override fun eventDispatched(e: AWTEvent) {
        val me = e as? MouseEvent ?: return
        val src = me.source as? Component ?: return
        // windowForComponent(frame) is null: an event targeted at the frame itself (the glass
        // margins around the content) still belongs to this window.
        val inFrame = src === frame || SwingUtilities.windowForComponent(src) === frame
        if (!inFrame) return
        val p = SwingUtilities.convertPoint(src, me.point, frame) ?: return
        val maximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        when (me.id) {
            MouseEvent.MOUSE_PRESSED -> {
                if (!maximized && me.button == MouseEvent.BUTTON1) {
                    val edges = edgesAt(p)
                    if (edges != 0) {
                        dragEdges = edges
                        startBounds = frame.bounds
                        startPointer = MouseInfo.getPointerInfo().location
                        me.consume()
                    }
                }
            }
            MouseEvent.MOUSE_DRAGGED -> {
                if (dragEdges != 0) {
                    resizeTo(MouseInfo.getPointerInfo().location)
                    me.consume()
                }
            }
            MouseEvent.MOUSE_RELEASED -> dragEdges = 0
            MouseEvent.MOUSE_MOVED -> updateCursor(src, p, maximized)
        }
    }

    private fun edgesAt(p: Point): Int {
        // Zones sit just inside the shaped panel edge: the transparent margin outside the
        // shape passes clicks through to the window below, like a native shaped window.
        val inset = GlassFrame.PANEL_INSET_PX.px
        val zone = maxOf(7, 7.px)
        var edges = 0
        if (p.x < inset + zone) edges = edges or WEST
        if (p.x >= frame.width - inset - zone) edges = edges or EAST
        if (p.y < inset + zone) edges = edges or NORTH
        if (p.y >= frame.height - inset - zone) edges = edges or SOUTH
        return edges
    }

    private fun resizeTo(pointer: Point) {
        val dx = pointer.x - startPointer.x
        val dy = pointer.y - startPointer.y
        val min = frame.minimumSize ?: Dimension(0, 0)
        var x = startBounds.x
        var y = startBounds.y
        var w = startBounds.width
        var h = startBounds.height
        if (dragEdges and WEST != 0) { x += dx; w -= dx }
        if (dragEdges and EAST != 0) { w += dx }
        if (dragEdges and NORTH != 0) { y += dy; h -= dy }
        if (dragEdges and SOUTH != 0) { h += dy }
        if (w < min.width) {
            if (dragEdges and WEST != 0 && dragEdges and EAST == 0) x -= (min.width - w)
            w = min.width
        }
        if (h < min.height) {
            if (dragEdges and NORTH != 0 && dragEdges and SOUTH == 0) y -= (min.height - h)
            h = min.height
        }
        frame.bounds = Rectangle(x, y, w, h)
    }

    private fun updateCursor(src: Component, p: Point, maximized: Boolean) {
        val edges = if (maximized) 0 else edgesAt(p)
        if (edges == 0) {
            restoreCursor()
            return
        }
        if (cursorComp !== src) {
            restoreCursor()
            cursorComp = src
            cursorSaved = src.cursor
        }
        src.cursor = when (edges) {
            WEST, EAST -> Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)
            NORTH, SOUTH -> Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)
            NORTH or WEST, SOUTH or EAST -> Cursor.getPredefinedCursor(Cursor.NW_RESIZE_CURSOR)
            else -> Cursor.getPredefinedCursor(Cursor.NE_RESIZE_CURSOR)
        }
    }

    private fun restoreCursor() {
        cursorComp?.cursor = cursorSaved ?: Cursor.getDefaultCursor()
        cursorComp = null
        cursorSaved = null
    }

    private companion object {
        const val WEST = 1
        const val EAST = 2
        const val NORTH = 4
        const val SOUTH = 8
    }
}

/**
 * Root panel of the main window: paints the frosted panel material (translucent fill,
 * hairline border, top highlight, faint outer shadow) as a rounded rect inset from the
 * window edge. When [frameless] is false (decorated fallback) or the window is maximized,
 * it paints a square full-bleed surface instead. Content is laid out by the inherited
 * BorderLayout inside the border insets.
 */
class GlassPanel(private val frameless: Boolean) : JPanel(java.awt.BorderLayout()) {

    init {
        isOpaque = false
        border = ScaledEmptyBorder(16, 16, 14, 16)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val maximized = (SwingUtilities.windowForComponent(this) as? Frame)
                ?.let { it.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH } == true
            val inset = if (frameless && !maximized) GlassFrame.PANEL_INSET_PX.px else 0
            val arc = if (frameless && !maximized) (GlassFrame.CORNER_RADIUS_PX * 2).px.toFloat() else 0f
            val x = inset.toFloat()
            val y = inset.toFloat()
            val w = (width - 2 * inset).coerceAtLeast(0).toFloat()
            val h = (height - 2 * inset).coerceAtLeast(0).toFloat()
            // Faint outer shadow inside the transparent margin (fake blur: stacked strokes).
            if (inset > 0) {
                for (i in 3 downTo 1) {
                    g2.color = Color(0, 0, 0, 10 + (3 - i) * 8)
                    val grow = (i * 2).px.toFloat()
                    g2.drawRoundRect(
                        (x - grow).toInt(), (y - grow).toInt() + 1.px,
                        (w + 2 * grow).toInt(), (h + 2 * grow).toInt(), (arc + grow * 2).toInt(), (arc + grow * 2).toInt()
                    )
                }
            }
            g2.color = AppTheme.glassPanel
            g2.fillRoundRect(x.toInt(), y.toInt(), w.toInt(), h.toInt(), arc.toInt(), arc.toInt())
            // Inset top highlight (the tokens' inset 0 1px 0).
            val highlight = Color(255, 255, 255, if (com.formdev.flatlaf.FlatLaf.isLafDark()) 28 else 130)
            g2.color = highlight
            g2.drawLine(x.toInt() + (arc / 2).toInt(), y.toInt() + 1, (x + w).toInt() - (arc / 2).toInt(), y.toInt() + 1)
            g2.color = AppTheme.glassBorder
            g2.drawRoundRect(x.toInt(), y.toInt(), w.toInt(), h.toInt(), arc.toInt(), arc.toInt())
        } finally {
            g2.dispose()
        }
    }
}

/**
 * A card panel that clips everything it paints (background and children) to a rounded rect
 * with the design token's 18px card radius, then strokes a hairline border on top. Used for
 * the download-list card so the white box's corners follow the window's curved edges
 * (concentric: window 24px outside, card 18px inside).
 */
class RoundedCardPanel(layout: java.awt.LayoutManager) : JPanel(layout) {

    override fun paint(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val arc = (18 * 2).px.toFloat()
            g2.clip = RoundRectangle2D.Float(0f, 0f, width.toFloat(), height.toFloat(), arc, arc)
            super.paint(g2)
            g2.clip = null
            g2.color = AppTheme.glassBorder
            g2.drawRoundRect(0, 0, width - 1, height - 1, arc.toInt(), arc.toInt())
        } finally {
            g2.dispose()
        }
    }
}

/** Glyphs painted inside a traffic light on group hover (macOS shows them for all three). */
private enum class TrafficGlyph { CLOSE, MINIMIZE, ZOOM_IN, ZOOM_OUT }

/** One 12px macOS traffic-light button: saturated circle, inset ring, hover glyph. */
private class TrafficButton(
    private val color: Color,
    glyph: TrafficGlyph,
    label: String,
    action: () -> Unit
) : JButton() {

    var glyph: TrafficGlyph = glyph

    var showGlyph = false
    var windowActive = true

    init {
        text = null
        toolTipText = label
        // getAccessibleContext() (not the field Kotlin resolves here): creates it on demand.
        getAccessibleContext().accessibleName = label
        isFocusPainted = false
        isContentAreaFilled = false
        isBorderPainted = false
        border = EmptyBorder(0, 0, 0, 0)
        val d = Dimension(12.px, 12.px)
        preferredSize = d
        minimumSize = d
        maximumSize = d
        addActionListener { action() }
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val d = minOf(width, height)
            val x = (width - d) / 2
            val y = (height - d) / 2
            val fill = if (windowActive) color else if (com.formdev.flatlaf.FlatLaf.isLafDark()) Color(0x5A5A5E) else Color(0xD8D8DC)
            g2.color = fill
            g2.fillOval(x, y, d, d)
            // Token inset ring: inset 0 0 0 0.5px rgb(0 0 0 / 0.14)
            g2.color = Color(0, 0, 0, 36)
            g2.drawOval(x, y, d - 1, d - 1)
            if (showGlyph || model.isPressed) {
                val cx = width / 2.0
                val cy = height / 2.0
                val r = (d * 0.22).coerceAtLeast(1.5)
                g2.color = Color(0, 0, 0, 140)
                g2.stroke = java.awt.BasicStroke(maxOf(1.0f, 1.1f.px))
                when (glyph) {
                    TrafficGlyph.CLOSE -> {
                        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
                        g2.drawLine((cx + r).toInt(), (cy - r).toInt(), (cx - r).toInt(), (cy + r).toInt())
                    }
                    TrafficGlyph.MINIMIZE -> g2.drawLine((cx - r).toInt(), cy.toInt(), (cx + r).toInt(), cy.toInt())
                    TrafficGlyph.ZOOM_IN -> {
                        g2.drawLine((cx - r).toInt(), cy.toInt(), (cx + r).toInt(), cy.toInt())
                        g2.drawLine(cx.toInt(), (cy - r).toInt(), cx.toInt(), (cy + r).toInt())
                    }
                    TrafficGlyph.ZOOM_OUT -> {
                        // macOS zoom-out glyph: opposing corner triangles; simplified to a
                        // short diagonal pair reads the same at 12px.
                        g2.drawLine((cx - r).toInt(), (cy + r * 0.6).toInt(), (cx - r * 0.2).toInt(), (cy + r * 0.6).toInt())
                        g2.drawLine((cx - r * 0.2).toInt(), (cy + r * 0.6).toInt(), (cx - r * 0.2).toInt(), (cy - r * 0.2).toInt())
                        g2.drawLine((cx + r).toInt(), (cy - r * 0.6).toInt(), (cx + r * 0.2).toInt(), (cy - r * 0.6).toInt())
                        g2.drawLine((cx + r * 0.2).toInt(), (cy - r * 0.6).toInt(), (cx + r * 0.2).toInt(), (cy + r * 0.2).toInt())
                    }
                }
            }
        } finally {
            g2.dispose()
        }
    }
}

/**
 * macOS title bar row: traffic lights at the left, bold window title beside them, the rest
 * draggable. Purely presentational plus callbacks — the owner decides what close/minimize/
 * zoom do, and [GlassHandle] drives drag/resize on the frame.
 */
class MacTitleBar(
    title: String,
    private val onClose: () -> Unit,
    private val onMinimize: () -> Unit,
    private val onZoomToggle: () -> Unit
) : JPanel() {

    private val closeBtn = TrafficButton(Color(0xFF5F57), TrafficGlyph.CLOSE, I8N.text("LBL_CLOSE")) { onClose() }
    private val minimizeBtn = TrafficButton(Color(0xFEBC2E), TrafficGlyph.MINIMIZE, I8N.text("WINDOW_MINIMIZE")) { onMinimize() }
    private val zoomBtn = TrafficButton(Color(0x28C840), TrafficGlyph.ZOOM_IN, I8N.text("WINDOW_ZOOM")) { onZoomToggle() }
    private val buttons = listOf(closeBtn, minimizeBtn, zoomBtn)
    private val titleLabel = JLabel(title)

    init {
        layout = BoxLayout(this, BoxLayout.X_AXIS)
        isOpaque = false
        border = ScaledEmptyBorder(10, 4, 8, 8)
        titleLabel.font = (UIManager.getFont("Label.font") ?: titleLabel.font).deriveFont(Font.BOLD)
        titleLabel.foreground = UIManager.getColor("Label.foreground")
        add(closeBtn)
        add(Box.createRigidArea(Dimension(8.px, 0)))
        add(minimizeBtn)
        add(Box.createRigidArea(Dimension(8.px, 0)))
        add(zoomBtn)
        add(Box.createRigidArea(Dimension(16.px, 0)))
        add(titleLabel)
        add(Box.createHorizontalGlue())
        // macOS: hovering the group shows every glyph.
        addMouseMotionListener(object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) = updateHover(e.point)
            override fun mouseExited(e: MouseEvent) = setGlyphsVisible(false)
        })
        for (btn in buttons) {
            btn.addMouseListener(object : MouseAdapter() {
                override fun mouseEntered(e: MouseEvent) = setGlyphsVisible(true)
                override fun mouseExited(e: MouseEvent) = setGlyphsVisible(false)
            })
        }
    }

    private fun updateHover(p: Point) {
        val over = buttons.any { b ->
            val loc = b.location
            p.x in loc.x until loc.x + b.width && p.y in loc.y until loc.y + b.height
        }
        setGlyphsVisible(over)
    }

    private fun setGlyphsVisible(visible: Boolean) {
        for (b in buttons) {
            if (b.showGlyph != visible) {
                b.showGlyph = visible
                b.repaint()
            }
        }
    }

    /** Whether the owner window is the active window (inactive lights render grey). */
    var windowActive: Boolean = true
        set(value) {
            field = value
            for (b in buttons) {
                b.windowActive = value
                b.repaint()
            }
        }

    /** Zoom state: swaps the green light's glyph and tooltip between Zoom and Restore. */
    var zoomed: Boolean = false
        set(value) {
            field = value
            zoomBtn.glyph = if (value) TrafficGlyph.ZOOM_OUT else TrafficGlyph.ZOOM_IN
            val label = I8N.text(if (value) "MSG_RESTORE" else "WINDOW_ZOOM")
            zoomBtn.toolTipText = label
            zoomBtn.getAccessibleContext().accessibleName = label
            zoomBtn.repaint()
        }

    /** Re-reads theme-owned colors after a live theme switch. */
    fun refreshTheme() {
        titleLabel.foreground = UIManager.getColor("Label.foreground")
        for (b in buttons) b.repaint()
        repaint()
    }

    /**
     * Header dragging: pressing anywhere on the bar (except the lights) moves [frame];
     * double-click toggles zoom. A no-op while maximized, like a native title bar.
     */
    fun attachDrag(frame: JFrame) {
        // Every descendant except the traffic lights drags the window — including the
        // horizontal glue, which otherwise swallows presses over the empty bar area.
        val targets = mutableListOf<JComponent>()
        fun walk(c: Component) {
            if (c is TrafficButton) return
            if (c is JComponent) targets += c
            if (c is java.awt.Container) c.components.forEach(::walk)
        }
        walk(this)
        for (t in targets) {
            t.addMouseListener(object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    if (e.button != MouseEvent.BUTTON1) return
                    if (SwingUtilities.windowForComponent(t) === frame &&
                        frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
                    ) return
                    dragOffset = Point(e.locationOnScreen.x - frame.x, e.locationOnScreen.y - frame.y)
                }

                override fun mouseClicked(e: MouseEvent) {
                    if (e.clickCount == 2 && e.button == MouseEvent.BUTTON1) onZoomToggle()
                }
            })
            t.addMouseMotionListener(object : MouseAdapter() {
                override fun mouseDragged(e: MouseEvent) {
                    val off = dragOffset ?: return
                    if (frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH) return
                    val p = e.locationOnScreen
                    frame.setLocation(p.x - off.x, p.y - off.y)
                }
            })
        }
    }

    private var dragOffset: Point? = null

    override fun getPreferredSize(): Dimension {
        val pref = super.getPreferredSize()
        return Dimension(pref.width, pref.height)
    }
}
