package org.embeddedt.modernfix.forge.dynresources;

import com.google.common.graph.MutableGraph;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;

public class ModelBakeEventHelper {
    private final Map<ResourceLocation, BakedModel> modelRegistry;
    private final Set<ResourceLocation> topLevelModelLocations;
    private final Set<String> namespacesWithModels;
    private final MutableGraph<String> dependencyGraph;

    public ModelBakeEventHelper(Map<ResourceLocation, BakedModel> registry) {
        this.modelRegistry = registry;
        this.topLevelModelLocations = null;
        this.namespacesWithModels = null;
        this.dependencyGraph = null;
    }
}
