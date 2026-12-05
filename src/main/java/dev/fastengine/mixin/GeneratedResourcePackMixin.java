package dev.fastengine.mixin;

import dev.latvian.mods.kubejs.script.data.GeneratedResourcePack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Indexes KubeJS generated resources by namespace and directory. */
@Mixin(value = GeneratedResourcePack.class, remap = false)
public abstract class GeneratedResourcePackMixin {
    @Shadow(remap = false)
    @Final
    private PackType packType;

    @Shadow(remap = false)
    public abstract Map<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> getGenerated();

    @Unique
    private Map<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> fastengine$source;

    @Unique
    private Map<String, List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>>> fastengine$namespaces;

    @Unique
    private Map<String, Map<String, List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>>>> fastengine$directories;

    @Inject(method = "m_8031_", at = @At("HEAD"), cancellable = true, remap = false)
    private void fastengine$listIndexed(PackType type, String namespace, String path, PackResources.ResourceOutput output, CallbackInfo callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled")) {
            if (type == packType) {
                if (!path.endsWith("/")) {
                    path = path + "/";
                }
                synchronized (this) {
                    Map<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> generated = getGenerated();
                    if (generated != fastengine$source) {
                        fastengine$source = generated;
                        fastengine$namespaces = new HashMap<>();
                        fastengine$directories = new HashMap<>();
                        for (Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> entry : generated.entrySet()) {
                            String entryNamespace = entry.getKey().getNamespace();
                            String entryPath = entry.getKey().getPath();
                            fastengine$namespaces.computeIfAbsent(entryNamespace, key -> new ArrayList<>()).add(entry);
                            Map<String, List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>>> directories =
                                    fastengine$directories.computeIfAbsent(entryNamespace, key -> new HashMap<>());
                            directories.computeIfAbsent("", key -> new ArrayList<>()).add(entry);
                            for (int slash = entryPath.indexOf('/'); slash >= 0; slash = entryPath.indexOf('/', slash + 1)) {
                                directories.computeIfAbsent(entryPath.substring(0, slash + 1), key -> new ArrayList<>()).add(entry);
                            }
                        }
                    }
                }
                Map<String, List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>>> directories = fastengine$directories.get(namespace);
                if (directories != null) {
                    List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>> entries = directories.get(path);
                    if (entries != null) {
                        for (Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> entry : entries) {
                            output.accept(entry.getKey(), entry.getValue());
                        }
                    } else {
                        List<Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>>> namespaceEntries = fastengine$namespaces.get(namespace);
                        if (namespaceEntries != null) {
                            for (Map.Entry<ResourceLocation, ? extends IoSupplier<java.io.InputStream>> entry : namespaceEntries) {
                                if (entry.getKey().getPath().startsWith(path)) {
                                    output.accept(entry.getKey(), entry.getValue());
                                }
                            }
                        }
                    }
                }
            }
            callback.cancel();
        }
    }
}
