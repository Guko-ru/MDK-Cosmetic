package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.NetherLabyrinthStructure;
import com.mdk.cosmetic.progression.NetherLabyrinthWorldgen;
import com.mdk.cosmetic.progression.ProgressionMist.Sight;
import com.mdk.cosmetic.progression.ProgressionMistPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid = "mdkcosmetic_validation")
public final class AshCitadelEcologyValidation {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-ash-ecology-test");
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static Scenario run;

    private AshCitadelEcologyValidation() {}

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        if (!Boolean.getBoolean("mdkcosmetic.ashEcologyValidation")) return;
        try {
            run = new Scenario(event.getServer().getLevel(Level.NETHER));
        } catch (Throwable error) {
            LOG.error("MDK_ASH_ECOLOGY_FAILED during setup", error);
            event.getServer().halt(false);
        }
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (run == null || run.level.getServer() != event.getServer()) return;
        try {
            if (run.tick()) {
                run = null;
                event.getServer().halt(false);
            }
        } catch (Throwable error) {
            LOG.error("MDK_ASH_ECOLOGY_FAILED after {} ticks", run.level.getGameTime() - run.started, error);
            run = null;
            event.getServer().halt(false);
        }
    }

    @SubscribeEvent
    public static void keepEncounterInView(EntityJoinLevelEvent event) {
        if (run == null || event.getLevel() != run.level || !(event.getEntity() instanceof Mob mob)) return;
        var type = mob.getType();
        if (type == EncounterActors.ASH_COLOSSUS.get() || type == EncounterActors.ASH_PATROL.get()
                || type == EncounterActors.ASH_SENTRY.get()) {
            mob.setNoAi(true);
        }
    }

    private static final class Scenario {
        private final ServerLevel level;
        private final BlockPos center;
        private final BlockPos supplyChest;
        private final BlockPos breakTarget;
        private final ServerPlayer first, second;
        private final List<Sight> firstSight = new ArrayList<>();
        private final List<Sight> secondSight = new ArrayList<>();
        private final long started;
        private UUID firstBoss;

        Scenario(ServerLevel level) throws ReflectiveOperationException {
            this.level = level;
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
            var holder = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(NetherLabyrinthWorldgen.STRUCTURE_KEY);
            var location = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder),
                    new BlockPos(0, NetherLabyrinthStructure.FLOOR_Y, 0), 24, false);
            check(location != null, "No natural Citadel found");
            var hint = location.getFirst().atY(NetherLabyrinthStructure.FLOOR_Y);
            level.getChunkAt(hint);
            center = NetherLabyrinthWorldgen.center(level, hint);
            check(center != null, "Natural structure reference missing");
            supplyChest = NetherLabyrinthWorldgenValidation.supplyPositions(level, center).stream()
                    .min(Comparator.comparingDouble(center::distSqr)).orElseThrow();
            force(center, 2);
            force(supplyChest, 1);
            check(level.getBlockState(supplyChest).is(Blocks.CHEST), "Natural supply chest missing");
            breakTarget = supplyChest.east().below();
            first = visitor("AshVisitor", center.east(8), 0, firstSight);
            second = visitor("AshPartner", center.west(8), 1, secondSight);
            first.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 3));
            started = level.getGameTime();
            LOG.info("MDK_ASH_ECOLOGY_START natural={} chest={} baseline={}", center, supplyChest, started);
        }

        private void force(BlockPos pos, int radius) {
            var chunk = new ChunkPos(pos);
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++)
                level.setChunkForced(chunk.x + x, chunk.z + z, true);
        }

        private ServerPlayer visitor(String name, BlockPos start, int armor, List<Sight> packets) throws ReflectiveOperationException {
            var player = CombatPlayerFactory.create(level, UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name,
                    packet -> {
                        if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ProgressionMistPayload mist) {
                            check(mist.dimension().equals(Level.NETHER.location()), "Sight payload has wrong dimension");
                            packets.add(mist.sight());
                        }
                    });
            player.setGameMode(GameType.SURVIVAL);
            var protection = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            protection.setAccessible(true);
            protection.setInt(player, 0);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(120);
            player.setHealth(120);
            player.setAbsorptionAmount(0);
            place(player, start);
            suit(player, armor);
            return player;
        }

        boolean tick() {
            int t = Math.toIntExact(level.getGameTime() - started);
            if (t == 215) suit(first, 2);
            if (t == 230) suit(second, 2);
            if (t == 510) {
                place(first, center.offset(151, 0, 0));
                place(second, center.offset(-151, 0, 0));
            }
            clock(first, t);
            clock(second, t);
            switch (t) {
                case 5 -> {
                    check(firstSight.equals(List.of(Sight.RED)) && secondSight.equals(List.of(Sight.RED)),
                            "Entering visitors each receive red fog");
                }
                case 20 -> {
                    var bosses = count(EncounterActors.ASH_COLOSSUS.get(), center, 22);
                    check(bosses.size() == 1, "Two survival arrivals should share one Colossus");
                    firstBoss = bosses.getFirst().getUUID();
                    check(count(EncounterActors.ASH_PATROL.get(), center, 70).size() == 1, "First visit spawns one air patrol");
                }
                case 45 -> {
                    openNaturalChest();
                    expectSentries(1);
                }
                case 60 -> {
                    breakNearby();
                    expectSentries(1);
                }
                case 100 -> health(first, 120, "No early fog damage before 100 ticks of exposure");
                case 105 -> health(first, 110, "First fog hit deals exactly 10 HP through Resistance IV");
                case 130 -> { breakNearby(); expectSentries(2); }
                case 200 -> health(first, 110, "Second fog hit must honor the full interval");
                case 205 -> {
                    health(first, 100, "Exactly 100 ticks between fog hits");
                    health(second, 120, "Full T1 suit is red but prevents damage");
                    LOG.info("MDK_ASH_FOG_TIMING_OK hp=120,110,100 ticks=5,105,205 T1=red-and-unharmed");
                }
                case 215 -> check(firstSight.equals(List.of(Sight.RED, Sight.ASH)), "Hot equip of T2 changes the next sight packet");
                case 220 -> { breakNearby(); expectSentries(3); }
                case 230 -> check(secondSight.equals(List.of(Sight.RED, Sight.ASH)), "Peers have independent equipment and sight");
                case 305 -> { breakNearby(); expectSentries(4); }
                case 310 -> health(first, 100, "Full T2 stops subsequent fog damage");
                case 390 -> { breakNearby(); expectSentries(5); }
                case 475 -> { breakNearby(); expectSentries(5); }
                case 510 -> {
                    check(firstSight.equals(List.of(Sight.RED, Sight.ASH, Sight.CLEAR))
                                    && firstSight.equals(secondSight),
                            "Leaving each edge clears the server's fog payload");
                    var bosses = count(EncounterActors.ASH_COLOSSUS.get(), center, 22);
                    check(bosses.size() == 1 && bosses.getFirst().getUUID().equals(firstBoss), "Persistent shared boss UUID throughout encounter");
                    var patrols = count(EncounterActors.ASH_PATROL.get(), center, 70);
                    check(patrols.size() == 4 && patrols.stream().allMatch(unit -> unit.isNoGravity()
                            && CollectorArmorTiers.fullSet(unit, 2)), "Patrol cap and real T2 equipment");
                    check(count(EncounterActors.ASH_SENTRY.get(), supplyChest, 30).stream()
                            .allMatch(unit -> CollectorArmorTiers.fullSet(unit, 2)), "All five sentries wear full T2 after ticking");
                    LOG.info("MDK_ASH_ECOLOGY_OK one shared boss, four flying guards, five sentries, chest and block-break events, exact cooldown and independent fog packets");
                    return true;
                }
                default -> { }
            }
            return false;
        }

        private void openNaturalChest() {
            place(first, supplyChest.south());
            var hit = new BlockHitResult(Vec3.atCenterOf(supplyChest).add(0, 0, .5), Direction.SOUTH, supplyChest, false);
            first.gameMode.useItemOn(first, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
            check(first.containerMenu != first.inventoryMenu, "Real chest interaction opened a loot container");
            first.closeContainer();
        }

        private void breakNearby() {
            place(first, supplyChest.south());
            level.setBlockAndUpdate(breakTarget, Blocks.NETHER_BRICKS.defaultBlockState());
            check(first.gameMode.destroyBlock(breakTarget) && level.getBlockState(breakTarget).isAir(),
                    "Real server game mode must break the selected block");
            level.setBlockAndUpdate(breakTarget, Blocks.NETHER_BRICKS.defaultBlockState());
        }

        private void expectSentries(int expected) {
            var guards = count(EncounterActors.ASH_SENTRY.get(), supplyChest, 30);
            check(guards.size() == expected, "Sentry count " + guards.size() + " expected " + expected);
        }

        private List<Mob> count(EntityType<?> type, BlockPos pos, int size) {
            return level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(size), unit -> unit.getType() == type);
        }
    }

    private static void clock(ServerPlayer player, int ticks) {
        player.tickCount = ticks;
        NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
    }

    private static void place(ServerPlayer player, BlockPos feet) {
        player.setPos(Vec3.atBottomCenterOf(feet));
    }

    private static void suit(ServerPlayer player, int tier) {
        for (var slot : SLOTS) player.setItemSlot(slot,
                tier == 0 ? ItemStack.EMPTY : new ItemStack(CollectorArmorTiers.piece(tier, slot)));
    }

    private static void health(ServerPlayer player, float expected, String detail) {
        check(player.getHealth() == expected, detail + ", got " + player.getHealth());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
