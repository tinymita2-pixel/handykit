package mcport.macro.mixin;

import mcport.ignore.Ignore;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** A muted player's rocket bursts in silence: its bangs and crackles are played later, by the sparks, so they are told now. */
@Mixin(ClientLevel.class)
public abstract class IgnoreFireworksMixin {
   @ModifyVariable(method = "createFireworks", at = @At("HEAD"), argsOnly = true)
   private boolean handykit$silentRocket(boolean playSound) {
      return playSound && !Ignore.silencing();
   }
}
