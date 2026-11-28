package mcport.tabs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.WorldBorderRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Every LevelRenderer makes a WorldBorderRenderer, and that registers a new forcefield texture under the one id,
 * which closes the loaded one and leaves an empty one in its place until the next resource reload. The game makes
 * one renderer at start; server tabs make more (a tab that leaves the screen, a small view), and the first frame
 * near a world border afterwards crashed with "Texture view does not exist". The texture that is there stays.
 */
@Mixin(WorldBorderRenderer.class)
public abstract class WorldBorderTextureMixin {
   @WrapOperation(
      method = "<init>",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/texture/TextureManager;register(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/renderer/texture/AbstractTexture;)V"
      )
   )
   private void handykit$keepLoaded(TextureManager manager, Identifier id, AbstractTexture texture, Operation<Void> original) {
      AbstractTexture there = ((TextureManagerAccess)manager).handykit$byPath().get(id);
      if (there != null && there != texture) {
         texture.close();
         return;
      }

      original.call(manager, id, texture);
   }
}
