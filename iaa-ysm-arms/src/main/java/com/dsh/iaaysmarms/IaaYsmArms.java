package com.dsh.iaaysmarms;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only add-on for the exact IAA / YSM / IAA-YSM-Compat versions used by
 * the target modpack. It swaps only IAA's baked-in first-person arm geometry for
 * YSM's arm model inside the gun's existing arm-bone transforms.
 */
@Mod("iaa_ysm_arms")
public final class IaaYsmArms {
    public IaaYsmArms(IEventBus modBus, ModContainer container) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            container.registerConfig(ModConfig.Type.CLIENT, ArmConfig.SPEC);
            // Makes the boolean available through Mods -> IAA x YSM -> Config.
            container.registerExtensionPoint(
                    IConfigScreenFactory.class,
                    (modContainer, parent) -> new ConfigurationScreen(modContainer, parent)
            );
        }
    }
}
