package dev.fastengine.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

class ProbeTargetsTest {
    @Test
    void verifiesMixinTargetsAgainstTheResolvedForgeArtifact() throws Exception {
        Map<String, Map<String, String>> targets = Map.of(
                "net/minecraft/client/main/Main", Map.of("main", "([Ljava/lang/String;)V"),
                "net/minecraft/client/Minecraft", Map.of(
                        "<init>", "(Lnet/minecraft/client/main/GameConfig;)V",
                        "runTick", "(Z)V"),
                "net/minecraftforge/client/loading/ClientModLoader", Map.of(
                        "begin", "(Lnet/minecraft/client/Minecraft;Lnet/minecraft/server/packs/repository/PackRepository;Lnet/minecraft/server/packs/resources/ReloadableResourceManager;)V",
                        "startModLoading", "(Lnet/minecraftforge/fml/ModWorkManager$DrivenExecutor;Ljava/util/concurrent/Executor;)V",
                        "finishModLoading", "(Lnet/minecraftforge/fml/ModWorkManager$DrivenExecutor;Ljava/util/concurrent/Executor;)V"),
                "net/minecraft/server/packs/resources/ReloadableResourceManager", Map.of(
                        "createReload", "(Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;Ljava/util/concurrent/CompletableFuture;Ljava/util/List;)Lnet/minecraft/server/packs/resources/ReloadInstance;"),
                "net/minecraft/server/packs/resources/SimpleReloadInstance", Map.of(
                        "create", "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;Ljava/util/concurrent/CompletableFuture;Z)Lnet/minecraft/server/packs/resources/ReloadInstance;"));

        for (var target : targets.entrySet()) {
            try (InputStream input = getClass().getClassLoader().getResourceAsStream(target.getKey() + ".class")) {
                assertNotNull(input, target.getKey());
                ClassNode node = new ClassNode();
                new ClassReader(input).accept(node, 0);
                for (var method : target.getValue().entrySet()) {
                    assertEquals(1, node.methods.stream().filter(candidate -> candidate.name.equals(method.getKey())
                            && candidate.desc.equals(method.getValue())).count(), target.getKey() + "." + method.getKey());
                }
                if (target.getKey().equals("net/minecraft/client/Minecraft")) {
                    MethodNode runTick = node.methods.stream().filter(method -> method.name.equals("runTick")).findFirst().orElseThrow();
                    boolean presentsFrame = false;
                    for (var instruction : runTick.instructions) {
                        if (instruction instanceof MethodInsnNode call && call.name.equals("updateDisplay")) {
                            presentsFrame = true;
                        }
                    }
                    assertTrue(presentsFrame, "runTick must present the frame before its RETURN probe");
                }
                if (target.getKey().equals("net/minecraft/client/main/Main")) {
                    long constructorCalls = 0;
                    for (var instruction : node.methods.stream().filter(method -> method.name.equals("main")).findFirst().orElseThrow().instructions) {
                        if (instruction instanceof MethodInsnNode call && call.owner.equals("net/minecraft/client/Minecraft")
                                && call.name.equals("<init>") && call.desc.equals("(Lnet/minecraft/client/main/GameConfig;)V")) {
                            constructorCalls++;
                        }
                    }
                    assertEquals(1, constructorCalls);
                }
                if (target.getKey().equals("net/minecraft/server/packs/resources/SimpleReloadInstance")) {
                    assertTrue(node.methods.stream().filter(method -> method.name.equals("create"))
                            .allMatch(method -> (method.access & Opcodes.ACC_STATIC) != 0));
                }
            }
        }
    }
}
