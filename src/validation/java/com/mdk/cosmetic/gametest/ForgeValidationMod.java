package com.mdk.cosmetic.gametest;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("mdkcosmetic_validation")
public final class ForgeValidationMod {
    public ForgeValidationMod(FMLJavaModLoadingContext context) {
        context.getModEventBus().addListener((net.minecraftforge.event.RegisterGameTestsEvent event) ->
                event.register(ForgeRelease42Tests.class));
        if (FMLEnvironment.dist.isClient()) {
            String lanRole = System.getProperty("mdkcosmetic.lanRole");
            if (lanRole != null) {
                ForgeLanCheck.install(lanRole, java.nio.file.Path.of(System.getProperty("mdkcosmetic.lanExchange")));
            } else if (Boolean.getBoolean("mdkcosmetic.clientSmoke")) {
                ForgeClientCheck.install();
            }
        }
    }
}
