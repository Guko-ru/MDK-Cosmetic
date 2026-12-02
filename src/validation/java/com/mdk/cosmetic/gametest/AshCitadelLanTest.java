package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.client.ProgressionMistClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.EncounterBoss;
import com.mdk.cosmetic.progression.NetherLabyrinthWorldgen;
import com.mdk.cosmetic.progression.ProgressionMist.Sight;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Runs natural Nether generation followed by two real TCP clients wearing different sets. */
final class AshCitadelLanTest {
    private static final long SEED = 123492111L;
    private static final BlockPos CENTER = new BlockPos(552, 91, 440);
    private static final String GUEST = "AshCitadelGuest";

    private AshCitadelLanTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_ASH_CITADEL_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_ASH_CITADEL_LAN", "industryClient", "ash-citadel-lan", GUEST,
                server -> server.runOnServer(mc -> {
                    var nether = mc.getLevel(Level.NETHER);
                    nether.getChunkAt(CENTER);
                    if (!CENTER.equals(NetherLabyrinthWorldgen.center(nether, CENTER)))
                        throw new AssertionError("Fixture must use a naturally generated citadel");
                }), AshCitadelLanTest::host, AshCitadelLanTest::guest,
                () -> context.worldBuilder().createFlat(SEED, true));
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture sync) {
        sync.await(context, "Citadel guest connected", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            var nether = mc.getLevel(Level.NETHER);
            var actors = mc.getPlayerList();
            stage(actors.getPlayerByName(sync.read("host")), nether, CENTER.offset(-2, 0, 6), 2);
            stage(actors.getPlayerByName(GUEST), nether, CENTER.offset(2, 0, 6), 1);
        });
        sync.await(context, "Actual T2 fog and the natural colossus are tracked", mc -> boss(mc) != null
                && mc.screen == null && ProgressionMistClient.sight() == Sight.ASH);
        sync.signal("colossus-" + context.computeOnClient(mc -> boss(mc).getUUID()));
        context.takeScreenshot("natural-citadel-t2-lan");
        sync.await(context, "T1 guest sees red fog and that same boss UUID", mc -> sync.has("guest-red"));
        server.runOnServer(mc -> armor(mc.getPlayerList().getPlayerByName(GUEST), 2));
        sync.await(context, "Guest's local fog clears independently when fully equipped", mc -> sync.has("guest-ash"));
        server.runOnServer(mc -> {
            var bosses = mc.getLevel(Level.NETHER).getEntitiesOfClass(EncounterBoss.class, new AABB(CENTER).inflate(35));
            if (bosses.size() != 1) throw new AssertionError("Two visitors must share one natural colossus");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ASH_CITADEL_LAN_OK native Nether generation, one shared colossus, real T1 red and T2 ash fog on two clients, live armor change");
    }

    private static void guest(LegacyClientContext context, LanClientFixture sync) {
        sync.await(context, "T1 guest receives personal red fog and the host's identical boss",
                mc -> mc.screen == null && ProgressionMistClient.sight() == Sight.RED && boss(mc) != null
                        && sync.has("colossus-" + boss(mc).getUUID()));
        context.takeScreenshot("natural-citadel-t1-lan");
        sync.signal("guest-red");
        sync.await(context, "New full T2 set changes only the guest's fog", mc -> ProgressionMistClient.sight() == Sight.ASH);
        sync.signal("guest-ash");
        sync.await(context, "Host confirms that the boss is shared", mc -> sync.has("finished"));
    }

    private static EncounterBoss boss(Minecraft mc) {
        if (mc.level == null || !mc.level.dimension().equals(Level.NETHER)) return null;
        var visible = mc.level.getEntitiesOfClass(EncounterBoss.class, new AABB(CENTER).inflate(35));
        return visible.isEmpty() ? null : visible.getFirst();
    }

    private static void stage(ServerPlayer player, ServerLevel nether, BlockPos position, int tier) {
        player.setGameMode(GameType.SURVIVAL);
        armor(player, tier);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180);
        player.setHealth(160);
        player.changeDimension(new DimensionTransition(nether, Vec3.atBottomCenterOf(position), Vec3.ZERO, 180, 0,
                DimensionTransition.DO_NOTHING));
    }

    private static void armor(ServerPlayer player, int tier) {
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
            player.setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(tier, slot)));
    }
}
