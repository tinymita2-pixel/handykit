package mcport.macro.mixin;

import mcport.ignore.Ignore;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a muted player's packet is handled, whatever it would play goes unheard (and is not noted as a tab's sound). */
@Mixin(SoundManager.class)
public abstract class IgnoreSilenceMixin {
   @Inject(method = "play", at = @At("HEAD"), cancellable = true)
   private void handykit$silenced(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
      if (Ignore.silencing()) {
         Ignore.dropped(sound);
         cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
      } else {
         Ignore.heard(sound);
      }
   }

   @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
   private void handykit$silencedLater(SoundInstance sound, int delay, CallbackInfo ci) {
      if (Ignore.silencing()) {
         Ignore.dropped(sound);
         ci.cancel();
      } else {
         Ignore.heard(sound);
      }
   }

   @Inject(method = "queueTickingSound", at = @At("HEAD"), cancellable = true)
   private void handykit$silencedTicking(TickableSoundInstance sound, CallbackInfo ci) {
      if (Ignore.silencing()) {
         ci.cancel();
      }
   }
}
