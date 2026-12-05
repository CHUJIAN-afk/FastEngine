package dev.fastengine;

import dev.fastengine.probe.StartupProbe;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("fastengine")
public final class FastEngine {
    public FastEngine() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            StartupProbe.get().mark("FastEngine mod constructed");
        }
    }
}
