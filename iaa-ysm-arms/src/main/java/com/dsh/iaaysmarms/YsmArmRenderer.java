package com.dsh.iaaysmarms;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Draws one side of YSM's first-person arm mesh in the local space of the
 * matching Iron's Artifice gun arm bone. Called from IAA's first-person
 * skin-arm lookup; returning true means IAA's vanilla-skin arm must be skipped
 * for this bone.
 */
public final class YsmArmRenderer {
    private YsmArmRenderer() {
    }

    public static boolean tryRender(
            String iaaBoneName,
            GeoBone bone,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        int renderMask = ArmPlacement.renderMask(iaaBoneName);
        if (renderMask == 0) {
            return false;
        }

        YsmArmBridge.Snapshot snapshot = YsmArmBridge.snapshot();
        if (snapshot == null) {
            return false;
        }
        ArmPlacement.Center center = renderMask == 1 ? snapshot.left() : snapshot.right();
        if (center == null) {
            return false;
        }

        try {
            VertexConsumer vertexConsumer = YsmArmBridge.bufferFor(bufferSource, snapshot.texture());
            poseStack.pushPose();
            try {
                // Same bone-local root transform IAA's own atBonePivot uses.
                RenderUtil.prepMatrixForBone(poseStack, bone);
                RenderUtil.translateToPivotPoint(poseStack, bone);

                // YSM's loader already exposes native geometry with the same
                // handedness and axis directions as IAA's arm-bone space:
                // arm.json X is pre-mirrored, and Y grows from hand to shoulder.
                // Adding another mirror here would flip left/right geometry
                // (and invert winding/normals). Translate the measured centre
                // without any extra scale.
                poseStack.translate(
                        ArmPlacement.translationX(center, renderMask),
                        ArmPlacement.translationY(center),
                        ArmPlacement.translationZ(center)
                );

                return YsmArmBridge.drawArm(
                        vertexConsumer,
                        poseStack.last(),
                        snapshot,
                        renderMask,
                        packedLight
                );
            } finally {
                poseStack.popPose();
            }
        } catch (Throwable failure) {
            YsmArmBridge.reportFailure(failure);
            return false;
        }
    }
}
