package dev.fastengine.mixin;

import dev.fastengine.probe.StartupProbe;
import dev.fastengine.probe.TimedReloadListener;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SimpleReloadInstance.class)
public abstract class ReloadListenersMixin {
    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static List<PreparableReloadListener> fastengine$measureListeners(List<PreparableReloadListener> listeners) {
        if (StartupProbe.get().isRunning()) {
            List<PreparableReloadListener> measured = new ArrayList<>(listeners.size());
            for (PreparableReloadListener listener : listeners) {
                measured.add(new TimedReloadListener(listener));
            }
            return measured;
        }
        return listeners;
    }
}
