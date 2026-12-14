package sw.surasnipers.fallingsky.mixin.client;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sw.surasnipers.fallingsky.client.systems.InventoryTracker;

/**
 * Tells the inventory tracker when items are thrown out of a menu: Q over a slot, or clicking outside
 * the menu while holding items on the cursor.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void fallingsky$onContainerInput(int containerId, int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
        AbstractContainerMenu menu = player.containerMenu;
        if (input == ContainerInput.THROW && slotId >= 0 && slotId < menu.slots.size()) {
            // Button 0 is Q (one item), button 1 is Ctrl+Q (the whole stack).
            ItemStack stack = menu.getSlot(slotId).getItem();
            InventoryTracker.onDrop(stack, button == 0 ? 1 : stack.getCount());
        } else if (input == ContainerInput.PICKUP && slotId == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE) {
            // Left click drops everything on the cursor, right click drops one.
            ItemStack carried = menu.getCarried();
            InventoryTracker.onDrop(carried, button == 0 ? carried.getCount() : 1);
        }
    }
}
