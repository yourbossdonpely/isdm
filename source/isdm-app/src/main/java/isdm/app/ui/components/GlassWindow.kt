package isdm.app.ui.components

import isdm.app.AppMain
import isdm.app.I8N
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.px
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dialog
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
import javax.swing.JDialog
import javax.swing.JPanel
import javax.swing.RootPaneContainer
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.WindowConstants
import javax.swing.border.EmptyBorder
import javax.swing.border.MatteBorder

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
    fun install(frame: JFrame): GlassHandle? = installWindow(frame)

    /** [install] for any window (frame or dialog). Call before the window is first shown. */
    fun installWindow(window: Window): GlassHandle? {
        if (!isSupported()) return null
        val gd = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice
        val perPixelTransparent =
            gd.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)
        when (window) {
            is Frame -> window.isUndecorated = true
            is Dialog -> window.isUndecorated = true
        }
        // The first translucency call chooses the mode; do it now, before the peer exists.
        if (perPixelTransparent) {
            window.background = Color(0, 0, 0, 0)
        } else {
            window.opacity = 1.0f
        }
        val handle = GlassHandle(window)
        handle.start()
        return handle
    }

    /**
     * Makes a secondary window (dialog) frameless frosted glass: wraps its current content in
     * a [GlassPanel] under a traffic-light title bar, strips the legacy root-pane accent band,
     * and grows the window by the added chrome so packed and explicitly-sized dialogs keep
     * their content size. Returns false (window untouched, decorated) when unsupported.
     * Call at the very end of the window's init/constructor, before it is shown.
     */
    fun installDialog(window: Window): MacTitleBar? {
        val handle = installWindow(window) ?: return null
        val frame = window as? Frame
        val title = when (window) {
            is Frame -> window.title
            is Dialog -> window.title
            else -> "ISDM"
        }
        val bar = MacTitleBar(
            title,
            onClose = { closeWindow(window) },
            onMinimize = { frame?.let { it.extendedState = it.extendedState or Frame.ICONIFIED } },
            onZoomToggle = { frame?.let { toggleZoom(it) } },
            minimizeEnabled = frame != null,
            zoomEnabled = frame != null && window.isResizable
        )
        bar.attachDrag(window)
        handle.onZoomStateChanged = { zoomed -> bar.zoomed = zoomed }
        // Strip the legacy accent band (a few-px matte top border on the root pane).
        val rootPane = (window as RootPaneContainer).rootPane
        val border = rootPane.border
        if (border is MatteBorder) {
            val ins = border.getBorderInsets(window.contentPane)
            if (ins.top > 0 && ins.left == 0 && ins.right == 0 && ins.bottom == 0 && ins.top <= 6.px) {
                rootPane.border = null
            }
        }
        val old = window.contentPane
        val glass = GlassPanel(frameless = true)
        val oldPref = old.preferredSize
        window.contentPane = glass
        glass.add(bar, BorderLayout.NORTH)
        glass.add(old, BorderLayout.CENTER)
        window.addWindowListener(object : WindowAdapter() {
            override fun windowGainedFocus(e: WindowEvent) { bar.windowActive = true }
            override fun windowLostFocus(e: WindowEvent) { bar.windowActive = false }
        })
        val listener: () -> Unit = { bar.refreshTheme(); glass.repaint() }
        AppMain.addThemeChangeListener(listener)
        window.addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                AppMain.removeThemeChangeListener(listener)
            }
        })
        // Grow by the added chrome so the content area keeps its exact previous size,
        // whether the dialog was packed, explicitly sized, or not sized yet. (Using the
        // content's preferred size here would balloon scrollable dialogs like Settings,
        // whose preferred height far exceeds their window height.)
        if (!window.isVisible && (window.width > 0 || window.height > 0)) {
            val addedW = 32.px
            val addedH = bar.preferredSize.height + 30.px
            window.size = Dimension(
                (if (window.width > 0) window.width else oldPref.width) + addedW,
                (if (window.height > 0) window.height else oldPref.height) + addedH
            )
            val min = window.minimumSize
            if (min.width > 0 || min.height > 0) {
                window.minimumSize = Dimension(min.width + addedW, min.height + addedH)
            }
        }
        return bar
    }

    /**
     * Red light: the same WINDOW_CLOSING event the OS caption produced (see AppWindow).
     * Each window's own defaultCloseOperation decides the outcome — including dialogs that
     * temporarily set DO_NOTHING_ON_CLOSE to lock themselves during work (the red light
     * must respect that lock, exactly like the old caption button did).
     */
    private fun closeWindow(window: Window) {
        window.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING))
    }

    private fun toggleZoom(frame: Frame) {
        if (!frame.toolkit.isFrameStateSupported(Frame.MAXIMIZED_BOTH)) return
        val maximized = frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH
        frame.extendedState = if (maximized) {
            frame.extendedState and Frame.MAXIMIZED_BOTH.inv()
        } else {
            frame.extendedState or Frame.MAXIMIZED_BOTH
        }
    }
}

/** Live handle of an installed glass window: shape upkeep and resize handling. */
class GlassHandle(private val window: Window) {

    private val resizeHandler = ResizeHandler(window)
    private val toolkit = Toolkit.getDefaultToolkit()

    /** Set by the title bar so the green light's glyph/tooltip can follow zoom state. */
    var onZoomStateChanged: ((zoomed: Boolean) -> Unit)? = null

    fun start() {
        toolkit.addAWTEventListener(resizeHandler, AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_MOTION_EVENT_MASK)
        window.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) = applyShape()
        })
        (window as? Frame)?.addWindowStateListener { applyShape(); notifyZoom() }
        window.addWindowListener(object : WindowAdapter() {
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
        (window as? Frame)?.let { it.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH } ?: false

    /** Rounded corners follow the panel; maximized windows are square and fill the work area. */
    fun applyShape() {
        val w = window.width
        val h = window.height
        try {
            window.shape = if (w <= 0 || h <= 0 || isMaximized()) {
                null
            } else {
                val inset = GlassFrame.PANEL_INSET_PX.px.toDouble()
                val arc = (GlassFrame.CORNER_RADIUS_PX * 2).px.toDouble()
                RoundRectangle2D.Double(inset, inset, (w - 2 * inset).coerceAtLeast(1.0), (h - 2 * inset).coerceAtLeast(1.0), arc, arc)
            }
        } catch (e: Exception) {
            // Some platforms reject shapes in the chosen translucency mode; the panel still
            // paints rounded over transparency, so the look survives without the shape.
            window.shape = null
        }
    }
}

/**
 * Edge/corner resizing for the undecorated frame, via a global AWT listener (the only way to
 * see pointer positions over all children). Presses inside the edge zone are consumed and
 * turned into a resize drag; the pointer cursor follows the zone. Decorated-window behaviors
 * we must preserve: minimum size, and no resizing while maximized.
 */
private class ResizeHandler(private val window: Window) : AWTEventListener {

    private var dragEdges = 0
    private var startBounds = Rectangle()
    private var startPointer = Point()

    private var cursorComp: Component? = null
    private var cursorSaved: Cursor? = null

    override fun eventDispatched(e: AWTEvent) {
        val me = e as? MouseEvent ?: return
        val src = me.source as? Component ?: return
        // windowForComponent(window) is null: an event targeted at the window itself (the
        // glass margins around the content) still belongs to this window.
        val inFrame = src === window || SwingUtilities.windowForComponent(src) === window
        if (!inFrame) return
        val p = SwingUtilities.convertPoint(src, me.point, window) ?: return
        val maximized = (window as? Frame)?.let { it.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH } ?: false
        when (me.id) {
            MouseEvent.MOUSE_PRESSED -> {
                if (!maximized && me.button == MouseEvent.BUTTON1) {
                    val edges = edgesAt(p)
                    if (edges != 0) {
                        dragEdges = edges
                        startBounds = window.bounds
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
        if (p.x >= window.width - inset - zone) edges = edges or EAST
        if (p.y < inset + zone) edges = edges or NORTH
        if (p.y >= window.height - inset - zone) edges = edges or SOUTH
        return edges
    }

    private fun resizeTo(pointer: Point) {
        val dx = pointer.x - startPointer.x
        val dy = pointer.y - startPointer.y
        val min = window.minimumSize ?: Dimension(0, 0)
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
        window.bounds = Rectangle(x, y, w, h)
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
        // Uniform inset on all sides: the content pacing is the same 10px inside the panel
        // edge everywhere, so opposite corners stay concentric.
        border = ScaledEmptyBorder(16, 16, 16, 16)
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
 * A card panel that clips everything it paints (background and children) to a rounded rect,
 * then strokes a hairline border on top. Used for the download-list card so the white box's
 * corners follow the window's curved edges concentrically: the card sits 16px inside the
 * window edge (6px panel margin + 10px border), so its radius is the window's 24px minus
 * that 10px gap — 14px — keeping both curves parallel at every corner.
 */
class RoundedCardPanel(layout: java.awt.LayoutManager) : JPanel(layout) {

    override fun paint(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val arc = (14 * 2).px.toFloat()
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
        alignmentY = Component.CENTER_ALIGNMENT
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
            val fill = if (isEnabled && windowActive) color else if (com.formdev.flatlaf.FlatLaf.isLafDark()) Color(0x5A5A5E) else Color(0xD8D8DC)
            g2.color = fill
            g2.fillOval(x, y, d, d)
            // Token inset ring: inset 0 0 0 0.5px rgb(0 0 0 / 0.14)
            g2.color = Color(0, 0, 0, 36)
            g2.drawOval(x, y, d - 1, d - 1)
            if (showGlyph || model.isPressed) {
                val cx = width / 2.0
                val cy = height / 2.0
                val r = (d * 0.28).coerceAtLeast(1.5)
                g2.color = Color(0, 0, 0, 140)
                g2.stroke = java.awt.BasicStroke(maxOf(1.0f, 1.1f.px))
                when (glyph) {
                    TrafficGlyph.CLOSE -> {
                        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
                        g2.drawLine((cx + r).toInt(), (cy - r).toInt(), (cx - r).toInt(), (cy + r).toInt())
                    }
                    TrafficGlyph.MINIMIZE -> g2.drawLine((cx - r).toInt(), cy.toInt(), (cx + r).toInt(), cy.toInt())
                    TrafficGlyph.ZOOM_IN -> {
                        // macOS expand glyph: diagonal arrows pointing out to the NW/SE corners.
                        val head = r * 0.55
                        // NW arrow: shaft from just off-center to the corner, with corner head.
                        g2.drawLine((cx - r * 0.15).toInt(), (cy - r * 0.15).toInt(), (cx - r).toInt(), (cy - r).toInt())
                        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx - r + head).toInt(), (cy - r).toInt())
                        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx - r).toInt(), (cy - r + head).toInt())
                        // SE arrow (mirrored).
                        g2.drawLine((cx + r * 0.15).toInt(), (cy + r * 0.15).toInt(), (cx + r).toInt(), (cy + r).toInt())
                        g2.drawLine((cx + r).toInt(), (cy + r).toInt(), (cx + r - head).toInt(), (cy + r).toInt())
                        g2.drawLine((cx + r).toInt(), (cy + r).toInt(), (cx + r).toInt(), (cy + r - head).toInt())
                    }
                    TrafficGlyph.ZOOM_OUT -> {
                        // macOS contract glyph: diagonal arrows pointing in toward the center.
                        val head = r * 0.55
                        // NW-in arrow: shaft from the corner area toward center, head at inner end.
                        g2.drawLine((cx - r).toInt(), (cy - r).toInt(), (cx - r * 0.15).toInt(), (cy - r * 0.15).toInt())
                        g2.drawLine((cx - r * 0.15).toInt(), (cy - r * 0.15).toInt(), (cx - r * 0.15 - head).toInt(), (cy - r * 0.15).toInt())
                        g2.drawLine((cx - r * 0.15).toInt(), (cy - r * 0.15).toInt(), (cx - r * 0.15).toInt(), (cy - r * 0.15 - head).toInt())
                        // SE-in arrow (mirrored).
                        g2.drawLine((cx + r).toInt(), (cy + r).toInt(), (cx + r * 0.15).toInt(), (cy + r * 0.15).toInt())
                        g2.drawLine((cx + r * 0.15).toInt(), (cy + r * 0.15).toInt(), (cx + r * 0.15 + head).toInt(), (cy + r * 0.15).toInt())
                        g2.drawLine((cx + r * 0.15).toInt(), (cy + r * 0.15).toInt(), (cx + r * 0.15).toInt(), (cy + r * 0.15 + head).toInt())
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
    private val onZoomToggle: () -> Unit,
    minimizeEnabled: Boolean = true,
    zoomEnabled: Boolean = true
) : JPanel() {

    private val closeBtn = TrafficButton(Color(0xFF5F57), TrafficGlyph.CLOSE, I8N.text("LBL_CLOSE")) { onClose() }
    private val minimizeBtn = TrafficButton(Color(0xFEBC2E), TrafficGlyph.MINIMIZE, I8N.text("WINDOW_MINIMIZE")) { onMinimize() }
    private val zoomBtn = TrafficButton(Color(0x28C840), TrafficGlyph.ZOOM_IN, I8N.text("WINDOW_ZOOM")) { onZoomToggle() }
    private val buttons = listOf(closeBtn, minimizeBtn, zoomBtn)
    private val titleLabel = JLabel(title)

    init {
        layout = BoxLayout(this, BoxLayout.X_AXIS)
        isOpaque = false
        minimizeBtn.isEnabled = minimizeEnabled
        zoomBtn.isEnabled = zoomEnabled
        border = ScaledEmptyBorder(10, 4, 8, 8)
        titleLabel.font = (UIManager.getFont("Label.font") ?: titleLabel.font).deriveFont(Font.BOLD)
        titleLabel.foreground = UIManager.getColor("Label.foreground")
        titleLabel.alignmentY = Component.CENTER_ALIGNMENT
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

    /** Updates the displayed title (windows that rewrite their title as they work). */
    fun setTitleText(newTitle: String) {
        titleLabel.text = newTitle
    }

    /** Re-reads theme-owned colors after a live theme switch. */
    fun refreshTheme() {
        titleLabel.foreground = UIManager.getColor("Label.foreground")
        for (b in buttons) b.repaint()
        repaint()
    }

    /**
     * Header dragging: pressing anywhere on the bar (except the lights) moves [window];
     * double-click toggles zoom. A no-op while maximized, like a native title bar.
     */
    fun attachDrag(window: Window) {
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
                    val maximized = (window as? Frame)
                        ?.let { it.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH } == true
                    if (maximized) return
                    dragOffset = Point(e.locationOnScreen.x - window.x, e.locationOnScreen.y - window.y)
                }

                override fun mouseClicked(e: MouseEvent) {
                    if (e.clickCount == 2 && e.button == MouseEvent.BUTTON1) onZoomToggle()
                }
            })
            t.addMouseMotionListener(object : MouseAdapter() {
                override fun mouseDragged(e: MouseEvent) {
                    val off = dragOffset ?: return
                    val maximized = (window as? Frame)
                        ?.let { it.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH } == true
                    if (maximized) return
                    val p = e.locationOnScreen
                    window.setLocation(p.x - off.x, p.y - off.y)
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
