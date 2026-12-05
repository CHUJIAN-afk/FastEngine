package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import punchy.config.PunchyTuningConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Caches Punchy's startup-only resource stack scans per resource manager. */
@Mixin(value = PunchyTuningConfig.class, remap = false)
public abstract class PunchyTuningConfigMixin {
    @Unique
    private static ResourceManager fastengine$manager;

    @Unique
    private static final Map<String, Map<ResourceLocation, List<Resource>>> fastengine$stacks = new HashMap<>();

    @Inject(method = "tryListResourceStacks", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fastengine$cachedStacks(ResourceManager manager, String path, CallbackInfoReturnable<Map<ResourceLocation, List<Resource>>> callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled") && StartupProbe.get().isRunning()) {
            if (manager != fastengine$manager) {
                fastengine$manager = manager;
                fastengine$stacks.clear();
            }
            if (fastengine$stacks.containsKey(path)) {
                callback.setReturnValue(fastengine$stacks.get(path));
            }
        }
    }

    @Inject(method = "tryListResourceStacks", at = @At("RETURN"), remap = false)
    private static void fastengine$storeStacks(ResourceManager manager, String path, CallbackInfoReturnable<Map<ResourceLocation, List<Resource>>> callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled") && StartupProbe.get().isRunning() && manager == fastengine$manager) {
            fastengine$stacks.put(path, callback.getReturnValue());
        }
    }
}
