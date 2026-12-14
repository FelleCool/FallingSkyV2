package sw.surasnipers.fallingsky.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sw.surasnipers.fallingsky.client.systems.InventoryTracker;

/** Tells the inventory tracker when the held item is dropped with Q (or Ctrl+Q for the whole stack). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerDropMixin {
    @Inject(method = "drop", at = @At("HEAD"))
    private void fallingsky$onDrop(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
        ItemStack held = ((LocalPlayer) (Object) this).getInventory().getSelectedItem();
        InventoryTracker.onDrop(held, fullStack ? held.getCount() : 1);
    }
}
