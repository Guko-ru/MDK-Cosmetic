package com.mdk.cosmetic.endcity;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.progression.EncounterActors;
import java.util.LinkedHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.mdk.cosmetic.progression.ActorSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;
import org.jetbrains.annotations.Nullable;

public final class EndCityRegistry {
    public static final String ID = "archon_city";
    public static final int RADIUS = ArchonCityPlan.RADIUS;
    public static final ResourceKey<Structure> STRUCTURE_KEY = ResourceKey.create(Registries.STRUCTURE, id(ID));
    private static final RegistryBatch<StructureType<?>> STRUCTURES = RegistryBatch.create(Registries.STRUCTURE_TYPE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<StructurePieceType> PIECES = RegistryBatch.create(Registries.STRUCTURE_PIECE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<EntityType<?>> ENTITIES = RegistryBatch.create(Registries.ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<Item> ITEMS = RegistryBatch.create(Registries.ITEM, MDKCosmetic.MOD_ID);

    static final RegistryEntry<StructureType<?>,StructureType<ArchonCityStructure>> STRUCTURE =
            STRUCTURES.register(ID, () -> () -> ArchonCityStructure.CODEC);
    static final RegistryEntry<StructurePieceType,StructurePieceType> PIECE =
            PIECES.register(ID, () -> (StructurePieceType.ContextlessType) ArchonCityPiece::new);
    public static final RegistryEntry<EntityType<?>,EntityType<ArchonCitizen>> CITIZEN =
            ENTITIES.register("archon_citizen", () -> EntityType.Builder.of(ArchonCitizen::new, MobCategory.CREATURE)
                    .sized(.62f,1.89f).clientTrackingRange(9).build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));
    public static final RegistryEntry<Item,SpawnEggItem> CITIZEN_EGG =
            ITEMS.register("archon_citizen_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(CITIZEN.get())));

    private EndCityRegistry() {}

    public static void register(BusGroup bus) {
        STRUCTURES.register(bus);
        PIECES.register(bus);
        ENTITIES.register(bus);
        ITEMS.register(bus);
        net.minecraftforge.event.entity.EntityAttributeCreationEvent.getBus(bus).addListener((EntityAttributeCreationEvent event) -> event.put(CITIZEN.get(),ArchonCitizen.attributes().build()));
        net.minecraftforge.event.TickEvent.LevelTickEvent.Post.BUS.addListener(EndCityRegistry::tick);
        ArchonDialogue.register(bus);
        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener(EndCityRegistry::death);
        net.minecraftforge.event.entity.living.LivingHurtEvent.BUS.addListener(EndCityRegistry::onDamage);
        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.EntityJoinLevelEvent>)EndCityRegistry::onJoin);
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,path); }

    @Nullable public static BlockPos center(ServerLevel level, BlockPos position) {
        if (level.dimension() != Level.END || !level.hasChunkAt(position)) return null;
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(STRUCTURE_KEY.location());
        if (structure != null) {
            var start = level.structureManager().getStructureAt(position,structure);
            if (start.isValid()) {
                for (var piece : start.getPieces()) {
                    if (piece instanceof ArchonCityPiece city && ArchonCityPiece.box(city.center()).isInside(position)) return city.center();
                }
            }
        }
        return EndCityData.get(level).manualAt(position);
    }

    public static ArchonCityPiece pieceForAdmin(BlockPos center) { return new ArchonCityPiece(center); }
    public static void registerAdminCity(ServerLevel level, BlockPos center) { EndCityData.get(level).registerManual(center); }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.level() instanceof ServerLevel level) || level.dimension() != Level.END || level.players().isEmpty()) return;
        if (level.getGameTime() % 20 != 0) return;
        var nearby = new LinkedHashSet<BlockPos>();
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            var center = center(level,player.blockPosition());
            if (center != null) {
                nearby.add(center);
                if (level.getGameTime() % 20 == 0) award(player,"archon_city");
            }
        }
        for (var center : nearby) update(level,center);
    }

    static void update(ServerLevel level, BlockPos center) {
        var data = EndCityData.get(level);
        var city = data.city(center);
        if (city.evacuated) return;
        if (city.boss == null && level.getGameTime()>=city.summonsAt && level.isPositionEntityTicking(center)) {
            var boss=EncounterActors.spawnArchon(level,center,null);
            if (boss != null) {
                city.boss=boss.getUUID(); data.setDirty();
            } else city.summonsAt=level.getGameTime()+100;
        }
        appease(level,center);
        for (int index=0; index<ArchonCityPlan.POSTS.size(); index++) {
            if (city.settled(index)) continue;
            var home = center.offset(ArchonCityPlan.POSTS.get(index).home());
            if (!level.hasChunkAt(home) || !level.getBlockState(home.below()).isFaceSturdy(level,home.below(),net.minecraft.core.Direction.UP)
                    || level.players().stream().noneMatch(p -> !p.isSpectator() && p.distanceToSqr(home.getX()+.5,home.getY(),home.getZ()+.5) <= 64*64)) continue;
            var citizen = CITIZEN.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            if (citizen == null) continue;
            citizen.snapTo(home.getX()+.5,home.getY(),home.getZ()+.5,180,0);
            if (!level.noCollision(citizen)) continue;
            citizen.assign(center,index);
            if (level.addFreshEntity(citizen)) {
                city.settledPosts |= 1L << index;
                data.setDirty();
            }
        }
    }

    private static void onDamage(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player.isSpectator()
                || !(event.getEntity().level() instanceof ServerLevel level)) return;
        BlockPos center;
        if(event.getEntity() instanceof ArchonCitizen citizen) center=citizen.city();
        else if(event.getEntity() instanceof com.mdk.cosmetic.progression.EncounterBoss boss && isRuler(boss,level)) center=boss.encounterHome();
        else return;
        if(center==null) return;
        var data=EndCityData.get(level);
        var city=data.city(center);
        if(city.evacuated) return;
        if (city.attackers.add(player.getUUID())) {
            var visitor=city.visitor(player.getUUID());
            visitor.putInt("Rep",Math.max(0,visitor.getIntOr("Rep", 0)-12));
            data.setDirty();
        }
        for(var defender:level.getEntitiesOfClass(ArchonCitizen.class,AABB.of(ArchonCityPiece.box(center)))) {
            if(center.equals(defender.city())) defender.defend(player);
        }
        if(city.boss!=null && level.getEntity(city.boss) instanceof com.mdk.cosmetic.progression.EncounterBoss boss) { ArchonDialogue.interrupt(boss); boss.setTarget(player); }
    }

    public static boolean isRuler(com.mdk.cosmetic.progression.EncounterBoss boss,ServerLevel level) {
        if (!boss.isArchon() || boss.encounterHome()==null) return false;
        var city=EndCityData.get(level).existing(boss.encounterHome());
        return city!=null && boss.getUUID().equals(city.boss);
    }
    public static boolean peaceful(com.mdk.cosmetic.progression.EncounterBoss boss,ServerLevel level) {
        return isRuler(boss,level) && EndCityData.get(level).city(boss.encounterHome()).attackers.isEmpty();
    }
    static void appease(ServerLevel level,BlockPos center) {
        var city=EndCityData.get(level).city(center);
        if (city.attackers.removeIf(id->{
            var enemy=level.getPlayerByUUID(id);
            return enemy==null || !enemy.isAlive() || enemy.isSpectator() || !ArchonCityPiece.box(center).isInside(enemy.blockPosition());
        })) EndCityData.get(level).setDirty();
    }
    private static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if(event.getEntity() instanceof com.mdk.cosmetic.progression.EncounterBoss boss
                && boss.level() instanceof ServerLevel level && isRuler(boss,level)) {
            var data=EndCityData.get(level);
            var city=data.city(boss.encounterHome());
            if(city.evacuated) return;
            city.evacuated=true; data.setDirty();
            boss.getPersistentData().putBoolean("CityRuneVictory",true);
        }
    }
    private static boolean onJoin(EntityJoinLevelEvent event) {
        boolean canceled = false;
        listener: {
            if (!(event.getLevel() instanceof ServerLevel level)) break listener;
            if (event.getEntity() instanceof ArchonCitizen citizen && citizen.city() != null
                    && EndCityData.get(level).evacuated(citizen.city())) canceled = true;
            if (event.getEntity() instanceof com.mdk.cosmetic.progression.EncounterBoss boss
                    && boss.isArchon() && boss.encounterHome()!=null) {
                var data=EndCityData.get(level);
                var city=data.existing(boss.encounterHome());
                if(city!=null && boss.getUUID().equals(city.legacyBoss)) {
                    if(city.boss==null&&!city.evacuated) city.boss=boss.getUUID();
                    else canceled = true;
                    city.legacyBoss=null;
                    data.setDirty();
                }
            }
        
        }
        return canceled;
    }

    static void award(ServerPlayer player, String path) {
        var advancement = com.mdk.cosmetic.platform.ServerAccess.get(player).getAdvancements().get(id("progression/"+path));
        if (advancement != null && !player.getAdvancements().getOrStartProgress(advancement).isDone())
            player.getAdvancements().award(advancement,"done");
    }
}
