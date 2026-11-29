package mcport.macro.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import mcport.ignore.Ignore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * What other players do is heard through packets: sound packets, and packets the client plays a sound for itself
 * (a broken block, an item picked up, a totem, a tool breaking, a rocket bursting, an explosion). The ones of a muted
 * player are dropped or handled without their sound. On the network thread vanilla only hands the packet over;
 * everything here is decided on the game thread, where the players can be read.
 */
@Mixin(ClientPacketListener.class)
public abstract class IgnoreSoundMixin {
   @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
   private void handykit$mutedSound(ClientboundSoundPacket packet, CallbackInfo ci) {
      if (!Minecraft.getInstance().isSameThread() || Ignore.released(packet)) {
         return;
      }

      int judged = Ignore.judge(packet.getX(), packet.getY(), packet.getZ(), Ignore.reach(packet.getSource(), packet.getSound().value().location()));
      if (judged == Ignore.MUTE || judged == Ignore.MINE && Ignore.hold((ClientPacketListener)(Object)this, packet)) {
         ci.cancel();
      }
   }

   @Inject(method = "handleSoundEntityEvent", at = @At("HEAD"), cancellable = true)
   private void handykit$mutedEntitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isSameThread() || Ignore.released(packet)) {
         return;
      }

      ClientLevel level = mc.level;
      Entity entity = level == null ? null : level.getEntity(packet.getId());
      if (Ignore.mutes(entity)
         || entity != null && entity == mc.player && Ignore.linesMatter() && Ignore.hold((ClientPacketListener)(Object)this, packet)) {
         ci.cancel();
      }
   }

   /** Sounds held back for a moment play before a stop that came after them. */
   @Inject(method = "handleStopSoundEvent", at = @At("HEAD"))
   private void handykit$heldBeforeStop(ClientboundStopSoundPacket packet, CallbackInfo ci) {
      if (Minecraft.getInstance().isSameThread()) {
         Ignore.flush();
      }
   }

   /** A block broken (the breaker's client plays nothing for others; the server tells them), a potion breaking, a door. */
   @WrapMethod(method = "handleLevelEvent")
   private void handykit$mutedLevelEvent(ClientboundLevelEventPacket packet, Operation<Void> original) {
      if (Minecraft.getInstance().isSameThread() && !packet.isGlobalEvent()) {
         BlockPos pos = packet.getPos();
         if (Ignore.judge(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, Ignore.reach(SoundSource.BLOCKS)) == Ignore.MUTE) {
            Ignore.silenced("level event " + packet.getType(), () -> original.call(packet));
            return;
         }
      }

      original.call(packet);
   }

   /** A wind charge at someone's feet, what they threw bursting where it hit. */
   @WrapMethod(method = "handleExplosion")
   private void handykit$mutedExplosion(ClientboundExplodePacket packet, Operation<Void> original) {
      if (Minecraft.getInstance().isSameThread()) {
         Vec3 at = packet.center();
         if (Ignore.judge(at.x, at.y, at.z, Ignore.BLAST_REACH) == Ignore.MUTE) {
            Ignore.silenced("explosion", () -> original.call(packet));
            return;
         }
      }

      original.call(packet);
   }

   /** The pop of an item or an orb someone picks up. */
   @WrapMethod(method = "handleTakeItemEntity")
   private void handykit$mutedPickup(ClientboundTakeItemEntityPacket packet, Operation<Void> original) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.isSameThread() && mc.level != null && Ignore.mutes(mc.level.getEntity(packet.getPlayerId()))) {
         Ignore.silenced("pickup", () -> original.call(packet));
         return;
      }

      original.call(packet);
   }

   /** A totem, a tool or armor breaking, a rocket (theirs) bursting. */
   @WrapMethod(method = "handleEntityEvent")
   private void handykit$mutedEntityEvent(ClientboundEntityEventPacket packet, Operation<Void> original) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.isSameThread() && mc.level != null && Ignore.mutes(packet.getEntity(mc.level))) {
         Ignore.silenced("entity event " + packet.getEventId(), () -> original.call(packet));
         return;
      }

      original.call(packet);
   }
}
