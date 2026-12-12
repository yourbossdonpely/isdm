package isdm.app.ui.components

import com.formdev.flatlaf.FlatClientProperties
import com.formdev.flatlaf.FlatLaf
import isdm.app.AppContext
import isdm.app.AppMain
import isdm.app.I8N.text
import isdm.app.ui.screens.AboutDialog
import isdm.app.ui.screens.SettingsWindow
import isdm.app.utils.RemixIcon
import isdm.app.utils.SingleWindows
import isdm.app.utils.WEBSITE_HELP_URL
import isdm.app.utils.WEBSITE_URL
import isdm.app.utils.createIcon
import isdm.app.utils.openInDefaultBrowser
import isdm.app.utils.px
import isdm.app.utils.scaledSize
import isdm.app.utils.showMenu
import isdm.app.utils.shownWindow
import isdm.core.util.Logger
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Insets
import java.awt.event.ActionEvent
import java.awt.event.ActionListener
import javax.swing.Box
import javax.swing.ButtonGroup
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JRadioButtonMenuItem
import javax.swing.BoxLayout
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

class AppToolBar(
    searchCallback: (String) -> Unit,
    private val buttonCallback: ActionListener,
    private val sortCallback: (SortKey, Boolean) -> Unit,
    /** Invoked after the settings window saves, so the main window can apply settings it reads once. */
    private val settingsSavedCallback: () -> Unit = {}
) {
    private val btnNew: JButton
    private val btnSort: JButton
    private val btnSettings: JButton
    private val btnTheme: JButton
    private val btnClear: JButton
    private val btnMenu: JButton
    private val btnDelete: JButton
    /** Every labeled pill button, for style/width refresh after a live theme switch. */
    private val pillButtons = mutableListOf<JButton>()
    // A plain panel, not a JToolBar: a real toolbar forces borderless tool-button styling,
    // which would make the glass pills invisible (seen in the first running screenshot).
    private val toolbar = JPanel().apply { layout = BoxLayout(this, BoxLayout.X_AXIS) }
    private val btnNewGap: Component
    private val btnSortGap: Component
    private val btnSettingsGap: Component
    private val btnThemeGap: Component
    private val btnClearGap: Component
    private val btnDeleteGap: Component
    private val contextMenu: JPopupMenu
    private val sortMenu: JPopupMenu
    private val newMenu: JPopupMenu
    private lateinit var mSettings: JMenuItem
    private lateinit var mHelp: JMenuItem
    private lateinit var mUpdate: JMenuItem
    private lateinit var mAbout: JMenuItem
    private lateinit var mExit: JMenuItem
    private lateinit var mSortNameAsc: JMenuItem
    private lateinit var mSortNameDesc: JMenuItem
    private lateinit var mSortSizeAsc: JMenuItem
    private lateinit var mSortSizeDesc: JMenuItem
    private lateinit var mSortDateAsc: JMenuItem
    private lateinit var mSortDateDesc: JMenuItem


    init {
        this.contextMenu = createContextMenu()
        this.sortMenu = createSortMenu()
        this.newMenu = createNewMenu()
        // Opens the kind-of-download menu; the main window's TOOL_DOWNLOAD action is its first item.
        this.btnNew = createToolButton(RemixIcon.ADD_LARGE_FILL, {}, "TOOL_DOWNLOAD", CategoryStyle.ACCENT)
        this.btnNew.addActionListener {
            showMenu(btnNew, newMenu, alignStart = true)
        }
        this.btnNewGap = Box.createRigidArea(scaledSize(12, 0))

        this.btnClear = createToolButton(RemixIcon.DELETE_BIN_LINE, buttonCallback, "TOOL_CLEAR", CategoryStyle.DANGER)
        this.btnClearGap = Box.createRigidArea(scaledSize(12, 0))

        this.btnDelete = createToolButton(RemixIcon.DELETE_BIN_LINE, buttonCallback, "TOOL_DELETE", CategoryStyle.DANGER)
        this.btnDeleteGap = Box.createRigidArea(scaledSize(12, 0))

        this.btnSort = createToolButton(RemixIcon.SORT_DESC, buttonCallback, "TOOL_SORT", CategoryStyle.neutralIcon()) // "Stop all");
        this.btnSort.addActionListener {
            showMenu(btnSort, sortMenu)
        }
        this.btnSortGap = Box.createRigidArea(scaledSize(12, 0))

        this.btnSettings = createToolButton(RemixIcon.SETTINGS_4_LINE, buttonCallback, "TOOL_SETTINGS", CategoryStyle.neutralIcon()) // "Settings");
        this.btnSettingsGap = Box.createRigidArea(scaledSize(12, 0))
        this.btnSettings.addActionListener { showSettings() }

        // Light/dark switch right after Settings: labeled with the mode it switches TO.
        val darkNow = FlatLaf.isLafDark()
        val themeKey = if (darkNow) "TOOL_LIGHT" else "TOOL_DARK"
        this.btnTheme = createToolButton(
            if (darkNow) RemixIcon.SUN_FILL else RemixIcon.MOON_FILL, {}, themeKey, CategoryStyle.neutralIcon()
        ).apply {
            toolTipText = text(themeKey)
            accessibleContext.accessibleName = text(themeKey)
            addActionListener { toggleTheme() }
        }
        this.btnThemeGap = Box.createRigidArea(scaledSize(12, 0))

        this.btnMenu = createToolButton(RemixIcon.MENU_LINE, CategoryStyle.neutralIcon()).apply {
            // Icon-only button: give hover text and screen readers the same name the row buttons carry.
            toolTipText = text("TOOL_MENU")
            accessibleContext.accessibleName = text("TOOL_MENU")
        }
        btnMenu.addActionListener {
            showMenu(btnMenu, contextMenu)
        }

        toolbar.apply {
            add(btnNew)
            add(btnNewGap)
            add(btnClear)
            add(btnClearGap)
            add(btnSort)
            add(btnSortGap)
            add(btnSettings)
            add(btnSettingsGap)
            add(btnTheme)
            add(btnThemeGap)
            add(btnDelete)
            add(btnDeleteGap)
            add(Box.createHorizontalGlue())

            // Transparent: the frosted glass panel behind the toolbar shows through.
            isOpaque = false
        }

        val txtSearch = JTextField(12).apply {
            addActionListener {
                searchCallback(this.text)
            }
            putClientProperty(FlatClientProperties.STYLE, "arc: 999")
            putClientProperty("JTextField.placeholderText", text("SEARCH"))
            putClientProperty(
                "JTextField.trailingIcon", createIcon(RemixIcon.SEARCH_LINE, 16, CategoryStyle.neutralIcon())
            )
            accessibleContext.accessibleName = text("SEARCH")
        }
        val d = txtSearch.preferredSize
        val d2 = Dimension(d.width, d.height + 5.px)
        txtSearch.maximumSize = d2
        txtSearch.preferredSize = d2
        // The search field gives way first when the window narrows; the labeled buttons never clip.
        txtSearch.minimumSize = Dimension(80.px, d2.height)

        toolbar.apply {
            add(txtSearch)
            add(Box.createRigidArea(scaledSize(12, 0)))
            add(btnMenu)
            add(Box.createRigidArea(scaledSize(12, 0)))
        }

        pillButtons += listOf(btnNew, btnClear, btnDelete, btnSort, btnSettings, btnTheme, btnMenu)
        // A live theme switch re-skins every button; pill styles and the theme button's
        // label/icon are computed from the old theme, so refresh them when it happens.
        AppMain.addThemeChangeListener { refreshAfterThemeChange() }
    }

    private fun createContextMenu(): JPopupMenu {
        val a = createMenuListener()
        val ctx = JPopupMenu()
        mSettings = addMenuItem("TITLE_SETTINGS", ctx, a)
        mUpdate = addMenuItem("MENU_UPDATE", ctx, a)
        mHelp = addMenuItem("MENU_HELP_SUP", ctx, a)
        mAbout = addMenuItem("MENU_ABOUT", ctx, a)
        addMenuItem("MENU_SYS_MONITOR", ctx, a)
        addMenuItem("MENU_INSIGHTS", ctx, a)
        mExit = addMenuItem("MENU_EXIT", ctx, a)
        return ctx
    }

    /** The + New menu: one item per kind of download. */
    private fun createNewMenu(): JPopupMenu {
        val ctx = JPopupMenu()
        val window = { SwingUtilities.windowForComponent(toolbar) }
        fun item(key: String, action: () -> Unit) = ctx.add(JMenuItem(text(key)).apply {
            name = key
            addActionListener { action() }
        })
        item("NEW_HTTP_DOWNLOAD") { AppContext.app.addDownload(null) }
        item("NEW_VIDEO_DOWNLOAD") { AppMenuHandler.showVideoDialog(window()) }
        item("NEW_TORRENT_DOWNLOAD") { AppMenuHandler.showTorrentDialog(window()) }
        item("MENU_STREAM_DOWNLOAD") { AppMenuHandler.showStreamDialog(window()) }
        item("MENU_BATCH_DOWNLOAD") { AppMenuHandler.showBatchDialog(window()) }
        return ctx
    }

    private fun createSortMenu(): JPopupMenu {
        val a = createSortMenuListener()
        val ctx = JPopupMenu()
        val group = ButtonGroup()
        mSortNameAsc = addSortMenuItem("SORT_NAME_ASC", SortKey.NAME, true, ctx, group, a)
        mSortNameDesc = addSortMenuItem("SORT_NAME_DESC", SortKey.NAME, false, ctx, group, a)
        ctx.addSeparator()
        mSortSizeAsc = addSortMenuItem("SORT_SIZE_ASC", SortKey.SIZE, true, ctx, group, a)
        mSortSizeDesc = addSortMenuItem("SORT_SIZE_DESC", SortKey.SIZE, false, ctx, group, a)
        ctx.addSeparator()
        mSortDateAsc = addSortMenuItem("SORT_DATE_ASC", SortKey.DATE, true, ctx, group, a)
        mSortDateDesc = addSortMenuItem("SORT_DATE_DESC", SortKey.DATE, false, ctx, group, a)
        return ctx
    }

    /** A radio item checked when it is the saved sort order; the [group] moves the check on click. */
    private fun addSortMenuItem(
        id: String, key: SortKey, ascending: Boolean, menu: JComponent, group: ButtonGroup, a: ActionListener
    ): JMenuItem {
        val config = AppContext.config
        val mItem = JRadioButtonMenuItem(text(id)).apply {
            name = id
            isSelected = config.sortKey == key && config.sortAscending == ascending
            addActionListener(a)
        }
        group.add(mItem)
        menu.add(mItem)
        return mItem
    }

    private fun createSortMenuListener(): ActionListener {
        return ActionListener { e: ActionEvent ->
            val name = (e.source as? JComponent)?.name
            when (name) {
                "SORT_NAME_ASC" -> sortCallback(SortKey.NAME, true)
                "SORT_NAME_DESC" -> sortCallback(SortKey.NAME, false)
                "SORT_SIZE_ASC" -> sortCallback(SortKey.SIZE, true)
                "SORT_SIZE_DESC" -> sortCallback(SortKey.SIZE, false)
                "SORT_DATE_ASC" -> sortCallback(SortKey.DATE, true)
                "SORT_DATE_DESC" -> sortCallback(SortKey.DATE, false)
            }
        }
    }

    private fun addMenuItem(id: String, menu: JComponent, a: ActionListener): JMenuItem {
        val mItem = JMenuItem(text(id)).apply {
            name = id
            addActionListener(a)
        }
        menu.add(mItem)
        return mItem
    }

    private fun createMenuListener(): ActionListener {
        return ActionListener { e: ActionEvent ->
            val name = (e.source as? JComponent)?.name
            when (name) {
                "TITLE_SETTINGS" -> {
                    showSettings()
                }

                "MENU_LANG" -> {

                }

                "MENU_UPDATE" -> {
                    buttonCallback.actionPerformed(e)
                }

                "MENU_HELP_SUP" -> {
                    openInDefaultBrowser(WEBSITE_HELP_URL)
                }

                "MENU_ABOUT" -> {
                    AboutDialog.open(SwingUtilities.windowForComponent(toolbar))
                }

                "MENU_SYS_MONITOR" -> {
                    SingleWindows.show(isdm.app.ui.screens.SystemMonitorWindow::class) {
                        isdm.app.ui.screens.SystemMonitorWindow()
                    }
                }

                "MENU_INSIGHTS" -> {
                    SingleWindows.show(isdm.app.ui.screens.InsightsWindow::class) {
                        isdm.app.ui.screens.InsightsWindow()
                    }
                }

                "MENU_EXIT" -> {
                    isdm.app.utils.AppExit.exit()
                }
            }
        }
    }

    /**
     * Light/dark toggle: saves the opposite mode as an explicit theme and applies it
     * immediately in this process (see [AppMain.applyThemeLive]); the registered
     * listener refreshes this toolbar's buttons. No restart, no prompt.
     */
    private fun toggleTheme() {
        val config = AppContext.config
        config.theme = if (FlatLaf.isLafDark()) "light" else "dark"
        config.save()
        AppMain.applyThemeLive(config.theme)
    }

    /** Rebuilds everything on these buttons that was computed from the previous theme. */
    private fun refreshAfterThemeChange() {
        val darkNow = FlatLaf.isLafDark()
        val themeKey = if (darkNow) "TOOL_LIGHT" else "TOOL_DARK"
        btnTheme.text = text(themeKey)
        btnTheme.name = themeKey
        btnTheme.icon = createIcon(if (darkNow) RemixIcon.SUN_FILL else RemixIcon.MOON_FILL, 16, CategoryStyle.neutralIcon())
        btnTheme.toolTipText = text(themeKey)
        btnTheme.accessibleContext.accessibleName = text(themeKey)
        for (btn in pillButtons) {
            btn.putClientProperty(FlatClientProperties.STYLE, pillStyle())
            btn.updateUI()
            fitButton(btn)
        }
        toolbar.revalidate()
        toolbar.repaint()
    }

    /**
     * Sizes [btn] to its real label: measured text + icon + gap + margins, plus slack.
     * The minimum tracks the measured width (recomputed on theme/font change), so the
     * label can never clip inside the pill at any UI scale.
     */
    private fun fitButton(btn: JButton) {
        val font = btn.font ?: UIManager.getFont("Button.font") ?: return
        val fm = btn.getFontMetrics(font)
        val label = btn.text ?: ""
        val textW = if (label.isEmpty()) 0 else fm.stringWidth(label)
        val iconW = btn.icon?.iconWidth ?: 0
        val gap = if (textW > 0 && iconW > 0) btn.iconTextGap else 0
        val insets = btn.insets ?: Insets(6.px, 14.px, 6.px, 14.px)
        val width = textW + iconW + gap + insets.left + insets.right + 4.px
        val height = btn.preferredSize.height
        btn.minimumSize = Dimension(width, height)
        if (btn.preferredSize.width < width) btn.preferredSize = Dimension(width, height)
    }

    private fun showSettings() {
        SingleWindows.show(SettingsWindow::class) {
            SettingsWindow().apply {
                onSaved = settingsSavedCallback
                setLocationRelativeTo(shownWindow(toolbar))
                loadConfig()
            }
        }
    }

    val component: Component
        get() = toolbar

    fun setMultiSelectView(isMultiSelect: Boolean) {
        btnSettings.isVisible = !isMultiSelect
        btnSettingsGap.isVisible = !isMultiSelect
        btnTheme.isVisible = !isMultiSelect
        btnThemeGap.isVisible = !isMultiSelect

        btnClear.isVisible = !isMultiSelect
        btnClearGap.isVisible = !isMultiSelect

        btnDelete.isVisible = isMultiSelect
        btnDeleteGap.isVisible = isMultiSelect
    }

    /** FlatLaf style for a glass pill button: card fill + hairline border, theme-derived. */
    private fun pillStyle(): String {
        fun hex(c: Color) = "#%02X%02X%02X".format(c.red, c.green, c.blue)
        val bg = UIManager.getColor("Button.background") ?: Color.WHITE
        // Strengthen the hairline toward the contrast pole so the pill reads at a glance
        // in bright light too (the raw token border is 10% black/white — nearly invisible).
        val base = AppTheme.solidOverList(UIManager.getColor("Component.borderColor") ?: Color.GRAY)
        val lum = (0.299 * bg.red + 0.587 * bg.green + 0.114 * bg.blue) / 255.0
        val border = if (lum > 0.5) {
            Color((base.red * 0.72).toInt(), (base.green * 0.72).toInt(), (base.blue * 0.72).toInt())
        } else {
            Color(
                base.red + ((255 - base.red) * 0.28).toInt(),
                base.green + ((255 - base.green) * 0.28).toInt(),
                base.blue + ((255 - base.blue) * 0.28).toInt(),
            )
        }
        return "arc: 999; background: ${hex(bg)}; borderColor: ${hex(border)}"
    }

    private fun createToolButton(
        iconName: RemixIcon,
        callback: ActionListener,
        key: String,
        iconColor: Color = CategoryStyle.neutralIcon()
    ): JButton {
        return JButton(text(key)).apply {
            name = key
            // Glass pill buttons: full radius AND a visible card fill (an arc alone on a
            // transparent toolbar button is invisible). Colors are the theme's own.
            putClientProperty("JButton.buttonType", "roundRect")
            putClientProperty(FlatClientProperties.STYLE, pillStyle())
            iconTextGap = 8.px
            icon = createIcon(iconName, 16, iconColor)
            // Generous pill padding, so the label breathes inside the pill at any scale.
            margin = Insets(6.px, 14.px, 6.px, 14.px)
            // Never shrink below the measured full label: a narrow window clips the search first.
            fitButton(this)
            addActionListener(callback)
        }
    }

    private fun createToolButton(iconName: RemixIcon, iconColor: Color = CategoryStyle.neutralIcon()): JButton {
        return JButton().apply {
            putClientProperty("JButton.buttonType", "roundRect")
            putClientProperty(FlatClientProperties.STYLE, pillStyle())
            icon = createIcon(iconName, 16, iconColor)
            margin = Insets(6.px, 12.px, 6.px, 12.px)
            minimumSize = preferredSize
        }
    }
}
