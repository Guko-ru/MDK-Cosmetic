package com.mdk.cosmetic;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
public final class CollectorSpawnerRegistry {
    public static final String ID = "collector_spawner";
    public static final TicketController TICKETS = new TicketController(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, ID));
    private CollectorSpawnerRegistry() {}
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.Block, CollectorSpawnerBlock> BLOCK =
            CollectorAutomationRegistry.BLOCKS.register(ID, () -> new CollectorSpawnerBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPAWNER).noOcclusion().lightLevel(state -> 0)));
    public static final net.neoforged.neoforge.registries.DeferredHolder<Item, net.minecraft.world.item.BlockItem> ITEM =
            CollectorAutomationRegistry.ITEMS.register(ID, () -> new net.minecraft.world.item.BlockItem(BLOCK.get(),
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorSpawnerBlockEntity>> ENTITY =
            CollectorAutomationRegistry.ENTITIES.register(ID, () -> new BlockEntityType<>(CollectorSpawnerBlockEntity::new, java.util.Set.of(BLOCK.get())));
    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<CollectorSpawnerMenu>> MENU =
            CollectorAutomationRegistry.MENUS.register(ID, () -> new MenuType<>(CollectorSpawnerMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static void register(IEventBus bus) {
        bus.addListener((RegisterTicketControllersEvent event) -> event.register(TICKETS));
        NeoForge.EVENT_BUS.addListener(CollectorSpawnerRegistry::vanillaSpawnerDrop);
        NeoForge.EVENT_BUS.addListener(CollectorSpawnerBlockEntity::animateSpawn);
        NeoForge.EVENT_BUS.addListener(CollectorSpawnerBlockEntity::despawn);
    }
    private static void vanillaSpawnerDrop(BlockDropsEvent event) {
        if (!event.getState().is(Blocks.SPAWNER) || !(event.getBreaker() instanceof net.minecraft.world.entity.player.Player player)
                || !player.hasCorrectToolForDrops(event.getState())) return;
        var silk = event.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH);
        if (net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(silk, event.getTool()) <= 0) return;
        if (event.getDrops().stream().anyMatch(drop -> drop.getItem().is(Blocks.SPAWNER.asItem()))) return;
        var pos = event.getPos();
        event.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(event.getLevel(),
                pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, new net.minecraft.world.item.ItemStack(Blocks.SPAWNER)));
        event.setDroppedExperience(0);
    }
}
