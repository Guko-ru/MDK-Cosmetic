package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.CollectorEquipmentData;
import com.mdk.cosmetic.CollectorEffectsCatalog;
import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorSpawnerCatalog;
import com.mdk.cosmetic.CollectorSpawnerRegistry;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

final class AdminClientChecks {
    private AdminClientChecks() {}

    static void run(LegacyClientContext context,LegacyClientContext.World world) {
        world.getServer().runOnServer(server -> {
            check(!server.isPublished(),"Admin fixture needs an unpublished single-player game");
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SURVIVAL);
            player.getInventory().clearContent();
            player.openMenu(new SimpleMenuProvider((id,inv,owner) -> new CollectorEquipmentMenu(id,inv),
                    Component.translatable("screen.mdkcosmetic.armor_title")));
        });
        context.waitForScreen(CollectorEquipmentScreen.class);
        context.waitTicks(3);
        context.runOnClient(client -> {
            var screen = screen(client);
            click(client,424,299);
            check(!screen.getMenu().isAdmin() && !adminOpen(screen),
                    "Private survival mode has no admin entry, even at the button coordinates");
            PacketDistributor.sendToServer(new CollectorAdmin.Action(screen.getMenu().containerId,12,""));
        });
        context.waitTicks(4);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            check(player.getInventory().countItem(CollectorSpawnerRegistry.ITEM.get()) == 0,
                    "A forced admin payload cannot grant items in private survival mode");
            player.setGameMode(GameType.CREATIVE);
        });
        context.waitFor(client -> screen(client).getMenu().isAdmin());
        context.runOnClient(client -> {
            click(client,424,299);
            check(adminOpen(screen(client)),"The creative admin entry opens the panel");
            client.getToasts().clear();
        });
        context.waitTicks(3);
        context.takeScreenshot("collector-admin");

        context.runOnClient(client -> {
            check(click(client,364,116),"Max helper action accepts clicks");
            check(click(client,364,134),"Unlock weapons accepts clicks");
            check(click(client,364,152),"All effects accepts clicks");
            check(click(client,364,170),"All achievements accepts clicks");
        });
        context.waitTicks(5);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            check(CollectorEquipmentData.get(player,"SwordUnlocked")==4,"All weapon appearances unlocked without a kit");
            var owned = player.getPersistentData().getCompound("MDKCollectorStyle").getCompound("Owned");
            check(CollectorEffectsCatalog.EFFECTS.stream().allMatch(effect -> owned.getBoolean(effect.id())),
                    "Every effect is granted");
            check(server.getAdvancements().getAllAdvancements().stream()
                    .filter(holder -> holder.id().getNamespace().equals(MDKCosmetic.MOD_ID))
                    .allMatch(holder -> player.getAdvancements().getOrStartProgress(holder).isDone()),"Every mod advancement is completed");
        });
        context.runOnClient(client -> {
            check(click(client,364,206),"The tier-four kit action accepts clicks");
            check(click(client,364,188),"The spawner action accepts clicks");
        });
        context.waitTicks(5);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            for (int branch=0;branch<4;branch++)
                check(HelperSkills.visibleCount(CollectorHelpers.data(player),branch) == HelperSkills.total(branch),
                        "The menu unlocks every skill in branch " + branch);
            verifyKit(player);
            verifySpawner(player);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(63.5,180,0.5,-90,0);
            var center = new BlockPos(69,182,0);
            for (var side : Direction.Plane.HORIZONTAL)
                player.serverLevel().getChunkAt(center.relative(side,5));
        });
        context.waitTicks(5);
        context.runOnClient(client -> {
            check(click(client,54,94),"Memory shelf opens");
            check(click(client,136,170),"The meteorite and spire action accepts clicks");
        });
        context.waitTicks(18);
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            var center = new BlockPos(69,182,0);
            var core = level.getBlockEntity(center.below(2));
            check(core instanceof CollectorMemoryCoreBlockEntity
                            && CollectorAutocraftSpire.ready((CollectorMemoryCoreBlockEntity)core)
                            && level.getBlockState(center.west()).is(MDKCosmetic.COLLECTOR_LINK.get())
                            && level.getBlockState(center.below(2).relative(Direction.WEST,5)).isAir(),
                    "The packet builds connected spires with an entrance facing the operator");
            server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL);
        });
        context.waitFor(client -> !screen(client).getMenu().isAdmin());
        context.waitTicks(2);
        context.runOnClient(client -> {
            click(client,424,299);
            check(!adminOpen(screen(client)),"The entry disappears when the player loses eligibility");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_ADMIN_CLIENT_OK: private creative restrictions, rejected forged survival packet, full helper skills, enchanted T4 kit, upgraded spawner and connected structure");
    }

    private static void verifyKit(ServerPlayer player) {
        var items = player.getInventory().items;
        for (var slot : List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
            var armor = items.stream().filter(s -> s.is(CollectorArmorTiers.piece(4,slot))).findFirst().orElseThrow();
            check(level(player,armor,Enchantments.PROTECTION)==4 && level(player,armor,Enchantments.THORNS)==3
                    && level(player,armor,Enchantments.UNBREAKING)==3 && level(player,armor,Enchantments.MENDING)==1,
                    "Tier-four armor has all requested enchantments");
        }
        var sword = items.stream().filter(s -> s.is(MDKCosmetic.COLLECTOR_SWORD.get())).findFirst().orElseThrow();
        check(CollectorSwordProgress.tier(sword)==4 && level(player,sword,Enchantments.SHARPNESS)==5
                && level(player,sword,Enchantments.SWEEPING_EDGE)==3 && level(player,sword,Enchantments.LOOTING)==3
                && level(player,sword,CollectorEssenceDrops.COLLECTOR)==1 && level(player,sword,Enchantments.UNBREAKING)==3
                && level(player,sword,Enchantments.MENDING)==1,"The tier-four sword is upgraded and fully enchanted");
        var tools = items.stream().filter(s -> s.is(MDKCosmetic.COLLECTOR_PICKAXE.get())).toList();
        check(tools.size()==2 && tools.stream().allMatch(tool -> level(player,tool,Enchantments.EFFICIENCY)==5
                && level(player,tool,Enchantments.UNBREAKING)==3 && level(player,tool,Enchantments.MENDING)==1)
                && tools.stream().anyMatch(tool -> level(player,tool,Enchantments.FORTUNE)==3)
                && tools.stream().anyMatch(tool -> level(player,tool,Enchantments.SILK_TOUCH)==1),
                "Both multitools have the respective enchantments");
    }

    private static void verifySpawner(ServerPlayer player) {
        var stack = player.getInventory().items.stream().filter(s -> s.is(CollectorSpawnerRegistry.ITEM.get()))
                .findFirst().orElseThrow();
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        int[] purchased = data.getIntArray("Purchased"), values = data.getIntArray("Values");
        check(purchased.length == CollectorSpawnerCatalog.UPGRADES.length && values.length == purchased.length,
                "The stack stores all spawner upgrades");
        for (int i=0;i<purchased.length;i++) check(purchased[i]==CollectorSpawnerCatalog.max(i) && values[i]==purchased[i],
                "Spawner purchase and value are both at their cap");
    }

    private static int level(ServerPlayer player,ItemStack stack,ResourceKey<Enchantment> enchantment) {
        var holder = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(enchantment);
        return EnchantmentHelper.getItemEnchantmentLevel(holder,stack);
    }

    private static CollectorEquipmentScreen screen(Minecraft client) {
        return (CollectorEquipmentScreen)client.screen;
    }

    private static boolean adminOpen(CollectorEquipmentScreen screen) {
        try {
            var field = CollectorEquipmentScreen.class.getDeclaredField("admin");
            field.setAccessible(true);
            var overlay = field.get(screen);
            var method = overlay.getClass().getDeclaredMethod("isOpen");
            method.setAccessible(true);
            return (boolean)method.invoke(overlay);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    static boolean click(Minecraft client,int x,int y) {
        var screen = screen(client);
        int w = CollectorEquipmentMenu.WIDTH,h = CollectorEquipmentMenu.HEIGHT;
        float scale = Math.max(.25F,Math.min(1F,Math.min((screen.width-12F)/w,(screen.height-12F)/h)));
        double mx = (Math.round((screen.width/scale-w)/2)+x)*scale;
        double my = (Math.round((screen.height/scale-h)/2)+y)*scale;
        boolean consumed = screen.mouseClicked(mx,my,GLFW.GLFW_MOUSE_BUTTON_LEFT);
        screen.mouseReleased(mx,my,GLFW.GLFW_MOUSE_BUTTON_LEFT);
        return consumed;
    }
}
