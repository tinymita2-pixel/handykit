package mcport.macro.mixin;

import mcport.ignore.Ignore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sounds of other players all come from the server as sound packets; the ones a muted player makes are dropped here. */
@Mixin(ClientPacketListener.class)
public abstract class IgnoreSoundMixin {
   @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
   private void handykit$mutedSound(ClientboundSoundPacket packet, CallbackInfo ci) {
      // on the network thread vanilla only reschedules; decide on the client thread, where the players can be read
      if (Minecraft.getInstance().isSameThread() && Ignore.mutes(packet.getX(), packet.getY(), packet.getZ(), packet.getSource())) {
         ci.cancel();
      }
   }

   @Inject(method = "handleSoundEntityEvent", at = @At("HEAD"), cancellable = true)
   private void handykit$mutedEntitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.isSameThread()) {
         ClientLevel level = mc.level;
         if (level != null && Ignore.mutes(level.getEntity(packet.getId()))) {
            ci.cancel();
         }
      }
   }
}
