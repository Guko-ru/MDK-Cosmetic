package com.mdk.cosmetic;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent;

public final class CollectorSpawnerRegistry {
    public static final String ID = "collector_spawner";
    private static final com.mdk.cosmetic.platform.RegistryBatch<TicketType> TICKETS =
            com.mdk.cosmetic.platform.RegistryBatch.create(net.minecraft.core.registries.Registries.TICKET_TYPE, MDKCosmetic.MOD_ID);
    static final com.mdk.cosmetic.platform.RegistryEntry<TicketType, TicketType> CHUNK_LOADER =
            TICKETS.register("collector_spawner", () -> new TicketType(TicketType.NO_TIMEOUT,
                    TicketType.FLAG_PERSIST | TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));
    private CollectorSpawnerRegistry() {}

    public static final com.mdk.cosmetic.platform.RegistryEntry<net.minecraft.world.level.block.Block, CollectorSpawnerBlock> BLOCK =
            CollectorAutomationRegistry.BLOCKS.register(ID, () -> new CollectorSpawnerBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.SPAWNER).noOcclusion().lightLevel(state -> 0)));
    public static final com.mdk.cosmetic.platform.RegistryEntry<Item, net.minecraft.world.item.BlockItem> ITEM =
            CollectorAutomationRegistry.ITEMS.register(ID, () -> new net.minecraft.world.item.BlockItem(BLOCK.get(),
                    new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)));
    public static final com.mdk.cosmetic.platform.RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorSpawnerBlockEntity>> ENTITY =
            CollectorAutomationRegistry.ENTITIES.register(ID, () -> new BlockEntityType<>(CollectorSpawnerBlockEntity::new, java.util.Set.of(BLOCK.get())));
    public static final com.mdk.cosmetic.platform.RegistryEntry<MenuType<?>, MenuType<CollectorSpawnerMenu>> MENU =
            CollectorAutomationRegistry.MENUS.register(ID, () -> new MenuType<>(CollectorSpawnerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static void register(BusGroup bus) {
        TICKETS.register(bus);
        com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent.BUS.addListener(CollectorSpawnerRegistry::vanillaSpawnerDrop);
        com.mdk.cosmetic.platform.ForgeEntityTicks.EntityTickEvent.Post.BUS.addListener(CollectorSpawnerBlockEntity::animateSpawn);
        net.minecraftforge.event.entity.living.MobSpawnEvent.AllowDespawn.BUS.addListener(CollectorSpawnerBlockEntity::despawn);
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
