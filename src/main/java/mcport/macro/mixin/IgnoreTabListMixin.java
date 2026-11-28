package mcport.macro.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import mcport.ignore.Ignore;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A player whose body is hidden (the ignore list's "body" switch) is not in the player list (Tab) either. */
@Mixin(PlayerTabOverlay.class)
public abstract class IgnoreTabListMixin {
   @ModifyReturnValue(method = "getPlayerInfos", at = @At("RETURN"))
   private List<PlayerInfo> handykit$withoutHidden(List<PlayerInfo> players) {
      return Ignore.listed(players);
   }
}
