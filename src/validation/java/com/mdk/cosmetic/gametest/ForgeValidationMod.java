package com.mdk.cosmetic.gametest;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("mdkcosmetic_validation")
public final class ForgeValidationMod {
    public ForgeValidationMod(FMLJavaModLoadingContext context) {
        var functions = net.minecraftforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.TEST_FUNCTION, "mdkcosmetic_validation");
        functions.register("native_ore_drops", () -> ForgeRelease42Tests::nativeOreDrops);
        functions.register("crusher_uses_shard_and_exposes_native_automation", () -> ForgeRelease42Tests::crusherUsesShardAndExposesNativeAutomation);
        functions.register("registry_backed_saved_data", () -> ForgeRelease42Tests::registryBackedSavedData);
        functions.register(context.getModBusGroup());
        if (FMLEnvironment.dist.isClient()) {
            String role = System.getProperty("mdkcosmetic.lanRole");
            if (role != null) ForgeLanCheck.install(role, java.nio.file.Path.of(System.getProperty("mdkcosmetic.lanExchange")));
            else if (Boolean.getBoolean("mdkcosmetic.clientSmoke")) ForgeClientCheck.install();
        }
    }
}
