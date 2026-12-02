package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EncounterActors {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = com.mdk.cosmetic.platform.ContextualRegistrations.create(Registries.ITEM, MDKCosmetic.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<EncounterBoss>> ASH_COLOSSUS =
            ENTITIES.register("ash_colossus", () -> EntityType.Builder.of(EncounterBoss::new, MobCategory.MONSTER)
                    .sized(2.4f, 4.55f).fireImmune().clientTrackingRange(12).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:ash_colossus"))));
    public static final DeferredHolder<EntityType<?>, EntityType<EncounterBoss>> RIFT_ARCHON =
            ENTITIES.register("rift_archon", () -> EntityType.Builder.of(EncounterBoss::new, MobCategory.MONSTER)
                    .sized(1.75f, 4f).clientTrackingRange(12).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:rift_archon"))));
    public static final DeferredHolder<EntityType<?>, EntityType<AshSoldier>> ASH_PATROL =
            ENTITIES.register("ash_patrol", () -> EntityType.Builder.of(AshSoldier::new, MobCategory.MONSTER)
                    .sized(.64f, 1.9f).fireImmune().clientTrackingRange(10).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:ash_patrol"))));
    public static final DeferredHolder<EntityType<?>, EntityType<AshSoldier>> ASH_SENTRY =
            ENTITIES.register("ash_sentry", () -> EntityType.Builder.of(AshSoldier::new, MobCategory.MONSTER)
                    .sized(.64f, 1.9f).fireImmune().clientTrackingRange(8).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:ash_sentry"))));

    public static final DeferredHolder<Item, SpawnEggItem> ASH_COLOSSUS_EGG = egg("ash_colossus", ASH_COLOSSUS, 0x302A36, 0xFC743B);
    public static final DeferredHolder<Item, SpawnEggItem> RIFT_ARCHON_EGG = egg("rift_archon", RIFT_ARCHON, 0x44395D, 0xE8D17A);
    public static final DeferredHolder<Item, SpawnEggItem> ASH_PATROL_EGG = egg("ash_patrol", ASH_PATROL, 0x2F3846, 0xB54E88);
    public static final DeferredHolder<Item, SpawnEggItem> ASH_SENTRY_EGG = egg("ash_sentry", ASH_SENTRY, 0x392D47, 0xD28266);

    private EncounterActors() {}

    private static DeferredHolder<Item, SpawnEggItem> egg(String id, DeferredHolder<EntityType<?>, ? extends EntityType<? extends Mob>> actor,
                                                         int shell, int pattern) {
        return ITEMS.register(id + "_spawn_egg", () -> new SpawnEggItem(actor.get(), shell, pattern, new Item.Properties()));
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(ASH_COLOSSUS.get(), EncounterBoss.attributes(false).build());
            event.put(RIFT_ARCHON.get(), EncounterBoss.attributes(true).build());
            event.put(ASH_PATROL.get(), AshSoldier.attributes(true).build());
            event.put(ASH_SENTRY.get(), AshSoldier.attributes(false).build());
        });
    }

    public static void addCreativeItems(CreativeModeTab.Output output) {
        output.accept(ASH_COLOSSUS_EGG.get());
        output.accept(RIFT_ARCHON_EGG.get());
        output.accept(ASH_PATROL_EGG.get());
        output.accept(ASH_SENTRY_EGG.get());
    }

    public static EncounterBoss spawnArchon(ServerLevel level, BlockPos floor, ServerPlayer target) {
        var boss = RIFT_ARCHON.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (boss == null) return null;
        boss.configure(floor);
        boss.moveTo(floor.getX() + .5, floor.getY(), floor.getZ() + .5, 0, 0);
        if (target != null) boss.setTarget(target);
        return level.addFreshEntity(boss) ? boss : null;
    }
}

