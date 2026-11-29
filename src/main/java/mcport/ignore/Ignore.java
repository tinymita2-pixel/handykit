package mcport.ignore;

import com.mojang.authlib.GameProfile;
import java.util.Iterator;
import mcport.macro.MacroConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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

   /** A sound that is no one's on the list: it plays. */
   public static final int PLAY = 0;
   /** A sound a muted player made, or something they shot or threw. */
   public static final int MUTE = 1;
   /** A sound the server played on the player themself: a plugin's, maybe for the chat line of someone on the list. */
   public static final int MINE = 2;

   /** How far a thrown or shot thing counts for the sounds where it lands. */
   private static final double SHOT_REACH = 3.0;
   /** How far from a player a note of the tune they play is theirs (see reach). */
   private static final double TUNE_REACH = 4.5;
   /** How far from a player an explosion is theirs: a wind charge at their feet, not a creeper they walk past. */
   public static final double BLAST_REACH = 3.0;

   /** How long a sound played on the player waits for a line that might come with it. */
   private static final long HOLD_NANOS = 15_000_000L;
   /** A line that came this long before a sound still goes with it. */
   private static final long LINE_BEFORE_NANOS = 150_000_000L;
   private static final int MOST_HELD = 64;

   private Ignore() {
   }

   /** Chat of hidden players never reaches the chat box, the log or the replies (called by MacroClient when this class is in the build). */
   public static void register() {
      net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> {
         String text = mcport.macro.MacroClient.text(message);
         if (someonesLine(text, sender)) {
            lineCame();
         }

         return !hidesChat(text, sender);
      });
      net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
         if (overlay) {
            return true;
         }

         String text = mcport.macro.MacroClient.text(message);
         if (someonesLine(text, null)) {
            lineCame();
         }

         return !hidesChat(text, null);
      });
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

   /** Asked for every entity on every frame: one look at the settings, and nothing more for anything but a player. */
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

   // ---------------------------------------------------------------- sounds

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

   /** Someone's chat is hidden or their sound is off: what is played on the player may be for one of their lines. */
   private static boolean linesMatter(MacroConfig config) {
      if (config.muteAllPlayers) {
         return true;
      }

      for (MacroConfig.Ignored e : config.ignoreIndex().values()) {
         if (e.chat || e.sound) {
            return true;
         }
      }

      return false;
   }

   public static boolean linesMatter() {
      return linesMatter(MacroConfig.get());
   }

   /** The player behind an entity: the player, or whoever shot or threw it (arrows, potions, wind charges, rockets). */
   private static @Nullable AbstractClientPlayer playerOf(@Nullable Entity entity) {
      if (entity instanceof AbstractClientPlayer player) {
         return player;
      }

      if (entity instanceof Projectile shot && shot.getOwner() instanceof AbstractClientPlayer owner) {
         return owner;
      }

      return null;
   }

   /** A sound, an event or an explosion tied to an entity: the player's own, or of what they shot or threw. */
   public static boolean mutes(@Nullable Entity source) {
      AbstractClientPlayer player = playerOf(source);
      if (player == null) {
         return false;
      }

      MacroConfig config = MacroConfig.get();
      boolean muted = anythingMuted(config) && mutedPlayer(config, Minecraft.getInstance(), player);
      if (DEBUG && muted) {
         MacroConfig.LOGGER.info("[ignore] {} is {}'s: muted", net.minecraft.world.entity.EntityType.getKey(source.getType()).getPath(),
            player.getGameProfile().name());
      }

      return muted;
   }

   /**
    * How close a sound of this kind has to be to a player to be theirs: steps, hits and eating at the body; placed and
    * broken blocks within reach; and what plugins play where a player stands (Paper plays those as MASTER unless the
    * plugin picks a kind), close to the body.
    */
   public static double reach(SoundSource source) {
      return switch (source) {
         case PLAYERS, NEUTRAL -> 3.0;
         case BLOCKS -> 5.5;
         default -> 2.5;
      };
   }

   /**
    * A note of a tune a player plays (a music plugin's note block sounds, or its own instruments as records): those
    * plugins pan each note up to two blocks to the left or right of the player for stereo, some play it over the head.
    */
   public static double reach(SoundSource source, net.minecraft.resources.@Nullable Identifier sound) {
      if (source == SoundSource.RECORDS || sound != null && sound.getPath().startsWith("block.note_block.")) {
         return TUNE_REACH;
      }

      return reach(source);
   }

   private static double toBody(AbstractClientPlayer player, double px, double py, double pz, double x, double y, double z) {
      double dx = px - x;
      double dy = py + player.getBbHeight() * 0.5 - y;
      double dz = pz - z;
      return dx * dx + dy * dy + dz * dz;
   }

   /** A thrown or shot thing still on its way: an arrow stuck in a wall long ago is no one's any more. */
   private static boolean flying(Projectile shot) {
      return shot.getX() != shot.xo || shot.getY() != shot.yo || shot.getZ() != shot.zo || shot.getDeltaMovement().lengthSqr() > 1.0E-6;
   }

   /**
    * A sound the server placed at a spot (steps, hits, eating, bow shots, placed blocks, plugin sounds), a block
    * broken there, a potion breaking there, or an explosion: whose it is. It is the closest player's within reach, or
    * the thrower's of a thing still flying that is closer still. A player is where the server last put them even when
    * they are drawn a little behind (running, flying with wings, riding).
    */
   public static int judge(double x, double y, double z, double reach) {
      MacroConfig config = MacroConfig.get();
      boolean muting = anythingMuted(config);
      if (!muting && !linesMatter(config)) {
         return PLAY;
      }

      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level == null) {
         return PLAY;
      }

      AbstractClientPlayer nearest = null;
      double best = Double.MAX_VALUE;
      double most = reach * reach;
      for (AbstractClientPlayer player : level.players()) {
         double d = toBody(player, player.getX(), player.getY(), player.getZ(), x, y, z);
         PositionAndRotation target = player == mc.player ? null : player.getInterpolation().target();
         if (target != null) {
            Vec3 at = target.position();
            d = Math.min(d, toBody(player, at.x, at.y, at.z, x, y, z));
         }

         if (d <= most && d < best) {
            best = d;
            nearest = player;
         }
      }

      String by = null;
      if (muting) {
         AABB box = new AABB(x - SHOT_REACH, y - SHOT_REACH, z - SHOT_REACH, x + SHOT_REACH, y + SHOT_REACH, z + SHOT_REACH);
         for (Projectile shot : level.getEntitiesOfClass(Projectile.class, box, Ignore::flying)) {
            if (shot.getOwner() instanceof AbstractClientPlayer owner) {
               double d = shot.distanceToSqr(x, y, z);
               if (d <= SHOT_REACH * SHOT_REACH && d < best) {
                  best = d;
                  nearest = owner;
                  by = net.minecraft.world.entity.EntityType.getKey(shot.getType()).getPath();
               }
            }
         }
      }

      int judged = nearest == null ? PLAY : nearest == mc.player ? MINE : muting && mutedPlayer(config, mc, nearest) ? MUTE : PLAY;
      if (DEBUG) {
         MacroConfig.LOGGER.info("[ignore] sound at {},{},{}: nearest {}{} -> {}", (int)Math.floor(x), (int)Math.floor(y), (int)Math.floor(z),
            nearest == null ? "-" : nearest.getGameProfile().name(), by == null ? "" : " by " + by,
            judged == MUTE ? "muted" : judged == MINE ? "own" : "played");
      }

      return judged;
   }

   // ---------------------------------------------------------------- what a muted player's packet plays

   private static int silenced;

   /** A packet whose every sound is a muted player's is being handled: nothing it plays is heard. */
   public static boolean silencing() {
      return silenced > 0;
   }

   public static void silenced(String what, Runnable action) {
      if (DEBUG) {
         MacroConfig.LOGGER.info("[ignore] {}: silenced", what);
      }

      silenced++;
      try {
         action.run();
      } finally {
         silenced--;
      }
   }

   public static void dropped(SoundInstance sound) {
      if (DEBUG) {
         MacroConfig.LOGGER.info("[ignore] dropped {} ({})", sound.getIdentifier(), sound.getSource().getName());
      }
   }

   /** Test runs (-Dhandykit.debug=true) see what was heard. */
   public static void heard(SoundInstance sound) {
      if (DEBUG && sound.getSource() != SoundSource.MUSIC && sound.getSource() != SoundSource.WEATHER) {
         MacroConfig.LOGGER.info("[ignore] heard {} ({})", sound.getIdentifier(), sound.getSource().getName());
      }
   }

   // ---------------------------------------------------------------- sounds played on the player for someone's line

   private record Held(ClientGamePacketListener listener, Packet<ClientGamePacketListener> packet, int tab, long at) {
   }

   private static final java.util.List<Held> HELD = new java.util.ArrayList<>();
   private static final java.util.Set<Packet<?>> RELEASED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
   private static final java.util.Map<Integer, Long> LAST_LINE = new java.util.HashMap<>();

   /**
    * A chat line of a player whose chat is hidden or whose sound is off, or a server line that names one (a join
    * line, or chat a plugin writes out itself). The player's own lines are theirs.
    */
   private static boolean someonesLine(String text, @Nullable GameProfile sender) {
      MacroConfig config = MacroConfig.get();
      if (!linesMatter(config)) {
         return false;
      }

      if (sender != null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && sender.id().equals(mc.player.getUUID())) {
            return false;
         }

         if (config.muteAllPlayers) {
            return true;
         }

         MacroConfig.Ignored e = entry(config, sender.name());
         return e != null && (e.chat || e.sound);
      }

      for (MacroConfig.Ignored e : config.ignoreIndex().values()) {
         if ((e.chat || e.sound) && names(text, e.name.trim())) {
            return true;
         }
      }

      return false;
   }

   private static void lineCame() {
      LAST_LINE.put(mcport.tabs.Tabs.contextId(), System.nanoTime());
      if (DEBUG) {
         MacroConfig.LOGGER.info("[ignore] a line of someone on the list");
      }
   }

   private static boolean lineSince(int tab, long since) {
      Long last = LAST_LINE.get(tab);
      return last != null && last - since >= 0L;
   }

   /**
    * A sound the server plays on the player: plugins ping everyone this way for a chat line, sometimes before the
    * line is sent, sometimes after. It waits for the end of the packets of this frame (and a few milliseconds); with
    * a line of someone on the list just before or by then, it is dropped. False: it plays now.
    */
   public static boolean hold(ClientGamePacketListener listener, Packet<ClientGamePacketListener> packet) {
      long now = System.nanoTime();
      int tab = mcport.tabs.Tabs.contextId();
      if (lineSince(tab, now - LINE_BEFORE_NANOS)) {
         if (DEBUG) {
            MacroConfig.LOGGER.info("[ignore] own sound after a line: dropped");
         }

         return true;
      }

      if (HELD.size() >= MOST_HELD) {
         return false;
      }

      HELD.add(new Held(listener, packet, tab, now));
      return true;
   }

   /** A sound packet that was held and is let go: it plays as it came. */
   public static boolean released(Packet<?> packet) {
      return !RELEASED.isEmpty() && RELEASED.remove(packet);
   }

   /** After each round of packets on the game thread: what waited long enough plays, in its own tab, unless a line came. */
   public static void endOfBatch() {
      if (HELD.isEmpty()) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      if (!mc.isSameThread()) {
         return;
      }

      if (RELEASED.size() > 256) {
         RELEASED.clear();
      }

      long now = System.nanoTime();
      for (Iterator<Held> it = HELD.iterator(); it.hasNext(); ) {
         Held h = it.next();
         if (now - h.at < HOLD_NANOS) {
            continue;
         }

         it.remove();
         if (lineSince(h.tab, h.at - LINE_BEFORE_NANOS)) {
            if (DEBUG) {
               MacroConfig.LOGGER.info("[ignore] own sound before a line: dropped");
            }

            continue;
         }

         RELEASED.add(h.packet);
         try {
            mc.packetProcessor().scheduleIfPossible(h.listener, h.packet);
         } catch (java.util.concurrent.RejectedExecutionException e) {
            RELEASED.remove(h.packet);
         }
      }
   }

   /** A "stop sound" of a tab: what that tab holds plays (or not) first, so the stop still comes after it. */
   public static void flush() {
      if (HELD.isEmpty()) {
         return;
      }

      int tab = mcport.tabs.Tabs.contextId();
      java.util.List<Held> now = new java.util.ArrayList<>();
      for (Iterator<Held> it = HELD.iterator(); it.hasNext(); ) {
         Held h = it.next();
         if (h.tab == tab) {
            it.remove();
            if (!lineSince(tab, h.at - LINE_BEFORE_NANOS)) {
               now.add(h);
            }
         }
      }

      for (Held h : now) {
         RELEASED.add(h.packet);
         h.packet.handle(h.listener);
      }
   }

   // ---------------------------------------------------------------- chat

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
