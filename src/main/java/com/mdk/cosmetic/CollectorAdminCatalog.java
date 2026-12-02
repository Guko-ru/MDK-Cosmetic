package com.mdk.cosmetic;

import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Typed administration operations shared by the equipment screen and Brigadier. */
public final class CollectorAdminCatalog {
    public static final int ITEM_LIMIT = 4096;
    public static final int ID_LENGTH = 192;

    public enum Group {
        ITEM, HELPER, EFFECT, ADVANCEMENT, RECIPE, WEAPON, SPAWNER, PROPERTY, ENCHANTMENT, BUILD, WORLD, ENTITY, ENCOUNTER;

        public String id() { return name().toLowerCase(Locale.ROOT); }
        public Component label() { return text("group." + id()); }
    }

    public record Entry(Group group, String id, Component label, String icon, int minimum, int maximum, int initial) {
        public boolean adjustable() { return maximum > minimum; }
    }

    public record PlayerId(UUID uuid, String name) {}

    private record Property(String id, String storage, int min, int max, int initial, boolean flag) {}

    private static final List<Property> PROPERTIES = List.of(
            toggle("t1_water_breathing", "T1WaterBreathing"), toggle("t1_ice_spikes", "T1IceSpikes"),
            toggle("t1_water_walking", "T1WaterWalking"), setting("t1_speed", "T1Speed", 0, 10, 10),
            toggle("night_vision", "NightVision"), toggle("flight", "Flight"), toggle("no_fall", "NoFall"),
            setting("speed", "Speed", 0, 10, 10),
            toggle("t3_night_vision", "T3NightVision"), toggle("t3_flight", "T3Flight"), toggle("t3_no_fall", "T3NoFall"),
            toggle("water_breathing", "T3WaterBreathing"), toggle("auto_feed", "T3AutoFeed"),
            toggle("ice_spikes", "T3IceSpikes"), toggle("ignore_slow", "T3IgnoreSlow"),
            toggle("rays", "T3Rays"), toggle("ray_players", "T3RayPlayers"),
            setting("flight_speed", "T3FlightSpeed", 0, 20, 10), setting("jump", "T3Jump", 1, 8, 1),
            setting("radius", "T3Radius", 1, 20, 10), setting("t3_speed", "T3Speed", 0, 20, 10),
            toggle("t4_night_vision", "T4NightVision"), toggle("t4_flight", "T4Flight"), toggle("t4_no_fall", "T4NoFall"),
            toggle("t4_water_breathing", "T4WaterBreathing"), toggle("t4_auto_feed", "T4AutoFeed"),
            toggle("t4_ice_spikes", "T4IceSpikes"), toggle("t4_ignore_slow", "T4IgnoreSlow"),
            toggle("t4_rays", "T4Rays"), toggle("t4_ray_players", "T4RayPlayers"),
            setting("t4_flight_speed", "T4FlightSpeed", 0, 40, 10), setting("t4_jump", "T4Jump", 1, 8, 1),
            setting("t4_radius", "T4Radius", 1, 20, 10), setting("t4_speed", "T4Speed", 0, 40, 10),
            toggle("t4_lava_vision", "T4LavaVision"), toggle("t4_inferno", "T4Inferno"),
            toggle("t4_inferno_players", "T4InfernoPlayers"), toggle("t4_fire_immunity", "T4FireImmunity"),
            toggle("t4_swim_boost", "T4SwimBoost"), toggle("t4_lava_walk", "T4LavaWalk"),
            toggle("t4_water_walk", "T4WaterWalk"), setting("t4_reach", "T4Reach", 10, 100, 20),
            setting("t4_swim_speed", "T4SwimSpeed", 0, 40, 10),
            toggle("rocket_skin", "RocketSkinUnlocked"), setting("backpack_skin", "BackpackSkin", 0, 8, 0),
            setting("experience", "", 0, 1000, 30));

    private CollectorAdminCatalog() {}

    private static Property toggle(String id, String key) { return new Property(id, key, 0, 1, 1, true); }
    private static Property setting(String id, String key, int min, int max, int initial) {
        return new Property(id, key, min, max, initial, false);
    }

    public static List<Entry> entries(MinecraftServer server) {
        var entries = new ArrayList<>(StaticEntries.ALL);
        for (var advancement : server.getAdvancements().getAllAdvancements()) {
            var id = advancement.id();
            if (!mod(id)) continue;
            var name = advancement.value().display().map(display -> display.title()).orElse(Component.literal(id.getPath()));
            var icon = advancement.value().display().map(display -> BuiltInRegistries.ITEM.getKey(display.icon().create().typeHolder().value()).toString()).orElse("");
            entries.add(new Entry(Group.ADVANCEMENT, id.toString(), name, icon, 1, 1, 1));
        }
        for (var recipe : server.getRecipeManager().getRecipes()) {
            if (!mod(recipe.id().identifier())) continue;
            var product = NativeRecipes.output(recipe.value(), server.overworld());
            var icon = product.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(product.getItem()).toString();
            var label = product.isEmpty() ? Component.literal(recipe.id().identifier().getPath()) : product.getHoverName();
            entries.add(new Entry(Group.RECIPE, recipe.id().identifier().toString(), label, icon, 1, 1, 1));
        }
        var enchantments = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        enchantments.listElements().forEach(holder -> {
            var id = holder.key().identifier();
            entries.add(new Entry(Group.ENCHANTMENT, id.toString(), holder.value().description(),
                    "minecraft:enchanted_book", 1, holder.value().getMaxLevel(), 1));
        });
        server.registryAccess().lookupOrThrow(Registries.STRUCTURE).keySet().stream()
                .filter(CollectorAdminCatalog::mod).forEach(id -> entries.add(new Entry(Group.WORLD, id.toString(),
                        Component.translatableWithFallback("structure." + id.toLanguageKey(), id.getPath()),
                        "minecraft:compass", 1, 1, 1)));
        return entries;
    }

    private static final class StaticEntries {
        static final List<Entry> ALL = create();

        private static List<Entry> create() {
            var entries = new ArrayList<Entry>();
            BuiltInRegistries.ITEM.entrySet().forEach(registration -> {
                var id = registration.getKey().identifier();
                if (mod(id)) entries.add(new Entry(Group.ITEM, id.toString(), registration.getValue().getDefaultInstance().getHoverName(),
                        id.toString(), 1, itemLimit(new ItemStack(registration.getValue())), 1));
            });
            for (int i = 0; i < CollectorHelpers.BRANCHES.length; i++) {
                for (var skill : HelperSkills.nodes(i)) {
                    var name = Component.translatable("screen.mdkcosmetic.helpers." + CollectorHelpers.BRANCHES[i])
                            .append(" · ").append(HelperSkills.title(i, skill.id()));
                    var icon = skill.item() == null ? "minecraft:amethyst_shard" : BuiltInRegistries.ITEM.getKey(skill.item()).toString();
                    entries.add(new Entry(Group.HELPER, CollectorHelpers.BRANCHES[i] + "/" + skill.id(), name, icon, 1, 1, 1));
                }
            }
            for (var effect : CollectorEffectsCatalog.EFFECTS)
                entries.add(new Entry(Group.EFFECT, effect.id(), Component.translatable("screen.mdkcosmetic.style.effect." + effect.id()),
                        "minecraft:amethyst_shard", 1, 1, 1));
            for (int tier = 1; tier <= 4; tier++) {
                entries.add(new Entry(Group.WEAPON, "tier_" + tier, text("sword", tier),
                        armorIcon(CollectorArmorTiers.piece(tier, net.minecraft.world.entity.EquipmentSlot.CHEST)), 1, 1, 1));
                entries.add(new Entry(Group.WEAPON, "kit_" + tier, Component.translatable("screen.mdkcosmetic.admin.kit", tier),
                        armorIcon(CollectorArmorTiers.piece(tier, net.minecraft.world.entity.EquipmentSlot.HEAD)), 1, 1, 1));
            }
            for (var branch : CollectorWeaponUpgrades.Branch.values())
                entries.add(new Entry(Group.WEAPON, "upgrade/" + branch.id(), Component.translatable(branch.key()),
                        "mdkcosmetic:collector_sword", 0, Integer.MAX_VALUE, 1));
            for (var skill : PedestalSkills.Skill.values()) {
                String icon = switch(skill) {
                    case GEO_SCAN, EXCAVATION, DRILL_SPEED -> "collector_pickaxe";
                    case FEAR, ARMOR_LIGHTNING, REPRIEVE -> "collector_helmet"; case TAUNT, INFERNO, AEGIS -> "collector_chestplate";
                    case STONE_STANCE, SECOND_WIND -> "collector_leggings"; case WIND_STEP, AFTERIMAGE -> "collector_boots";
                    default -> "collector_sword";
                };
                entries.add(new Entry(Group.WEAPON,"skill/"+skill.key(),skill.title(),"mdkcosmetic:"+icon,0,Integer.MAX_VALUE,1));
            }
            for (var mob : CollectorSpawnerCatalog.entries())
                entries.add(new Entry(Group.SPAWNER, mob.id().toString(), mob.type().getDescription(),
                        BuiltInRegistries.ITEM.getKey(mob.icon()).toString(), 1, 1, 1));
            for (int index = 0; index < CollectorSpawnerCatalog.UPGRADES.length; index++) {
                String key = CollectorSpawnerCatalog.UPGRADES[index];
                entries.add(new Entry(Group.SPAWNER, "upgrade/" + key,
                        text("spawner_upgrade", Component.translatable("screen.mdkcosmetic.spawner." + key)),
                        "mdkcosmetic:collector_spawner", 1, CollectorSpawnerCatalog.max(index), 1));
            }
            for (var property : PROPERTIES)
                entries.add(new Entry(Group.PROPERTY, property.id, text("property." + property.id), "minecraft:comparator",
                        property.min, property.max, property.initial));
            for (var structure : CollectorAdmin.Build.values())
                entries.add(new Entry(Group.BUILD, structure.id(), structure.label(), structure.icon(), 1, 1, 1));
            for (var actor : ExpeditionAdmin.actors()) {
                var id = net.minecraft.world.entity.EntityType.getKey(actor);
                entries.add(new Entry(Group.ENTITY, id.toString(), actor.getDescription(), id + "_spawn_egg", 1, 1, 1));
            }
            for (var operation : ExpeditionAdmin.operations())
                entries.add(new Entry(Group.ENCOUNTER, operation.id(), operation.label(), operation.icon(), 1, 1, 1));
            return List.copyOf(entries);
        }
    }

    private static String armorIcon(net.minecraft.world.item.Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    static boolean apply(ServerPlayer player, Group group, String id, int amount) {
        if (id.length() > ID_LENGTH || !group.equals(Group.ITEM) && !group.equals(Group.ENCHANTMENT)
                && !group.equals(Group.PROPERTY) && !group.equals(Group.SPAWNER) && !(group == Group.WEAPON && id.startsWith("upgrade/")) && amount != 1) return false;
        var resource = Identifier.tryParse(id);
        return switch (group) {
            case ITEM -> item(player, resource, amount);
            case HELPER -> helper(player, id);
            case EFFECT -> CollectorStyleNetwork.grantEffect(player, id);
            case ADVANCEMENT -> mod(resource) && advancement(player, player.level().getServer().getAdvancements().get(resource));
            case RECIPE -> mod(resource) && player.level().getServer().getRecipeManager().byKey(NativeRecipes.key(resource))
                    .map(recipe -> {
                        if (CollectorRecipeBookPolicy.restriction(player) != null) return false;
                        player.awardRecipes(List.of(recipe));
                        return player.getRecipeBook().contains(recipe.id());
                    }).orElse(false);
            case WEAPON -> weapon(player, id, amount);
            case SPAWNER -> spawner(player, id, resource, amount);
            case PROPERTY -> property(player, id, amount);
            case ENCHANTMENT -> enchantment(player, resource, amount);
            case ENTITY -> mod(resource) && ExpeditionAdmin.spawn(player, resource);
            case BUILD, WORLD, ENCOUNTER -> false;
        };
    }

    /** A reading is fetched for the selected player and row, using the same IDs as a grant. */
    public static Component read(ServerPlayer player, Group group, String id) {
        if (!supportsRead(group) || id.length() > ID_LENGTH) return null;
        var resource = Identifier.tryParse(id);
        return switch (group) {
            case ITEM -> mod(resource) ? BuiltInRegistries.ITEM.getOptional(resource)
                    .map(item -> text("inspect.inventory", player.getInventory().countItem(item))).orElse(null) : null;
            case WEAPON -> {
                var skill = pedestalSkill(id);
                if (skill != null) {
                    var gear=skillItem(player,skill);
                    yield gear.isEmpty()?null:text("inspect.value",PedestalSkills.level(gear,skill));
                }
                var branch = upgradeBranch(id);
                var sword = CollectorSwordProgress.held(player);
                yield branch == null || sword.isEmpty() ? null : text("inspect.value", CollectorWeaponUpgrades.level(sword, branch));
            }
            case PROPERTY -> readProperty(player, id);
            case HELPER -> readSkill(player, id);
            case EFFECT -> CollectorEffectsCatalog.effect(id) == null ? null
                    : text(CollectorStyleNetwork.owns(player, id) ? "inspect.unlocked" : "inspect.locked");
            case ADVANCEMENT -> {
                var holder = mod(resource) ? player.level().getServer().getAdvancements().get(resource) : null;
                yield holder == null ? null : text(player.getAdvancements().getOrStartProgress(holder).isDone()
                        ? "inspect.complete" : "inspect.incomplete");
            }
            case RECIPE -> mod(resource) ? player.level().getServer().getRecipeManager().byKey(NativeRecipes.key(resource))
                    .map(recipe -> {
                        var restriction = CollectorRecipeBookPolicy.restriction(player);
                        return restriction != null ? restriction
                                : text(player.getRecipeBook().contains(recipe.id()) ? "inspect.unlocked" : "inspect.locked");
                    }).orElse(null) : null;
            case ENCHANTMENT -> {
                var enchantment = resource == null ? null : player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                        .get(resource).orElse(null);
                yield enchantment == null ? null : text("inspect.held", net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(enchantment, player.getMainHandItem()));
            }
            case ENCOUNTER -> {
                var operation = ExpeditionAdmin.operation(id);
                yield operation == null ? null : ExpeditionAdmin.read(player, operation);
            }
            default -> null;
        };
    }

    public static boolean supportsRead(Group group) {
        return switch (group) {
            case ITEM, HELPER, EFFECT, ADVANCEMENT, RECIPE, WEAPON, PROPERTY, ENCHANTMENT, ENCOUNTER -> true;
            default -> false;
        };
    }

    private static Component readSkill(ServerPlayer player, String id) {
        int slash = id.indexOf('/');
        if (slash < 1) return null;
        int branch = List.of(CollectorHelpers.BRANCHES).indexOf(id.substring(0, slash));
        if (branch < 0) return null;
        try {
            int node = Integer.parseInt(id.substring(slash + 1));
            if (HelperSkills.node(branch, node) == null) return null;
            return text(HelperSkills.has(CollectorHelpers.data(player), branch, node) ? "inspect.learned" : "inspect.unlearned");
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static Component readProperty(ServerPlayer player, String id) {
        if (id.equals("experience")) return text("inspect.value", player.experienceLevel);
        var option = PROPERTIES.stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
        if (option == null) return null;
        var data = CollectorEquipmentData.tag(player);
        if (!data.contains(option.storage)) return text("inspect.default");
        if (option.flag) return text(data.getBooleanOr(option.storage, false) ? "inspect.on" : "inspect.off");
        return text("inspect.value", data.getInt(option.storage));
    }

    private static boolean item(ServerPlayer player, Identifier id, int amount) {
        if (!mod(id) || amount < 1 || amount > ITEM_LIMIT) return false;
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) return false;
        var prototype = new ItemStack(item);
        if (amount > itemLimit(prototype)) return false;
        while (amount > 0) {
            int part = Math.min(amount, prototype.getMaxStackSize());
            CollectorAdmin.deliver(player, prototype.copyWithCount(part));
            amount -= part;
        }
        return true;
    }

    private static int itemLimit(ItemStack prototype) {
        return Math.min(ITEM_LIMIT, 100 * prototype.getMaxStackSize());
    }

    private static boolean helper(ServerPlayer player, String id) {
        int slash = id.indexOf('/');
        if (slash < 1) return false;
        int node;
        try { node = Integer.parseInt(id.substring(slash + 1)); }
        catch (NumberFormatException invalid) { return false; }
        String name = id.substring(0, slash);
        for (int branch = 0; branch < CollectorHelpers.BRANCHES.length; branch++)
            if (name.equals(CollectorHelpers.BRANCHES[branch])) return CollectorHelpers.grantSkill(player, branch, node);
        return false;
    }

    static boolean advancement(ServerPlayer player, AdvancementHolder advancement) {
        if (advancement == null) return false;
        var progress = player.getAdvancements().getOrStartProgress(advancement);
        for (var criterion : progress.getRemainingCriteria()) player.getAdvancements().award(advancement, criterion);
        CollectorStyleNetwork.sync(player);
        return true;
    }

    private static CollectorWeaponUpgrades.Branch upgradeBranch(String id) {
        for (var branch : CollectorWeaponUpgrades.Branch.values())
            if (id.equals("upgrade/" + branch.id())) return branch;
        return null;
    }

    private static PedestalSkills.Skill pedestalSkill(String id) {
        for (var skill:PedestalSkills.Skill.values()) if (id.equals("skill/"+skill.key())) return skill;
        return null;
    }
    private static ItemStack skillItem(ServerPlayer player, PedestalSkills.Skill skill) {
        for (var slot:java.util.List.of(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                net.minecraft.world.entity.EquipmentSlot.OFFHAND,net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,net.minecraft.world.entity.EquipmentSlot.LEGS,net.minecraft.world.entity.EquipmentSlot.FEET)) {
            var item=player.getItemBySlot(slot);
            if (skill.applies(item)) return item;
        }
        return ItemStack.EMPTY;
    }
    private static boolean weapon(ServerPlayer player, String id, int amount) {
        var skill=pedestalSkill(id);
        if (skill!=null) {
            var gear=skillItem(player,skill);
            int tier=PedestalSkills.tier(gear);
            if (gear.isEmpty() || amount<0 || amount>PedestalSkills.cap(tier) || amount>0 && tier<skill.minTier()) return false;
            PedestalSkills.setLevel(gear,skill,amount);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            return true;
        }
        var branch = upgradeBranch(id);
        if (branch != null) {
            var sword = CollectorSwordProgress.held(player);
            if (sword.isEmpty() || amount < 0) return false;
            CollectorWeaponUpgrades.setLevel(sword, branch, amount);
            player.containerMenu.broadcastChanges();
            return true;
        }
        if (id.length() < 5 || id.length() > 6) return false;
        int tier = id.charAt(id.length() - 1) - '0';
        if (tier < 1 || tier > 4) return false;
        if (id.equals("kit_" + tier)) CollectorAdmin.grantEquipment(player, tier);
        else if (id.equals("tier_" + tier)) {
            var sword = CollectorSwordProgress.create(tier);
            CollectorAdmin.deliver(player, sword);
            CollectorSwordProgress.remember(player, sword);
        } else return false;
        return true;
    }

    private static boolean spawner(ServerPlayer player, String key, Identifier id, int amount) {
        var owned = new CompoundTag();
        var upgrades = new int[CollectorSpawnerCatalog.UPGRADES.length];
        if (key.startsWith("upgrade/")) {
            int index = List.of(CollectorSpawnerCatalog.UPGRADES).indexOf(key.substring(8));
            if (index < 0 || amount < 1 || amount > CollectorSpawnerCatalog.max(index)) return false;
            upgrades[index] = amount;
        } else {
            if (amount != 1 || id == null || CollectorSpawnerCatalog.entries().stream().noneMatch(mob -> mob.id().equals(id))) return false;
            owned.putBoolean(id.toString(), true);
        }
        CollectorAdmin.deliver(player, CollectorAdmin.configuredSpawner(owned, upgrades));
        return true;
    }

    private static boolean property(ServerPlayer player, String id, int amount) {
        var option = PROPERTIES.stream().filter(property -> property.id.equals(id)).findFirst().orElse(null);
        if (option == null || amount < option.min || amount > option.max) return false;
        if (id.equals("experience")) player.setExperienceLevels(amount);
        else {
            if (id.equals("backpack_skin") && !CollectorBackpackSkins.unlocked(player, amount)) return false;
            if (option.flag) CollectorEquipmentData.flag(player, option.storage, amount != 0);
            else CollectorEquipmentData.set(player, option.storage, amount);
            if (id.equals("rocket_skin") && amount == 0 && CollectorBackpackSkins.selected(player) == 4)
                CollectorEquipmentData.set(player, "BackpackSkin", 0);
            if (id.equals("backpack_skin") || id.equals("rocket_skin")) CollectorEquipmentData.syncVisual(player);
        }
        return true;
    }

    private static boolean enchantment(ServerPlayer player, Identifier id, int level) {
        if (id == null || level < 1) return false;
        var registry = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var entry = registry.get(id).orElse(null);
        var stack = player.getMainHandItem();
        if (entry == null || stack.isEmpty() || !entry.value().isSupportedItem(stack) || level > entry.value().getMaxLevel()) return false;
        stack.enchant(entry, level);
        return true;
    }

    private static boolean mod(Identifier id) { return id != null && id.getNamespace().equals(MDKCosmetic.MOD_ID); }

    static Component recipeRestriction(ServerPlayer player, Group group, String id, int amount) {
        if (group != Group.RECIPE || amount != 1 || id.length() > ID_LENGTH) return null;
        var key = Identifier.tryParse(id);
        return mod(key) && player.level().getServer().getRecipeManager().byKey(NativeRecipes.key(key)).isPresent()
                ? CollectorRecipeBookPolicy.restriction(player) : null;
    }

    static Component text(String key, Object... args) {
        return Component.translatable("screen.mdkcosmetic.admin.catalog." + key, args);
    }
}
