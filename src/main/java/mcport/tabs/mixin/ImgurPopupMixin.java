package mcport.tabs.mixin;

import mcport.tabs.Tabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Imgur Preview moves its pictures along with new chat lines: a line in a tab in the back is not in the chat on screen. */
@Pseudo
@Mixin(targets = "com.imgurpreview.ImagePopupRenderer", remap = false)
public abstract class ImgurPopupMixin {
   @Inject(method = "onNewChatMessage", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
   private void handykit$onlyOnScreen(CallbackInfo ci) {
      if (Tabs.inBackground()) {
         ci.cancel();
      }
   }
}
