package sw.surasnipers.fallingsky.client.commands

import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import sw.surasnipers.fallingsky.client.config.AlertEntry
import sw.surasnipers.fallingsky.client.config.ChatAlertConfig
import sw.surasnipers.fallingsky.client.utils.ChatUtils

/**
 * Saved lists of chat texts:
 *
 * `/sk textlist create <list>`        - make a new empty list
 * `/sk textlist delete <list>`        - delete a list
 * `/sk textlist add <list> <text>`    - add a text to a list; it shows the `/sk textut` text
 * `/sk textlist add <list> <text> | <display>` - add a text with its own display text (or change it)
 * `/sk textlist remove <list> <text>` - remove a text from a list
 * `/sk textlist use <list>`           - make a list the active one
 * `/sk textlist off`                  - turn off the active list
 * `/sk textlist show [list]`          - show all lists, or the texts in one list
 */
object ChatAlertListCommand {

    private const val LIST = "list"
    private const val TEXT = "text"

    /** Splits a chat text from its display text in `/sk textlist add`. */
    private const val DISPLAY_SEPARATOR = "|"

    private val LIST_SUGGESTIONS = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        ChatAlertConfig.lists.keys.forEach(builder::suggest)
        builder.buildFuture()
    }

    private val TEXT_SUGGESTIONS = SuggestionProvider<FabricClientCommandSource> { context, builder ->
        ChatAlertConfig.lists[listName(context)].orEmpty().forEach { builder.suggest(it.trigger) }
        builder.buildFuture()
    }

    fun register(root: SkCommandRoot) {
        root.register(
            ClientCommands.literal("textlist")
                .then(ClientCommands.literal("create").then(listArgument(suggest = false).executes(::create)))
                .then(ClientCommands.literal("delete").then(listArgument().executes(::delete)))
                .then(
                    ClientCommands.literal("add").then(
                        listArgument().then(
                            ClientCommands.argument(TEXT, StringArgumentType.greedyString()).executes(::add)
                        )
                    )
                )
                .then(
                    ClientCommands.literal("remove").then(
                        listArgument().then(
                            ClientCommands.argument(TEXT, StringArgumentType.greedyString())
                                .suggests(TEXT_SUGGESTIONS)
                                .executes(::remove)
                        )
                    )
                )
                .then(ClientCommands.literal("use").then(listArgument().executes(::use)))
                .then(ClientCommands.literal("off").executes(::off))
                .then(ClientCommands.literal("show").executes(::showAll).then(listArgument().executes(::showOne)))
        )
    }

    private fun listArgument(suggest: Boolean = true) =
        ClientCommands.argument(LIST, StringArgumentType.word()).apply {
            if (suggest) suggests(LIST_SUGGESTIONS)
        }

    private fun listName(context: CommandContext<FabricClientCommandSource>): String =
        StringArgumentType.getString(context, LIST).lowercase()

    /** Runs [action] on the named list, or tells the player it does not exist. */
    private fun withList(
        context: CommandContext<FabricClientCommandSource>,
        action: (name: String, entries: MutableList<AlertEntry>) -> Unit,
    ): Int {
        val name = listName(context)
        val entries = ChatAlertConfig.lists[name]
        if (entries == null) {
            ChatUtils.send("No list named '$name'. Make it with /sk textlist create $name")
        } else {
            action(name, entries)
        }
        return Command.SINGLE_SUCCESS
    }

    private fun create(context: CommandContext<FabricClientCommandSource>): Int {
        val name = listName(context)
        if (ChatAlertConfig.createList(name)) {
            ChatUtils.send("Created list '$name'")
        } else {
            ChatUtils.send("List '$name' already exists")
        }
        return Command.SINGLE_SUCCESS
    }

    private fun delete(context: CommandContext<FabricClientCommandSource>): Int = withList(context) { name, _ ->
        ChatAlertConfig.deleteList(name)
        ChatUtils.send("Deleted list '$name'")
    }

    /** `<text>` or `<text> | <display>`. Adding a text that is already in the list updates its display text. */
    private fun add(context: CommandContext<FabricClientCommandSource>): Int = withList(context) { name, _ ->
        val entry = parseEntry(StringArgumentType.getString(context, TEXT))
        if (entry == null) {
            ChatUtils.send("Usage: /sk textlist add <list> <text> [$DISPLAY_SEPARATOR <display text>]")
            return@withList
        }
        val verb = if (ChatAlertConfig.putEntry(name, entry)) "Updated" else "Added"
        ChatUtils.send("$verb '${entry.trigger}' in '$name' -> shows ${describeDisplay(entry)}")
    }

    private fun parseEntry(input: String): AlertEntry? {
        val trigger = input.substringBefore(DISPLAY_SEPARATOR).trim()
        val display = input.substringAfter(DISPLAY_SEPARATOR, "").trim().ifEmpty { null }
        return if (trigger.isEmpty()) null else AlertEntry(trigger, display)
    }

    private fun describeDisplay(entry: AlertEntry): String =
        entry.display?.let { "'$it'" } ?: "the /sk textut text"

    private fun remove(context: CommandContext<FabricClientCommandSource>): Int = withList(context) { name, _ ->
        val text = StringArgumentType.getString(context, TEXT)
        if (ChatAlertConfig.removeEntry(name, text)) {
            ChatUtils.send("Removed '$text' from '$name'")
        } else {
            ChatUtils.send("'$text' is not in '$name'")
        }
    }

    private fun use(context: CommandContext<FabricClientCommandSource>): Int = withList(context) { name, entries ->
        ChatAlertConfig.activeList = name
        ChatAlertConfig.save()
        ChatUtils.send("Active list: '$name' (${entries.size} texts)")
    }

    private fun off(context: CommandContext<FabricClientCommandSource>): Int {
        ChatAlertConfig.activeList = null
        ChatAlertConfig.save()
        ChatUtils.send("No list active")
        return Command.SINGLE_SUCCESS
    }

    private fun showAll(context: CommandContext<FabricClientCommandSource>): Int {
        ChatUtils.send("Temp text: ${ChatAlertConfig.tempTrigger ?: "(none)"}")
        if (ChatAlertConfig.lists.isEmpty()) {
            ChatUtils.send("No lists yet. Make one with /sk textlist create <name>")
        } else {
            ChatUtils.send("Lists:")
            for ((name, entries) in ChatAlertConfig.lists) {
                val active = if (name == ChatAlertConfig.activeList) " (active)" else ""
                ChatUtils.send(" - $name: ${entries.size} texts$active")
            }
        }
        return Command.SINGLE_SUCCESS
    }

    private fun showOne(context: CommandContext<FabricClientCommandSource>): Int = withList(context) { name, entries ->
        val active = if (name == ChatAlertConfig.activeList) " (active)" else ""
        ChatUtils.send("List '$name'$active:")
        if (entries.isEmpty()) ChatUtils.send(" (empty)")
        entries.forEach { ChatUtils.send(" - ${it.trigger} -> ${describeDisplay(it)}") }
    }
}
