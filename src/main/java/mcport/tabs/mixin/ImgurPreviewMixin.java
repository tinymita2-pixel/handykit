package mcport.tabs.mixin;

import mcport.tabs.Tabs;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Imgur Preview (another mod) pops up the pictures linked in chat. The chat of a tab in the back reaches it too, and
 * pictures posted on another server came up over the one on screen. Only the tab on screen gets previews now.
 * Only applied when that mod is installed; never required.
 */
@Pseudo
@Mixin(targets = "com.imgurpreview.ImgurPreviewMod", remap = false)
public abstract class ImgurPreviewMixin {
   @Inject(method = "checkMessage", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
   private void handykit$onlyOnScreen(Component message, CallbackInfo ci) {
      if (Tabs.inBackground()) {
         ci.cancel();
      }
   }
}
