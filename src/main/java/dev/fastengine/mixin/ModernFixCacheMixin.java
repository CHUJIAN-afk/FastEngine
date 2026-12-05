package dev.fastengine.mixin;

import org.embeddedt.modernfix.util.CacheUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Raises ModernFix's small dynamic-resource cache limits. */
@Mixin(value = CacheUtil.class, remap = false)
public abstract class ModernFixCacheMixin {
    @ModifyVariable(method = "simpleCacheForLambda", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private static long fastengine$resizeCache(long maxSize) {
        int configured = Integer.getInteger("fastengine.modernfix.cacheSize", 8192);
        if (!Boolean.getBoolean("fastengine.optimization.disabled") && configured > 0 && maxSize > 0 && maxSize < configured) {
            return configured;
        }
        return maxSize;
    }
}
