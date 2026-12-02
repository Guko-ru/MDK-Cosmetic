package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorVoidPortalController;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class VoidIslands {
    private static final String MOD = "mdkcosmetic";
    private static final String ID = "void_island";
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(MOD, ID));
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, MOD);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, MOD);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MOD);
    private static final DeferredRegister<Item> ITEMS = com.mdk.cosmetic.platform.ContextualRegistrations.create(Registries.ITEM, MOD);

    static final DeferredHolder<StructureType<?>, StructureType<VoidIslandStructure>> STRUCTURE =
            STRUCTURES.register(ID, () -> () -> VoidIslandStructure.CODEC);
    static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register(ID + "_piece", () -> (StructurePieceType.ContextlessType) VoidIslandPiece::new);
    static final DeferredHolder<StructureType<?>,StructureType<ArenaStructure>> ARENA =
            STRUCTURES.register("void_arena",() -> () -> ArenaStructure.CODEC);
    static final DeferredHolder<StructurePieceType,StructurePieceType> ARENA_PIECE =
            PIECES.register("void_arena_piece",() -> (StructurePieceType.ContextlessType)ArenaPiece::new);
    public static final DeferredHolder<EntityType<?>,EntityType<ArenaResident>> ARENA_RESIDENT =
            ENTITIES.register("arena_resident",() -> EntityType.Builder.of(ArenaResident::new,MobCategory.CREATURE)
                    .sized(.6f,1.95f).clientTrackingRange(10).fireImmune().build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:arena_resident"))));
    public static final DeferredHolder<EntityType<?>,EntityType<ArenaMimic>> ARENA_MIMIC =
            ENTITIES.register("arena_mimic",() -> EntityType.Builder.of(ArenaMimic::new,MobCategory.CREATURE)
                    .sized(1.2f,1.4f).clientTrackingRange(10).updateInterval(1).fireImmune().build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:arena_mimic"))));
    public static final DeferredHolder<EntityType<?>,EntityType<ArenaGladiator>> ARENA_GLADIATOR =
            ENTITIES.register("arena_gladiator",() -> EntityType.Builder.of(ArenaGladiator::new,MobCategory.CREATURE)
                    .sized(.6f,1.95f).clientTrackingRange(8).fireImmune().build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:arena_gladiator"))));
    public static final DeferredHolder<EntityType<?>,EntityType<ArenaHerald>> ARENA_HERALD =
            ENTITIES.register("arena_herald",() -> EntityType.Builder.of(ArenaHerald::new,MobCategory.CREATURE)
                    .sized(.65f,1.95f).clientTrackingRange(10).fireImmune().build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:arena_herald"))));
    public static final DeferredHolder<EntityType<?>, EntityType<VoidTrader>> TRADER =
            ENTITIES.register("void_trader", () -> EntityType.Builder.of(VoidTrader::new, MobCategory.CREATURE)
                    .sized(.65f, 1.92f).clientTrackingRange(9).fireImmune().build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(MOD + ":void_trader"))));
    public static final DeferredHolder<EntityType<?>, EntityType<MindShard>> SHARD =
            ENTITIES.register("mind_shard", () -> EntityType.Builder.<MindShard>of(MindShard::new, MobCategory.MISC)
                .sized(.24f,.24f).clientTrackingRange(8).updateInterval(1).build(net.minecraft.resources.ResourceKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(MOD + ":mind_shard"))));
    public static final DeferredHolder<Item, SpawnEggItem> TRADER_EGG =
            ITEMS.register("void_trader_spawn_egg", () -> new SpawnEggItem(TRADER.get(), new Item.Properties()));

    private VoidIslands() {}

    public static void register(IEventBus bus) {
        ActorSounds.register(bus);
        bus.addListener(TraderContract::register);
        bus.addListener(ArenaMatches::register);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(ARENA_RESIDENT.get(),ArenaResident.attributes().build());
            event.put(ARENA_GLADIATOR.get(),ArenaGladiator.attributes().build());
            event.put(ARENA_HERALD.get(),ArenaHerald.attributes().build());
            event.put(ARENA_MIMIC.get(),ArenaMimic.attributes().build());
        });
        STRUCTURES.register(bus);
        PIECES.register(bus);
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(TRADER.get(), VoidTrader.attributes().build()));
    }

    public static net.minecraft.world.level.levelgen.structure.StructurePiece preview(BlockPos center, long seed) {
        return new VoidIslandPiece(center, seed);
    }

    static void visit(ServerLevel level, ServerPlayer player) {
        if (player.tickCount % 20 != 0 || !player.onGround() && player.getDeltaMovement().y < -1.25) return;
        BlockPos center = center(level, player.blockPosition());
        if (center == null || !level.hasChunkAt(center)) return;
        var visits = level.getDataStorage().computeIfAbsent(Visits.FACTORY);
        if (!visits.generated.add(center.asLong())) return;
        var trader = TRADER.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (trader == null) {
            visits.generated.remove(center.asLong());
            return;
        }
        var anchor = center;
        var feet = anchor.above();
        if (!level.getBlockState(anchor).blocksMotion() || !level.getBlockState(feet).isAir()) {
            // A player can rebuild the dais before the first visit. Use a nearby open pad.
            for (var alternative : java.util.List.of(center.north(3), center.south(3), center.east(3), center.west(3))) {
                if (level.getBlockState(alternative).blocksMotion() && level.getBlockState(alternative.above()).isAir()) {
                    anchor = alternative;
                    feet = anchor.above();
                    break;
                }
            }
        }
        trader.establishIsland(anchor, center);
        trader.snapTo(feet.getX() + .5, feet.getY() + .35, feet.getZ() + .5, level.random.nextFloat() * 360, 0);
        if (level.noCollision(trader) && level.addFreshEntity(trader)) visits.setDirty();
        else visits.generated.remove(center.asLong());
    }

    public static BlockPos center(ServerLevel level, BlockPos pos) {
        if (!level.dimension().equals(CollectorVoidPortalController.VOID)) return null;
        var source = level.getChunkSource();
        var chunk = source.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (!(entry.getKey() instanceof VoidIslandStructure)) continue;
            for (long reference : entry.getValue()) {
                var at = new ChunkPos(reference);
                var holder = source.chunkMap.getVisibleChunkIfPresent(reference);
                var ready = holder == null ? source.getChunkNow(at.x, at.z) : holder.getChunkIfPresent(ChunkStatus.STRUCTURE_STARTS);
                var start = ready == null ? null : ready.getStartForStructure(entry.getKey());
                if (start == null || !start.isValid() || !start.getBoundingBox().isInside(pos)) continue;
                for (var piece : start.getPieces()) if (piece instanceof VoidIslandPiece island) return island.center();
            }
        }
        return null;
    }

    private static final class Visits extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
        private static final net.minecraft.world.level.saveddata.SavedDataType<Visits> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_void_island_traders", Visits::new, Visits::read);
        private final Set<Long> generated = new HashSet<>();

        private static Visits read(CompoundTag tag, HolderLookup.Provider provider) {
            var visits = new Visits();
            for (long key : tag.getLongArray("Islands").orElse(new long[0])) visits.generated.add(key);
            return visits;
        }

        public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLongArray("Islands", generated.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }
}
