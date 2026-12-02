package com.mdk.cosmetic.gametest;

import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod("mdkcosmetic_validation")
public final class ValidationMod {
    public ValidationMod(IEventBus bus) {
        var functions = net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.TEST_FUNCTION, "mdkcosmetic_validation");
        functions.register("native_ore_drops", () -> NativeRelease42Tests::nativeOreDrops);
        functions.register("crusher_uses_shard_and_exposes_native_automation", () -> NativeRelease42Tests::crusherUsesShardAndExposesNativeAutomation);
        functions.register("registry_backed_saved_data", () -> NativeRelease42Tests::registryBackedSavedData);
        functions.register("collector_chest_loot", () -> NativeRelease42Tests::collectorChestLoot);
        functions.register(bus);
        if (FMLEnvironment.getDist().isClient()) {
            String role = System.getProperty("mdkcosmetic.lanRole");
            if (role != null) NativeLanCheck.install(role, java.nio.file.Path.of(System.getProperty("mdkcosmetic.lanExchange")));
            else if (Boolean.getBoolean("mdkcosmetic.clientSmoke")) NativeClientCheck.install();
        }
    }
}
