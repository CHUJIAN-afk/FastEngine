package dev.latvian.mods.kubejs.script.data;

import java.io.InputStream;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

public abstract class GeneratedResourcePack {
    private final PackType packType = null;

    public Map<ResourceLocation, ? extends IoSupplier<InputStream>> getGenerated() {
        return null;
    }

    public void m_8031_(PackType type, String namespace, String path, PackResources.ResourceOutput visitor) {
    }
}
