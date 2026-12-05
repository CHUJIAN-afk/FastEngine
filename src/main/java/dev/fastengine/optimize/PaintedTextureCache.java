package dev.fastengine.optimize;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/** Holds precomputed painted textures until the render thread uploads them. */
public final class PaintedTextureCache {
    private static final ConcurrentHashMap<Key, NativeImage> IMAGES = new ConcurrentHashMap<>();

    private PaintedTextureCache() {
    }

    public static void put(ResourceLocation base, ResourceLocation paint, NativeImage image) {
        IMAGES.put(new Key(base, paint), image);
    }

    public static NativeImage take(ResourceLocation base, ResourceLocation paint) {
        return IMAGES.remove(new Key(base, paint));
    }

    public static void clear() {
        IMAGES.values().forEach(NativeImage::close);
        IMAGES.clear();
    }

    private record Key(ResourceLocation base, ResourceLocation paint) {
    }
}
