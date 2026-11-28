package mcport.macro.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import mcport.macro.KeyMacros;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every key press, before anything handles it: a key macro starts on a press made in the game, not on a held key. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
   @Inject(method = "keyPress", at = @At("HEAD"))
   private void handykit$press(long handle, int action, KeyEvent event, CallbackInfo ci) {
      // a press, not a release or the repeat of a held key
      if (action == InputConstants.PRESS && handle != 0L && handle == Minecraft.getInstance().getWindow().handle()) {
         KeyMacros.key(InputConstants.getKey(event));
      }
   }
}
