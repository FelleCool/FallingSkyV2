package sw.surasnipers.fallingsky.client

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import sw.surasnipers.fallingsky.client.commands.ModCommands
import sw.surasnipers.fallingsky.client.gui.ScreenOpener
import sw.surasnipers.fallingsky.client.keybinds.ModKeybinds
import sw.surasnipers.fallingsky.client.systems.ChatAlertSystem
import sw.surasnipers.fallingsky.client.systems.GlowSystem
import sw.surasnipers.fallingsky.client.systems.InventoryTracker
import sw.surasnipers.fallingsky.client.systems.ShardTracker
import sw.surasnipers.fallingsky.client.systems.CollectionTrackerSystem

class FallingskyClient : ClientModInitializer {

    override fun onInitializeClient() {
        ModKeybinds.register()
        ModCommands.register()
        ChatAlertSystem.register()
        CollectionTrackerSystem.register()
        InventoryTracker.register()
        ShardTracker.register()

        ClientTickEvents.END_CLIENT_TICK.register { client ->
            ModKeybinds.tick()
            GlowSystem.tick(client)
            ChatAlertSystem.tick()
            CollectionTrackerSystem.tick()
            InventoryTracker.tick()
            ScreenOpener.tick(client)
        }
    }
}
