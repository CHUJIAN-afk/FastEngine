package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import net.minecraftforge.client.loading.ClientModLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientModLoader.class, remap = false)
public abstract class ClientModLoaderMixin {
    @Inject(method = "begin", at = @At("HEAD"))
    private static void fastengine$gatherStarted(CallbackInfo callback) {
        StartupProbe.get().begin("Forge mod construction and registration");
    }

    @Inject(method = "begin", at = @At("RETURN"))
    private static void fastengine$gatherFinished(CallbackInfo callback) {
        StartupProbe.get().end("Forge mod construction and registration");
    }

    @Inject(method = "startModLoading", at = @At("HEAD"))
    private static void fastengine$setupStarted(CallbackInfo callback) {
        StartupProbe.get().begin("Forge common and client setup");
    }

    @Inject(method = "startModLoading", at = @At("RETURN"))
    private static void fastengine$setupFinished(CallbackInfo callback) {
        StartupProbe.get().end("Forge common and client setup");
    }

    @Inject(method = "finishModLoading", at = @At("HEAD"))
    private static void fastengine$completionStarted(CallbackInfo callback) {
        StartupProbe.get().begin("Forge IMC and load complete");
    }

    @Inject(method = "finishModLoading", at = @At("RETURN"))
    private static void fastengine$completionFinished(CallbackInfo callback) {
        StartupProbe.get().end("Forge IMC and load complete");
    }
}
