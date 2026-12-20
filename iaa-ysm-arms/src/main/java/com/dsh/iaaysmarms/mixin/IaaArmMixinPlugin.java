package com.dsh.iaaysmarms.mixin;

import java.io.InputStream;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies the arm-replacement Mixin only when the installed IAA renderer still
 * exposes the exact method and the FirstPersonArmsModel.forSkin lookup used by
 * the injection point.
 *
 * <p>This makes an IAA internal-structure change degrade to IAA's original arms
 * instead of failing Mixin application during startup.
 */
public final class IaaArmMixinPlugin implements IMixinConfigPlugin {
    private static final System.Logger LOGGER = System.getLogger("IAA-YSM-Arms");
    private static final String TARGET_CLASS = "io.redspace.irons_artifice.client.gun.GunInHandRenderer";
    private static final String TARGET_RESOURCE =
            "io/redspace/irons_artifice/client/gun/GunInHandRenderer.class";
    private static final String HAND_METHOD = "handleFirstPersonHandRendering";
    private static final String HAND_DESCRIPTOR =
            "(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lsoftware/bernie/geckolib/cache/object/GeoBone;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;FI)V";
    private static final String ARM_MODEL_OWNER =
            "io/redspace/irons_artifice/client/gun/FirstPersonArmsModel";
    private static final String ARM_MODEL_LOOKUP = "forSkin";
    private static final String ARM_MODEL_LOOKUP_DESCRIPTOR =
            "(Lnet/minecraft/client/resources/PlayerSkin$Model;)"
                    + "Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;";

    private static volatile boolean checked;
    private static volatile boolean compatible;

    public IaaArmMixinPlugin() {
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!TARGET_CLASS.equals(targetClassName)) {
            return false;
        }
        return isCompatible();
    }

    private static boolean isCompatible() {
        if (!checked) {
            synchronized (IaaArmMixinPlugin.class) {
                if (!checked) {
                    compatible = readAndCheckTarget();
                    checked = true;
                    if (compatible) {
                        LOGGER.log(System.Logger.Level.INFO,
                                "[IAA-YSM-Arms] Compatible IAA first-person arm hook found; Mixin enabled.");
                    } else {
                        LOGGER.log(System.Logger.Level.WARNING,
                                "[IAA-YSM-Arms] IAA arm hook not found in this version; Mixin skipped, IAA arms kept.");
                    }
                }
            }
        }
        return compatible;
    }

    private static boolean readAndCheckTarget() {
        try {
            ClassLoader loader = IaaArmMixinPlugin.class.getClassLoader();
            InputStream stream = loader == null ? null : loader.getResourceAsStream(TARGET_RESOURCE);
            if (stream == null) {
                ClassLoader context = Thread.currentThread().getContextClassLoader();
                stream = context == null ? null : context.getResourceAsStream(TARGET_RESOURCE);
            }
            if (stream == null) {
                return false;
            }
            try (InputStream input = stream) {
                return hasFirstPersonHook(input.readAllBytes());
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Pure bytecode predicate used by the plugin to decide whether the hook is
     * safe to apply. Any malformed/unknown class bytes simply return false.
     */
    static boolean hasFirstPersonHook(byte[] classBytes) {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(classBytes).accept(node, ClassReader.SKIP_FRAMES);
            for (MethodNode method : node.methods) {
                if (!HAND_METHOD.equals(method.name) || !HAND_DESCRIPTOR.equals(method.desc)) {
                    continue;
                }
                for (AbstractInsnNode instruction : method.instructions.toArray()) {
                    if (instruction instanceof MethodInsnNode call
                            && ARM_MODEL_OWNER.equals(call.owner)
                            && ARM_MODEL_LOOKUP.equals(call.name)
                            && ARM_MODEL_LOOKUP_DESCRIPTOR.equals(call.desc)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
        return false;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {
    }
}
