package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.EncounterAttack;
import com.mdk.cosmetic.progression.EncounterBoss;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** The remote subject sees the actual action chosen from the host's native admin directory. */
final class ExpeditionAdminLanTest {
    private static final String GUEST = "ExpeditionPeer";
    private static final String PHASE = "ash_colossus/phase/2";
    private static final String MOVE = "ash_colossus/attack/cinder_claw";
    private static final String ARCHON_PHASE = "rift_archon/phase/3";
    private static final String ARCHON_MOVE = "rift_archon/attack/fallen_crown";
    private static final BlockPos LOCAL = new BlockPos(3,105,0), REMOTE = new BlockPos(99,105,0);
    private static final BlockPos ARCHON = REMOTE.south(7);
    private static final String LABYRINTH = "mdkcosmetic:nether_labyrinth";

    private ExpeditionAdminLanTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_EXPEDITION_ADMIN_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_EXPEDITION_ADMIN_LAN", "shipLanClient", "expedition-admin-lan", GUEST,
                server -> server.runOnServer(mc -> {
                    var operator = mc.getPlayerList().getPlayers().getFirst();
                    mc.getPlayerList().op(operator.getGameProfile());
                    stage(operator, LOCAL.west(5));
                    for (var position : List.of(LOCAL, REMOTE, ARCHON))
                        for (int x=-6; x<=6; x++) for (int z=-6; z<=6; z++)
                            IndustryClientTest.set(mc.overworld(), position.offset(x,-1,z), Blocks.STONE);
                    place(mc.overworld(), EncounterActors.ASH_COLOSSUS.get(), LOCAL);
                    place(mc.overworld(), EncounterActors.ASH_COLOSSUS.get(), REMOTE);
                    place(mc.overworld(), EncounterActors.RIFT_ARCHON.get(), ARCHON);
                }), ExpeditionAdminLanTest::host, ExpeditionAdminLanTest::guest,
                () -> context.worldBuilder().createFlat(835179L, true));
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        context.waitFor(mc -> mc.getConnection() != null && mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            stage(guest, REMOTE.west(5));
            guest.setExperienceLevels(13);
            open(guest);
        });
        fixture.signal("deny-test");
        fixture.await(context, "non-operator issued UI and command requests", mc -> fixture.has("deny-sent"));
        server.runOnServer(mc -> {
            check(boss(mc, REMOTE, false).phase() == 1 && boss(mc, ARCHON, true).phase() == 1,
                    "The administrator controls do not accept non-operator requests");
        });
        context.runOnClient(mc -> {
            mc.options.languageCode = "ru_ru";
            mc.getLanguageManager().setSelected("ru_ru");
            mc.reloadResourcePacks();
            mc.getToasts().clear();
        });
        fixture.await(context, "Russian textures and language finished loading", mc -> mc.getOverlay() == null
                && Component.translatable("screen.mdkcosmetic.admin.catalog.group.encounter").getString().equals("Боссы экспедиций"));
        server.runOnServer(mc -> open(mc.getPlayerList().getPlayerByName(fixture.read("host"))));
        context.waitForScreen(CollectorEquipmentScreen.class);
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 424, 299);
            AdminClientChecks.click(mc, 223, 34);
        });
        fixture.await(context, "server delivered all 44 diagnostic rows",
                mc -> ((int[])field(panel(mc), "counts"))[CollectorAdminCatalog.Group.ENCOUNTER.ordinal()] == 44);
        var uuid = context.computeOnClient(mc -> mc.getConnection().getPlayerInfo(GUEST).getProfile().getId().toString());
        context.runOnClient(mc -> {
            ((EditBox)field(overlay(mc), "target")).setValue(uuid);
            AdminClientChecks.click(mc, 67, 274);
            check(field(panel(mc), "group") == CollectorAdminCatalog.Group.ENCOUNTER, "The last dashboard group can be activated");
            select(mc, PHASE);
        });
        fixture.await(context, "selected remote boss phase readback appears", mc -> reading(mc).contains("Фаза 1")
                && reading(mc).contains("99, 105, 0") && reading(mc).contains("minecraft:overworld"));
        context.runOnClient(mc -> AdminClientChecks.click(mc, 417, 273));
        fixture.await(context, "Russian readback shows the start of phase two", mc -> reading(mc).contains("Фаза 2")
                && reading(mc).contains("140/280") && reading(mc).contains("Переход фазы"));
        fixture.signal("phase-visible");
        fixture.await(context, "phase two reached the peer client", mc -> fixture.has("phase-seen"));
        server.runOnServer(mc -> check(boss(mc, LOCAL, false).phase() == 1 && boss(mc, REMOTE, false).phase() == 2
                && boss(mc, REMOTE, false).getHealth() == 140f, "The entry changes the boss near the selected UUID only"));
        context.getInput().resizeWindow(1440, 900);
        context.runOnClient(mc -> { mc.options.guiScale().set(2); mc.resizeDisplay(); mc.getToasts().clear(); });
        context.waitTicks(4);
        context.takeScreenshot("admin-expedition-phase-1440");
        context.getInput().resizeWindow(854, 480);
        context.runOnClient(mc -> { mc.options.guiScale().set(3); mc.resizeDisplay(); });
        context.waitTicks(4);
        context.runOnClient(mc -> select(mc, MOVE));
        fixture.await(context, "compact screen can select and read a Russian attack row", mc -> reading(mc).contains("Фаза 2"));
        context.runOnClient(mc -> AdminClientChecks.click(mc, 417, 273));
        fixture.await(context, "localized live readback names the requested attack", mc -> reading(mc).contains("Угольный коготь"));
        fixture.await(context, "peer received the active attack synced entity state", mc -> fixture.has("move-seen"));
        context.takeScreenshot("admin-expedition-attack-854");
        context.runOnClient(mc -> mc.getConnection().sendCommand("mdkadmin inspect " + uuid + " property experience"));
        fixture.await(context, "read-only property command reports the peer's level", mc -> chat(mc).stream()
                .anyMatch(message -> message.contains(GUEST) && message.contains("experience") && message.contains("13")));
        command(context, uuid, ARCHON_PHASE);
        fixture.await(context, "the other boss entered phase three at the peer client", mc -> fixture.has("archon-phase-seen"));
        command(context, uuid, ARCHON_MOVE);
        fixture.await(context, "the other boss launched the exact separate attack", mc -> fixture.has("archon-move-seen"));
        server.runOnServer(mc -> check(count(mc.overworld()) == 3, "The entire diagnostic sequence creates no new mob"));
        context.runOnClient(mc -> {
            ((EditBox)field(overlay(mc), "target")).setValue(mc.player.getUUID().toString());
            select(mc, ARCHON_PHASE);
        });
        fixture.await(context, "the same operation reports no Archon near the operator", mc -> reading(mc).contains("радиусе 32"));
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 48, 132 + CollectorAdminCatalog.Group.WORLD.ordinal()*13);
            select(mc, LABYRINTH);
            var previous = mc.keyboardHandler.getClipboard();
            try {
                AdminClientChecks.click(mc, 357, 273);
                check(mc.keyboardHandler.getClipboard().equals(ExpeditionAdmin.locateCommand(LABYRINTH)), "Copy uses the vanilla dimensional command");
                mc.keyboardHandler.setClipboard("expedition-locate-sentinel");
                AdminClientChecks.click(mc, 417, 273);
                check(mc.keyboardHandler.getClipboard().equals("expedition-locate-sentinel"), "Running locate leaves the clipboard alone");
            } finally {
                mc.keyboardHandler.setClipboard(previous);
            }
        });
        fixture.await(context, "real Nether locate returns matching coordinates to panel and chat", mc -> {
            String result = reading(mc);
            int start = result.indexOf('['), end = result.indexOf(']');
            if (start < 0 || end <= start || !result.contains("minecraft:the_nether")) return false;
            String coordinates = result.substring(start, end+1);
            return chat(mc).stream().anyMatch(message -> message.contains(coordinates));
        });
        context.takeScreenshot("admin-expedition-locate-854");
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_EXPEDITION_ADMIN_LAN_OK 44 rows, permission denial, selected remote Colossus phase and attack, Archon command action, property read, no mob creation, vanilla Nether locate, 1440×900 + 854×480");
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "non-operator obtained a native equipment screen",
                mc -> fixture.has("deny-test") && mc.screen instanceof CollectorEquipmentScreen);
        context.runOnClient(mc -> {
            var screen = (CollectorEquipmentScreen) mc.screen;
            check(!screen.getMenu().isAdmin(), "A non-operator Creative player cannot open expedition diagnostics");
            PacketDistributor.sendToServer(new CollectorAdmin.Grant(screen.getMenu().containerId, GUEST,
                    CollectorAdminCatalog.Group.ENCOUNTER, PHASE, 1));
            mc.getConnection().sendCommand("mdkadmin encounter " + GUEST + " \"" + ARCHON_PHASE + "\"");
        });
        context.waitTicks(6);
        fixture.signal("deny-sent");
        fixture.await(context, "phase of the Colossus by the guest", mc -> fixture.has("phase-visible") && clientState(mc, false, 2, null));
        fixture.signal("phase-seen");
        fixture.await(context, "Colossus active attack by the guest", mc -> clientState(mc, false, 2, EncounterAttack.CINDER_CLAW));
        fixture.signal("move-seen");
        fixture.await(context, "Archon phase three by the guest", mc -> clientState(mc, true, 3, null));
        fixture.signal("archon-phase-seen");
        fixture.await(context, "Archon active attack by the guest", mc -> clientState(mc, true, 3, EncounterAttack.FALLEN_CROWN));
        fixture.signal("archon-move-seen");
        fixture.await(context, "operator finished expedition diagnostics", mc -> fixture.has("finished"));
    }

    private static void command(LegacyClientContext context, String uuid, String operation) {
        context.runOnClient(mc -> mc.getConnection().sendCommand("mdkadmin encounter " + uuid + " \"" + operation + "\""));
    }

    private static void stage(ServerPlayer player, BlockPos position) {
        player.setGameMode(GameType.CREATIVE);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(position.getX()+.5,position.getY(),position.getZ()+.5,0,0);
        player.connection.resetPosition();
        player.resetFallDistance();
    }

    private static void place(ServerLevel level, EntityType<EncounterBoss> type, BlockPos position) {
        var boss = type.create(level);
        check(boss != null, "The registered expedition boss exists");
        boss.moveTo(position.getX()+.5,position.getY(),position.getZ()+.5,0,0);
        boss.configure(position);
        check(level.addFreshEntity(boss), "The isolated fixture added the existing encounter");
    }

    private static int count(ServerLevel level) {
        return level.getEntitiesOfClass(EncounterBoss.class,
                new AABB(Vec3.atBottomCenterOf(LOCAL), Vec3.atBottomCenterOf(ARCHON)).inflate(18)).size();
    }

    private static EncounterBoss boss(MinecraftServer server, BlockPos anchor, boolean archon) {
        return server.overworld().getEntitiesOfClass(EncounterBoss.class, new AABB(anchor).inflate(5), boss -> boss.isArchon() == archon)
                .stream().findFirst().orElseThrow();
    }

    private static boolean clientState(Minecraft mc, boolean archon, int phase, EncounterAttack attack) {
        return mc.level != null && mc.level.getEntitiesOfClass(EncounterBoss.class, new AABB(archon ? ARCHON : REMOTE).inflate(18),
                boss -> boss.isArchon() == archon && boss.phase() == phase && (attack == null || boss.actionId() == attack.id())).size() == 1;
    }

    private static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new CollectorEquipmentMenu(id, inventory), Component.empty()));
    }

    private static void select(Minecraft mc, String id) {
        ((EditBox)field(panel(mc), "search")).setValue(id);
        var visible = (List<?>)field(panel(mc), "visible");
        check(!visible.isEmpty() && ((CollectorAdminCatalog.Entry)field(visible.getFirst(), "entry")).id().equals(id),
                "The first exact search result must be " + id);
        AdminClientChecks.click(mc, 202, 122);
    }

    private static String reading(Minecraft mc) {
        return field(panel(mc), "currentValue") instanceof Component value ? value.getString() : "";
    }

    private static List<String> chat(Minecraft mc) {
        return ((List<?>)field(mc.gui.getChat(), "allMessages")).stream()
                .map(message -> ((GuiMessage) message).content().getString()).toList();
    }

    private static Object overlay(Minecraft mc) { return field(mc.screen,"admin"); }
    private static Object panel(Minecraft mc) { return field(overlay(mc),"catalogue"); }

    private static Object field(Object instance, String field) {
        try {
            var member = instance.getClass().getDeclaredField(field);
            member.setAccessible(true);
            return member.get(instance);
        } catch (ReflectiveOperationException error) { throw new AssertionError(field, error); }
    }
}
