package mcport.macro.mixin;

import mcport.ignore.Ignore;
import net.minecraft.network.PacketProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The packets of a frame are through: sounds held back for a line that might come with them go on (Ignore.hold). */
@Mixin(PacketProcessor.class)
public abstract class IgnoreBatchMixin {
   @Inject(method = "processQueuedPackets", at = @At("RETURN"))
   private void handykit$afterPackets(CallbackInfo ci) {
      Ignore.endOfBatch();
   }
}
