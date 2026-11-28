package mcport.macro;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The attack and use keys may stay "held" in the game after the mouse button was let go (a release that never
 * reached the game: the window lost focus, a screen opened and closed in between, another mod). The game then
 * attacks or breaks on and on. When neither the player nor anything of this mod holds the key for a few ticks, it is
 * let go, and the log says so once (to find out where it came from).
 */
final class StuckKeys {
   /** Ticks a key may look held without its button before it is let go. */
   private static final int GRACE = 3;
   private static int attackTicks;
   private static int useTicks;

   private StuckKeys() {
   }

   /** Start of every client tick, before the clicker and the macros press anything. */
   static void startTick(Minecraft mc, AutoClicker clicker, Recorder recorder) {
      if (mc.player == null || mc.gui.screen() != null || mc.gui.overlay() != null || recorder.drivingKeys()) {
         attackTicks = 0;
         useTicks = 0;
         return;
      }

      // with the game's own "toggle" option a key stays held after one click on purpose
      attackTicks = mc.options.toggleAttack().get() ? 0 : check(mc.options.keyAttack, clicker.left, attackTicks);
      useTicks = mc.options.toggleUse().get() ? 0 : check(mc.options.keyUse, clicker.right, useTicks);
   }

   private static int check(KeyMapping key, AutoClicker.Side side, int ticks) {
      boolean ours = side.on && side.holding || KeyMacros.drives(key);
      if (!key.isDown() || ours || Keys.held(key)) {
         return 0;
      }

      if (++ticks < GRACE) {
         return ticks;
      }

      Keys.setDown(key, false);
      Keys.setClicks(key, 0);
      MacroConfig.LOGGER.info("[handykit] {} stayed held with its button up; let go", key.getName());
      return 0;
   }
}
