package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import sw.surasnipers.fallingsky.client.config.CollectionTrackerConfig
import sw.surasnipers.fallingsky.client.systems.CollectionTrackerSystem
import sw.surasnipers.fallingsky.client.systems.SkyblockLocation

/**
 * Collection tracker screen. Open it with `/sk collection`.
 *
 * - Pick which group the HUD shows with `<` / `>` ("All items" shows the most collected items).
 * - Create / delete groups, and add items to the shown group (from the list, or by typing a name).
 * - Hide items you don't want on the HUD.
 * - Move the HUD, turn it on / off, reset the data.
 * - Pick which price the coin estimate uses (bazaar insta-sell, bazaar sell offer or NPC).
 */
class CollectionTrackerScreen : Screen(Component.literal("Collection Tracker")) {

    private companion object {
        const val PANEL_WIDTH = 340
        const val TOP = 8
        const val ROW_HEIGHT = 20
        const val ROW_SPACING = 25
        const val ENTRY_HEIGHT = 22
        const val TEXT_OFFSET_Y = 6
        const val BOTTOM_MARGIN = 28
        const val STATUS_OFFSET_Y = 12
        const val MAX_TEXT_LENGTH = 64
        const val NAME_COLUMN_WIDTH = 120
        const val COUNT_COLUMN_X = 125
        const val RATE_COLUMN_X = 185
        const val SMALL_BUTTON_WIDTH = 45
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GRAY = 0xFFAAAAAA.toInt()
        const val DARK_GRAY = 0xFF666666.toInt()
        const val GOLD = 0xFFFFAA00.toInt()
        const val GREEN = 0xFF55FF55.toInt()
        const val YELLOW = 0xFFFFFF55.toInt()
        const val ROW_BACKGROUND = 0x30FFFFFF
        const val ALL_ITEMS = "All items"
    }

    /** Index of the first item shown in the list. */
    private var scroll = 0

    /** Reset needs two clicks, so one misclick doesn't throw away hours of data. */
    private var confirmReset = false

    // Text typed in the boxes, kept here so it survives rebuilding the widgets.
    private var newGroupText = ""
    private var itemText = ""
    private var locationText = ""

    /** The item name box. The list is filtered by what is typed in it. */
    private var itemBox: EditBox? = null

    /** Feedback shown above the bottom buttons, e.g. "Added Enchanted Bone". */
    private var status: String? = null

    // Positions computed in init() and used when drawing.
    private var left = 0
    private var groupRowY = 0
    private var listTop = 0
    private var bottomY = 0
    private val shownRows = ArrayList<Row>()
    private var totalRows = 0

    /**
     * One item in the list. Items in the shown group use the group's own count and time ([millis]);
     * other items use the "All items" data.
     */
    private data class ListItem(val item: String, val count: Long, val millis: Long, val inGroup: Boolean)

    /** The numbers in the top line: for the shown group, or for all items. */
    private data class Totals(val label: String, val total: Long, val millis: Long, val perHour: Long?)

    private class Row(val y: Int, val data: ListItem, val hidden: Boolean)

    private val group get() = CollectionTrackerConfig.activeGroup

    override fun init() {
        shownRows.clear()
        itemBox = null
        left = width / 2 - PANEL_WIDTH / 2
        var y = TOP + 47

        // Group selector: < name >  [Delete]
        groupRowY = y
        val hasGroups = CollectionTrackerConfig.groups.isNotEmpty()
        addRenderableWidget(button("<", left, y, 20) { cycleGroup(-1) }).active = hasGroups
        addRenderableWidget(button(">", left + 230, y, 20) { cycleGroup(1) }).active = hasGroups
        addRenderableWidget(button("Delete group", left + 255, y, 85) { deleteGroup() }).active = group != null
        y += ROW_SPACING

        // New group, which price the coin estimate uses, and shard tracking
        textBox(left, y, 110, "New group name", newGroupText) { newGroupText = it }
        addRenderableWidget(button("Create", left + 113, y, 50) { createGroup() })
        addRenderableWidget(button("Price: ${CollectionTrackerConfig.priceMode.shortLabel}", left + 166, y, 100) { cyclePrice() })
        addRenderableWidget(button(if (CollectionTrackerConfig.trackShards) "Shards: On" else "Shards: Off", left + 270, y, 70) { toggleShards() })
        y += ROW_SPACING

        // Add an item to the group by name, e.g. one you haven't collected yet
        if (group != null) {
            itemBox = textBox(left, y, 250, "Item name, e.g. Enchanted Bone", itemText, ::onItemTyped)
            addRenderableWidget(button("Add to group", left + 255, y, 85) { addTypedItem() })
            y += ROW_SPACING

            // Area / island: the HUD switches to this group when you go there
            textBox(left, y, 135, "Area or island name", locationText) { locationText = it }
            addRenderableWidget(button("Set", left + 138, y, 35) { setLocation(locationText) })
            addRenderableWidget(button("This area", left + 176, y, 80) {
                SkyblockLocation.area()?.let(::setLocation) ?: refresh("No area found in the sidebar")
            })
            addRenderableWidget(button("This island", left + 259, y, 81) {
                SkyblockLocation.island()?.let(::setLocation) ?: refresh("No island found in the tab list")
            })
            y += ROW_SPACING
        }

        // Item list
        listTop = y + 4
        bottomY = height - BOTTOM_MARGIN + 5
        val rowsVisible = ((bottomY - STATUS_OFFSET_Y - 4 - listTop) / ENTRY_HEIGHT).coerceAtLeast(1)
        val rows = listRows()
        totalRows = rows.size
        scroll = scroll.coerceIn(0, (rows.size - rowsVisible).coerceAtLeast(0))
        rows.drop(scroll).take(rowsVisible).forEachIndexed { i, data ->
            val (item, _, _, inGroup) = data
            val rowY = listTop + i * ENTRY_HEIGHT
            val hidden = item in CollectionTrackerConfig.hiddenItems
            shownRows += Row(rowY, data, hidden)
            addRenderableWidget(button(if (hidden) "Show" else "Hide", left + 250, rowY, SMALL_BUTTON_WIDTH) {
                CollectionTrackerConfig.toggleHidden(item)
                refresh(if (hidden) "$item is shown on the HUD" else "$item is hidden on the HUD")
            })
            if (group != null) {
                addRenderableWidget(button(if (inGroup) "- Group" else "+ Group", left + 295, rowY, SMALL_BUTTON_WIDTH) {
                    toggleInGroup(item)
                })
            }
        }

        // Bottom bar
        var x = left
        for ((label, width, action) in listOf(
            Triple(if (CollectionTrackerConfig.hudEnabled) "HUD: On" else "HUD: Off", 58, ::toggleHud),
            Triple("Move HUD", 58) { minecraft.gui.setScreen(CollectionHudPositionScreen(this)) },
            Triple(if (CollectionTrackerConfig.trackInventory) "Inventory: On" else "Inventory: Off", 82, ::toggleInventory),
            Triple(if (confirmReset) "Confirm reset" else if (group != null) "Reset group" else "Reset data", 76, ::reset),
            Triple("Done", 50, ::onClose),
        )) {
            addRenderableWidget(button(label, x, bottomY, width, action))
            x += width + 4
        }
    }

    /**
     * Every collected item, plus items added to the group by name that haven't been collected yet.
     * Items in the shown group come first; then the most collected.
     *
     * While an item name is typed, only matching items are listed, and names that start with the
     * typed text come first. So typing "ench" lists "Enchanted ..." items at the top.
     */
    private fun listRows(): List<ListItem> {
        val group = CollectionTrackerConfig.activeGroup()
        val groupItems = group?.items.orEmpty()
        val names = sortedSetOf(String.CASE_INSENSITIVE_ORDER).apply {
            addAll(CollectionTrackerConfig.items.keys)
            addAll(groupItems)
        }
        val search = searchText()
        if (search != null) {
            return names.filter { it.contains(search, ignoreCase = true) }
                .map(::listItem)
                .sortedWith(
                    compareByDescending<ListItem> { it.item.startsWith(search, ignoreCase = true) }
                        .thenByDescending { it.count },
                )
        }
        return names.map(::listItem)
            .sortedWith(compareByDescending<ListItem> { it.inGroup }.thenByDescending { it.count })
    }

    /** What is typed in the item box, or `null` if nothing (or no group is shown, so the box is hidden). */
    private fun searchText(): String? = itemText.trim().takeIf { it.isNotEmpty() && group != null }

    private fun listItem(name: String): ListItem {
        val group = CollectionTrackerConfig.activeGroup()
        val groupName = CollectionTrackerConfig.activeGroup
        if (group != null && groupName != null && name in group.items) {
            // Time since the item was added to the group, so items added later still get a fair rate.
            val millis = CollectionTrackerSystem.groupItemMillis(groupName, group, name)
            return ListItem(name, group.countOf(name), millis, inGroup = true)
        }
        return ListItem(name, CollectionTrackerConfig.countOf(name), CollectionTrackerSystem.allItemsMillis(), inGroup = false)
    }

    /** Filters the list as you type, keeping the cursor in the box. */
    private fun onItemTyped(text: String) {
        itemText = text
        scroll = 0
        status = null
        rebuildWidgets()
        itemBox?.let(::setFocused)
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, delta)
        graphics.centeredText(font, title, width / 2, TOP, WHITE)

        // Totals for the shown group (its own data), or for all items.
        val name = CollectionTrackerConfig.activeGroup
        val group = CollectionTrackerConfig.activeGroup()
        val (label, total, millis, rate) = if (group != null && name != null) {
            Totals(
                "Group total", group.counts.values.sum(), CollectionTrackerSystem.groupMillis(name, group),
                CollectionTrackerSystem.groupPerHour(name, group),
            )
        } else {
            val millis = CollectionTrackerSystem.allItemsMillis()
            val total = CollectionTrackerConfig.totalItems
            Totals("All items", total, millis, CollectionTrackerSystem.perHour(total, millis))
        }
        val time = CollectionTrackerSystem.formatDuration(millis)
        graphics.centeredText(
            font,
            "$label: ${CollectionTrackerSystem.formatNumber(total)} (${CollectionTrackerSystem.formatPerHour(rate)}) - $time of data",
            width / 2, TOP + 12, GOLD,
        )
        val coins = if (group != null && name != null) {
            CollectionTrackerSystem.groupCoinText(name, group)
        } else {
            CollectionTrackerSystem.allItemsCoinText()
        }
        graphics.centeredText(font, "$coins - estimate", width / 2, TOP + 23, YELLOW)
        val here = listOfNotNull(SkyblockLocation.area(), SkyblockLocation.island()).joinToString(", ")
        graphics.centeredText(font, "You are in: ${here.ifEmpty { "unknown" }}", width / 2, TOP + 34, GRAY)

        // e.g. "Group: fig (Galatea)" when the group is set to an area or island.
        val location = CollectionTrackerConfig.activeGroup()?.location?.let { " ($it)" }.orEmpty()
        val groupName = group?.let { "Group: $it$location" } ?: ALL_ITEMS
        graphics.centeredText(font, groupName, left + 125, groupRowY + TEXT_OFFSET_Y, YELLOW)

        if (shownRows.isEmpty()) {
            val empty = searchText()?.let { "No items match '$it'. Click Add to group to add it anyway." }
                ?: "No items collected yet. Collect items that go into your sacks or inventory."
            graphics.centeredText(font, empty, width / 2, listTop + TEXT_OFFSET_Y, GRAY)
        }
        for ((i, row) in shownRows.withIndex()) {
            if ((scroll + i) % 2 == 0) graphics.fill(left - 2, row.y - 1, left + 248, row.y + ROW_HEIGHT + 1, ROW_BACKGROUND)
            val nameColor = when {
                row.hidden -> DARK_GRAY
                row.data.inGroup -> GREEN
                else -> WHITE
            }
            graphics.text(font, font.plainSubstrByWidth(row.data.item, NAME_COLUMN_WIDTH), left, row.y + TEXT_OFFSET_Y, nameColor)
            graphics.text(font, CollectionTrackerSystem.formatNumber(row.data.count), left + COUNT_COLUMN_X, row.y + TEXT_OFFSET_Y, WHITE)
            graphics.text(font, CollectionTrackerSystem.formatRate(row.data.count, row.data.millis), left + RATE_COLUMN_X, row.y + TEXT_OFFSET_Y, GOLD)
        }

        val message = status ?: if (totalRows > shownRows.size) {
            "${scroll + 1}-${scroll + shownRows.size} of $totalRows items (scroll for more)"
        } else {
            null
        }
        message?.let { graphics.centeredText(font, it, width / 2, bottomY - STATUS_OFFSET_Y, YELLOW) }
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true
        scroll -= scrollY.toInt()
        status = null
        rebuildWidgets()
        return true
    }

    /** Switches between "All items" and each group. The HUD shows the chosen one. */
    private fun cycleGroup(direction: Int) {
        val options = listOf<String?>(null) + CollectionTrackerConfig.groups.keys
        val index = options.indexOf(group)
        CollectionTrackerConfig.activeGroup = options[(index + direction).mod(options.size)]
        CollectionTrackerConfig.save()
        scroll = 0
        refresh(null)
    }

    private fun createGroup() {
        val name = newGroupText.trim().lowercase()
        when {
            name.isEmpty() -> refresh("Type a group name first")
            !CollectionTrackerConfig.createGroup(name) -> refresh("'$name' already exists")
            else -> {
                CollectionTrackerConfig.activeGroup = name
                CollectionTrackerConfig.save()
                newGroupText = ""
                scroll = 0
                refresh("Created '$name'. Add items with + Group or by typing a name.")
            }
        }
    }

    private fun deleteGroup() {
        val name = group ?: return
        CollectionTrackerConfig.deleteGroup(name)
        refresh("Deleted '$name'")
    }

    private fun addTypedItem() {
        val item = itemText.trim()
        if (item.isEmpty()) {
            refresh("Type an item name first")
            return
        }
        // Use the name as Hypixel writes it, if the item has been collected before.
        val name = CollectionTrackerConfig.items.keys.firstOrNull { it.equals(item, ignoreCase = true) } ?: item
        if (CollectionTrackerConfig.activeGroup()?.items?.contains(name) == true) {
            refresh("$name is already in the group")
            return
        }
        toggleInGroup(name)
        itemText = ""
    }

    private fun toggleInGroup(item: String) {
        val name = group ?: return
        val added = CollectionTrackerConfig.toggleInGroup(name, item)
        refresh(if (added) "Added $item to '$name'" else "Removed $item from '$name'")
    }

    /** Sets the shown group's area / island. An empty name removes it. */
    private fun setLocation(location: String) {
        val name = group ?: return
        val collectionGroup = CollectionTrackerConfig.activeGroup() ?: return
        collectionGroup.location = location.trim().ifEmpty { null }
        CollectionTrackerConfig.save()
        locationText = ""
        refresh(
            collectionGroup.location?.let { "'$name' is shown when you are in $it" }
                ?: "'$name' is no longer tied to an area",
        )
    }

    /** Switches the coin estimate between bazaar insta-sell, bazaar sell offer and NPC price. */
    private fun cyclePrice() {
        CollectionTrackerConfig.priceMode = CollectionTrackerConfig.priceMode.next()
        CollectionTrackerConfig.save()
        refresh("Coin estimate uses: ${CollectionTrackerConfig.priceMode.label}")
    }

    /** Turns counting items that come into the inventory (not only sacks) on or off. */
    private fun toggleInventory() {
        CollectionTrackerConfig.trackInventory = !CollectionTrackerConfig.trackInventory
        CollectionTrackerConfig.save()
        refresh(if (CollectionTrackerConfig.trackInventory) "Items coming into your inventory are tracked too" else "Only sack items are tracked")
    }

    /** Turns tracking attribute shards on or off. */
    private fun toggleShards() {
        CollectionTrackerConfig.trackShards = !CollectionTrackerConfig.trackShards
        CollectionTrackerConfig.save()
        refresh(if (CollectionTrackerConfig.trackShards) "Shards are tracked" else "Shards are not tracked")
    }

    private fun toggleHud() {
        CollectionTrackerConfig.hudEnabled = !CollectionTrackerConfig.hudEnabled
        CollectionTrackerConfig.save()
        refresh(null)
    }

    /** Resets the shown group's data, or the "All items" data if no group is shown. */
    private fun reset() {
        val name = group
        val collectionGroup = CollectionTrackerConfig.activeGroup()
        when {
            !confirmReset && collectionGroup != null ->
                refresh("Click again to clear the counts and time of '$name'", pendingReset = true)
            !confirmReset ->
                refresh("Click again to clear the All items counts and time", pendingReset = true)
            collectionGroup != null -> {
                collectionGroup.reset()
                CollectionTrackerConfig.save()
                refresh("Reset '$name'. Its items are kept.")
            }
            else -> {
                CollectionTrackerConfig.reset()
                scroll = 0
                refresh("All items data reset. Groups and hidden items are kept.")
            }
        }
    }

    /** Rebuilds the buttons after a change. Any click other than Reset cancels a pending reset. */
    private fun refresh(message: String?, pendingReset: Boolean = false) {
        confirmReset = pendingReset
        status = message
        rebuildWidgets()
    }

    private fun button(text: String, x: Int, y: Int, width: Int, onPress: () -> Unit): Button =
        Button.builder(Component.literal(text)) { onPress() }.bounds(x, y, width, ROW_HEIGHT).build()

    private fun textBox(x: Int, y: Int, width: Int, hint: String, value: String, onChange: (String) -> Unit): EditBox {
        val box = EditBox(font, x, y, width, ROW_HEIGHT, Component.literal(hint))
        box.setMaxLength(MAX_TEXT_LENGTH)
        box.setHint(Component.literal(hint))
        box.setValue(value)
        box.setResponder(onChange)
        return addRenderableWidget(box)
    }
}
