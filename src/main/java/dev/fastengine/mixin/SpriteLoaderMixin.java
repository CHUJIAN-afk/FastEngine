package dev.fastengine.mixin;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {
    @Inject(method = "runSpriteSuppliers", at = @At("HEAD"), cancellable = true)
    private static void fastengine$batchSpriteSuppliers(List<Supplier<SpriteContents>> suppliers, Executor executor,
            CallbackInfoReturnable<CompletableFuture<List<SpriteContents>>> callback) {
        if (suppliers.size() > 8 && !Boolean.getBoolean("fastengine.optimization.disabled")
                && !"false".equalsIgnoreCase(System.getProperty("fastengine.reload.chunkedSprites"))) {
            SpriteContents[] results = new SpriteContents[suppliers.size()];
            int chunkSize = Math.max(1, Integer.getInteger("fastengine.reload.spriteBatchSize", 16));
            int chunks = (suppliers.size() + chunkSize - 1) / chunkSize;
            CompletableFuture<?>[] futures = new CompletableFuture<?>[chunks];
            for (int chunk = 0; chunk < chunks; chunk++) {
                int from = chunk * chunkSize;
                int to = Math.min(suppliers.size(), from + chunkSize);
                futures[chunk] = CompletableFuture.runAsync(() -> {
                    for (int index = from; index < to; index++) {
                        results[index] = suppliers.get(index).get();
                    }
                }, executor);
            }
            callback.setReturnValue(CompletableFuture.allOf(futures).thenApply(ignored ->
                    Arrays.stream(results).filter(Objects::nonNull).toList()));
        }
    }
}
