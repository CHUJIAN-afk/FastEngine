package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Main.class)
public abstract class MainMixin {
    @Inject(method = "main", at = @At("HEAD"))
    private static void fastengine$mainStarted(CallbackInfo callback) {
        StartupProbe.get().mark("Minecraft Main.main entered");
    }

    @Inject(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;<init>(Lnet/minecraft/client/main/GameConfig;)V"))
    private static void fastengine$constructionStarted(CallbackInfo callback) {
        StartupProbe.get().begin("Minecraft constructor");
    }
}
