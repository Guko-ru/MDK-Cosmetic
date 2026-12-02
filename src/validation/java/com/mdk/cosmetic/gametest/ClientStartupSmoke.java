package com.mdk.cosmetic.gametest;



import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** Client-only startup check, supplied solely by the separate integration-test mod. */
public final class ClientStartupSmoke {
    public static void initialize() {
        if (!Boolean.getBoolean("mdkcosmetic.clientSmoke")) return;
        int[] readyTicks = {0};
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            var client = Minecraft.getInstance();
            if (client.getOverlay() != null || client.screen == null || ++readyTicks[0] < 20) return;
            int items = 0, blocks = 0, states = 0;
            var missing = client.getModelManager().getMissingModel();
            for (var item : BuiltInRegistries.ITEM) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                if (!id.getNamespace().equals(MDKCosmetic.MOD_ID)) continue;
                var stack = new ItemStack(item);
                var model = client.getItemRenderer().getModel(stack, null, null, 0);
                if (model == missing) throw new AssertionError("Missing baked item model: " + id);
                if ((id.getPath().startsWith("cinder_") || id.getPath().startsWith("archon_")
                        || id.getPath().equals("purified_collector_coin")
                        || java.util.Set.of("collector_casing", "collector_soul_storage", "collector_link",
                                "collector_memory_core", "collector_memory_casing", "collector_meteor_block").contains(id.getPath()))
                        && model.getParticleIcon() == missing.getParticleIcon())
                    throw new AssertionError("Missing item particle texture: " + id);
                String name = stack.getHoverName().getString();
                if (name.startsWith("item.mdkcosmetic.") || name.startsWith("block.mdkcosmetic."))
                    throw new AssertionError("Missing item display name: " + id + " → " + name);
                items++;
            }
            for (var block : BuiltInRegistries.BLOCK) {
                var id = BuiltInRegistries.BLOCK.getKey(block);
                if (!id.getNamespace().equals(MDKCosmetic.MOD_ID)) continue;
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (state.getRenderShape() != RenderShape.MODEL) continue;
                    if (client.getBlockRenderer().getBlockModel(state) == missing)
                        throw new AssertionError("Missing baked block model: " + id + " → " + state);
                    states++;
                }
                blocks++;
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_CLIENT_SMOKE_OK: {} named item models, {} block registrations, {} model states; client renderers and mixins initialized",
                    items, blocks, states);
            client.stop();
        });
    }
}
