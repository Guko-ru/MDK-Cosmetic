package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.ProgressionMistClient;
import com.mdk.cosmetic.endcity.ArchonCitizen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.EncounterActors;
import com.mdk.cosmetic.progression.ProgressionMist.Sight;
import com.mdk.cosmetic.progression.VoidIslands;
import com.mdk.cosmetic.progression.VoidTrader;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import com.mdk.cosmetic.client.VoidPactScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

final class ExpeditionLanTest {
    private static final String GUEST = "ExpeditionGuest";
    private static final BlockPos ISLAND = new BlockPos(512, 94, 480);
    private static final BlockPos CITY = new BlockPos(1280, 96, 1296);
    private static final BlockPos MERCHANT = CITY.offset(-5, 0, 3);
    private static final BlockPos GUARD = CITY.offset(5, 0, 3);

    private ExpeditionLanTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_EXPEDITION_LAN"))) return false;
        return LanClientFixture.runIfRequested(client, "MDK_EXPEDITION_LAN", "industryClient", "expedition-lan", GUEST,
                ignored -> {}, ExpeditionLanTest::host, ExpeditionLanTest::guest);
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "Expedition guest joins localhost", game -> game.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            var level = mc.getLevel(CollectorVoidPortalController.VOID);
            for (var pos : BlockPos.betweenClosed(ISLAND.offset(-8, -1, -8), ISLAND.offset(8, -1, 8)))
                level.setBlockAndUpdate(pos, Blocks.PURPUR_BLOCK.defaultBlockState());
            var trader = VoidIslands.TRADER.get().create(level);
            trader.establishIsland(ISLAND.below(), ISLAND);
            trader.setNoAi(true);
            trader.moveTo(ISLAND.getX() + .5, ISLAND.getY() + .25, ISLAND.getZ() + .5, 0, 0);
            level.addFreshEntity(trader);
            // A pack can register a wandering-trader addition between spawning and opening the merchant screen.
            var stock = trader.getOffers();
            int originalSize=stock.size();
            var first = stock.getFirst();
            stock.addFirst(new net.minecraft.world.item.trading.MerchantOffer(
                    new net.minecraft.world.item.trading.ItemCost(Items.EMERALD, 17), new ItemStack(Items.MAP), 12, 0, .2f));
            if (trader.getOffers().size() != originalSize || trader.getOffers().getFirst() != first)
                throw new AssertionError("Foreign wandering-trader addition changed the island's one-use stock");
            var cost = trader.getOffers().getFirst().getCostA();
            stage(player(mc, fixture.read("host")), level, ISLAND.south(2), 4, cost);
            stage(player(mc, GUEST), level, ISLAND.east(2), 0, cost);
        });
        fixture.signal("void-ready");
        fixture.await(context, "T4 sees far in blue VOID fog", mc -> alive(mc) && ProgressionMistClient.sight() == Sight.BLUE
                && actor(mc, VoidTrader.class, ISLAND) != null);
        fixture.await(context, "Unarmored guest sees dense blue independently", mc -> fixture.has("void-guest-fog"));
        context.takeScreenshot("void-t4-mist-lan");
        acceptPact(context,fixture);
        fixture.await(context,"Guest accepted independently",mc -> fixture.has("guest-pact"));
        server.runOnServer(mc -> {
            var level=mc.getLevel(CollectorVoidPortalController.VOID);
            prepareDuel(level,player(mc,fixture.read("host")), ISLAND.east(32));
            prepareDuel(level,player(mc,GUEST), ISLAND.east(64));
        });
        fixture.signal("rivals-ready");
        defeatRival(context,fixture,ISLAND.east(32));
        fixture.await(context,"Guest defeated own rival",mc -> fixture.has("guest-rival"));
        server.runOnServer(mc -> {
            player(mc,fixture.read("host")).teleportTo(ISLAND.getX()+.5,ISLAND.getY(),ISLAND.getZ()+2.5);
            player(mc,GUEST).teleportTo(ISLAND.getX()+2.5,ISLAND.getY(),ISLAND.getZ()+.5);
        });
        fixture.await(context,"Returned to the original trader",mc -> actor(mc,VoidTrader.class,ISLAND)!=null && mc.player.distanceToSqr(Vec3.atCenterOf(ISLAND))<12);
        open(context, fixture, VoidTrader.class, ISLAND);
        buyFirst(context, fixture);
        fixture.await(context, "First VOID offer sold to owner", mc -> menu(mc) != null && menu(mc).getOffers().getFirst().isOutOfStock());
        close(context);
        fixture.signal("void-bought");
        fixture.await(context, "Second client sees exhausted VOID offer", mc -> fixture.has("void-stock-confirmed"));
        server.runOnServer(mc -> {
            var level = mc.getLevel(CollectorVoidPortalController.VOID);
            level.getEntitiesOfClass(VoidTrader.class, new AABB(ISLAND).inflate(6)).getFirst().setNoAi(false);
        });
        float healthBefore = context.computeOnClient(mc -> mc.player.getHealth());
        fixture.signal("void-attack");
        fixture.await(context,"Guest hit by a moving shard",mc -> fixture.has("retaliation-seen"));
        server.runOnServer(mc -> {
            var guest=player(mc,GUEST);
            var trader=guest.level().getEntitiesOfClass(VoidTrader.class,new AABB(ISLAND).inflate(15)).stream().filter(t->t.isAlive()).findFirst().orElseThrow();
            trader.setNoAi(true);
            trader.setDeltaMovement(Vec3.ZERO);
            guest.teleportTo(trader.getX()+1,trader.getY(),trader.getZ());
        });
        fixture.signal("retaliation-in-reach");
        fixture.await(context, "Bystander heard the merchant defend against the attacker", mc -> fixture.has("void-retaliation"));
        if (context.computeOnClient(mc -> mc.player.getHealth()) < healthBefore)
            throw new AssertionError("The neutral island trader harmed the bystander");

        server.runOnServer(mc -> {
            var level = mc.getLevel(Level.END);
            EndCityGameTests.stage(level, CITY);
            stage(player(mc, fixture.read("host")), level, MERCHANT.south(2), 3,
                    new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), 12));
            stage(player(mc, GUEST), level, GUARD.south(2), 2, ItemStack.EMPTY);
        });
        fixture.signal("end-ready");
        fixture.await(context, "Full T3 sees violet End mist", mc -> alive(mc) && ProgressionMistClient.sight() == Sight.VIOLET
                && actor(mc, ArchonCitizen.class, MERCHANT) != null);
        fixture.await(context, "Guest's full T2 remains red without stopping the host", mc -> fixture.has("end-red"));
        open(context, fixture, ArchonCitizen.class, MERCHANT);
        fixture.await(context, "Archon City sells an elytra for purified coins", mc -> menu(mc).getOffers().getFirst().getResult().is(Items.ELYTRA)
                && menu(mc).getOffers().getFirst().getCostA().is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));
        buyFirst(context, fixture);
        fixture.await(context, "Host obtained a real elytra through the city market", mc -> mc.player.getInventory().contains(new ItemStack(Items.ELYTRA)));
        close(context);
        server.runOnServer(mc -> {
            var guest = player(mc, GUEST);
            armor(guest, 0);
            guest.setHealth(160);
        });
        fixture.signal("end-test-damage");
        fixture.await(context, "A first pure 42-point hit reached the naked guest", mc -> fixture.has("end-pure-hit"));
        server.runOnServer(mc -> armor(player(mc, GUEST), 3));
        fixture.signal("end-attack");
        fixture.await(context, "Host sees citizens defending alongside the ruler", ExpeditionLanTest::bossAndResidents);
        fixture.await(context, "Guest confirms the same living residents and ruler", mc -> fixture.has("end-guest-boss"));
        context.takeScreenshot("end-shared-defense-lan");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EXPEDITION_LAN_OK personal T4 and T3 fog, actual one-use VOID purchase and selective retaliation, paid End elytra, pure mist damage, same residents and Archon under attack on two clients");
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "Guest sees dense blue VOID without T4", mc -> fixture.has("void-ready") && alive(mc)
                && ProgressionMistClient.sight() == Sight.DENSE_BLUE && actor(mc, VoidTrader.class, ISLAND) != null);
        context.takeScreenshot("void-dense-mist-lan");
        fixture.signal("void-guest-fog");
        acceptPact(context,fixture);
        fixture.signal("guest-pact");
        fixture.await(context,"Two rival traders staged",mc -> fixture.has("rivals-ready"));
        defeatRival(context,fixture,ISLAND.east(64));
        fixture.signal("guest-rival");
        fixture.await(context, "Host completed the single-use purchase", mc -> fixture.has("void-bought"));
        open(context, fixture, VoidTrader.class, ISLAND);
        fixture.await(context, "Second buyer sees no stock for that offer",
                mc -> menu(mc) != null && menu(mc).getOffers().getFirst().getUses() == 1 && menu(mc).getOffers().getFirst().isOutOfStock());
        close(context);
        fixture.signal("void-stock-confirmed");
        fixture.await(context, "The naturally moving merchant remains in attack range", mc -> {
            var trader = actor(mc, VoidTrader.class, ISLAND);
            return fixture.has("void-attack") && trader != null && mc.player.distanceToSqr(trader) < 3.5 * 3.5;
        });
        float healthBefore = context.computeOnClient(mc -> mc.player.getHealth());
        context.runOnClient(mc -> mc.gameMode.attack(mc.player, actor(mc, VoidTrader.class, ISLAND)));
        fixture.await(context, "Trader's hostile pulse hits only the initiating player", mc -> mc.player.getHealth() < healthBefore && mc.player.hasEffect(MobEffects.BLINDNESS) && mc.player.hasEffect(MobEffects.WITHER));
        fixture.signal("retaliation-seen");
        fixture.await(context,"In reach for hostile interaction", mc -> fixture.has("retaliation-in-reach")
                && actor(mc,VoidTrader.class,ISLAND)!=null && mc.player.distanceToSqr(actor(mc,VoidTrader.class,ISLAND))<16);
        context.runOnClient(mc -> mc.gameMode.interact(mc.player, actor(mc, VoidTrader.class, ISLAND), InteractionHand.MAIN_HAND));
        context.waitTicks(7);
        if (context.computeOnClient(mc -> mc.screen != null))
            throw new AssertionError("The provoked trader opened a merchant screen");
        fixture.signal("void-retaliation");

        fixture.await(context, "T2 guest sees red in the End City",
                mc -> fixture.has("end-ready") && alive(mc) && ProgressionMistClient.sight() == Sight.RED
                        && actor(mc, ArchonCitizen.class, GUARD) != null);
        fixture.signal("end-red");
        fixture.await(context, "A real mist tick does 42 pure damage without armor",
                mc -> fixture.has("end-test-damage") && mc.player.getHealth() == 118);
        fixture.signal("end-pure-hit");
        fixture.await(context, "T3 set restores visibility before attacking",
                mc -> fixture.has("end-attack") && ProgressionMistClient.sight() == Sight.VIOLET);
        context.runOnClient(mc -> mc.gameMode.attack(mc.player, actor(mc, ArchonCitizen.class, GUARD)));
        fixture.await(context, "Attacker sees living residents and same ruler", ExpeditionLanTest::bossAndResidents);
        fixture.signal("end-guest-boss");
        fixture.await(context, "Host validated both new dimensions", mc -> fixture.has("finished"));
    }

    private static <T extends Entity> T actor(Minecraft mc, Class<T> type, BlockPos point) {
        if (mc.level == null) return null;
        return mc.level.getEntitiesOfClass(type, new AABB(point).inflate(type == VoidTrader.class ? 14 : 4.1)).stream()
                .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(Vec3.atCenterOf(point)))).orElse(null);
    }

    private static boolean bossAndResidents(Minecraft mc) {
        if (mc.level == null) return false;
        boolean boss = false, resident = false;
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity.getType() == EncounterActors.RIFT_ARCHON.get()) boss = true;
            else if (entity instanceof ArchonCitizen citizen && citizen.isAlive()) resident = true;
        }
        return boss && resident;
    }

    private static void acceptPact(LegacyClientContext context, LanClientFixture fixture) {
        talk(context, fixture);
        context.takeScreenshot("void-trader-pact");
        choose(context, "decline");
        talk(context, fixture);
        choose(context, "accept");
    }

    private static void talk(LegacyClientContext context, LanClientFixture fixture) {
        context.runOnClient(mc -> mc.gameMode.interact(mc.player, actor(mc, VoidTrader.class, ISLAND), InteractionHand.MAIN_HAND));
        fixture.await(context, "Native contract prompt", mc -> mc.screen instanceof VoidPactScreen);
    }

    private static void choose(LegacyClientContext context, String response) {
        context.runOnClient(mc -> {
            Component label = Component.translatable("dialog.mdkcosmetic.trader." + response);
            mc.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.getMessage().equals(label)).findFirst().orElseThrow().onPress();
        });
        context.waitForScreen(null);
    }

    private static void prepareDuel(ServerLevel world,ServerPlayer player,BlockPos other) {
        for (var p:BlockPos.betweenClosed(other.offset(-3,-1,-3),other.offset(3,-1,3)))
            world.setBlockAndUpdate(p,Blocks.PURPUR_BLOCK.defaultBlockState());
        var rival=VoidIslands.TRADER.get().create(world);
        rival.establishIsland(other.below(),other);
        rival.setNoAi(true);
        // A small health pool exercises both lethal blows and the real last-stand transition.
        rival.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2);
        rival.setHealth(.01f);
        rival.moveTo(other.getX()+.5,other.getY(),other.getZ()+.5);
        world.addFreshEntity(rival);
        player.teleportTo(other.getX()+.5,other.getY(),other.getZ()+2.5);
    }

    private static void defeatRival(LegacyClientContext context,LanClientFixture fixture,BlockPos at) {
        fixture.await(context,"Arrived at the rival",mc -> actor(mc,VoidTrader.class,at)!=null && mc.player.distanceToSqr(Vec3.atCenterOf(at))<12);
        context.runOnClient(mc -> mc.gameMode.attack(mc.player,actor(mc,VoidTrader.class,at)));
        fixture.await(context,"First hit triggered the last stand",mc -> actor(mc,VoidTrader.class,at)!=null && actor(mc,VoidTrader.class,at).getHealth()>.1f);
        for(int hit=0;hit<12;hit++) {
            context.waitTicks(16);
            if(context.computeOnClient(mc -> actor(mc,VoidTrader.class,at)==null || !actor(mc,VoidTrader.class,at).isAlive())) break;
            context.runOnClient(mc -> mc.gameMode.attack(mc.player,actor(mc,VoidTrader.class,at)));
        }
        fixture.await(context,"Rival defeated by ordinary client attack",mc -> actor(mc,VoidTrader.class,at)==null || !actor(mc,VoidTrader.class,at).isAlive());
    }

    private static boolean alive(Minecraft mc) { return mc.player != null && mc.player.isAlive() && mc.screen == null; }
    private static ServerPlayer player(net.minecraft.server.MinecraftServer mc, String name) { return mc.getPlayerList().getPlayerByName(name); }

    private static MerchantMenu menu(Minecraft mc) {
        return mc.screen instanceof MerchantScreen && mc.player.containerMenu instanceof MerchantMenu menu ? menu : null;
    }

    private static <T extends Entity> void open(LegacyClientContext context, LanClientFixture fixture, Class<T> type, BlockPos point) {
        context.runOnClient(mc -> mc.gameMode.interact(mc.player, actor(mc, type, point), InteractionHand.MAIN_HAND));
        if (type == ArchonCitizen.class) {
            fixture.await(context,"Civic dialogue opened",mc -> mc.screen instanceof com.mdk.cosmetic.client.ArchonDialogueScreen);
            context.runOnClient(mc->{
                var court=(com.mdk.cosmetic.client.ArchonDialogueScreen)mc.screen;
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.endcity.ArchonDialogue.Choice(court.view().ticket(),2));
            });
        }
        fixture.await(context, "Native merchant screen opened", mc -> menu(mc) != null && !menu(mc).getOffers().isEmpty());
    }

    private static void buyFirst(LegacyClientContext context, LanClientFixture fixture) {
        context.runOnClient(mc -> {
            menu(mc).setSelectionHint(0);
            mc.player.connection.send(new ServerboundSelectTradePacket(0));
        });
        fixture.await(context, "Actual selected trade populated the result slot",
                mc -> menu(mc) != null && !menu(mc).getSlot(2).getItem().isEmpty());
        context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(menu(mc).containerId, 2, 0, ClickType.QUICK_MOVE, mc.player));
    }

    private static void close(LegacyClientContext context) {
        context.runOnClient(mc -> mc.player.closeContainer());
        context.waitForScreen(null);
    }

    private static void stage(ServerPlayer player, ServerLevel level, BlockPos pos, int tier, ItemStack payment) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().setItem(9, payment.copy());
        armor(player, tier);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180);
        player.setHealth(170);
        if (!level.getBlockState(pos.below()).blocksMotion())
            level.setBlockAndUpdate(pos.below(), Blocks.PURPUR_BLOCK.defaultBlockState());
        player.changeDimension(new DimensionTransition(level, Vec3.atBottomCenterOf(pos), Vec3.ZERO, 180, 0, DimensionTransition.DO_NOTHING));
        player.containerMenu.broadcastFullState();
    }

    private static void armor(ServerPlayer player, int tier) {
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
            player.setItemSlot(slot, tier == 0 ? ItemStack.EMPTY : new ItemStack(CollectorArmorTiers.piece(tier, slot)));
    }
}
