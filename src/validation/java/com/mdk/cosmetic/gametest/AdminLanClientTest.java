package com.mdk.cosmetic.gametest;

import com.google.gson.JsonParser;
import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorGameSettings;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.CollectorOffers;
import com.mdk.cosmetic.CollectorRoulette;
import com.mdk.cosmetic.CollectorSpawnerRegistry;
import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.client.CollectorStyleClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Real loopback clients verify distinct operator, survival and creative authorization paths. */
final class AdminLanClientTest {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");
    private static final String GUEST = "AdminGuest";
    private static final String NODE = "guardian/49";
    private static final String SHARD = "mdkcosmetic:power_essence";
    private static final String EFFECT = "notes";
    private static final String UPGRADE = "upgrade/speed";
    private static final String OFFER = "diamond";
    private static final ResourceLocation ADVANCEMENT = ResourceLocation.parse("mdkcosmetic:industry/first_ore");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("mdkcosmetic:collector_essence_pipe");
    private static final String SHARED_NOTICE = "screen.mdkcosmetic.admin.catalog.recipe_book_shared";
    private static final String APPLIED_NOTICE = "screen.mdkcosmetic.admin.feedback.applied_grant";
    private static final BlockPos OPERATOR_SITE = new BlockPos(40, 90, 48);
    private static final BlockPos GUEST_SITE = new BlockPos(43, 90, 46);
    private static final BlockPos TANK = OPERATOR_SITE.east(8);
    private static final BlockPos OBSTRUCTION = TANK.offset(1, 1, 0);
    private static final BlockPos INDUSTRY_SITE = new BlockPos(120, 106, 70);
    private static final BlockPos INDUSTRY = INDUSTRY_SITE.east(13);

    private AdminLanClientTest() {}

    private static boolean sharedRecipeBook() {
        return switch (System.getenv().getOrDefault("MDK_ADMIN_RECIPE_MODE", "individual")) {
            case "individual" -> false;
            case "shared" -> true;
            default -> throw new IllegalArgumentException("MDK_ADMIN_RECIPE_MODE must be individual or shared");
        };
    }

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_ADMIN_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_ADMIN_LAN", "shipLanClient", "admin-lan", GUEST,
                server -> server.runOnServer(mc -> {
                    var operator = mc.getPlayerList().getPlayers().getFirst();
                    mc.getPlayerList().op(operator.getGameProfile());
                    operator.setGameMode(GameType.SURVIVAL);
                    operator.getInventory().clearContent();
                }), AdminLanClientTest::host, AdminLanClientTest::guest);
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "guest joins the operator's real localhost game", 90,
                mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            var list = mc.getPlayerList();
            var guest = list.getPlayerByName(GUEST);
            check(guest != null && !list.isOp(guest.getGameProfile()), "Guest must be a non-operator on the server");
            guest.setGameMode(GameType.SURVIVAL);
            guest.getInventory().clearContent();
            open(guest);
        });
        fixture.signal("test-survival");
        fixture.await(context, "non-op survival guest sent forged packet and command", mc -> fixture.has("denied-survival"));
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            check(noUnauthorizedChange(guest), "The non-op survival guest gained no resources");
            check(CollectorGameSettings.shipMax(mc.overworld()) == 3500, "Survival non-op cannot save game settings");
            guest.setGameMode(GameType.CREATIVE);
        });
        fixture.signal("test-creative");
        fixture.await(context, "non-op creative guest sent forged packet and command", mc -> fixture.has("denied-creative"));
        server.runOnServer(mc -> {
            var list = mc.getPlayerList();
            var guest = list.getPlayerByName(GUEST);
            var operator = list.getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
            check(noUnauthorizedChange(guest), "The non-op creative guest did not gain resources");
            check(CollectorGameSettings.shipMax(mc.overworld()) == 3500, "Creative non-op cannot save game settings");
            check(CollectorAdmin.available(operator), "A survival operator has access in multiplayer");
            open(operator);
        });
        context.waitForScreen(CollectorEquipmentScreen.class);
        context.runOnClient(mc -> {
            mc.getTutorial().setStep(TutorialSteps.NONE);
            if (!"ru_ru".equals(mc.getLanguageManager().getSelected())) {
                mc.options.languageCode = "ru_ru";
                mc.getLanguageManager().setSelected("ru_ru");
                mc.reloadResourcePacks();
            }
            mc.getToasts().clear();
        });
        fixture.await(context, "Russian administrator controls are loaded", mc -> mc.getOverlay() == null
                && Component.translatable("screen.mdkcosmetic.admin.player_search").getString().equals("Поиск по нику или UUID"));
        fixture.await(context, "operator sees admin button", mc -> ((CollectorEquipmentScreen) mc.screen).getMenu().isAdmin());
        context.runOnClient(mc -> AdminClientChecks.click(mc, 424, 299));
        fixture.await(context, "authoritative catalogue and online players arrived", mc -> players(mc).size() == 2);
        context.runOnClient(mc -> {
            check(value(overlay(mc), "shelf").toString().equals("INDUSTRY")
                    && ((List<?>)value(value(overlay(mc), "shelf"), "builds")).getFirst() == CollectorAdmin.Build.INDUSTRY,
                    "Fully connected production is the first action on entry");
            AdminClientChecks.click(mc, 54, 94);
            check(value(overlay(mc), "shelf").toString().equals("MEMORY"), "Memory blueprints open together");
            AdminClientChecks.click(mc, 199, 94);
            check(value(overlay(mc), "shelf").toString().equals("DEVICES"), "Devices have their own shelf");
            AdminClientChecks.click(mc, 130, 94);
            AdminClientChecks.click(mc, 468, 251);
            check((Integer)value(overlay(mc), "grantOffset") == CollectorAdmin.Shortcut.values().length - 8,
                    "The right list reaches the last kit");
            mc.getToasts().clear();
        });
        context.waitTicks(2);
        context.takeScreenshot("admin-lan-quick-access");
        context.runOnClient(AdminLanClientTest::searchGuestByName);
        context.getInput().resizeWindow(854, 480);
        context.waitTicks(4);
        context.takeScreenshot("admin-lan-player-filter-854");
        context.runOnClient(AdminLanClientTest::copyGuestIdAndChoose);
        context.getInput().resizeWindow(1440, 900);
        context.waitTicks(4);
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 296, 34);
            var stored = ((EditBox)value(overlay(mc), "target")).getValue();
            var clipboard = mc.keyboardHandler.getClipboard();
            try {
                AdminClientChecks.click(mc, 196, 112);
                check(mc.keyboardHandler.getClipboard().equals("/mdkadmin player " + stored),
                        "The command page copies a command for the selected UUID");
            } finally {
                mc.keyboardHandler.setClipboard(clipboard);
            }
            AdminClientChecks.click(mc, 223, 34);
            check(value(value(overlay(mc), "catalogue"), "group") == null, "Database starts with the category directory");
            AdminClientChecks.click(mc, 60, 128);
            check(value(value(overlay(mc), "catalogue"), "group") == CollectorAdminCatalog.Group.HELPER,
                    "Native dashboard tile opens the helper skill database");
            search(mc, NODE);
            check(rows(mc).size() == 1, "Typed search resolves exactly one learned node");
            AdminClientChecks.click(mc, 202, 122);
            mc.getToasts().clear();
        });
        fixture.await(context, "inspector reads the selected guest's unlearned skill", mc -> reading(mc, "inspect.unlearned"));
        context.runOnClient(mc -> copyInspection(mc, CollectorAdminCatalog.Group.HELPER, NODE));
        context.takeScreenshot("admin-lan-exact-inspector-1440");
        context.runOnClient(mc -> AdminClientChecks.click(mc, 417, 273));
        context.waitTicks(3);
        fixture.await(context, "inspector reads the selected guest learned the skill", mc -> reading(mc, "inspect.learned"));
        context.takeScreenshot("admin-lan-grant-guardian");
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            check(HelperSkills.has(CollectorHelpers.data(guest), 2, 49), "The addressed client received Guardian 49");
            for (int branch = 0; branch < 4; branch++)
                check(HelperSkills.visibleCount(CollectorHelpers.data(guest), branch) == (branch == 2 ? 1 : 0),
                        "Unrelated helper skills remain at their initial state");
        });

        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 50, 133);
            search(mc, SHARD);
            check(rows(mc).size() == 1, "The registered shard resolves by qualified item ID");
            AdminClientChecks.click(mc, 202, 122);
            var panel = value(overlay(mc), "catalogue");
            ((EditBox) value(panel, "amount")).setValue("17");
            AdminClientChecks.click(mc, 417, 273);
        });
        context.waitTicks(3);
        fixture.await(context, "inspector reports 17 shards held by the recipient", mc -> reading(mc, "inspect.inventory", 17));
        fixture.signal("grant-visible");
        fixture.await(context, "actual guest inventory contains the result", mc -> fixture.has("grant-received"));
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var operator = mc.getPlayerList().getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
            check(guest.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == 17, "Exactly 17 items reached the selected UUID");
            check(operator.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == 0, "The sender's inventory was unchanged");
            verifyCommand(operator, guest);
        });
        context.runOnClient(mc -> AdminClientChecks.click(mc, 405, 34));
        fixture.await(context, "operator downloaded the world settings", mc -> value(settings(mc), "status").equals("loaded"));
        context.runOnClient(mc -> {
            var search = (EditBox)value(settings(mc), "search");
            search.setValue("unmatched-settings-query");
            AdminClientChecks.click(mc, 210, 64);
            check(value(settings(mc), "selected").equals("") && ((EditBox)value(settings(mc), "value")).getValue().isEmpty(),
                    "Switching categories while a filter is empty removes the previous editor");
            AdminClientChecks.click(mc, 95, 64);
            search.setValue("ship.maximum_blocks");
            check(value(settings(mc), "selected").equals("ship.maximum_blocks"), "The search selects the matching numeric setting");
            ((EditBox)value(settings(mc), "value")).setValue("3501");
            AdminClientChecks.click(mc, 372, 192);
            AdminClientChecks.click(mc, 74, 281);
        });
        fixture.await(context, "the settings editor applied and reloaded the new ship maximum",
                mc -> value(settings(mc),"status").equals("saved") && CollectorGameSettings.shipMax(mc.level) == 3501);
        fixture.signal("settings-visible");
        fixture.await(context, "the peer received the refreshed maximum ship block count", mc -> fixture.has("settings-received"));
        server.runOnServer(mc -> check(CollectorGameSettings.shipMax(mc.overworld()) == 3501,
                "The change saved by the panel is authoritative on the server"));
        context.takeScreenshot("admin-lan-settings");
        LOG.info(
                "MDK_ADMIN_LAN_OK: non-op permissions in two modes, quick-list scrolls, clipboard, UUID, exact Guardian node, 17 shards, command granting and synchronized settings");
        catalogue(context, server, fixture);
        portableSettings(context, server, fixture);
        quickDeployment(context, server, fixture);
        LOG.info("MDK_ADMIN_CATALOG_LAN_OK: recipient isolation, typed grants, {} recipe policy, blocked and successful tank deployment, portable settings rejection/import/export, shop and roulette edits and live peer sync",
                sharedRecipeBook() ? "shared" : "individual");
        LOG.info("MDK_ADMIN_DIRECTORY_LAN_OK: partial nickname, UUID fragment, UUID copy, exact inspector and grant copies, one live advancement, quick production network with {} full tanks",
                CollectorExtractCatalog.LIQUIDS.size());
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "guest opened equipment in survival", mc -> fixture.has("test-survival")
                && mc.screen instanceof CollectorEquipmentScreen && mc.gameMode.getPlayerMode() == GameType.SURVIVAL);
        forge(context);
        fixture.signal("denied-survival");
        fixture.await(context, "guest entered creative without operator permission", mc -> fixture.has("test-creative")
                && mc.gameMode.getPlayerMode() == GameType.CREATIVE);
        forge(context);
        fixture.signal("denied-creative");
        fixture.await(context, "the recipient sees 17 shards from the operator", mc -> fixture.has("grant-visible")
                && mc.player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == 17);
        fixture.signal("grant-received");
        fixture.await(context, "the unprivileged peer observes the settings change", mc -> fixture.has("settings-visible")
                && CollectorGameSettings.shipMax(mc.level) == 3501);
        fixture.signal("settings-received");
        boolean shared = sharedRecipeBook();
        fixture.await(context, "the recipient sees the controlled recipe baseline", mc -> fixture.has("catalogue-baseline")
                && mc.getConnection().getRecipeManager().byKey(RECIPE).isPresent()
                && !mc.player.getRecipeBook().contains(RECIPE)
                && mc.player.getMainHandItem().is(Items.DIAMOND_SWORD));
        fixture.signal("catalogue-baseline-received");
        var previous = new CatalogueState[1];
        fixture.await(context, "the recipient sees all expected granular catalogue results", mc -> {
            if (!fixture.has("catalogue-visible")) return false;
            var current = catalogueState(mc.player, ownsEffect(clientStyle()), clientAdvancement(mc),
                    mc.player.getRecipeBook().contains(RECIPE));
            if (!current.equals(previous[0])) {
                LOG.info("MDK_ADMIN_RECIPE_GUEST mode={} observed={}", shared ? "shared" : "individual", current);
                previous[0] = current;
            }
            return current.exactRecipient(shared);
        });
        fixture.signal("catalogue-received");
        fixture.await(context, "the peer receives both imported settings", mc -> fixture.has("settings-imported")
                && importedSettings(mc.level) && economySettings());
        fixture.signal("settings-import-received");
        fixture.await(context, "the guest sees the chest and intact empty blueprint site", mc -> fixture.has("tank-blocked")
                && mc.level.getBlockState(OBSTRUCTION).is(Blocks.CHEST) && emptyTankFootprint(mc.level));
        fixture.signal("tank-blocked-received");
        fixture.await(context, "the guest sees all six formed sections and their glass after retry", mc -> fixture.has("tank-placed")
                && tankFormed(mc.level));
        fixture.signal("tank-placed-received");
        fixture.await(context, "the guest sees all five deployed processing machines", mc -> fixture.has("industry-placed")
                && industryPlaced(mc.level));
        fixture.signal("industry-placed-received");
        fixture.await(context, "operator verified the server results", mc -> fixture.has("finished"));
    }

    private static void catalogue(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        boolean shared = sharedRecipeBook();
        var initialAdvancements = new java.util.concurrent.atomic.AtomicReference<Set<ResourceLocation>>();
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            guest.getInventory().selected = 0;
            guest.connection.send(new ClientboundSetCarriedItemPacket(0));
            guest.getInventory().setItem(8, guest.getInventory().getItem(0));
            guest.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
            guest.containerMenu.broadcastChanges();
            // Start with the same vanilla per-player state in both worlds, including the shared-book case.
            var recipe = mc.getRecipeManager().byKey(RECIPE).orElseThrow();
            for (var player : mc.getPlayerList().getPlayers()) player.resetRecipes(List.of(recipe));
            check(!guest.getRecipeBook().contains(RECIPE), "The guest starts the recipe grant unlearned");
            check(guest.getRecipeBook().toNbt().isEmpty() == shared,
                    "The installed server recipe-book policy matches the requested test mode");
            check(!guest.getAdvancements().getOrStartProgress(mc.getAdvancements().get(ADVANCEMENT)).isDone(),
                    "The guest begins without the industry advancement");
            initialAdvancements.set(industryAdvancements(guest));
            LOG.info("MDK_ADMIN_RECIPE_BASELINE mode={} recipeBookTracksPlayers={}", shared ? "shared" : "individual", !shared);
        });
        fixture.signal("catalogue-baseline");
        fixture.await(context, "the guest confirms the recipe and inventory baseline",
                mc -> fixture.has("catalogue-baseline-received"));

        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 223, 34);
            AdminClientChecks.click(mc, 350, 63);
            check(target(mc).getValue().equals(mc.player.getUUID().toString()), "Me selects the operator's UUID");
            grant(mc, CollectorAdminCatalog.Group.ITEM, SHARD, 3);
            selectGuest(mc);
            grant(mc, CollectorAdminCatalog.Group.SPAWNER, UPGRADE, 3);
            grant(mc, CollectorAdminCatalog.Group.EFFECT, EFFECT, 1);
            selectEntry(mc, CollectorAdminCatalog.Group.ADVANCEMENT, ADVANCEMENT.toString());
        });
        fixture.await(context, "live achievement is found but still incomplete", mc -> reading(mc, "inspect.incomplete"));
        context.runOnClient(mc -> {
            copyInspection(mc, CollectorAdminCatalog.Group.ADVANCEMENT, ADVANCEMENT.toString());
            AdminClientChecks.click(mc, 417, 273);
        });
        fixture.await(context, "the exact live advancement now reads complete", mc -> reading(mc, "inspect.complete"));
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var gained = new java.util.HashSet<>(industryAdvancements(guest));
            gained.removeAll(initialAdvancements.get());
            check(gained.equals(Set.of(ADVANCEMENT)), "Exactly one live industry advancement was awarded: " + gained);
        });
        context.runOnClient(mc -> mc.getToasts().clear());
        context.waitTicks(2);
        context.takeScreenshot("admin-lan-single-advancement-1440");
        context.runOnClient(mc -> grant(mc, CollectorAdminCatalog.Group.RECIPE, RECIPE.toString(), 1));
        String recipeGrant = RECIPE + " · " + GUEST;
        fixture.await(context, "the admin reports the active recipe-book policy", mc -> shared
                ? adminMessage(mc, SHARED_NOTICE, null) && reading(mc, "recipe_book_shared")
                : adminMessage(mc, APPLIED_NOTICE, recipeGrant) && reading(mc, "inspect.unlocked"));
        context.runOnClient(mc -> {
            if (shared) check(!adminMessage(mc, APPLIED_NOTICE, recipeGrant), "A shared recipe is never reported as a personal grant");
            grant(mc, CollectorAdminCatalog.Group.ENCHANTMENT, Enchantments.SHARPNESS.location().toString(), 3);
        });
        fixture.await(context, "the server acknowledges the last granular grant",
                mc -> adminMessage(mc, APPLIED_NOTICE, Enchantments.SHARPNESS.location() + " · " + GUEST));
        server.runOnServer(mc -> LOG.info("MDK_ADMIN_RECIPE_SERVER before peer wait guest={} operator={}",
                serverCatalogueState(mc.getPlayerList().getPlayerByName(GUEST)),
                serverCatalogueState(mc.getPlayerList().getPlayers().stream().filter(player -> !player.getGameProfile().getName().equals(GUEST))
                        .findFirst().orElseThrow())));

        fixture.signal("catalogue-visible");
        fixture.await(context, "the recipient's client confirms all catalogue changes", mc -> fixture.has("catalogue-received"));
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var operator = mc.getPlayerList().getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
            var recipient = serverCatalogueState(guest);
            var sender = serverCatalogueState(operator);
            check(recipient.exactRecipient(shared), "The server confirms all five expected recipient states: " + recipient);
            check(sender.shards() == 3 && sender.spawners() == 0 && !sender.effect()
                            && !sender.recipe() && !sender.advancement(),
                    "Each grant remains isolated to its chosen UUID: " + sender);
            var persisted = guest.getRecipeBook().toNbt().getList("recipes", Tag.TAG_STRING);
            check(persisted.stream().anyMatch(entry -> entry.getAsString().equals(RECIPE.toString())) != shared,
                    "The recipient recipe is actually saved only in individual-book mode");
            LOG.info("MDK_ADMIN_RECIPE_{}_OK recipient={} operator={}", shared ? "SHARED" : "INDIVIDUAL", recipient, sender);
        });
        context.takeScreenshot("admin-lan-granular-catalogue");
    }

    private static void portableSettings(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 405, 34);
            importSettings(mc, "{\"ship.maximum_blocks\":10,\"ship.fuel_interval_seconds\":701}");
        });
        fixture.await(context, "import rejects inconsistent ship thresholds", mc -> value(settings(mc), "status").equals("invalid")
                && CollectorGameSettings.shipMax(mc.level) == 3501 && CollectorGameSettings.shipFuelSeconds(mc.level) == 600);
        server.runOnServer(mc -> check(CollectorGameSettings.shipMax(mc.overworld()) == 3501
                        && CollectorGameSettings.shipFuelSeconds(mc.overworld()) == 600,
                "Invalid settings import does not partially update authoritative state"));

        context.runOnClient(mc -> importSettings(mc, "{\"ship.maximum_blocks\":3502,\"ship.fuel_interval_seconds\":701}"));
        fixture.await(context, "successful import refreshes the settings editor", mc -> value(settings(mc), "status").equals("saved")
                && importedSettings(mc.level));
        context.runOnClient(mc -> {
            selectOffer(mc, 210);
            ((EditBox) value(settings(mc), "value")).setValue("11");
            AdminClientChecks.click(mc, 372, 166);
            check(value(settings(mc), "currency").equals("shard"), "Shop editor selects shard currency");
            AdminClientChecks.click(mc, 372, 192);
            selectOffer(mc, 360);
            ((EditBox) value(settings(mc), "value")).setValue("12.5");
            AdminClientChecks.click(mc, 372, 192);
            AdminClientChecks.click(mc, 74, 281);
        });
        fixture.await(context, "shop price, currency and roulette chance refresh the client", mc ->
                value(settings(mc), "status").equals("saved") && importedSettings(mc.level) && economySettings());
        fixture.signal("settings-imported");
        fixture.await(context, "peer confirms the imported settings update", mc -> fixture.has("settings-import-received"));
        server.runOnServer(mc -> check(importedSettings(mc.overworld()) && economySettings(), "Imported and edited settings are authoritative"));
        context.runOnClient(mc -> {
            var clipboard = mc.keyboardHandler.getClipboard();
            try {
                AdminClientChecks.click(mc, 291, 281);
                check(value(settings(mc), "status").equals("exported"), "Export writes the accepted document");
                var document = JsonParser.parseString(mc.keyboardHandler.getClipboard()).getAsJsonObject();
                check(document.get("ship.maximum_blocks").getAsInt() == 3502
                                && document.get("ship.fuel_interval_seconds").getAsInt() == 701
                                && document.getAsJsonObject("shop_prices").getAsJsonObject(OFFER).get("amount").getAsInt() == 11
                                && document.getAsJsonObject("roulette_percent").get(OFFER).getAsDouble() == 12.5,
                        "Export contains authoritative values and the complete settings document");
                var file = mc.gameDirectory.toPath().resolve("config/mdkcosmetic/collector-game-settings.json");
                check(JsonParser.parseString(Files.readString(file)).equals(document), "Export writes the same portable JSON to disk");
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            } finally {
                mc.keyboardHandler.setClipboard(clipboard);
            }
        });
        context.takeScreenshot("admin-lan-portable-settings");
    }

    private static void quickDeployment(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var operator = mc.getPlayerList().getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
            placeAt(operator, OPERATOR_SITE);
            placeAt(guest, GUEST_SITE);
            check(emptyTankFootprint(mc.overworld()), "The isolated blueprint site starts clear");
            mc.overworld().setBlockAndUpdate(OBSTRUCTION, Blocks.CHEST.defaultBlockState());
        });
        fixture.await(context, "operator faces the test blueprint site", mc -> OPERATOR_SITE.equals(mc.player.blockPosition())
                && mc.player.getDirection() == Direction.EAST && mc.level.getBlockState(OBSTRUCTION).is(Blocks.CHEST));
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 145, 34);
            AdminClientChecks.click(mc, 130, 94);
            clickTankBlueprint(mc);
        });
        fixture.await(context, "the quick action reports the obstructing chest", mc -> feedback(mc, "occupied", OBSTRUCTION));
        server.runOnServer(mc -> check(mc.overworld().getBlockState(OBSTRUCTION).is(Blocks.CHEST) && emptyTankFootprint(mc.overworld()),
                "Quick deployment leaves both the obstructing block and all planned sections untouched"));
        fixture.signal("tank-blocked");
        fixture.await(context, "peer confirms the blocked tank left the scene unchanged", mc -> fixture.has("tank-blocked-received"));

        server.runOnServer(mc -> mc.overworld().setBlockAndUpdate(OBSTRUCTION, Blocks.AIR.defaultBlockState()));
        fixture.await(context, "the obstruction is removed before retry", mc -> mc.level.getBlockState(OBSTRUCTION).isAir());
        context.runOnClient(AdminLanClientTest::clickTankBlueprint);
        fixture.await(context, "the retried quick action builds a fully formed tank", mc -> feedback(mc, "built", TANK) && tankFormed(mc.level));
        server.runOnServer(mc -> check(tankFormed(mc.overworld()), "All six sections and the chamber are present on the server"));
        fixture.signal("tank-placed");
        fixture.await(context, "peer sees the finished quick build", mc -> fixture.has("tank-placed-received"));
        context.takeScreenshot("admin-lan-tank-deployment");

        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var operator = mc.getPlayerList().getPlayers().stream().filter(player -> player != guest).findFirst().orElseThrow();
            for (int x = -16; x <= 48; x += 16) for (int z = -32; z <= 32; z += 16)
                mc.overworld().getChunkAt(INDUSTRY.offset(x, 0, z));
            placeAt(operator, INDUSTRY_SITE);
            placeAt(guest, INDUSTRY_SITE.north(3));
            check(mc.overworld().getBlockState(INDUSTRY).isAir(), "The second blueprint site is empty");
        });
        fixture.await(context, "the operator faces the larger production blueprint site", mc -> INDUSTRY_SITE.equals(mc.player.blockPosition())
                && mc.player.getDirection() == Direction.EAST);
        context.runOnClient(mc -> {
            AdminClientChecks.click(mc, 130, 94);
            check(AdminClientChecks.click(mc, 100, 116), "The first workshop button places the connected industry");
        });
        fixture.await(context, "the operator sees all five machines and the successful build result",
                mc -> feedback(mc, "built", INDUSTRY) && industryPlaced(mc.level));
        server.runOnServer(mc -> assertIndustryNetwork(mc.overworld()));
        fixture.signal("industry-placed");
        fixture.await(context, "peer sees all five processing machines", mc -> fixture.has("industry-placed-received"));
        context.takeScreenshot("admin-lan-industry-deployment");
    }

    private static boolean industryPlaced(Level level) {
        return level.getBlockState(INDUSTRY).is(CollectorEssenceIndustry.EXTRACTOR.get())
                && level.getBlockState(INDUSTRY.south(7)).is(CollectorEssenceIndustry.PLANT_PRESS.get())
                && level.getBlockState(INDUSTRY.north(7)).is(CollectorEssenceIndustry.WOOD_PRESS.get())
                && level.getBlockState(INDUSTRY.south(2).west(6).above()).is(CollectorGeology.GENERATOR.get())
                && level.getBlockState(INDUSTRY.south(5).west(6).above()).is(CollectorGeology.COMPRESSOR.get());
    }

    private static void assertIndustryNetwork(net.minecraft.server.level.ServerLevel level) {
        try {
            var type = Class.forName("com.mdk.cosmetic.CollectorEssenceNetwork");
            var constructor = type.getDeclaredConstructor(net.minecraft.server.level.ServerLevel.class, BlockPos.class);
            var checked = type.getDeclaredMethod("hasFullIndustry");
            var balances = type.getDeclaredMethod("balances");
            constructor.setAccessible(true);
            checked.setAccessible(true);
            balances.setAccessible(true);
            var network = constructor.newInstance(level, INDUSTRY);
            var amounts = (long[]) balances.invoke(network);
            check((boolean) checked.invoke(network) && amounts.length == CollectorExtractCatalog.LIQUIDS.size()
                            && Arrays.stream(amounts).allMatch(amount -> amount == 10_000),
                    "The native quick action connects every processor and fills one tank per fluid");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void placeAt(ServerPlayer player, BlockPos position) {
        player.serverLevel().setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(position.getX() + .5, position.getY(), position.getZ() + .5, -90, 0);
    }

    private static boolean emptyTankFootprint(Level level) {
        for (var cell : BlockPos.betweenClosed(TANK, TANK.offset(2, 0, 1)))
            if (!level.getBlockState(cell).isAir()) return false;
        return true;
    }

    private static boolean tankFormed(Level level) {
        for (var cell : BlockPos.betweenClosed(TANK, TANK.offset(2, 0, 1))) {
            var chamber = level.getBlockState(cell.above());
            if (!level.getBlockState(cell).is(CollectorEssenceIndustry.TANK.get()) || !CollectorEssenceIndustry.isTankPart(chamber)
                    || chamber.is(CollectorEssenceIndustry.TANK.get())) return false;
        }
        return true;
    }

    private static void clickTankBlueprint(Minecraft mc) {
        int row = ((List<?>)value(value(overlay(mc), "shelf"), "builds")).indexOf(CollectorAdmin.Build.TANK);
        check(row >= 0 && row < 8, "Tank is visible in the scrolled quick-access list");
        check(AdminClientChecks.click(mc, 100, 116 + 18 * row), "Tank quick action accepts a native click");
    }

    private static boolean reading(Minecraft mc, String key, Object... args) {
        var panel = value(overlay(mc), "catalogue");
        var result = (net.minecraft.network.chat.Component)value(panel, "currentValue");
        return result != null && result.getContents() instanceof TranslatableContents translated
                && translated.getKey().equals("screen.mdkcosmetic.admin.catalog." + key)
                && Arrays.equals(translated.getArgs(), args);
    }

    private static boolean feedback(Minecraft mc, String key, BlockPos pos) {
        var messages = (List<?>) value(mc.gui.getChat(), "allMessages");
        return messages.stream().map(GuiMessage.class::cast).anyMatch(message ->
                message.content().getContents() instanceof TranslatableContents contents
                        && contents.getKey().equals("screen.mdkcosmetic.admin.feedback." + key)
                        && Arrays.asList(contents.getArgs()).contains(pos.toShortString()));
    }

    private static boolean importedSettings(Level level) {
        return CollectorGameSettings.shipMax(level) == 3502 && CollectorGameSettings.shipFuelSeconds(level) == 701;
    }

    private static boolean economySettings() {
        int offer = CollectorOffers.indexOfId(OFFER);
        return CollectorOffers.cost(offer) == 11 && CollectorOffers.currency(offer) == MDKCosmetic.POWER_ESSENCE.get()
                && CollectorRoulette.chance(offer, false) == 12.5 && CollectorRoulette.chance(offer, true) == 12.5;
    }

    private static void selectOffer(Minecraft mc, int tabX) {
        AdminClientChecks.click(mc, tabX, 64);
        ((EditBox) value(settings(mc), "search")).setValue(OFFER);
        int row = ((List<?>) value(settings(mc), "entries")).indexOf(OFFER);
        check(row >= 0 && row < 8, "Diamond is visible in the filtered settings list");
        AdminClientChecks.click(mc, 122, 115 + 17 * row);
        check(value(settings(mc), "selected").equals(OFFER), "Diamond is selected in the settings editor");
    }

    private static void importSettings(Minecraft mc, String json) {
        var clipboard = mc.keyboardHandler.getClipboard();
        try {
            mc.keyboardHandler.setClipboard(json);
            AdminClientChecks.click(mc, 414, 281);
        } finally {
            mc.keyboardHandler.setClipboard(clipboard);
        }
    }

    private record CatalogueState(int shards, int spawners, boolean exactUpgrade, int selectedSlot, String held,
                                  boolean exactSword, boolean effect, boolean advancement, boolean recipe) {
        boolean exactRecipient(boolean shared) {
            return shards == 17 && spawners == 1 && exactUpgrade && exactSword && effect && advancement && recipe != shared;
        }
    }

    private static CatalogueState catalogueState(Player player, boolean effect, boolean advancement, boolean recipe) {
        var inventory = player.getInventory();
        var stack = player.getInventory().items.stream().filter(item -> item.is(CollectorSpawnerRegistry.ITEM.get()))
                .findFirst().orElse(ItemStack.EMPTY);
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int[] exact = {0, 3, 0, 0, 0, 0, 0};
        var sharpness = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS);
        boolean exactUpgrade = data.getCompound("Owned").isEmpty() && data.getInt("Available") == 2
                && Arrays.equals(data.getIntArray("Purchased"), exact) && Arrays.equals(data.getIntArray("Values"), exact);
        var held = player.getMainHandItem();
        boolean exactSword = held.is(Items.DIAMOND_SWORD) && EnchantmentHelper.getItemEnchantmentLevel(sharpness, held) == 3;
        return new CatalogueState(inventory.countItem(MDKCosmetic.POWER_ESSENCE.get()),
                inventory.countItem(CollectorSpawnerRegistry.ITEM.get()), exactUpgrade, inventory.selected,
                held.getItem().toString(), exactSword, effect, advancement, recipe);
    }

    private static CatalogueState serverCatalogueState(ServerPlayer player) {
        var advancement = player.server.getAdvancements().get(ADVANCEMENT);
        return catalogueState(player, ownsEffect(player.getPersistentData().getCompound("MDKCollectorStyle")),
                player.getAdvancements().getOrStartProgress(advancement).isDone(), player.getRecipeBook().contains(RECIPE));
    }

    private static boolean adminMessage(Minecraft mc, String key, String argument) {
        var messages = (List<?>) value(mc.gui.getChat(), "allMessages");
        return messages.stream().map(GuiMessage.class::cast).anyMatch(message ->
                message.content().getContents() instanceof TranslatableContents translated && translated.getKey().equals(key)
                        && (argument == null || translated.getArgs().length == 1
                        && argument.equals(translated.getArgs()[0].toString())));
    }

    private static CompoundTag clientStyle() { return (CompoundTag) value(CollectorStyleClient.class, "data"); }

    private static boolean ownsEffect(CompoundTag style) {
        var owned = style.getCompound("Owned");
        return owned.getBoolean(EFFECT) && owned.getAllKeys().size() == 1 && style.getString("Effect").isEmpty();
    }

    private static boolean clientAdvancement(Minecraft mc) {
        var progress = (Map<?, ?>) value(mc.getConnection().getAdvancements(), "progress");
        return progress.entrySet().stream().anyMatch(entry -> entry.getKey() instanceof AdvancementHolder holder
                && holder.id().equals(ADVANCEMENT) && ((AdvancementProgress) entry.getValue()).isDone());
    }

    private static Set<ResourceLocation> industryAdvancements(ServerPlayer player) {
        return player.server.getAdvancements().getAllAdvancements().stream()
                .filter(holder -> holder.id().getNamespace().equals("mdkcosmetic") && holder.id().getPath().startsWith("industry/"))
                .filter(holder -> player.getAdvancements().getOrStartProgress(holder).isDone())
                .map(AdvancementHolder::id).collect(Collectors.toSet());
    }

    private static void searchGuestByName(Minecraft mc) {
        var panel = overlay(mc);
        check(AdminClientChecks.click(mc, 402, 63), "The online picker opens");
        var search = (EditBox) value(panel, "playerSearch");
        search.setValue("");
        for (char letter : "mInGu".toCharArray()) check(mc.screen.charTyped(letter, 0), "The focused picker accepts typing");
        check(search.getValue().equals("mInGu") && matchingPlayers(mc).stream().map(CollectorAdminCatalog.PlayerId::name).toList()
                        .equals(List.of(GUEST)), "Case-insensitive partial nickname finds only the live guest");
    }

    private static void copyGuestIdAndChoose(Minecraft mc) {
        var player = matchingPlayers(mc).getFirst();
        var oldTarget = target(mc).getValue();
        var clipboard = mc.keyboardHandler.getClipboard();
        try {
            check(AdminClientChecks.click(mc, 453, 133)
                    && mc.keyboardHandler.getClipboard().equals(player.uuid().toString())
                    && target(mc).getValue().equals(oldTarget),
                    "The ID button copies the exact UUID without changing the recipient");
        } finally {
            mc.keyboardHandler.setClipboard(clipboard);
        }
        var search = (EditBox) value(overlay(mc), "playerSearch");
        search.setValue("Missing-000");
        check(matchingPlayers(mc).isEmpty(), "An unmatched query has an empty view");
        mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        check(target(mc).getValue().equals(oldTarget), "Enter leaves the target alone with an empty result");
        search.setValue(player.uuid().toString().substring(0, 12).toUpperCase(java.util.Locale.ROOT));
        check(matchingPlayers(mc).equals(List.of(player)), "The directory finds a UUID fragment");
        check(mc.screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0)
                && target(mc).getValue().equals(player.uuid().toString()),
                "Enter selects the matched online UUID");
    }

    private static void selectGuest(Minecraft mc) {
        searchGuestByName(mc);
        var player = matchingPlayers(mc).getFirst();
        check(AdminClientChecks.click(mc, 235, 133) && target(mc).getValue().equals(player.uuid().toString()),
                "A native click on a filtered result enters the exact peer UUID");
    }

    @SuppressWarnings("unchecked")
    private static List<CollectorAdminCatalog.PlayerId> matchingPlayers(Minecraft mc) {
        return (List<CollectorAdminCatalog.PlayerId>) value(overlay(mc), "matchingPlayers");
    }

    private static void copyInspection(Minecraft mc, CollectorAdminCatalog.Group group, String id) {
        var clipboard = mc.keyboardHandler.getClipboard();
        try {
            var target = target(mc).getValue();
            var argument = com.mojang.brigadier.arguments.StringArgumentType.escapeIfRequired(id);
            check(AdminClientChecks.click(mc, 339, 273) && mc.keyboardHandler.getClipboard()
                            .equals("/mdkadmin inspect " + target + " " + group.id() + " " + argument),
                    "Inspection copies the selected UUID, group and registered ID");
            check(AdminClientChecks.click(mc, 363, 273) && mc.keyboardHandler.getClipboard()
                            .equals("/mdkadmin give " + target + " " + group.id() + " " + argument),
                    "The adjacent copy control still copies the exact grant");
        } finally {
            mc.keyboardHandler.setClipboard(clipboard);
        }
    }

    private static CollectorAdminCatalog.Entry selectEntry(Minecraft mc, CollectorAdminCatalog.Group group, String id) {
        AdminClientChecks.click(mc, 50, 132 + group.ordinal() * 13);
        search(mc, id);
        var matches = rows(mc);
        check(!matches.isEmpty() && ((CollectorAdminCatalog.Entry) value(matches.getFirst(), "entry")).id().equals(id),
                "The exact registered ID ranks first");
        for (int i = 0; i < Math.min(matches.size(), 6); i++) {
            var row = (CollectorAdminCatalog.Entry) value(matches.get(i), "entry");
            if (row.group() != group || !row.id().equals(id)) continue;
            AdminClientChecks.click(mc, 202, 122 + 22 * i);
            return row;
        }
        throw new AssertionError("No exact catalogue match for " + group.id() + " " + id);
    }

    private static void grant(Minecraft mc, CollectorAdminCatalog.Group group, String id, int count) {
        var row = selectEntry(mc, group, id);
        var panel = value(overlay(mc), "catalogue");
        if (row.adjustable()) ((EditBox) value(panel, "amount")).setValue(Integer.toString(count));
        check(AdminClientChecks.click(mc, 417, 273), "Apply accepts the selected " + group.id() + " " + id);
    }

    private static void forge(LegacyClientContext context) {
        context.runOnClient(mc -> {
            var screen = (CollectorEquipmentScreen) mc.screen;
            check(!screen.getMenu().isAdmin(), "The non-operator has no admin control");
            AdminClientChecks.click(mc, 424, 299);
            check(!(Boolean) value(overlay(mc), "open"), "The admin modal remains closed");
            PacketDistributor.sendToServer(new CollectorAdmin.Grant(screen.getMenu().containerId, mc.player.getUUID().toString(),
                    CollectorAdminCatalog.Group.ITEM, SHARD, 17));
            PacketDistributor.sendToServer(new CollectorAdmin.Grant(screen.getMenu().containerId, mc.player.getUUID().toString(),
                    CollectorAdminCatalog.Group.EFFECT, EFFECT, 1));
            PacketDistributor.sendToServer(new CollectorAdmin.Grant(screen.getMenu().containerId, mc.player.getUUID().toString(),
                    CollectorAdminCatalog.Group.SPAWNER, UPGRADE, 3));
            PacketDistributor.sendToServer(new CollectorGameSettings.Request(screen.getMenu().containerId, true,
                    "{\"ship.maximum_blocks\":3600}"));
            mc.getConnection().sendCommand("mdkadmin give " + GUEST + " helper \"" + NODE + "\"");
        });
        context.waitTicks(6);
    }

    private static void verifyCommand(ServerPlayer actor, ServerPlayer target) {
        actor.server.getCommands().performPrefixedCommand(actor.createCommandSourceStack(),
                "mdkadmin give " + target.getUUID() + " property experience 32");
        check(target.experienceLevel == 32, "Executable command resolves the UUID and applies a valid typed property");
        actor.server.getCommands().performPrefixedCommand(actor.createCommandSourceStack(),
                "mdkadmin give " + target.getUUID() + " property experience 4096");
        check(target.experienceLevel == 32, "Out-of-range value does not mutate state");
    }

    private static boolean noUnauthorizedChange(ServerPlayer player) {
        return player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == 0
                && player.getInventory().countItem(CollectorSpawnerRegistry.ITEM.get()) == 0
                && !player.getPersistentData().getCompound("MDKCollectorStyle").getCompound("Owned").getBoolean(EFFECT)
                && !HelperSkills.has(CollectorHelpers.data(player), 2, 49);
    }
    private static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inv, owner) -> new CollectorEquipmentMenu(id, inv),
                Component.translatable("screen.mdkcosmetic.armor_title")));
    }
    private static Object overlay(Minecraft mc) { return value(mc.screen, "admin"); }
    private static Object settings(Minecraft mc) { return value(overlay(mc), "settings"); }
    private static EditBox target(Minecraft mc) { return (EditBox) value(overlay(mc), "target"); }
    @SuppressWarnings("unchecked")
    private static List<CollectorAdminCatalog.PlayerId> players(Minecraft mc) {
        return (List<CollectorAdminCatalog.PlayerId>) value(overlay(mc), "players");
    }
    private static List<?> rows(Minecraft mc) { return (List<?>) value(value(overlay(mc), "catalogue"), "visible"); }
    private static void search(Minecraft mc, String query) {
        AdminClientChecks.click(mc, 50, 93);
        ((EditBox) value(value(overlay(mc), "catalogue"), "search")).setValue(query);
    }
    private static Object value(Object instance, String name) {
        try {
            var declaring = instance instanceof Class<?> type ? type : instance.getClass();
            var field = declaring.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(instance);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(name, error);
        }
    }
}
