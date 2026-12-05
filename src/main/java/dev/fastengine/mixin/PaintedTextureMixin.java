package dev.fastengine.mixin;

import com.alekiponi.alekiships.client.render.texture.PaintedTexture;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import dev.fastengine.optimize.PaintedTextureCache;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Uploads precomputed AlekiShips textures on the render thread. */
@Mixin(value = PaintedTexture.class)
public abstract class PaintedTextureMixin {
    @Shadow(remap = false)
    @Final
    private ResourceLocation baseTexturePath;

    @Shadow(remap = false)
    @Final
    private ResourceLocation paintTexturePath;

    @Inject(method = "m_6704_", at = @At("HEAD"), cancellable = true, remap = false)
    private void fastengine$usePrecomputedTexture(ResourceManager manager, CallbackInfo callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled") && !Boolean.getBoolean("fastengine.parallel.disabled")
                && !"false".equalsIgnoreCase(System.getProperty("fastengine.parallel.paintedTextures", "true"))) {
            NativeImage image = PaintedTextureCache.take(baseTexturePath, paintTexturePath);
            if (image != null) {
                AbstractTexture texture = (AbstractTexture) (Object) this;
                TextureUtil.prepareImage(texture.getId(), 0, image.getWidth(), image.getHeight());
                image.upload(0, 0, 0, true);
                callback.cancel();
            }
        }
    }
}
