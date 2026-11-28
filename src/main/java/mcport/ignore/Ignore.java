package mcport.ignore;

import com.mojang.authlib.GameProfile;
import mcport.macro.MacroConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Tuning other players out: not drawn, not heard, not read. Started from the Ignoring mod (stellium1, MIT), which
 * had one list with a chat switch and a render switch; here each name has its own three switches, and two more
 * act on every player whatever the list says.
 *
 * The list belongs to the settings of the server things are being done for (the shared ones, or that server's own
 * profile), and so does the index by name: each caller asks for the settings once and looks up in those.
 */
public final class Ignore {
   private static final boolean DEBUG = Boolean.getBoolean("handykit.debug");

   private Ignore() {
   }

   /** Chat of hidden players never reaches the chat box, the log or the replies (called by MacroClient when this class is in the build). */
   public static void register() {
      net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT.register(
         (message, signed, sender, params, time) -> !hidesChat(mcport.macro.MacroClient.text(message), sender)
      );
      net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register(
         (message, overlay) -> overlay || !hidesChat(mcport.macro.MacroClient.text(message), null)
      );
   }

   private static MacroConfig.@Nullable Ignored entry(MacroConfig config, String name) {
      java.util.Map<String, MacroConfig.Ignored> byName = config.ignoreIndex();
      return byName.isEmpty() ? null : byName.get(name);
   }

   /** Players the server lists in the tab list; NPCs drawn as players are usually not in it and stay visible. */
   private static boolean isListed(Minecraft mc, AbstractClientPlayer player) {
      ClientPacketListener listener = mc.getConnection();
      return listener != null && listener.getPlayerInfo(player.getUUID()) != null;
   }

   /** Asked for every entity on every frame: one look at the settings, and nothing more for anything but a player. */
   /** The player list (Tab) without the players whose body is hidden by name; the player's own line always stays. */
   public static java.util.List<net.minecraft.client.multiplayer.PlayerInfo> listed(java.util.List<net.minecraft.client.multiplayer.PlayerInfo> players) {
      MacroConfig config = MacroConfig.get();
      if (config.ignored.isEmpty()) {
         return players;
      }

      Minecraft mc = Minecraft.getInstance();
      java.util.UUID own = mc.player == null ? null : mc.player.getUUID();
      java.util.List<net.minecraft.client.multiplayer.PlayerInfo> kept = new java.util.ArrayList<>(players.size());
      for (net.minecraft.client.multiplayer.PlayerInfo info : players) {
         MacroConfig.Ignored e = info.getProfile().id().equals(own) ? null : entry(config, info.getProfile().name());
         if (e == null || !e.render) {
            kept.add(info);
         }
      }

      return kept.size() == players.size() ? players : kept;
   }

   public static boolean hides(Entity entity) {
      if (!(entity instanceof AbstractClientPlayer player)) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      if (player == mc.player) {
         return false;
      }

      MacroConfig config = MacroConfig.get();
      if (config.hideAllPlayers) {
         return isListed(mc, player);
      }

      MacroConfig.Ignored e = entry(config, player.getGameProfile().name());
      return e != null && e.render;
   }

   private static boolean mutedPlayer(MacroConfig config, Minecraft mc, AbstractClientPlayer player) {
      if (player == mc.player) {
         return false;
      }

      if (config.muteAllPlayers) {
         return isListed(mc, player);
      }

      MacroConfig.Ignored e = entry(config, player.getGameProfile().name());
      return e != null && e.sound;
   }

   private static boolean anythingMuted(MacroConfig config) {
      return config.muteAllPlayers || config.ignoreAnySound();
   }

   /** A sound the server tied to an entity. */
   public static boolean mutes(@Nullable Entity source) {
      if (!(source instanceof AbstractClientPlayer player)) {
         return false;
      }

      MacroConfig config = MacroConfig.get();
      return anythingMuted(config) && mutedPlayer(config, Minecraft.getInstance(), player);
   }

   /**
    * A sound the server placed at a spot: steps, hits, eating, bow shots, placed blocks, and what plugins play where
    * a player stands (Paper plays those as MASTER unless the plugin picks a kind). It counts as a muted player's
    * when that player is the one closest to it and close enough for the kind of sound.
    */
   public static boolean mutes(double x, double y, double z, SoundSource source) {
      double reach = switch (source) {
         case PLAYERS, NEUTRAL -> 3.0;
         case BLOCKS -> 5.5;
         // a plugin's sound is played on the player (feet or eyes): close to the body only
         default -> 2.0;
      };

      MacroConfig config = MacroConfig.get();
      if (!anythingMuted(config)) {
         return false;
      }

      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null) {
         return false;
      }

      AbstractClientPlayer nearest = null;
      double best = reach * reach;
      for (AbstractClientPlayer player : level.players()) {
         double dx = player.getX() - x;
         double dy = player.getY() + player.getBbHeight() * 0.5 - y;
         double dz = player.getZ() - z;
         double d = dx * dx + dy * dy + dz * dz;
         if (d <= best) {
            best = d;
            nearest = player;
         }
      }

      boolean muted = nearest != null && mutedPlayer(config, mc, nearest);
      if (DEBUG) {
         MacroConfig.LOGGER.info("[ignore] sound {} at {},{},{}: nearest {} -> {}", source, (int)x, (int)y, (int)z,
            nearest == null ? "-" : nearest.getGameProfile().name(), muted ? "muted" : "played");
      }

      return muted;
   }

   /**
    * Chat written by a hidden-chat player, or a line the server wrote itself that names one. A line with a known
    * sender is judged by its sender alone: what someone else says about a hidden player is still theirs to say.
    */
   public static boolean hidesChat(String text, @Nullable GameProfile sender) {
      MacroConfig config = MacroConfig.get();
      java.util.Map<String, MacroConfig.Ignored> byName = config.ignoreIndex();
      if (byName.isEmpty()) {
         return false;
      }

      if (sender != null) {
         MacroConfig.Ignored e = byName.get(sender.name());
         return e != null && e.chat;
      }

      for (MacroConfig.Ignored e : byName.values()) {
         if (e.chat && names(text, e.name.trim())) {
            return true;
         }
      }

      return false;
   }

   /** The name as a whole word: "Kim" does not match "Kimchi". */
   private static boolean names(String text, String name) {
      int n = name.length();
      if (n == 0) {
         return false;
      }

      for (int at = indexOfIgnoreCase(text, name, 0); at >= 0; at = indexOfIgnoreCase(text, name, at + 1)) {
         boolean before = at == 0 || !isNameChar(text.charAt(at - 1));
         boolean after = at + n >= text.length() || !isNameChar(text.charAt(at + n));
         if (before && after) {
            return true;
         }
      }

      return false;
   }

   private static int indexOfIgnoreCase(String text, String name, int from) {
      int n = name.length();
      for (int i = from; i + n <= text.length(); i++) {
         if (text.regionMatches(true, i, name, 0, n)) {
            return i;
         }
      }

      return -1;
   }

   private static boolean isNameChar(char c) {
      return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
   }
}
