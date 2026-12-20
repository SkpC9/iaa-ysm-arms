package com.dsh.iaaysmarms;

import java.util.List;

/**
 * Pure geometry rules for placing the current YSM model's arm in Iron's
 * Artifice's arm-bone space. Kept free of Minecraft types.
 *
 * <p>IAA's own arm model spans y=0..0.75 (hand at the gun pivot, shoulder at
 * +Y). YSM's native arm geometry already has the same handedness and direction
 * (its loader mirrors arm.json X, and its Y grows from hand to shoulder).
 * We therefore apply only a centre-to-target translation, without another
 * mirror or rotation, so geometry chirality, winding and normals stay intact.
 */
final class ArmPlacement {
    static final double IAA_ARM_CENTER_Y = 0.375D;
    // Fixed centre for a measured right-hand band. Width does not move the
    // target: wide and narrow hands are centred on the same gun reference.
    static final double IAA_RIGHT_CENTER_X = -0.03125D;
    static final double IAA_LEFT_CENTER_X = -0.125D;

    // Arm -> HandLocator delta in YSM's standard default arm.json. Used only
    // when a model has neither a locator nor a forearm pivot to measure.
    private static final float FALLBACK_TIP_DX = 0.725F;
    private static final float FALLBACK_TIP_DY = -11.45F;
    private static final float FALLBACK_TIP_DZ = 0.025F;

    private ArmPlacement() {
    }

    record Bone(String name, float pivotX, float pivotY, float pivotZ) {
    }

    /** x/y/z are model-space centres in pixels. */
    record Center(float x, float y, float z) {
    }

    record CenterPair(Center left, Center right) {
    }

    /**
     * Adapts to each model without a model-ID table: find the LeftArm/RightArm
     * roots, find the matching hand locator (or forearm/hand as fallbacks), and
     * use the midpoint of the root-to-tip pivot segment as that arm's centre.
     * This follows arm length, offset, and slight left/right asymmetry from the
     * actual loaded model.
     */
    static CenterPair centers(List<Bone> bones) {
        if (bones == null || bones.isEmpty()) {
            return null;
        }
        Bone leftRoot = findExact(bones, "LeftArm");
        Bone rightRoot = findExact(bones, "RightArm");

        // The Bone objects come from YSM's already-loaded native model, whose
        // X axis is mirrored relative to arm.json: LeftArm is negative-X and
        // RightArm positive-X. Repair a root pivot on the wrong side by
        // mirroring its counterpart rather than dragging the arm across.
        if (leftRoot != null && rightRoot != null) {
            boolean leftBad = leftRoot.pivotX() >= 0.0F;
            boolean rightBad = rightRoot.pivotX() <= 0.0F;
            if (leftBad && !rightBad) {
                leftRoot = mirrorRoot(rightRoot, "LeftArm");
            } else if (rightBad && !leftBad) {
                rightRoot = mirrorRoot(leftRoot, "RightArm");
            }
        } else if (leftRoot == null && rightRoot != null) {
            leftRoot = mirrorRoot(rightRoot, "LeftArm");
        } else if (rightRoot == null && leftRoot != null) {
            rightRoot = mirrorRoot(leftRoot, "RightArm");
        }
        if (leftRoot == null || rightRoot == null) {
            return null;
        }

        Bone leftTip = findTip(bones, "Left", leftRoot);
        Bone rightTip = findTip(bones, "Right", rightRoot);
        if (leftTip == null && rightTip != null) {
            leftTip = mirroredTip(rightRoot, rightTip, leftRoot, "LeftTip");
        }
        if (rightTip == null && leftTip != null) {
            rightTip = mirroredTip(leftRoot, leftTip, rightRoot, "RightTip");
        }
        if (leftTip == null) {
            leftTip = fallbackTip(leftRoot, true);
            rightTip = fallbackTip(rightRoot, false);
        }

        return new CenterPair(midpoint(leftRoot, leftTip), midpoint(rightRoot, rightTip));
    }

    /** Translation that maps the measured centre onto IAA's right-hand target. */
    static double translationX(Center center, int renderMask) {
        double targetX = renderMask == 1 ? IAA_LEFT_CENTER_X : IAA_RIGHT_CENTER_X;
        return targetX - center.x() / 16.0D;
    }

    /** Translation that maps the measured centre onto IAA's vertical centre. */
    static double translationY(Center center) {
        return IAA_ARM_CENTER_Y - center.y() / 16.0D;
    }

    /** Translation that maps the measured centre onto IAA's local Z centre. */
    static double translationZ(Center center) {
        return -center.z() / 16.0D;
    }

    /**
     * YSM's own RenderArmEvent uses mask 1 for HumanoidArm.LEFT and mask 2 for
     * HumanoidArm.RIGHT (confirmed in its 2.6.5 renderer bytecode).
     */
    static int renderMask(String iaaBoneName) {
        if ("left_arm".equals(iaaBoneName)) {
            return 1;
        }
        if ("right_arm".equals(iaaBoneName)) {
            return 2;
        }
        return 0;
    }

    static String ysmRootNameForMask(int mask) {
        return mask == 1 ? "LeftArm" : mask == 2 ? "RightArm" : null;
    }

    private static Bone findExact(List<Bone> bones, String name) {
        for (Bone bone : bones) {
            if (name.equals(bone.name())) {
                return bone;
            }
        }
        return null;
    }

    /**
     * Prefer the authored hand locator (including numbered variants such as
     * LeftHandLocator3), then a forearm pivot, then a hand pivot.
     */
    private static Bone findTip(List<Bone> bones, String side, Bone root) {
        Bone locator = farthest(bones, side, root, "HandLocator", false);
        if (locator != null) {
            return locator;
        }
        Bone forearm = farthest(bones, side, root, "ForeArm", false);
        if (forearm != null) {
            return forearm;
        }
        return farthest(bones, side, root, "Hand", true);
    }

    private static Bone farthest(List<Bone> bones, String side, Bone root, String part, boolean excludeLocator) {
        Bone best = null;
        double bestDistance = 0.0001D;
        String prefix = side + part;
        for (Bone bone : bones) {
            String name = bone.name();
            if (!name.startsWith(prefix) || (excludeLocator && name.contains("Locator"))) {
                continue;
            }
            double dx = bone.pivotX() - root.pivotX();
            double dy = bone.pivotY() - root.pivotY();
            double dz = bone.pivotZ() - root.pivotZ();
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance > bestDistance) {
                bestDistance = distance;
                best = bone;
            }
        }
        return best;
    }

    private static Bone mirrorRoot(Bone root, String name) {
        return new Bone(name, -root.pivotX(), root.pivotY(), root.pivotZ());
    }

    private static Bone mirroredTip(Bone otherRoot, Bone otherTip, Bone root, String name) {
        float dx = otherTip.pivotX() - otherRoot.pivotX();
        float dy = otherTip.pivotY() - otherRoot.pivotY();
        float dz = otherTip.pivotZ() - otherRoot.pivotZ();
        return new Bone(name, root.pivotX() - dx, root.pivotY() + dy, root.pivotZ() + dz);
    }

    private static Bone fallbackTip(Bone root, boolean left) {
        // Native YSM model space has LeftArm on negative X and RightArm on +X.
        float dx = left ? -FALLBACK_TIP_DX : FALLBACK_TIP_DX;
        return new Bone(
                left ? "LeftTip" : "RightTip",
                root.pivotX() + dx,
                root.pivotY() + FALLBACK_TIP_DY,
                root.pivotZ() + FALLBACK_TIP_DZ
        );
    }

    private static Center midpoint(Bone a, Bone b) {
        return new Center(
                (a.pivotX() + b.pivotX()) * 0.5F,
                (a.pivotY() + b.pivotY()) * 0.5F,
                (a.pivotZ() + b.pivotZ()) * 0.5F
        );
    }
}
