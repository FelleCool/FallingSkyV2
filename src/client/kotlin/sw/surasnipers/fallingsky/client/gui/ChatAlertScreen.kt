package sw.surasnipers.fallingsky.client.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.AbstractSliderButton
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import sw.surasnipers.fallingsky.client.config.AlertEntry
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.systems.ChatAlertSystem
import kotlin.math.roundToInt

/**
 * Chat alert settings screen: sound volume, choosing a group (list),
 * and adding / removing the text alerts in it. Open it with `/sk textmenu`.
 */
class ChatAlertScreen : Screen(Component.literal("Chat Alerts")) {

    private companion object {
        const val PANEL_WIDTH = 310
        const val ROW_HEIGHT = 20
        const val ROW_SPACING = 25
        const val ENTRY_HEIGHT = 22
        const val TOP = 30
        const val BOTTOM_MARGIN = 30
        const val TEXT_OFFSET_Y = 6
        const val STATUS_OFFSET_Y = 12
        const val MAX_TEXT_LENGTH = 256
        const val TRIGGER_COLUMN_WIDTH = 120
        const val DISPLAY_COLUMN_WIDTH = 120
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GRAY = 0xFFAAAAAA.toInt()
        const val YELLOW = 0xFFFFFF55.toInt()
    }

    /** The group being edited. Starts on the active group, or the first one. */
    private var selected: String? = ChatAlertConfig.activeList ?: ChatAlertConfig.lists.keys.firstOrNull()
    private var page = 0
    private var pageCount = 1

    // Text typed in the boxes, kept here so it survives rebuilding the widgets.
    private var newGroupText = ""
    private var triggerText = ""
    private var displayText = ""

    /** Feedback shown at the bottom, e.g. "Group already exists". */
    private var status: Component? = null

    // Positions computed in init() and used when drawing labels.
    private var left = 0
    private var groupRowY = 0
    private var bottomY = 0
    private val shownEntries = ArrayList<Pair<Int, AlertEntry>>()

    private val selectedEntries: List<AlertEntry>
        get() = selected?.let { ChatAlertConfig.lists[it] }.orEmpty()

    override fun init() {
        shownEntries.clear()
        // The group may have been deleted, or there may be none yet. (The map can't be asked about a null key.)
        if (selected?.let { it in ChatAlertConfig.lists } != true) selected = ChatAlertConfig.lists.keys.firstOrNull()
        left = width / 2 - PANEL_WIDTH / 2
        var y = TOP

        // Sound volume
        addRenderableWidget(VolumeSlider(left, y, 200, ROW_HEIGHT))
        addRenderableWidget(button("Test sound", left + 205, y, 105) { ChatAlertSystem.playSound() })
        y += ROW_SPACING

        // Group selector: < name >  [Set active]  [Delete]
        groupRowY = y
        val hasGroup = selected != null
        val manyGroups = ChatAlertConfig.lists.size > 1
        addRenderableWidget(button("<", left, y, 20) { cycleGroup(-1) }).active = manyGroups
        addRenderableWidget(button(">", left + 158, y, 20) { cycleGroup(1) }).active = manyGroups
        val isActive = hasGroup && ChatAlertConfig.activeList == selected
        addRenderableWidget(button(if (isActive) "Active ✔" else "Set active", left + 180, y, 65) { toggleActive() })
            .active = hasGroup
        addRenderableWidget(button("Delete", left + 247, y, 63) { deleteGroup() }).active = hasGroup
        y += ROW_SPACING

        // New group
        textBox(left, y, 200, "New group name", newGroupText) { newGroupText = it }
        addRenderableWidget(button("Create group", left + 205, y, 105) { createGroup() })
        y += ROW_SPACING

        // New text alert in the selected group
        textBox(left, y, 125, "Chat text", triggerText) { triggerText = it }.active = hasGroup
        textBox(left + 128, y, 125, "Screen text (&c = red)", displayText) { displayText = it }.active = hasGroup
        addRenderableWidget(button("Add", left + 256, y, 54) { addEntry() }).active = hasGroup
        y += ROW_SPACING + 5

        // Text alerts in the selected group, one page at a time
        bottomY = height - BOTTOM_MARGIN + 5
        // Leave room above the bottom bar for the status line.
        val perPage = ((bottomY - STATUS_OFFSET_Y - 5 - y) / ENTRY_HEIGHT).coerceAtLeast(1)
        val entries = selectedEntries
        pageCount = ((entries.size + perPage - 1) / perPage).coerceAtLeast(1)
        page = page.coerceIn(0, pageCount - 1)
        entries.drop(page * perPage).take(perPage).forEachIndexed { i, entry ->
            val rowY = y + i * ENTRY_HEIGHT
            shownEntries += rowY to entry
            addRenderableWidget(button("Remove", left + 250, rowY, 60) { removeEntry(entry) })
        }

        // Bottom bar: page buttons and Done
        addRenderableWidget(button("<", left, bottomY, 20) { changePage(-1) }).active = page > 0
        addRenderableWidget(button(">", left + 80, bottomY, 20) { changePage(1) }).active = page < pageCount - 1
        addRenderableWidget(button("Move text", left + 105, bottomY, 100) {
            minecraft.gui.setScreen(AlertPositionScreen(this))
        })
        addRenderableWidget(button("Done", left + 210, bottomY, 100) { onClose() })
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        super.extractRenderState(graphics, mouseX, mouseY, delta)
        graphics.centeredText(font, title, width / 2, TOP - 18, WHITE)

        val groupName = selected ?: "(no groups yet)"
        graphics.centeredText(font, Component.literal(groupName), left + 89, groupRowY + TEXT_OFFSET_Y, YELLOW)

        if (selected != null && shownEntries.isEmpty()) {
            graphics.text(font, "No text alerts in this group yet", left, groupRowY + 3 * ROW_SPACING + 5 + TEXT_OFFSET_Y, GRAY)
        }
        for ((rowY, entry) in shownEntries) {
            val trigger = font.plainSubstrByWidth(entry.trigger, TRIGGER_COLUMN_WIDTH)
            graphics.text(font, trigger, left, rowY + TEXT_OFFSET_Y, WHITE)
            val display = entry.display?.let { font.plainSubstrByWidth(it, DISPLAY_COLUMN_WIDTH) }
            if (display != null) {
                graphics.text(font, ChatAlertSystem.colored(display), left + 125, rowY + TEXT_OFFSET_Y, WHITE)
            } else {
                graphics.text(font, "(/sk textut text)", left + 125, rowY + TEXT_OFFSET_Y, GRAY)
            }
        }

        graphics.centeredText(font, "${page + 1}/$pageCount", left + 50, bottomY + TEXT_OFFSET_Y, WHITE)
        status?.let { graphics.centeredText(font, it, width / 2, bottomY - STATUS_OFFSET_Y, YELLOW) }
    }

    /** Saves when the screen closes for any reason (Done, Esc, disconnect), mainly for the volume. */
    override fun removed() {
        ChatAlertConfig.save()
        super.removed()
    }

    private fun cycleGroup(direction: Int) {
        val names = ChatAlertConfig.lists.keys.toList()
        if (names.isEmpty()) return
        val index = names.indexOf(selected)
        selected = names[(index + direction).mod(names.size)]
        page = 0
        refresh(null)
    }

    private fun toggleActive() {
        val name = selected ?: return
        val nowActive = ChatAlertConfig.activeList != name
        ChatAlertConfig.activeList = if (nowActive) name else null
        ChatAlertConfig.save()
        refresh(if (nowActive) "'$name' is now active" else "No group active")
    }

    private fun deleteGroup() {
        val name = selected ?: return
        ChatAlertConfig.deleteList(name)
        selected = null
        refresh("Deleted '$name'")
    }

    private fun createGroup() {
        val name = newGroupText.trim().lowercase()
        when {
            name.isEmpty() -> refresh("Type a group name first")
            name.contains(' ') -> refresh("Group names can't have spaces")
            !ChatAlertConfig.createList(name) -> refresh("'$name' already exists")
            else -> {
                selected = name
                newGroupText = ""
                page = 0
                refresh("Created '$name'")
            }
        }
    }

    private fun addEntry() {
        val name = selected ?: return
        val trigger = triggerText.trim()
        if (trigger.isEmpty()) {
            refresh("Type the chat text first")
            return
        }
        val entry = AlertEntry(trigger, displayText.trim().ifEmpty { null })
        val replaced = ChatAlertConfig.putEntry(name, entry)
        triggerText = ""
        displayText = ""
        refresh(if (replaced) "Updated '$trigger'" else "Added '$trigger'")
    }

    private fun removeEntry(entry: AlertEntry) {
        val name = selected ?: return
        ChatAlertConfig.removeEntry(name, entry.trigger)
        refresh("Removed '${entry.trigger}'")
    }

    private fun changePage(direction: Int) {
        page += direction
        refresh(null)
    }

    private fun refresh(message: String?) {
        status = message?.let { Component.literal(it) }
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

    private class VolumeSlider(x: Int, y: Int, width: Int, height: Int) :
        AbstractSliderButton(x, y, width, height, Component.empty(), ChatAlertConfig.soundVolume.toDouble()) {

        init {
            updateMessage()
        }

        override fun updateMessage() {
            message = Component.literal("Sound volume: ${(value * 100).roundToInt()}%")
        }

        override fun applyValue() {
            ChatAlertConfig.soundVolume = value.toFloat()
        }

        /** Plays the sound when the slider is let go, so you hear the new volume. */
        override fun onRelease(event: MouseButtonEvent) {
            super.onRelease(event)
            ChatAlertSystem.playSound()
        }
    }
}
