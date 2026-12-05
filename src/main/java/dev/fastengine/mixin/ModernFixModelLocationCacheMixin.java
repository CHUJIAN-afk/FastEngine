package dev.fastengine.mixin;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import org.embeddedt.modernfix.forge.dynresources.ModelBakeEventHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ModelBakeEventHelper.class, remap = false)
public abstract class ModernFixModelLocationCacheMixin {
    @Shadow
    private Set<ResourceLocation> topLevelModelLocations;
    @Shadow
    private Set<String> namespacesWithModels;
    @Unique
    private static List<ResourceLocation> fastengine$generatedLocations = List.of();
    @Unique
    private static Set<String> fastengine$generatedNamespaces = Set.of();
    @Unique
    private boolean fastengine$reuseLocations;

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Set;forEach(Ljava/util/function/Consumer;)V", ordinal = 0), remap = false)
    private void fastengine$skipBlockLocations(Set source, Consumer action) {
        synchronized (ModernFixModelLocationCacheMixin.class) {
            fastengine$reuseLocations = !Boolean.getBoolean("fastengine.optimization.disabled")
                    && !fastengine$generatedLocations.isEmpty();
        }
        if (!fastengine$reuseLocations) {
            source.forEach(action);
        }
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Set;forEach(Ljava/util/function/Consumer;)V", ordinal = 1), remap = false)
    private void fastengine$skipItemLocations(Set source, Consumer action) {
        if (!fastengine$reuseLocations) {
            source.forEach(action);
        }
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Set;addAll(Ljava/util/Collection;)Z"), remap = false)
    private boolean fastengine$restoreLocations(Set<ResourceLocation> target, Collection<? extends ResourceLocation> registryKeys) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled")) {
            synchronized (ModernFixModelLocationCacheMixin.class) {
                if (fastengine$reuseLocations) {
                    target.addAll(fastengine$generatedLocations);
                    namespacesWithModels.addAll(fastengine$generatedNamespaces);
                } else {
                    fastengine$generatedLocations = List.copyOf(target);
                    fastengine$generatedNamespaces = Set.copyOf(namespacesWithModels);
                }
            }
        }
        return target.addAll(registryKeys);
    }
}
