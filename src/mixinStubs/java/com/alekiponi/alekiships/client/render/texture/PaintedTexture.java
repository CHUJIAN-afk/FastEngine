package com.alekiponi.alekiships.client.render.texture;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

public class PaintedTexture extends AbstractTexture {
    private final ResourceLocation baseTexturePath = null;
    private final ResourceLocation paintTexturePath = null;

    private static NativeImage paintTexture(Resource base, Resource paint) throws IOException {
        return null;
    }

    @Override
    public void load(ResourceManager resourceManager) throws IOException {
    }

    public void m_6704_(ResourceManager resourceManager) throws IOException {
    }
}
