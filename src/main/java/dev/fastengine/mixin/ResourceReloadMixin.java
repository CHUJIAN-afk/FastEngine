package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ReloadableResourceManager.class)
public abstract class ResourceReloadMixin {
    @Unique
    private String fastengine$reloadName;

    @Inject(method = "createReload", at = @At("HEAD"))
    private void fastengine$reloadStarted(CallbackInfoReturnable<ReloadInstance> callback) {
        if (StartupProbe.get().isRunning()) {
            fastengine$reloadName = StartupProbe.get().nextReload();
            StartupProbe.get().begin(fastengine$reloadName);
        }
    }

    @Inject(method = "createReload", at = @At("RETURN"))
    private void fastengine$reloadScheduled(CallbackInfoReturnable<ReloadInstance> callback) {
        if (StartupProbe.get().isRunning()) {
            String name = fastengine$reloadName;
            callback.getReturnValue().done().whenComplete((result, error) -> StartupProbe.get().end(name, error));
        }
    }
}
