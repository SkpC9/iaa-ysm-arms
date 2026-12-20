package com.dsh.iaaysmarms.mixin;

import com.dsh.iaaysmarms.YsmArmRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Replaces the vanilla-skin arms that Iron's Artifice 1.21.1-1.2.0
 * draws inside its gun model. The replacement is YSM's own LeftArm/RightArm
 * mesh, drawn in the local space of IAA's matching left_arm/right_arm bone.
 * IAA's gun, attachments, muzzle flash, and arm-bone animations still run.
 */
@Mixin(targets = "io.redspace.irons_artifice.client.gun.GunInHandRenderer")
public abstract class GunInHandRendererMixin {
    @Inject(
            method = "handleFirstPersonHandRendering(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lsoftware/bernie/geckolib/cache/object/GeoBone;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;FI)V",
            // By this point IAA has already checked first-person perspective, the
            // player, left/right arm bones, and (for left_arm) two-handed occupancy.
            // Injecting at the skin-arm lookup avoids rendering YSM arms in third person.
            at = @At(
                    value = "INVOKE",
                    target = "Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;"
                            + "forSkin(Lnet/minecraft/client/resources/PlayerSkin$Model;)"
                            + "Lio/redspace/irons_artifice/client/gun/FirstPersonArmsModel;"
            ),
            cancellable = true,
            // The config plugin verifies this hook before applying the mixin.
            // Keeping require=0 is a second guard: if a future IAA removes only
            // the lookup call, startup continues and IAA keeps its own arms.
            require = 0
    )
    private void iaaYsmArms$replaceBakedArms(
            PoseStack poseStack,
            GeoBone bone,
            MultiBufferSource bufferSource,
            float partialTick,
            int packedLight,
            CallbackInfo callback
    ) {
        // When IAA has no YSM replacement (no model, custom hand flag off, version
        // mismatch, ...), tryRender returns false and IAA proceeds untouched.
        if (YsmArmRenderer.tryRender(bone.getName(), bone, poseStack, bufferSource, packedLight)) {
            callback.cancel();
        }
    }
}
