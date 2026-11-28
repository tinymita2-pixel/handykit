package mcport.macro.mixin;

import mcport.ignore.Ignore;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hidden players are skipped where the renderer decides what to draw: body, held items, name tag and shadow go together. */
@Mixin(EntityRenderer.class)
public abstract class IgnoreRenderMixin {
   @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
   private void handykit$hidden(Entity entity, Frustum frustum, double x, double y, double z, float partialTick, CallbackInfoReturnable<Boolean> cir) {
      if (Ignore.hides(entity)) {
         cir.setReturnValue(false);
      }
   }
}
