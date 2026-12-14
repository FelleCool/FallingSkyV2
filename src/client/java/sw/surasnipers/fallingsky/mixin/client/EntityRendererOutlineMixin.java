package sw.surasnipers.fallingsky.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sw.surasnipers.fallingsky.client.systems.GlowSystem;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererOutlineMixin<T extends Entity> {

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    public void extractRenderState(T entity, EntityRenderState state, float tickDelta, CallbackInfo ci) {
        if (GlowSystem.INSTANCE.shouldGlow(entity)) {
            state.outlineColor = GlowSystem.INSTANCE.outlineColor(entity);
        }
    }
}
