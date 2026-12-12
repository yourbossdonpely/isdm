package isdm.app.ui.components

import isdm.app.utils.px
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.JPanel

/**
 * Row background of the Classic list: a soft accent card across the whole row for a selected row,
 * and a faint neutral one for the row under the mouse.
 */
class RowWashPanel : JPanel() {
    var selected = false
    var hovered = false

    override fun paintComponent(g: Graphics) {
        g.color = AppTheme.listBackground
        g.fillRect(0, 0, width, height)
        if (!selected && !hovered) return
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val x = 4.px
        // The row's bottom border is the gap between rows; keep the card off it.
        val h = height - 3.px
        val arc = 12.px
        g2.color = if (selected) AppTheme.listSelectionBackground else AppTheme.listHoverBackground
        g2.fillRoundRect(x, 0, width - 2 * x, h, arc, arc)
        if (selected) {
            // Accent bar down the card's left side plus a 1px top highlight between the
            // rounded corners: the selection must read at a glance (owner, 2026-12-12).
            g2.color = AppTheme.selectionEdge
            val edge = 4.px
            g2.fillRoundRect(x, 2.px, edge, h - 4.px, edge, edge)
            g2.fillRect(x + arc / 2, 0, width - 2 * x - arc, 1.px)
        }
        g2.dispose()
    }
}
