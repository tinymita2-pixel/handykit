package mcport.macro;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * Key macros: one key (or mouse button) presses a row of keys in turn, for example A, D, A. Each key of the row is
 * pressed the way the game sees a real press (every action bound to it is held and clicked once), held for the time
 * the macro says, and let go before the next one. Only in the game, with no menu open; one row runs at a time.
 */
public final class KeyMacros {
   /**
    * Keys and mouse buttons pressed with no menu open since the last tick. A row starts on one of these presses and
    * never on a key that is merely down: a letter typed in chat is often still held when Enter closes the chat, and
    * looking at what is held made that letter start its macro.
    */
   private static final Set<InputConstants.Key> PRESSED = new HashSet<>();

   /** The row being pressed: its keys, the one at hand, and how long it has been down. */
   private static final class Run {
      final List<InputConstants.Key> keys;
      final int hold;
      int index;
      int ticks;
      List<KeyMapping> down = List.of();

      Run(List<InputConstants.Key> keys, int hold) {
         this.keys = keys;
         this.hold = hold;
      }
   }

   private static @Nullable Run running;
   private static final boolean DEBUG = Boolean.getBoolean("handykit.debug");

   private KeyMacros() {
   }

   /** A key macro is holding this key right now. */
   static boolean drives(KeyMapping key) {
      Run run = running;
      return run != null && run.down.contains(key);
   }

   /** MouseHandler.onButton: a mouse button went down or up. */
   public static void mouse(int button, boolean down) {
      if (down && button >= 0) {
         pressed(InputConstants.Type.MOUSE.getOrCreate(button));
      }
   }

   /** KeyboardHandler.keyPress: a key went down (not a repeat, not a release). */
   public static void key(InputConstants.Key key) {
      pressed(key);
   }

   private static void pressed(InputConstants.Key key) {
      // with a menu open (chat, a sign, a book, an inventory) the key belongs to the menu
      if (Minecraft.getInstance().gui.screen() == null && PRESSED.size() < 64) {
         PRESSED.add(key);
      }
   }

   private static boolean same(InputConstants.Key a, InputConstants.Key b) {
      return a.getType() == b.getType() && a.getValue() == b.getValue();
   }

   private static boolean pressedSinceLastTick(InputConstants.Key trigger) {
      for (InputConstants.Key key : PRESSED) {
         if (same(key, trigger)) {
            return true;
         }
      }

      return false;
   }

   /** Start of every client tick, after the clicker. */
   static void startTick(Minecraft mc) {
      MacroConfig config = MacroConfig.get();
      boolean inGame = mc.player != null && mc.level != null && mc.gui.screen() == null;
      if (running != null) {
         if (inGame) {
            step(mc);
         } else {
            stop();
         }
      }

      if (inGame && running == null && !PRESSED.isEmpty()) {
         for (MacroConfig.KeyMacro macro : config.keyMacros) {
            InputConstants.Key trigger = trigger(macro);
            if (trigger != null && pressedSinceLastTick(trigger)) {
               start(mc, macro);
               break;
            }
         }
      }

      PRESSED.clear();
   }

   private static void start(Minecraft mc, MacroConfig.KeyMacro macro) {
      List<InputConstants.Key> keys = parse(macro.keys);
      if (keys != null && !keys.isEmpty()) {
         if (DEBUG) {
            MacroConfig.LOGGER.info("[handykit] key macro {}: {} ({} keys, {} ticks each)", macro.trigger, macro.keys, keys.size(), ticks(macro.hold));
         }

         running = new Run(keys, ticks(macro.hold));
         step(mc);
      }
   }

   /** Test hook (scripts cannot hold a real key): "run <n>" starts the n-th macro as its key would. Only with -Dhandykit.debug=true. */
   public static void debug(String command) {
      if (!DEBUG) {
         return;
      }

      String[] p = command.trim().split(" ");
      Minecraft mc = Minecraft.getInstance();
      List<MacroConfig.KeyMacro> macros = MacroConfig.get().keyMacros;
      if (p[0].equals("stick")) {
         // what a lost release looks like: the attack key held in the game, the button up
         Keys.setDown(mc.options.keyAttack, true);
      }

      if (p[0].equals("run") && p.length > 1) {
         int index = Integer.parseInt(p[1]) - 1;
         if (index >= 0 && index < macros.size() && running == null) {
            start(mc, macros.get(index));
         }
      }

      KeyMapping attack = mc.options.keyAttack;
      MacroConfig.LOGGER.info("[handykit] key macros {} -> {} macros, running={}, attack down={} clicks={} mouseLeft={} clicker={}", command, macros.size(),
         running == null ? "-" : running.index + "/" + running.keys.size(), attack.isDown(), Keys.clicks(attack), mc.mouseHandler.isLeftPressed(), MacroClient.CLICKER.left.on);
   }

   private static void step(Minecraft mc) {
      Run run = running;
      if (run == null) {
         return;
      }

      if (run.ticks == 0) {
         // the next key goes down
         InputConstants.Key key = run.keys.get(run.index);
         List<KeyMapping> bound = new ArrayList<>();
         for (KeyMapping mapping : mc.options.keyMappings) {
            if (key.equals(Keys.raw(mapping).handykit$key())) {
               bound.add(mapping);
            }
         }

         for (KeyMapping mapping : bound) {
            Keys.setDown(mapping, true);
            Keys.addClicks(mapping, 1);
         }

         run.down = bound;
      } else {
         for (KeyMapping mapping : run.down) {
            Keys.setDown(mapping, true);
         }
      }

      run.ticks++;
      if (run.ticks < run.hold) {
         return;
      }

      // let go; the next key goes down on this same tick when it is another key, on the next one when it is the same
      for (KeyMapping mapping : run.down) {
         Keys.setDown(mapping, Keys.physicallyDown(mapping));
      }

      InputConstants.Key was = run.keys.get(run.index);
      run.down = List.of();
      run.ticks = 0;
      run.index++;
      if (run.index >= run.keys.size()) {
         running = null;
      } else if (!run.keys.get(run.index).equals(was)) {
         step(mc);
      }
   }

   private static void stop() {
      Run run = running;
      running = null;
      if (run != null) {
         for (KeyMapping mapping : run.down) {
            Keys.restore(mapping);
         }
      }
   }

   static int ticks(double seconds) {
      return Math.clamp(Math.round(seconds * 20.0), 1, 200);
   }

   static InputConstants.@Nullable Key trigger(MacroConfig.KeyMacro macro) {
      if (macro.trigger == null || macro.trigger.isEmpty()) {
         return null;
      }

      try {
         InputConstants.Key key = InputConstants.getKey(macro.trigger);
         return key == InputConstants.UNKNOWN ? null : key;
      } catch (RuntimeException e) {
         return null;
      }
   }

   // ---------------------------------------------------------------- what is typed for a row of keys

   /** Korean letters as the same keys on a two-set Korean keyboard, for a row typed with the Korean input on. */
   private static final String JAMO = "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔㅁㄴㅇㄹㅎㅗㅓㅏㅣㅋㅌㅊㅍㅠㅜㅡㅃㅉㄸㄲㅆㅒㅖ";
   private static final String LATIN = "qwertyuiopasdfghjklzxcvbnmqwertop";

   /**
    * "a d a", "a,d,a" or "ada": the keys in turn. Names: letters and digits, space, shift, ctrl, alt, tab, enter, the
    * arrows (up, down, left, right), f1 to f12, lmb, rmb, mmb (mouse buttons). Null when something is not a key.
    */
   public static @Nullable List<InputConstants.Key> parse(@Nullable String text) {
      if (text == null || text.isBlank()) {
         return List.of();
      }

      String trimmed = text.trim();
      List<String> tokens = new ArrayList<>();
      if (trimmed.matches(".*[\\s,].*")) {
         for (String token : trimmed.split("[\\s,]+")) {
            if (!token.isEmpty()) {
               tokens.add(token);
            }
         }
      } else if (trimmed.codePointCount(0, trimmed.length()) > 1 && key(trimmed) != null) {
         tokens.add(trimmed);
      } else {
         trimmed.codePoints().forEach(cp -> tokens.add(new String(Character.toChars(cp))));
      }

      List<InputConstants.Key> keys = new ArrayList<>(tokens.size());
      for (String token : tokens) {
         InputConstants.Key key = key(token);
         if (key == null) {
            return null;
         }

         keys.add(key);
      }

      return keys;
   }

   private static InputConstants.@Nullable Key key(String token) {
      String t = token.toLowerCase(Locale.ROOT);
      int jamo = t.length() == 1 ? JAMO.indexOf(t.charAt(0)) : -1;
      if (jamo >= 0) {
         t = String.valueOf(LATIN.charAt(jamo));
      }

      String name = switch (t) {
         case "space", "스페이스" -> "key.keyboard.space";
         case "shift", "lshift" -> "key.keyboard.left.shift";
         case "rshift" -> "key.keyboard.right.shift";
         case "ctrl", "lctrl" -> "key.keyboard.left.control";
         case "rctrl" -> "key.keyboard.right.control";
         case "alt", "lalt" -> "key.keyboard.left.alt";
         case "tab" -> "key.keyboard.tab";
         case "enter" -> "key.keyboard.enter";
         case "up", "down", "left", "right" -> "key.keyboard." + t;
         case "lmb", "mouse1", "좌클릭" -> "key.mouse.left";
         case "rmb", "mouse2", "우클릭" -> "key.mouse.right";
         case "mmb", "mouse3", "휠클릭" -> "key.mouse.middle";
         default -> t.length() == 1 && (t.charAt(0) >= 'a' && t.charAt(0) <= 'z' || t.charAt(0) >= '0' && t.charAt(0) <= '9') ? "key.keyboard." + t
            : t.matches("f([1-9]|1[0-2])") ? "key.keyboard." + t : null;
      };
      if (name == null) {
         return null;
      }

      try {
         InputConstants.Key key = InputConstants.getKey(name);
         return key == InputConstants.UNKNOWN ? null : key;
      } catch (RuntimeException e) {
         return null;
      }
   }
}
