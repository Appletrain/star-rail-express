// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
public class WatheBlocker implements PreLaunchEntrypoint {
    private static final Logger LOGGER = LoggerFactory.getLogger(WatheBlocker.class);
    private static final String TARGET_MOD_ID = "wathe";
    private static final HashSet<String> WatheWhiteList = new HashSet<>(
            List.of("dev.doctor4t.wathe.client.model.WatheModelLayers", "dev.doctor4t.wathe.Wathe"));
    private static final HashSet<String> WatheWhiteListPrefix = new HashSet<>(List.of("dev.doctor4t.wathe.util"));
    @Override public void onPreLaunch() {
        blockAllStaticInit();
        blockEntrypoints();
        blockAccessWidener();
        blockCustomData();
    }
    private void blockAllStaticInit() {
        try {
            ClassLoader cl = Thread.currentThread().getContextClassLoader();
            if (cl == null) {
                cl = WatheBlocker.class.getClassLoader();
            }
            java.lang.reflect.Method getDelegateMethod = findMethod(cl.getClass(), "getDelegate");
            if (getDelegateMethod == null) {
                LOGGER.debug("[WatheBlocker] Non-Knot classloader ({}), skipping <clinit> hook", cl.getClass().getName());
                return;
            }
            Object delegate = getDelegateMethod.invoke(cl);
            java.lang.reflect.Method getMixinTransformer = findMethod(delegate.getClass(), "getMixinTransformer");
            if (getMixinTransformer == null) {
                LOGGER.warn("[WatheBlocker] getMixinTransformer not found on {}", delegate.getClass().getName());
                return;
            }
            Object mixinTransformer = getMixinTransformer.invoke(delegate);
            if (mixinTransformer == null) {
                LOGGER.debug("[WatheBlocker] MixinTransformer is null, skipping <clinit> hook");
                return;
            }
            Field transformerField = null;
            Class<?> clazz = delegate.getClass();
            while (clazz != null && clazz != Object.class) {
                for (Field f : clazz.getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(delegate);
                        if (val == mixinTransformer) {
                            transformerField = f;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (transformerField != null)
                    break;
                clazz = clazz.getSuperclass();
            }
            if (transformerField == null) {
                LOGGER.warn("[WatheBlocker] could not find MixinTransformer field");
                return;
            }
            LOGGER.info("[WatheBlocker] find transformer: {} in {}",
                    transformerField.getName(), transformerField.getDeclaringClass().getSimpleName());
            Object wrapper = java.lang.reflect.Proxy.newProxyInstance(mixinTransformer.getClass().getClassLoader(),
                    mixinTransformer.getClass().getInterfaces(), (proxy, method, args) -> {
                        Object result = method.invoke(mixinTransformer, args);
                        if (method.getName().equals("transformClassBytes") && args != null && args.length == 3
                                && args[0] instanceof String name && name.startsWith("dev.doctor4t.wathe.")
                                && result instanceof byte[] bytes) {
                            if (!WatheWhiteList.contains(name)
                                    && !WatheWhiteListPrefix.stream().anyMatch((prefix) -> name.startsWith(prefix)))
                                return stripClinit(bytes, name);
                        }
                        return result;
                    });
            transformerField.set(delegate, wrapper);
            LOGGER.info("[WatheBlocker] Installed <clinit> remover!");
        } catch (Throwable e) { LOGGER.warn("[WatheBlocker] blockAllStaticInit skipped: {}", e.toString()); }
    }
    private static java.lang.reflect.Method findMethod(Class<?> startClass, String name, Class<?>... paramTypes) {
        Class<?> clazz = startClass;
        while (clazz != null && clazz != Object.class) {
            try {
                java.lang.reflect.Method m = clazz.getDeclaredMethod(name, paramTypes);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                clazz = clazz.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }
    private byte[] stripClinit(byte[] bytes, String className) {
        try {
            org.objectweb.asm.ClassReader cr = new org.objectweb.asm.ClassReader(bytes);
            org.objectweb.asm.ClassWriter cw = new org.objectweb.asm.ClassWriter(cr, 0);
            cr.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9, cw) {
                @Override public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor,
                        String signature, String[] exceptions) {
                    if (name.equals("<clinit>")) {
                        LOGGER.info("[WatheBlocker] Cleared {}.{}", className, "<clinit>");
                        org.objectweb.asm.MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                        mv.visitCode();
                        mv.visitInsn(org.objectweb.asm.Opcodes.RETURN);
                        mv.visitMaxs(0, 0);
                        mv.visitEnd();
                        return null;
                    }
                    return super.visitMethod(access, name, descriptor, signature, exceptions);
                }
            }, 0);
            return cw.toByteArray();
        } catch (Exception e) {
            LOGGER.warn("[WatheBlocker] stripClinit failed: {}", className, e);
            return bytes;
        }
    }
    private void blockEntrypoints() {
        FabricLoader.getInstance().getModContainer(TARGET_MOD_ID).ifPresentOrElse(container -> {
                    try {
                        Object meta = container.getMetadata();
                        Field entrypointsField = findField(meta, Map.class, "entrypoints", "entrypointKeys", "entrypointMap");
                        if (entrypointsField == null) {
                            LOGGER.warn("[WatheBlocker] not found entrypoints, all: ");
                            printAllFields(meta);
                            return;
                        }
                        @SuppressWarnings("unchecked")
                        Map<String, ?> entrypoints = (Map<String, ?>) entrypointsField.get(meta);
                        LOGGER.info("[WatheBlocker] Remove entrypoints: {}", entrypoints.keySet());
                        entrypointsField.set(meta, new java.util.HashMap<>());
                        LOGGER.info("[WatheBlocker] Clear {} entrypoints!", TARGET_MOD_ID);
                    } catch (Exception e) { LOGGER.error("[WatheBlocker] Clear entrypoints failed!", e); }
                }, () -> LOGGER.warn("[WatheBlocker] Mod not found: {}", TARGET_MOD_ID));
    }
    private void blockAccessWidener() {
        FabricLoader.getInstance().getModContainer(TARGET_MOD_ID).ifPresentOrElse(container -> {
                    try {
                        Object meta = container.getMetadata();
                        Field customField = findField(meta, String.class, "accessWidener");
                        if (customField == null) {
                            LOGGER.debug("[WatheBlocker] accessWidener already absent.");
                            return;
                        }
                        String custom = (String) customField.get(meta);
                        LOGGER.info("[WatheBlocker] remove accessWidener data: {}", custom);
                        customField.set(meta, "");
                        LOGGER.info("[WatheBlocker] Cleared {} accessWidener data", TARGET_MOD_ID);
                    } catch (Exception e) { LOGGER.error("[WatheBlocker] Clear accessWidener failed! ", e); }
                }, () -> LOGGER.warn("[WatheBlocker] Mod not found: {}", TARGET_MOD_ID));
    }
    private void blockCustomData() {
        FabricLoader.getInstance().getModContainer(TARGET_MOD_ID).ifPresentOrElse(container -> {
                    try {
                        Object meta = container.getMetadata();
                        Field customField = findField(meta, Map.class, "custom", "customValues", "customData");
                        if (customField == null) {
                            LOGGER.warn("[WatheBlocker] custom not found. All: ");
                            printAllFields(meta);
                            return;
                        }
                        @SuppressWarnings("unchecked")
                        Map<String, ?> custom = (Map<String, ?>) customField.get(meta);
                        LOGGER.info("[WatheBlocker] Remove custom data: {}", custom.keySet());
                        Map<String, ?> map = new java.util.HashMap<String, Object>(custom);
                        map.remove("loom:injected_interfaces");
                        map.remove("cardinal-components");
                        customField.set(meta, map);
                        LOGGER.info("[WatheBlocker] cleared {} custom data!", TARGET_MOD_ID);
                    } catch (Exception e) { LOGGER.error("[WatheBlocker] cleared custom failed! ", e); }
                }, () -> LOGGER.warn("[WatheBlocker] Mod not found: {}", TARGET_MOD_ID));
    }
    private Field findField(Object obj, Class<?> expectedType, String... names) {
        Class<?> clazz = obj.getClass();
        while (clazz != null && clazz != Object.class) {
            for (String name : names) {
                try {
                    Field f = clazz.getDeclaredField(name);
                    f.setAccessible(true);
                    if (expectedType.isAssignableFrom(f.getType())) { return f; }
                } catch (NoSuchFieldException ignored) {
                }
            }
            clazz = clazz.getSuperclass();
        }
        return null;
    }
    private void printAllFields(Object obj) {
        for (Field f : obj.getClass().getDeclaredFields()) {
            LOGGER.warn("  - {} : {}", f.getName(), f.getType().getName());
        }
    }
}
