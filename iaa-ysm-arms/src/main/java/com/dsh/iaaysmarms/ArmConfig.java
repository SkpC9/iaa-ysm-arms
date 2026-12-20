package com.dsh.iaaysmarms;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client config, exposed through NeoForge's in-game mod config screen. */
public final class ArmConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue USE_YSM_ARMS = BUILDER
            .comment(
                    "Render YSM's first-person arm model on Iron's Artifice guns.",
                    "When OFF, Iron's Artifice keeps its original vanilla-skin arms.",
                    "Takes effect immediately; no game restart is needed.",
                    "在 IAA 枪械上使用 YSM 的第一人称手臂模型；关闭后恢复 IAA 原版手臂。",
                    "修改后立即生效，无需重启游戏。"
            )
            .translation("iaa_ysm_arms.configuration.useYsmArms")
            .define("useYsmArms", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ArmConfig() {
    }

    public static boolean useYsmArms() {
        return Boolean.TRUE.equals(USE_YSM_ARMS.get());
    }

}
