package dev.fastengine.mixin;

import com.alekiponi.alekiships.client.resources.PaintedTextureGenerator;
import com.mojang.blaze3d.platform.NativeImage;
import dev.fastengine.optimize.PaintedTextureCache;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.DyeColor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Precomputes AlekiShips painted textures in parallel before render-thread upload. */
@Mixin(value = PaintedTextureGenerator.class)
public abstract class PaintedTextureGeneratorMixin {
    @Shadow(remap = false)
    @Final
    private static FileToIdConverter TEXTURE_ID_CONVERTER;

    @Shadow(remap = false)
    @Final
    private ResourceLocation baseTexture;

    @Shadow(remap = false)
    @Final
    private ResourceLocation paintDirectory;

    @Unique
    private static final Method FASTENGINE_PAINT = fastengine$paintMethod();

    @Unique
    private static Method fastengine$paintMethod() {
        try {
            Method method = Class.forName("com.alekiponi.alekiships.client.render.texture.PaintedTexture")
                    .getDeclaredMethod("paintTexture", Resource.class, Resource.class);
            method.setAccessible(true);
            return method;
        } catch (Exception exception) {
            return null;
        }
    }

    @Inject(method = "m_6213_", at = @At("HEAD"), remap = false)
    private void fastengine$precomputePaintedTextures(ResourceManager manager, CallbackInfo callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled") && !Boolean.getBoolean("fastengine.parallel.disabled")
                && !"false".equalsIgnoreCase(System.getProperty("fastengine.parallel.paintedTextures", "true")) && FASTENGINE_PAINT != null) {
            PaintedTextureCache.clear();
            ResourceLocation basePath = TEXTURE_ID_CONVERTER.idToFile(baseTexture);
            ResourceLocation outputBase = baseTexture.withPrefix("textures/");
            List<CompletableFuture<Void>> tasks = new ArrayList<>();
            for (DyeColor dyeColor : DyeColor.values()) {
                ResourceLocation outputPath = outputBase.withSuffix("/" + dyeColor.getSerializedName());
                if (manager.getResource(outputPath).isEmpty()) {
                    ResourceLocation paintPath = TEXTURE_ID_CONVERTER.idToFile(paintDirectory.withSuffix("/" + dyeColor.getSerializedName()));
                    tasks.add(CompletableFuture.runAsync(() -> {
                        Optional<Resource> base = manager.getResource(basePath);
                        Optional<Resource> paint = manager.getResource(paintPath);
                        if (base.isPresent() && paint.isPresent()) {
                            try {
                                NativeImage image = (NativeImage) FASTENGINE_PAINT.invoke(null, base.get(), paint.get());
                                if (image != null) {
                                    PaintedTextureCache.put(basePath, paintPath, image);
                                }
                            } catch (Exception exception) {
                            }
                        }
                    }, Util.backgroundExecutor()));
                }
            }
            CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).join();
        }
    }

    @Inject(method = "m_6213_", at = @At("RETURN"), remap = false)
    private void fastengine$clearPaintedTextures(ResourceManager manager, CallbackInfo callback) {
        if (!"false".equalsIgnoreCase(System.getProperty("fastengine.parallel.paintedTextures", "true"))) {
            PaintedTextureCache.clear();
        }
    }
}
