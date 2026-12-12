package isdm.app.ui.components

import isdm.manager.DownloadCategory
import java.awt.Color
import javax.swing.UIManager

/**
 * Main-window colors. The values live in the theme overrides under `resources/isdm/app/themes/`
 * (one file per FlatLaf theme: frosted Glass light, Glass dark — NetMonitor theme-design
 * tokens), so the light and dark palettes are data rather than branches on `config.theme`.
 * The fallbacks only matter if those files fail to load.
 */
object AppTheme {
    private fun color(key: String, fallback: String): Color =
        UIManager.getColor(key) ?: UIManager.getColor(fallback) ?: Color.GRAY

    /** Background of the download list and everything around it (toolbar, split pane). */
    val listBackground: Color get() = color("ISDM.list.background", "Table.background")
    /** File name in a download row: a step softer than the normal text. */
    val listTitle: Color get() = color("ISDM.list.titleForeground", "Label.foreground")
    val emptyIconColor: Color get() = color("ISDM.list.emptyIconColor", "Panel.background")

    val sidebarBackground: Color get() = color("ISDM.sidebar.background", "Panel.background")
    val sidebarBorder: Color get() = color("ISDM.sidebar.borderColor", "Component.borderColor")
    val sidebarForeground: Color get() = color("ISDM.sidebar.foreground", "Label.foreground")
    val sidebarSelectedForeground: Color get() = color("ISDM.sidebar.selectedForeground", "Label.foreground")
    val sidebarSelection: Color get() = color("ISDM.sidebar.selectionBackground", "Button.background")
    val sidebarHover: Color get() = color("ISDM.sidebar.hoverBackground", "Button.background")
    val sidebarIcon: Color get() = color("ISDM.sidebar.iconColor", "Label.disabledForeground")
    val sidebarSection: Color get() = color("ISDM.sidebar.sectionForeground", "Label.disabledForeground")
    val sidebarCount: Color get() = color("ISDM.sidebar.countForeground", "Label.disabledForeground")
    val sidebarSelectedCount: Color get() = color("ISDM.sidebar.selectedCountForeground", "Label.foreground")

    /** Primary blue for fills, borders, bands and icons. Not for text: see [accentText]. */
    val accent: Color get() = color("ISDM.accent", "Component.accentColor")

    /**
     * Deep blue for text on light surfaces (WCAG AA); bright blue on dark. The primary
     * [accent] is for surfaces, *words* use this darker/lighter step. Falls back to
     * [accent] where a theme does not set it.
     */
    val accentText: Color get() = color("ISDM.accentText", "ISDM.accent")

    /** Frosted panel material of the frameless main window (translucent; painted over the desktop). */
    val glassPanel: Color get() = color("ISDM.glass.panelBackground", "ISDM.list.background")
    /** Hairline around the glass panel (painted over the translucent material). */
    val glassBorder: Color get() = color("ISDM.glass.borderColor", "ISDM.sidebar.borderColor")

    val pausedForeground: Color get() = color("ISDM.list.pausedForeground", "Label.foreground")
    val pausedBackground: Color get() = color("ISDM.list.pausedBackground", "Button.background")
    val failedForeground: Color get() = color("ISDM.list.failedForeground", "Actions.Red")
    val failedBackground: Color get() = color("ISDM.list.failedBackground", "Button.background")
    val seedingForeground: Color get() = color("ISDM.list.seedingForeground", "Actions.Green")
    val seedingBackground: Color get() = color("ISDM.list.seedingBackground", "Button.background")

    /** Classic list: the selected and hovered row's card, across the whole row. */
    val listSelectionBackground: Color get() = color("ISDM.list.selectionBackground", "Table.selectionInactiveBackground")
    val listHoverBackground: Color get() = color("ISDM.list.hoverBackground", "ISDM.sidebar.hoverBackground")
    /** Classic list: the subtitle and the row button icons, normally and on the selected row's card. */
    val listInfoForeground: Color get() = UIManager.getColor("ISDM.list.infoForeground") ?: Color.GRAY
    val listButtonColor: Color get() = listInfoForeground
    val listSelectedInfoForeground: Color get() = UIManager.getColor("ISDM.list.selectedInfoForeground") ?: listInfoForeground
    val listSelectedButtonColor: Color get() = UIManager.getColor("ISDM.list.selectedButtonColor") ?: listButtonColor

    /** Colors of a download row's round icon tile: [background] fill and [glyph] color. */
    data class Tile(val background: Color, val glyph: Color)

    /**
     * Tile for a download of [category] (null: a file no category claims). The fill is the
     * category color blended over the list background rather than a translucent color, so the
     * opaque badge panel paints cleanly.
     */
    fun tile(category: DownloadCategory?): Tile = tile(tileHue(category))

    fun tileHue(category: DownloadCategory?): Color = category?.let { categoryColor(it) } ?: otherColor

    /** [hovered] doubles the tint, for the tile under the mouse. */
    fun tile(hue: Color, hovered: Boolean = false): Tile {
        val tint = (UIManager.getInt("ISDM.list.tileTint").takeIf { it > 0 } ?: 22) * (if (hovered) 2 else 1)
        val shade = UIManager.getInt("ISDM.list.tileGlyphShade")
        return Tile(blend(listBackground, hue, tint / 100f), blend(hue, Color.BLACK, shade / 100f))
    }

    private val otherColor: Color get() = color("ISDM.category.other", "Component.accentColor")

    /**
     * [c] composited over the list background as an opaque color: a translucent status pill fill
     * looks the same on the selection card as it does on an unselected row.
     */
    fun solidOverList(c: Color): Color =
        if (c.alpha == 255) c else blend(listBackground, Color(c.red, c.green, c.blue), c.alpha / 255f)

    private fun blend(c: Color, towards: Color, amount: Float): Color = Color(
        (c.red + (towards.red - c.red) * amount).toInt(),
        (c.green + (towards.green - c.green) * amount).toInt(),
        (c.blue + (towards.blue - c.blue) * amount).toInt()
    )

    private const val CUSTOM_HUES = 4

    /**
     * Color of a category (sidebar dot, Category combo dot, row tile): the one the user picked, else
     * the theme's: built-ins have their own hue, a user category takes one of the custom hues picked
     * from its id, so it keeps the same color across restarts and edits.
     */
    /** Header gradient edge: 3px left edge + top highlight for the selected-row card. */
    val selectionEdge: Color get() = accent
    /** Active download fill (blue = down/primary in the glass tokens). */
    val goldGlow: Color get() = color("ISDM.progress.foreground", "ProgressBar.foreground")
    /** Active download bar track behind [goldGlow]. */
    val progressTrack: Color get() = color("ISDM.progress.background", "ProgressBar.background")
    /** In-content dialog header title: near-black on light, near-white on dark. */
    val dialogTitle: Color get() = color("ISDM.dialog.titleForeground", "Label.foreground")
    /** System Monitor page accents: one bright color per page. */
    val monitorProcesses: Color get() = color("ISDM.monitor.processes", "Component.accentColor")
    val monitorMemory: Color get() = color("ISDM.monitor.memory", "Component.accentColor")
    val monitorPerformance: Color get() = color("ISDM.monitor.performance", "Component.accentColor")

    fun categoryColor(category: DownloadCategory): Color =
        category.color?.let { Color(it) }
            ?: UIManager.getColor("ISDM.category.${category.id}")
            ?: UIManager.getColor("ISDM.category.custom${Math.floorMod(category.id.hashCode(), CUSTOM_HUES) + 1}")
            ?: sidebarIcon
}
