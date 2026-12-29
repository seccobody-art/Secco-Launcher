package com.secco.suite.adapter;

import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.particle.EmitterParticle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.render.chunk.BlockBufferAllocatorStorage;
import net.minecraft.client.render.chunk.ChunkOcclusionDataBuilder;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.client.render.chunk.SectionBuilder;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.pathing.PathNodeNavigator;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.WorldChunk;
import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Stage 19 adapter verification for Minecraft 1.21.11 (Yarn 1.21.11+build.6).
 *
 * Checks metadata and the real 1.21.11 named classes on the compile classpath:
 * every injected method exists and ParticleManager.tick() still calls every redirect
 * target. Mixin annotations have CLASS retention, so this test reads the adapter
 * bytecode with ASM. This is a build-time JVM/bytecode test, not a Minecraft runtime test.
 */
public class V1_21_11AdapterTest {
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String AT = "Lorg/spongepowered/asm/mixin/injection/At;";

    private static String readResource(String name) throws Exception {
        ClassLoader loader = V1_21_11AdapterTest.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(name)) {
            assertNotNull("missing resource: " + name, in);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    public void modMetadataTargets12111() throws Exception {
        String json = readResource("fabric.mod.json");
        assertTrue(json.contains("\"id\": \"secco-suite\""));
        assertTrue(json.contains("\"minecraft\": \"1.21.11\""));
        assertTrue(json.contains("\"java\": \">=21\""));
        assertTrue(json.contains("\"fabricloader\": \">=0.15.0\""));
        assertTrue(json.contains("\"fabric-api\": \"*\""));
        assertTrue(json.contains("com.secco.suite.fabric.SeccoSuiteFabricMod"));
        assertTrue(json.contains("com.secco.suite.fabric.SeccoSuiteClient"));
    }

    @Test
    public void mixinConfigsUseJava21AndListAllAdapters() throws Exception {
        String common = readResource("secco-suite.mixins.json");
        assertTrue(common.contains("\"compatibilityLevel\": \"JAVA_21\""));
        assertTrue(common.contains("MixinServerWorld"));
        assertTrue(common.contains("MixinWorld"));
        assertTrue(common.contains("MixinPathNodeNavigator"));

        String client = readResource("secco-suite.client.mixins.json");
        assertTrue(client.contains("\"compatibilityLevel\": \"JAVA_21\""));
        assertTrue(client.contains("MixinParticleManager"));
        assertTrue(client.contains("MixinSoundManager"));
        assertTrue(client.contains("MixinChunkOcclusionDataBuilder"));
        assertTrue(client.contains("MixinSectionBuilder"));
    }

    private static ClassNode readClass(Class<?> type) throws Exception {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(path)) {
            assertNotNull("missing class resource: " + path, in);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static AnnotationNode find(List<AnnotationNode> annotations, String descriptor) {
        if (annotations == null) {
            return null;
        }
        for (AnnotationNode annotation : annotations) {
            if (descriptor.equals(annotation.desc)) {
                return annotation;
            }
        }
        return null;
    }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation == null || annotation.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) {
                return annotation.values.get(i + 1);
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object value) {
        if (value == null) {
            return Collections.emptyList();
        }
        if (value instanceof List) {
            return (List<Object>) value;
        }
        return Collections.singletonList(value);
    }

    private static String mixinTargetName(Class<?> mixinClass) throws Exception {
        ClassNode node = readClass(mixinClass);
        List<AnnotationNode> all = new ArrayList<AnnotationNode>();
        if (node.visibleAnnotations != null) {
            all.addAll(node.visibleAnnotations);
        }
        if (node.invisibleAnnotations != null) {
            all.addAll(node.invisibleAnnotations);
        }
        AnnotationNode mixin = find(all, MIXIN);
        assertNotNull("missing @Mixin: " + mixinClass.getName(), mixin);
        List<Object> targets = asList(value(mixin, "value"));
        assertEquals("one @Mixin target", 1, targets.size());
        return ((Type) targets.get(0)).getClassName();
    }

    @Test
    public void chunkOcclusionMixinRedirectsBothScratchAllocations() throws Exception {
        assertEquals(ChunkOcclusionDataBuilder.class.getName(),
                mixinTargetName(com.secco.suite.mixin.client.MixinChunkOcclusionDataBuilder.class));
        assertNotNull(ChunkOcclusionDataBuilder.class.getDeclaredMethod("getOpenFaces", int.class));

        ClassNode node = readClass(com.secco.suite.mixin.client.MixinChunkOcclusionDataBuilder.class);
        Set<String> redirectTargets = new HashSet<String>();
        for (MethodNode method : node.methods) {
            List<AnnotationNode> all = new ArrayList<AnnotationNode>();
            if (method.visibleAnnotations != null) {
                all.addAll(method.visibleAnnotations);
            }
            if (method.invisibleAnnotations != null) {
                all.addAll(method.invisibleAnnotations);
            }
            AnnotationNode redirect = find(all, REDIRECT);
            if (redirect == null) {
                continue;
            }
            for (Object target : asList(value(redirect, "method"))) {
                assertEquals("getOpenFaces", target);
            }
            List<Object> ats = asList(value(redirect, "at"));
            assertEquals("one @At per @Redirect", 1, ats.size());
            AnnotationNode at = (AnnotationNode) ats.get(0);
            assertEquals(AT, at.desc);
            redirectTargets.add(value(at, "value") + "|" + value(at, "target"));
        }
        Set<String> expected = new HashSet<String>();
        expected.add("INVOKE|Ljava/util/EnumSet;noneOf(Ljava/lang/Class;)Ljava/util/EnumSet;");
        expected.add("NEW|()Lit/unimi/dsi/fastutil/ints/IntArrayFIFOQueue;");
        assertEquals(expected, redirectTargets);

        final Set<String> calls = new HashSet<String>();
        try (InputStream in = ChunkOcclusionDataBuilder.class.getClassLoader().getResourceAsStream(
                "net/minecraft/client/render/chunk/ChunkOcclusionDataBuilder.class")) {
            assertNotNull("ChunkOcclusionDataBuilder.class resource missing", in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!"getOpenFaces".equals(name) || !"(I)Ljava/util/Set;".equals(descriptor)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                                                    String descriptor, boolean isInterface) {
                            calls.add(owner + "." + name + descriptor);
                        }
                    };
                }
            }, 0);
        }
        assertTrue("missing EnumSet.noneOf: " + calls,
                calls.contains("java/util/EnumSet.noneOf(Ljava/lang/Class;)Ljava/util/EnumSet;"));
        assertTrue("missing IntArrayFIFOQueue.<init>: " + calls,
                calls.contains("it/unimi/dsi/fastutil/ints/IntArrayFIFOQueue.<init>()V"));
    }

    @Test
    public void sectionBuilderMeasurementMixinInjectsBuildHeadAndReturn() throws Exception {
        assertNotNull(SectionBuilder.class.getMethod("build", ChunkSectionPos.class,
                ChunkRendererRegion.class, VertexSorter.class, BlockBufferAllocatorStorage.class));
        assertEquals(SectionBuilder.class.getName(),
                mixinTargetName(com.secco.suite.mixin.client.MixinSectionBuilder.class));

        ClassNode node = readClass(com.secco.suite.mixin.client.MixinSectionBuilder.class);
        List<String> injectPoints = new ArrayList<String>();
        for (MethodNode method : node.methods) {
            List<AnnotationNode> all = new ArrayList<AnnotationNode>();
            if (method.visibleAnnotations != null) {
                all.addAll(method.visibleAnnotations);
            }
            if (method.invisibleAnnotations != null) {
                all.addAll(method.invisibleAnnotations);
            }
            AnnotationNode inject = find(all, INJECT);
            if (inject == null) {
                continue;
            }
            for (Object target : asList(value(inject, "method"))) {
                assertEquals("build", target);
            }
            List<Object> ats = asList(value(inject, "at"));
            assertEquals("one @At per @Inject", 1, ats.size());
            AnnotationNode at = (AnnotationNode) ats.get(0);
            assertEquals(AT, at.desc);
            injectPoints.add((String) value(at, "value"));
        }
        assertEquals("two @Inject hooks (HEAD and RETURN)",
                new HashSet<String>(Arrays.asList("HEAD", "RETURN")), new HashSet<String>(injectPoints));
    }

    @Test
    public void particleMixinDeclaresExpectedTargets() throws Exception {
        assertEquals(ParticleManager.class.getName(),
                mixinTargetName(com.secco.suite.mixin.client.MixinParticleManager.class));

        ClassNode node = readClass(com.secco.suite.mixin.client.MixinParticleManager.class);
        Set<String> redirectTargets = new HashSet<String>();
        Set<String> injectPoints = new HashSet<String>();
        for (MethodNode method : node.methods) {
            List<AnnotationNode> all = new ArrayList<AnnotationNode>();
            if (method.visibleAnnotations != null) {
                all.addAll(method.visibleAnnotations);
            }
            if (method.invisibleAnnotations != null) {
                all.addAll(method.invisibleAnnotations);
            }
            AnnotationNode inject = find(all, INJECT);
            if (inject != null) {
                for (Object target : asList(value(inject, "method"))) {
                    assertEquals("tick", target);
                }
                List<Object> ats = asList(value(inject, "at"));
                assertEquals("one @At per @Inject", 1, ats.size());
                AnnotationNode at = (AnnotationNode) ats.get(0);
                assertEquals(AT, at.desc);
                injectPoints.add((String) value(at, "value"));
            }
            AnnotationNode redirect = find(all, REDIRECT);
            if (redirect != null) {
                for (Object target : asList(value(redirect, "method"))) {
                    assertEquals("tick", target);
                }
                List<Object> ats = asList(value(redirect, "at"));
                assertEquals("one @At per @Redirect", 1, ats.size());
                AnnotationNode at = (AnnotationNode) ats.get(0);
                assertEquals(AT, at.desc);
                assertEquals("INVOKE", value(at, "value"));
                redirectTargets.add((String) value(at, "target"));
            }
        }
        assertEquals("two @Inject hooks (HEAD and RETURN)",
                new HashSet<String>(Arrays.asList("HEAD", "RETURN")), injectPoints);
        Set<String> expected = new HashSet<String>();
        expected.add("Lcom/google/common/collect/Lists;newArrayList()Ljava/util/ArrayList;");
        expected.add("Ljava/util/Queue;iterator()Ljava/util/Iterator;");
        expected.add("Ljava/util/Queue;removeAll(Ljava/util/Collection;)Z");
        expected.add("Ljava/util/Iterator;hasNext()Z");
        expected.add("Ljava/util/Iterator;next()Ljava/lang/Object;");
        expected.add("Lnet/minecraft/client/particle/EmitterParticle;tick()V");
        expected.add("Lnet/minecraft/client/particle/EmitterParticle;isAlive()Z");
        expected.add("Ljava/util/List;add(Ljava/lang/Object;)Z");
        assertEquals(expected, redirectTargets);
    }

    @Test
    public void allInjectedTargetMethodsExistIn12111() throws Exception {
        assertNotNull(ParticleManager.class.getMethod("tick"));
        assertNotNull(EmitterParticle.class.getMethod("tick"));
        assertNotNull(EmitterParticle.class.getMethod("isAlive"));
        assertNotNull(SoundManager.class.getMethod("tick", boolean.class));
        assertNotNull(World.class.getMethod("tickBlockEntities"));
        assertNotNull(ServerWorld.class.getMethod("tick", BooleanSupplier.class));
        assertNotNull(ServerWorld.class.getMethod("tickEntity", Entity.class));
        assertNotNull(ServerWorld.class.getMethod("tickChunk", WorldChunk.class, int.class));
        assertNotNull(PathNodeNavigator.class.getMethod("findPathToAny",
                ChunkCache.class, MobEntity.class, Set.class, float.class, int.class, float.class));

        assertEquals(ParticleManager.class.getName(),
                mixinTargetName(com.secco.suite.mixin.client.MixinParticleManager.class));
        assertEquals(SoundManager.class.getName(),
                mixinTargetName(com.secco.suite.mixin.client.MixinSoundManager.class));
        assertEquals(World.class.getName(),
                mixinTargetName(com.secco.suite.mixin.MixinWorld.class));
        assertEquals(ServerWorld.class.getName(),
                mixinTargetName(com.secco.suite.mixin.MixinServerWorld.class));
        assertEquals(PathNodeNavigator.class.getName(),
                mixinTargetName(com.secco.suite.mixin.MixinPathNodeNavigator.class));
    }

    @Test
    public void serverHooksInjectIntoVerifiedMethodSignatures() throws Exception {
        assertInjectsInto(com.secco.suite.mixin.client.MixinSoundManager.class, "tick");
        assertInjectsInto(com.secco.suite.mixin.MixinWorld.class, "tickBlockEntities");
        assertInjectsInto(com.secco.suite.mixin.MixinServerWorld.class,
                "tick", "tickEntity", "tickChunk");
        assertInjectsInto(com.secco.suite.mixin.MixinPathNodeNavigator.class, "findPathToAny");
    }

    private static void assertInjectsInto(Class<?> mixinClass, String... targetMethods)
            throws Exception {
        ClassNode node = readClass(mixinClass);
        java.util.Map<String, Integer> counts = new java.util.HashMap<String, Integer>();
        for (MethodNode method : node.methods) {
            List<AnnotationNode> all = new ArrayList<AnnotationNode>();
            if (method.visibleAnnotations != null) {
                all.addAll(method.visibleAnnotations);
            }
            if (method.invisibleAnnotations != null) {
                all.addAll(method.invisibleAnnotations);
            }
            AnnotationNode inject = find(all, INJECT);
            if (inject == null) {
                continue;
            }
            List<Object> targets = asList(value(inject, "method"));
            assertEquals("one target method per @Inject", 1, targets.size());
            String name = (String) targets.get(0);
            counts.put(name, counts.containsKey(name) ? counts.get(name) + 1 : 1);
        }
        Set<String> expected = new HashSet<String>(Arrays.asList(targetMethods));
        assertEquals(mixinClass.getSimpleName() + " inject targets", expected, counts.keySet());
        for (String name : expected) {
            assertEquals(mixinClass.getSimpleName() + " @Inject count for " + name,
                    Integer.valueOf(2), counts.get(name));
        }
    }

    @Test
    public void particleManagerTickBytecodeStillContainsEveryRedirectCall() throws Exception {
        final Set<String> calls = new HashSet<String>();
        ClassLoader loader = ParticleManager.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(
                "net/minecraft/client/particle/ParticleManager.class")) {
            assertNotNull("ParticleManager.class resource missing", in);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    if (!"tick".equals(name) || !"()V".equals(descriptor)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name,
                                                    String descriptor, boolean isInterface) {
                            calls.add(owner + "." + name + descriptor);
                        }
                    };
                }
            }, 0);
        }
        assertTrue("missing Lists.newArrayList: " + calls,
                calls.contains("com/google/common/collect/Lists.newArrayList()Ljava/util/ArrayList;"));
        assertTrue("missing Queue.iterator: " + calls,
                calls.contains("java/util/Queue.iterator()Ljava/util/Iterator;"));
        assertTrue("missing Queue.removeAll: " + calls,
                calls.contains("java/util/Queue.removeAll(Ljava/util/Collection;)Z"));
        assertTrue("missing Iterator.hasNext: " + calls,
                calls.contains("java/util/Iterator.hasNext()Z"));
        assertTrue("missing Iterator.next: " + calls,
                calls.contains("java/util/Iterator.next()Ljava/lang/Object;"));
        assertTrue("missing EmitterParticle.tick: " + calls,
                calls.contains("net/minecraft/client/particle/EmitterParticle.tick()V"));
        assertTrue("missing EmitterParticle.isAlive: " + calls,
                calls.contains("net/minecraft/client/particle/EmitterParticle.isAlive()Z"));
        assertTrue("missing List.add: " + calls,
                calls.contains("java/util/List.add(Ljava/lang/Object;)Z"));
    }
}
