package com.dsh.iaaysmarms;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.systems.RenderSystem;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Bridges to the installed YSM 2.6.5 arm model and its native mesh renderer.
 *
 * <p>YSM renders first-person arms in two places: its own camera-space
 * RenderHandEvent/RenderArmEvent paths, and the arm geometry exposed here. This
 * bridge uses only the arm geometry (part masks 1/2), never the camera-space
 * background (mask 3), so the IAA-YSM compatibility mod's suppression of YSM's
 * independent first-person rendering stays in force.
 */
final class YsmArmBridge {
    private static final System.Logger LOGGER = System.getLogger("IAA-YSM-Arms");

    private static final String COMPAT_CONFIG = "com.shizhi.iaaysm.CompatConfig";
    private static final String YSM_BRIDGE = "com.shizhi.iaaysm.client.YsmBridge";
    private static final String YSM_MAIN = "com.elfmcys.yesstevemodel.YesSteveModel";
    private static final String YSM_CONFIG = "com.elfmcys.yesstevemodel.oOOoO0O0ooOo00O0o0OOOo0O";
    private static final String YSM_ARM_MODEL = "com.elfmcys.yesstevemodel.O0OOo0OoOoo0o0o0oO000o00";
    private static final String YSM_NATIVE_RENDERER = "com.elfmcys.yesstevemodel.OoooOoo0o0000O0o00o0O0Oo";

    private static boolean resolveAttempted;
    private static boolean resolveAvailable;
    private static boolean warned;
    private static boolean loggedActive;

    private static Field hideYsmHandsField;
    private static Method configBooleanGetter;
    private static Method ysmIsUsable;
    private static Method ysmAnimatable;
    private static Method ysmIsAvailable;
    private static Field ysmDisableSelfHandsField;
    private static Field ysmDisableSelfModelField;

    private static Method ysmModelReady;
    private static Method ysmRenderContext;
    private static Method ysmRenderModel;
    private static Method ysmArmSettings;
    private static Method ysmBoneParams;
    private static Method ysmArmBones;
    private static Method ysmTexture;
    private static Method ysmTextureIndex;
    private static Method ysmModelId;
    private static Method ysmBoneName;
    private static Method ysmPivotX;
    private static Method ysmPivotY;
    private static Method ysmPivotZ;

    private static Method ysmNativeRenderArm;
    private static final Map<Object, ArmPlacement.CenterPair> CENTER_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private YsmArmBridge() {
    }

    static Snapshot snapshot() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !ArmConfig.useYsmArms()) {
            return null;
        }

        try {
            if (!resolve()) {
                return null;
            }

            // The existing compatibility mod must keep suppressing YSM's separate
            // RenderHandEvent/RenderArmEvent rendering. Our geometry is drawn from
            // the gun arm bones instead, not through either camera-space hook.
            if (!isTrue(hideYsmHandsField)) {
                return null;
            }
            if (!Boolean.TRUE.equals(ysmIsAvailable.invoke(null))) {
                return null;
            }
            if (isTrue(ysmDisableSelfHandsField) || isTrue(ysmDisableSelfModelField)) {
                return null;
            }
            if (!Boolean.TRUE.equals(ysmIsUsable.invoke(null))) {
                return null;
            }

            Object modelData = ysmAnimatable.invoke(null, player);
            if (modelData == null || !Boolean.TRUE.equals(ysmModelReady.invoke(modelData))) {
                return null;
            }

            Object renderContext = ysmRenderContext.invoke(modelData);
            if (renderContext == null) {
                return null;
            }
            Object renderModel = ysmRenderModel.invoke(renderContext);
            if (renderModel == null) {
                return null;
            }
            Object armModel = ysmArmSettings.invoke(renderModel);
            if (armModel == null) {
                return null;
            }

            float[] boneParams = (float[]) ysmBoneParams.invoke(armModel);
            if (boneParams == null) {
                return null;
            }

            ResourceLocation texture = (ResourceLocation) ysmTexture.invoke(modelData);
            if (texture == null) {
                return null;
            }
            int textureIndex = ((Number) ysmTextureIndex.invoke(modelData)).intValue();
            String modelId = (String) ysmModelId.invoke(modelData);
            ArmPlacement.CenterPair centers = centersFor(
                    armModel, boneParams, textureIndex, modelId);
            if (centers == null || (centers.left() == null && centers.right() == null)) {
                return null;
            }
            return new Snapshot(
                    armModel, boneParams, centers.left(), centers.right(), texture, textureIndex
            );
        } catch (Throwable failure) {
            warnOnce(failure);
            return null;
        }
    }

    static boolean drawArm(
            VertexConsumer vertexConsumer,
            PoseStack.Pose pose,
            Snapshot snapshot,
            int renderMask,
            int packedLight
    ) {
        try {
            // Match YSM's own RenderArmEvent call exactly except for the root pose,
            // render mask, and packed light supplied by IAA's arm bone.
            ysmNativeRenderArm.invoke(
                    null,
                    vertexConsumer,
                    pose,
                    snapshot.armModel(),
                    snapshot.boneParams(),
                    null,
                    snapshot.textureIndex(),
                    renderMask,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    1.0F,
                    1.0F,
                    1.0F,
                    1.0F
            );
            if (!loggedActive) {
                loggedActive = true;
                LOGGER.log(System.Logger.Level.INFO,
                        "[IAA-YSM-Arms] Rendering YSM arm geometry on IAA gun arm bones.");
            }
            return true;
        } catch (Throwable failure) {
            warnOnce(failure);
            return false;
        }
    }

    /**
     * Resolves arm centres from real geometry, in this order:
     *
     * 1. Cube bounds from the current model's arm.json (built-in folders and
     *    readable custom zip packs). This handles pivots far outside the mesh.
     * 2. For encrypted/binary .ysm packs without readable JSON, render the YSM
     *    arm mesh once into a tiny VertexConsumer and measure emitted vertices.
     * 3. Bone-pivot chain heuristic, only if both geometry sources are absent.
     *
     * Centres are returned in model pixels (the unit used by ArmPlacement).
     * Results are cached per loaded YSM arm model.
     */
    private static ArmPlacement.CenterPair centersFor(
            Object armModel,
            float[] boneParams,
            int textureIndex,
            String modelId
    ) throws ReflectiveOperationException {
        synchronized (CENTER_CACHE) {
            if (CENTER_CACHE.containsKey(armModel)) {
                return CENTER_CACHE.get(armModel);
            }
        }

        // .ysm is the encrypted native format and cannot supply JSON geometry;
        // skip the directory/zip scan entirely for it.
        boolean binaryModel = modelId != null && modelId.toLowerCase(Locale.ROOT).endsWith(".ysm");
        // Open packs (built-in directories and custom zip packs) expose their
        // arm.json, so prefer the actual cube bounds from that file. This also
        // covers models whose bone pivots sit far outside the visible arm.
        ArmPlacement.CenterPair fileGeometry = binaryModel
                ? null : YsmModelGeometry.fromCurrentModel(modelId);
        if (fileGeometry != null && fileGeometry.left() != null && fileGeometry.right() != null) {
            synchronized (CENTER_CACHE) {
                CENTER_CACHE.put(armModel, fileGeometry);
            }
            return fileGeometry;
        }

        // Reflection into per-bone metadata is only needed on a cache miss.
        Iterable<?> ysmBones = (Iterable<?>) ysmArmBones.invoke(armModel);
        if (ysmBones == null) {
            return null;
        }
        List<ArmPlacement.Bone> bones = new ArrayList<>();
        for (Object bone : ysmBones) {
            bones.add(new ArmPlacement.Bone(
                    (String) ysmBoneName.invoke(bone),
                    ((Number) ysmPivotX.invoke(bone)).floatValue(),
                    ((Number) ysmPivotY.invoke(bone)).floatValue(),
                    ((Number) ysmPivotZ.invoke(bone)).floatValue()
            ));
        }
        ArmPlacement.CenterPair pivotFallback = ArmPlacement.centers(bones);
        ArmPlacement.Center measuredLeft = null;
        ArmPlacement.Center measuredRight = null;
        try {
            measuredLeft = measureCenter(armModel, boneParams, textureIndex, 1);
            measuredRight = measureCenter(armModel, boneParams, textureIndex, 2);
        } catch (Throwable ignored) {
            // Fall back to arm.json bounds / pivot estimate below.
        }

        ArmPlacement.CenterPair geometryFallback = fileGeometry != null ? fileGeometry : pivotFallback;
        ArmPlacement.CenterPair result;
        if (measuredLeft == null && measuredRight == null) {
            result = geometryFallback;
        } else {
            ArmPlacement.Center left = measuredLeft != null
                    ? measuredLeft
                    : geometryFallback == null ? null : geometryFallback.left();
            ArmPlacement.Center right = measuredRight != null
                    ? measuredRight
                    : geometryFallback == null ? null : geometryFallback.right();
            result = new ArmPlacement.CenterPair(left, right);
        }

        synchronized (CENTER_CACHE) {
            CENTER_CACHE.put(armModel, result);
        }
        return result;
    }

    private static ArmPlacement.Center measureCenter(
            Object armModel,
            float[] boneParams,
            int textureIndex,
            int renderMask
    ) throws ReflectiveOperationException {
        // Native YSM culls faces using projection * currentModelView * rootPose.
        // Pre-multiply the root pose by inverse(currentModelView), so culling
        // sees the arm near the view-space origin regardless of where the player
        // is standing. Vertex positions are converted back to model space in the
        // measuring consumer before taking their bounds.
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4f inverseView = new Matrix4f(modelView).invert();
        PoseStack measureRoot = new PoseStack();
        measureRoot.last().pose().mul(inverseView);
        BoundsVertexConsumer bounds = new BoundsVertexConsumer(modelView);
        ysmNativeRenderArm.invoke(
                null,
                bounds,
                measureRoot.last(),
                armModel,
                boneParams,
                null,
                textureIndex,
                renderMask,
                0x00F000F0,
                OverlayTexture.NO_OVERLAY,
                1.0F,
                1.0F,
                1.0F,
                1.0F
        );
        return bounds.centerInModelPixels();
    }

    static VertexConsumer bufferFor(MultiBufferSource bufferSource, ResourceLocation texture) {
        // Use the same cutout entity layer as IAA's gun and original arm.
        // YSM's separate entity_translucent_ysm layer is not the layer Iris
        // associates with IAA's gun and receives different shading.
        return bufferSource.getBuffer(RenderType.entityCutoutNoCull(texture));
    }

    private static boolean resolve() throws ReflectiveOperationException {
        if (resolveAttempted) {
            return resolveAvailable;
        }
        // Mark the attempt before the first lookup. If YSM's obfuscated names
        // change or a descriptor no longer matches, the partial lookup must
        // stay permanently unavailable instead of being retried every frame.
        resolveAttempted = true;

        ClassLoader loader = YsmArmBridge.class.getClassLoader();
        Class<?> compatConfig = Class.forName(COMPAT_CONFIG, false, loader);
        hideYsmHandsField = compatConfig.getField("HIDE_FIRST_PERSON_HANDS");
        configBooleanGetter = hideYsmHandsField.getType().getMethod("get");

        Class<?> bridge = Class.forName(YSM_BRIDGE, false, loader);
        ysmIsUsable = bridge.getMethod("isUsable");
        ysmAnimatable = bridge.getMethod("animatable", Player.class);

        Class<?> ysmMain = Class.forName(YSM_MAIN, false, loader);
        ysmIsAvailable = ysmMain.getMethod("isAvailable");

        Class<?> ysmConfig = Class.forName(YSM_CONFIG, false, loader);
        ysmDisableSelfHandsField = ysmConfig.getField("OO000o0ooOooooOOOOO0Ooo0");
        ysmDisableSelfModelField = ysmConfig.getField("Oo0O0OoOo0O0oOoo0000O0oO");

        Class<?> modelDataClass = Class.forName("com.elfmcys.yesstevemodel.OoooO0OO0000O00oo0Oo00OO", false, loader);
        ysmModelReady = modelDataClass.getMethod("oOooO00OOooOO0ooo000o0o0");
        ysmRenderContext = modelDataClass.getMethod("oo0o0Oooo0OOO00OOo0OO000");
        ysmTexture = modelDataClass.getMethod("b_");
        ysmTextureIndex = modelDataClass.getMethod("OO0OOOooOOO0oO00o0O0O0oo");
        ysmModelId = modelDataClass.getMethod("O000OOo000oOOo0OO0oo0o0O");

        Class<?> renderContextClass = ysmRenderContext.getReturnType();
        ysmRenderModel = renderContextClass.getMethod("oOo0OO0O0o000OO0O000oo0o");

        Class<?> renderModelClass = ysmRenderModel.getReturnType();
        ysmArmSettings = renderModelClass.getMethod("oOoo00O0o0oO0o0oO00OO0O0");

        Class<?> armModelClass = Class.forName(YSM_ARM_MODEL, false, loader);
        ysmBoneParams = armModelClass.getMethod("oOoo00O0o0oO0o0oO00OO0O0");
        ysmArmBones = armModelClass.getMethod("oOo0OO0O0o000OO0O000oo0o");

        Class<?> boneClass = Class.forName("com.elfmcys.yesstevemodel.O0o0OoO0O0ooo0o0ooo0OOOo", false, loader);
        ysmBoneName = boneClass.getMethod("oOo0OO0O0o000OO0O000oo0o");
        ysmPivotX = boneClass.getMethod("O0o0OoOOooOo0O0OOoo0Oo00");
        ysmPivotY = boneClass.getMethod("OoooO0OO0000O00oo0Oo00OO");
        ysmPivotZ = boneClass.getMethod("oOOO00ooO0oOOoOOo0OoOOOo");

        Class<?> nativeRendererClass = Class.forName(YSM_NATIVE_RENDERER, false, loader);
        ysmNativeRenderArm = nativeRendererClass.getMethod(
                "oOo0OO0O0o000OO0O000oo0o",
                VertexConsumer.class,
                PoseStack.Pose.class,
                armModelClass,
                float[].class,
                float[].class,
                int.class,
                int.class,
                int.class,
                int.class,
                float.class,
                float.class,
                float.class,
                float.class
        );
        resolveAvailable = true;
        return true;
    }

    private static boolean isTrue(Field field) throws ReflectiveOperationException {
        Object value = field.get(null);
        return value != null && Boolean.TRUE.equals(configBooleanGetter.invoke(value));
    }

    private static void warnOnce(Throwable failure) {
        if (!warned) {
            warned = true;
            LOGGER.log(System.Logger.Level.WARNING,
                    "[IAA-YSM-Arms] YSM arm geometry unavailable; keeping IAA built-in arms.", failure);
        }
    }

    static void reportFailure(Throwable failure) {
        warnOnce(failure);
    }

    record Snapshot(
            Object armModel,
            float[] boneParams,
            ArmPlacement.Center left,
            ArmPlacement.Center right,
            ResourceLocation texture,
            int textureIndex
    ) {
    }

    /** Collects only positions; UVs, colours, normals and lighting are unused. */
    private static final class BoundsVertexConsumer implements VertexConsumer {
        private final Matrix4f modelView;
        private final Vector3f modelPosition = new Vector3f();
        private final List<Vector3f> positions = new ArrayList<>();
        private float minX = Float.POSITIVE_INFINITY;
        private float minY = Float.POSITIVE_INFINITY;
        private float minZ = Float.POSITIVE_INFINITY;
        private float maxX = Float.NEGATIVE_INFINITY;
        private float maxY = Float.NEGATIVE_INFINITY;
        private float maxZ = Float.NEGATIVE_INFINITY;

        private BoundsVertexConsumer(Matrix4f modelView) {
            this.modelView = modelView;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            // Native emitted position is in the inverted view space supplied by
            // measureCenter(); map it back to raw YSM model space.
            modelPosition.set(x, y, z).mulPosition(modelView);
            positions.add(new Vector3f(modelPosition));
            if (modelPosition.x < minX) minX = modelPosition.x;
            if (modelPosition.y < minY) minY = modelPosition.y;
            if (modelPosition.z < minZ) minZ = modelPosition.z;
            if (modelPosition.x > maxX) maxX = modelPosition.x;
            if (modelPosition.y > maxY) maxY = modelPosition.y;
            if (modelPosition.z > maxZ) maxZ = modelPosition.z;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        ArmPlacement.Center centerInModelPixels() {
            if (positions.isEmpty()) {
                return null;
            }
            // Use the low-Y hand band for horizontal centring/width, just like
            // the arm.json path. Measuring the entire mesh would let sleeves,
            // cuffs and decorative geometry widen the right hand and pull its
            // inner-edge alignment too far outward.
            float handMaxY = minY + 2.0F / 16.0F;
            float handMinX = Float.POSITIVE_INFINITY;
            float handMaxX = Float.NEGATIVE_INFINITY;
            float handMinZ = Float.POSITIVE_INFINITY;
            float handMaxZ = Float.NEGATIVE_INFINITY;
            for (Vector3f position : positions) {
                if (position.y <= handMaxY) {
                    handMinX = Math.min(handMinX, position.x);
                    handMaxX = Math.max(handMaxX, position.x);
                    handMinZ = Math.min(handMinZ, position.z);
                    handMaxZ = Math.max(handMaxZ, position.z);
                }
            }
            if (handMinX == Float.POSITIVE_INFINITY) {
                handMinX = minX;
                handMaxX = maxX;
                handMinZ = minZ;
                handMaxZ = maxZ;
            }
            // Native YSM vertex positions are in block units (1/16 block).
            // ArmPlacement's pivot coordinates and translations use pixels.
            return new ArmPlacement.Center(
                    (handMinX + handMaxX) * 8.0F,
                    (minY + maxY) * 8.0F,
                    (handMinZ + handMaxZ) * 8.0F
            );
        }
    }
}
