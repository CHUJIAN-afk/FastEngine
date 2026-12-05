package punchy.client.model;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

public final class ResourcePackGeoRegistry {
    private static final Map<ResourceLocation, BedrockGeoModel> GEO_MODELS = null;
    private static final Map<ResourceLocation, BedrockGeoModel> MODEL_BONES = null;
    private static final Map<ResourceLocation, ResourceLocation> TARGET_TO_GEO = null;
    private static final Map<ResourceLocation, ResourceLocation> TARGET_TO_MODEL = null;
    private static final Map<ResourceLocation, List<Object>> TARGET_TO_CONDITIONAL_MODEL = null;

    private static void loadGeoModels(ResourceManager manager) {
    }

    private static void loadModelBones(ResourceManager manager) {
    }

    private static void loadMappings(ResourceManager manager) {
    }

    private static BedrockGeoModel parseModelAsBones(JsonObject json) {
        return null;
    }
}
