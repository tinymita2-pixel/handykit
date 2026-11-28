package mcport.macro.mixin;

import mcport.macro.MacroClient;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Once per frame, right where the mouse turns the player: smooth look between the 20 ticks of a playback. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
   /** Every mouse button, side buttons too: a key macro can start on any of them. */
   @Inject(method = "onButton", at = @At("HEAD"))
   private void handykit$button(long window, net.minecraft.client.input.MouseButtonInfo button, int action, CallbackInfo ci) {
      mcport.macro.KeyMacros.mouse(button.button(), action != 0);
   }

   @Inject(method = "handleAccumulatedMovement", at = @At("TAIL"))
   private void handykit$playbackLook(CallbackInfo ci) {
      MacroClient.onFrame();
   }
}
