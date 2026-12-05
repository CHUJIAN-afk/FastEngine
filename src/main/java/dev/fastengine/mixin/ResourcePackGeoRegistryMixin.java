package dev.fastengine.mixin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import punchy.client.model.BedrockGeoModel;
import punchy.client.model.ResourcePackGeoRegistry;

/** Loads only model-bone data referenced by Punchy's resource-pack mappings. */
@Mixin(value = ResourcePackGeoRegistry.class)
public abstract class ResourcePackGeoRegistryMixin {
    @Shadow(remap = false)
    @Final
    private static Map<ResourceLocation, BedrockGeoModel> GEO_MODELS;

    @Shadow(remap = false)
    @Final
    private static Map<ResourceLocation, BedrockGeoModel> MODEL_BONES;

    @Shadow(remap = false)
    @Final
    private static Map<ResourceLocation, ResourceLocation> TARGET_TO_GEO;

    @Shadow(remap = false)
    @Final
    private static Map<ResourceLocation, ResourceLocation> TARGET_TO_MODEL;

    @Shadow(remap = false)
    @Final
    private static Map<ResourceLocation, List<Object>> TARGET_TO_CONDITIONAL_MODEL;

    @Shadow(remap = false)
    private static void loadGeoModels(ResourceManager manager) {
    }

    @Shadow(remap = false)
    private static void loadModelBones(ResourceManager manager) {
    }

    @Shadow(remap = false)
    private static void loadMappings(ResourceManager manager) {
    }

    @Shadow(remap = false)
    private static BedrockGeoModel parseModelAsBones(JsonObject json) {
        return null;
    }

    @Unique
    private static final Field FASTENGINE_MODEL_ID = fastengine$modelIdField();

    @Unique
    private static Field fastengine$modelIdField() {
        try {
            Field field = Class.forName("punchy.client.model.ResourcePackGeoRegistry$ModelCondition").getDeclaredField("modelId");
            field.setAccessible(true);
            return field;
        } catch (Exception exception) {
            return null;
        }
    }

    @Inject(method = "load", at = @At("HEAD"), cancellable = true, remap = false)
    private static void fastengine$loadReferencedModels(ResourceManager manager, CallbackInfo callback) {
        if (!Boolean.getBoolean("fastengine.optimization.disabled")) {
            GEO_MODELS.clear();
            MODEL_BONES.clear();
            TARGET_TO_GEO.clear();
            TARGET_TO_MODEL.clear();
            TARGET_TO_CONDITIONAL_MODEL.clear();
            if (manager != null) {
                loadGeoModels(manager);
                loadMappings(manager);
                Set<ResourceLocation> mapped = new HashSet<>(TARGET_TO_MODEL.values());
                boolean fallback = false;
                if (FASTENGINE_MODEL_ID != null) {
                    for (List<Object> conditions : TARGET_TO_CONDITIONAL_MODEL.values()) {
                        for (Object condition : conditions) {
                            try {
                                mapped.add((ResourceLocation) FASTENGINE_MODEL_ID.get(condition));
                            } catch (Exception exception) {
                                fallback = true;
                            }
                        }
                    }
                } else {
                    fallback = !TARGET_TO_CONDITIONAL_MODEL.isEmpty();
                }
                for (ResourceLocation id : mapped) {
                    Optional<Resource> resource = manager.getResource(id);
                    if (resource.isPresent()) {
                        try (InputStreamReader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
                            BedrockGeoModel model = parseModelAsBones(JsonParser.parseReader(reader).getAsJsonObject());
                            if (model != null) {
                                MODEL_BONES.put(id, model);
                            }
                        } catch (Exception exception) {
                        }
                    }
                }
                if (fallback) {
                    loadModelBones(manager);
                }
            }
            callback.cancel();
        }
    }
}
