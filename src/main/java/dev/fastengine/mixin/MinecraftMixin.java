package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void fastengine$constructionFinished(CallbackInfo callback) {
        StartupProbe.get().end("Minecraft constructor");
    }

    @Inject(method = "runTick", at = @At("RETURN"))
    private void fastengine$framePresented(boolean render, CallbackInfo callback) {
        if (StartupProbe.get().isRunning() && render) {
            Minecraft minecraft = (Minecraft) (Object) this;
            if (minecraft.screen != null && minecraft.getOverlay() == null && minecraft.level == null) {
                StartupProbe.get().finish("first_client_screen_frame");
            }
        }
    }
}
