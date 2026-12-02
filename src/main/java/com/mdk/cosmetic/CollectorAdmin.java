package com.mdk.cosmetic;



import com.mdk.cosmetic.progression.ExpeditionAdmin;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.ArrayList;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.UUID;

import net.minecraft.core.BlockPos;

import net.minecraft.commands.CommandSource;

import net.minecraft.core.Direction;

import net.minecraft.core.component.DataComponents;

import net.minecraft.core.registries.Registries;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.RegistryFriendlyByteBuf;

import net.minecraft.network.chat.Component;

import net.minecraft.network.chat.ComponentUtils;

import net.minecraft.network.chat.contents.TranslatableContents;

import net.minecraft.network.chat.ComponentSerialization;

import net.minecraft.network.codec.StreamCodec;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.minecraft.resources.ResourceKey;

import net.minecraft.resources.Identifier;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.world.item.enchantment.Enchantment;

import net.minecraft.world.item.enchantment.Enchantments;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.phys.AABB;

import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

import com.mdk.cosmetic.platform.Networking;



/** Administrative helpers. The server decides every target, grant, and block position. */

public final class CollectorAdmin {

    public static final int BUILD_EXTRACTOR = 13, BUILD_CROP_FARM = 14, BUILD_TREE_FARM = 15;

    public static final int TARGET_LENGTH = 36;

    private static final int MAX_ROWS = 6000;

    private static final int MAX_PLAYERS = 1000;

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("mdkcosmetic-admin");

    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,

            EquipmentSlot.LEGS, EquipmentSlot.FEET);



    private CollectorAdmin() {}



    public enum Build {

        SOUL("soul", "structure_basic", "collector_soul_storage"),

        MEMORY("memory", "structure_memory", "collector_memory_core"),

        METEOR("meteor", "structure_meteor", "collector_meteor_block"),

        SPIRES("spires", "structure_spires", "collector_autocraft_spire"),

        EXTRACTOR("extractor", "structure_extractor", "collector_extractor"),

        CROP_FARM("crop_farm", "structure_crop_farm", "collector_crop_farm"),

        TREE_FARM("tree_farm", "structure_tree_farm", "collector_tree_farm"),

        PLANT_PRESS("plant_press", "structure_plant_press", "collector_plant_press"),

        WOOD_PRESS("wood_press", "structure_wood_press", "collector_wood_press"),

        GENERATOR("generator", "structure_generator", "collector_geology_generator"),

        COMPRESSOR("compressor", "structure_compressor", "collector_ore_compressor"),

        TANK("tank", "structure_tank", "collector_essence_tank"),

        MONITOR("monitor", "structure_monitor", "collector_monitor"),

        SACRIFICIAL("sacrificial", "structure_sacrificial", "collector_sacrificial_frame"),

        SHIP_DECK("ship_deck", "structure_ship_deck", "collector_ship_helm"),

        INDUSTRY("industry", "structure_industry", "collector_extractor"),

        PEDESTAL("pedestal", "pedestal", "collector_weapon_pedestal"),

        CRUSHER("ore_crusher", "structure_crusher", CollectorGeology.CRUSHER_ID);



        private final String id, label, icon;

        Build(String id, String label, String icon) {

            this.id = id; this.label = label; this.icon = "mdkcosmetic:" + icon;

        }

        public String id() { return id; }

        public Component label() { return Component.translatable("screen.mdkcosmetic.admin." + label); }

        public String icon() { return icon; }

        static Build byId(String id) {

            for (Build option : values()) if (option.id.equals(id)) return option;

            return null;

        }

    }



    public enum Shortcut {

        HELPERS("helpers", 0), WEAPONS("weapons", 5), EFFECTS("effects", 6), ADVANCEMENTS("advancements", 7),

        SPAWNER("spawner", 12), KIT_4("kit_4", 8), KIT_3("kit_3", 9), KIT_2("kit_2", 10), KIT_1("kit_1", 11), SWORD_200("sword_200", 16);

        private final String id;

        private final int action;

        Shortcut(String id, int action) { this.id = id; this.action = action; }

        public String id() { return id; }

        public int action() { return action; }

        public Component label() {

            return action >= 8 && action <= 11 ? Component.translatable("screen.mdkcosmetic.admin.kit", 12 - action)

                    : Component.translatable("screen.mdkcosmetic.admin." + id);

        }

        static Shortcut byId(String id) {

            for (Shortcut option : values()) if (option.id.equals(id)) return option;

            return null;

        }

    }



    public record Action(int menu, int action, String target) implements CustomPacketPayload {

        static final Type<Action> TYPE = new Type<>(CollectorHelpers.id("admin_action"));

        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of((buffer, packet) -> {

            buffer.writeVarInt(packet.menu);

            buffer.writeByte(packet.action);

            buffer.writeUtf(packet.target, TARGET_LENGTH);

        }, buffer -> new Action(buffer.readVarInt(), buffer.readUnsignedByte(), buffer.readUtf(TARGET_LENGTH)));

        @Override public Type<Action> type() { return TYPE; }

    }



    public record CatalogRequest(int menu) implements CustomPacketPayload {

        static final Type<CatalogRequest> TYPE = new Type<>(CollectorHelpers.id("admin_catalog_request"));

        static final StreamCodec<RegistryFriendlyByteBuf, CatalogRequest> CODEC = StreamCodec.of(

                (b, p) -> b.writeVarInt(p.menu), b -> new CatalogRequest(b.readVarInt()));

        @Override public Type<CatalogRequest> type() { return TYPE; }

    }



    public record CatalogSnapshot(int menu, List<CollectorAdminCatalog.Entry> entries,

            List<CollectorAdminCatalog.PlayerId> players) implements CustomPacketPayload {

        static final Type<CatalogSnapshot> TYPE = new Type<>(CollectorHelpers.id("admin_catalog_snapshot"));

        static final StreamCodec<RegistryFriendlyByteBuf, CatalogSnapshot> CODEC = StreamCodec.of((b, p) -> {

            b.writeVarInt(p.menu);

            b.writeVarInt(p.entries.size());

            for (var row : p.entries) {

                b.writeEnum(row.group());

                b.writeUtf(row.id(), CollectorAdminCatalog.ID_LENGTH);

                ComponentSerialization.STREAM_CODEC.encode(b, row.label());

                b.writeUtf(row.icon(), CollectorAdminCatalog.ID_LENGTH);

                b.writeVarInt(row.minimum()); b.writeVarInt(row.maximum()); b.writeVarInt(row.initial());

            }

            b.writeVarInt(p.players.size());

            for (var player : p.players) {

                b.writeUUID(player.uuid());

                b.writeUtf(player.name(), 16);

            }

        }, b -> {

            int menu = b.readVarInt();

            int count = b.readVarInt();

            if (count < 0 || count > MAX_ROWS) throw new io.netty.handler.codec.DecoderException("Admin catalogue size");

            var rows = new ArrayList<CollectorAdminCatalog.Entry>(count);

            for (int i = 0; i < count; i++) rows.add(new CollectorAdminCatalog.Entry(

                    b.readEnum(CollectorAdminCatalog.Group.class), b.readUtf(CollectorAdminCatalog.ID_LENGTH),

                    ComponentSerialization.STREAM_CODEC.decode(b), b.readUtf(CollectorAdminCatalog.ID_LENGTH),

                    b.readVarInt(), b.readVarInt(), b.readVarInt()));

            int playerCount = b.readVarInt();

            if (playerCount < 0 || playerCount > MAX_PLAYERS) throw new io.netty.handler.codec.DecoderException("Admin player count");

            var players = new ArrayList<CollectorAdminCatalog.PlayerId>(playerCount);

            for (int i = 0; i < playerCount; i++) players.add(new CollectorAdminCatalog.PlayerId(b.readUUID(), b.readUtf(16)));

            return new CatalogSnapshot(menu, List.copyOf(rows), List.copyOf(players));

        });

        @Override public Type<CatalogSnapshot> type() { return TYPE; }

    }



    public record Grant(int menu, String target, CollectorAdminCatalog.Group group, String id, int amount) implements CustomPacketPayload {

        static final Type<Grant> TYPE = new Type<>(CollectorHelpers.id("admin_catalog_grant"));

        static final StreamCodec<RegistryFriendlyByteBuf, Grant> CODEC = StreamCodec.of((b, p) -> {

            b.writeVarInt(p.menu); b.writeUtf(p.target, TARGET_LENGTH); b.writeEnum(p.group);

            b.writeUtf(p.id, CollectorAdminCatalog.ID_LENGTH); b.writeVarInt(p.amount);

        }, b -> new Grant(b.readVarInt(), b.readUtf(TARGET_LENGTH), b.readEnum(CollectorAdminCatalog.Group.class),

                b.readUtf(CollectorAdminCatalog.ID_LENGTH), b.readVarInt()));

        @Override public Type<Grant> type() { return TYPE; }

    }



    public record Probe(int menu, String target, CollectorAdminCatalog.Group group, String id) implements CustomPacketPayload {

        static final Type<Probe> TYPE = new Type<>(CollectorHelpers.id("admin_probe"));

        static final StreamCodec<RegistryFriendlyByteBuf, Probe> CODEC = StreamCodec.of((b, p) -> {

            b.writeVarInt(p.menu); b.writeUtf(p.target, TARGET_LENGTH); b.writeEnum(p.group);

            b.writeUtf(p.id, CollectorAdminCatalog.ID_LENGTH);

        }, b -> new Probe(b.readVarInt(), b.readUtf(TARGET_LENGTH), b.readEnum(CollectorAdminCatalog.Group.class),

                b.readUtf(CollectorAdminCatalog.ID_LENGTH)));

        @Override public Type<Probe> type() { return TYPE; }

    }



    public record Reading(Probe request, Component value) implements CustomPacketPayload {

        static final Type<Reading> TYPE = new Type<>(CollectorHelpers.id("admin_reading"));

        static final StreamCodec<RegistryFriendlyByteBuf, Reading> CODEC = StreamCodec.composite(

                Probe.CODEC, Reading::request, ComponentSerialization.STREAM_CODEC, Reading::value, Reading::new);

        @Override public Type<Reading> type() { return TYPE; }

    }



    public static boolean available(Player player) {

        if (!(player instanceof ServerPlayer actor)) return false;

        var server = actor.level().getServer();

        var list = server.getPlayerList();

        if (server.isSingleplayer() && !server.isPublished() && list.getPlayerCount() <= 1

                && server.isSingleplayerOwner(new net.minecraft.server.players.NameAndId(actor.getGameProfile()))) return actor.isCreative();

        return list.isOp(new net.minecraft.server.players.NameAndId(actor.getGameProfile()));

    }



    static void register(RegisterPayloadHandlersEvent event) {

        CollectorGameSettings.register(event);

        var registrar = event.registrar("3");

        registrar.playToServer(Action.TYPE,Action.CODEC,(packet,context) -> {

            if (context.player() instanceof ServerPlayer actor) handle(actor,packet);

        });

        registrar.playToServer(CatalogRequest.TYPE, CatalogRequest.CODEC, (packet, context) -> {

            if (!(context.player() instanceof ServerPlayer actor) || !open(actor, packet.menu)) return;

            var rows = CollectorAdminCatalog.entries(actor.level().getServer()).stream()

                    .filter(row -> row.id().length() <= CollectorAdminCatalog.ID_LENGTH && row.icon().length() <= CollectorAdminCatalog.ID_LENGTH)

                    .limit(MAX_ROWS).toList();

            var players = actor.level().getServer().getPlayerList().getPlayers().stream().limit(MAX_PLAYERS)

                    .map(player -> new CollectorAdminCatalog.PlayerId(player.getUUID(), player.getGameProfile().name())).toList();

            Networking.sendToPlayer(actor, new CatalogSnapshot(packet.menu, rows, players));

        });

        registrar.playToClient(CatalogSnapshot.TYPE, CatalogSnapshot.CODEC, (packet, context) ->

                com.mdk.cosmetic.client.CollectorAdminOverlay.receive(packet));

        registrar.playToServer(Probe.TYPE, Probe.CODEC, (packet, context) -> {

            if (context.player() instanceof ServerPlayer actor && open(actor, packet.menu)) readFor(actor, packet);

        });

        registrar.playToClient(Reading.TYPE, Reading.CODEC, (packet, context) ->

                com.mdk.cosmetic.client.CollectorAdminOverlay.receive(packet));

        registrar.playToServer(Grant.TYPE, Grant.CODEC, (packet, context) -> {

            if (context.player() instanceof ServerPlayer actor) handleGrant(actor, packet);

        });

    }



    private static void readFor(ServerPlayer actor, Probe probe) {

        var target = player(actor.level().getServer(), actor, probe.target);

        var value = target == null ? Component.translatable("screen.mdkcosmetic.admin.feedback.player_missing", probe.target)

                : CollectorAdminCatalog.read(target, probe.group, probe.id);

        if (value != null) Networking.sendToPlayer(actor, new Reading(probe, value));

    }



    private static boolean open(ServerPlayer player, int containerId) {

        return available(player) && player.containerMenu instanceof CollectorEquipmentMenu menu

                && menu.containerId == containerId && menu.stillValid(player);

    }



    static void handle(ServerPlayer actor, Action request) {

        if (!open(actor, request.menu)) return;

        int action = request.action;

        if (action >= BUILD_EXTRACTOR && action <= BUILD_TREE_FARM) {

            runBuild(actor, Build.values()[action - BUILD_EXTRACTOR + Build.EXTRACTOR.ordinal()]);

            return;

        }

        if (action >= 1 && action <= 4) {

            runBuild(actor, Build.values()[action - 1]);

            return;

        }

        String name = request.target.strip();

        var target = player(actor.level().getServer(), actor, name);

        if (target == null) { feedback(actor,"player_missing",name); return; }

        if (!applyShortcut(target, action)) return;

        LOG.info("{} executed quick action {} for {}", actor.getGameProfile().name(), action, target.getGameProfile().name());

        feedback(actor,"done",target.getDisplayName());

    }



    static boolean applyShortcut(ServerPlayer target, int action) {

        switch (action) {

            case 0 -> CollectorHelpers.grantAllSkills(target);

            case 5 -> CollectorSwordProgress.remember(target,CollectorSwordProgress.create(4));

            case 6 -> CollectorStyleNetwork.grantAllEffects(target);

            case 7 -> allAdvancements(target);

            case 8,9,10,11 -> grantEquipment(target,12-action);

            case 12 -> deliver(target,maxSpawner());

            case 16 -> {

                var sword = CollectorSwordProgress.create(4);

                for (var branch : CollectorWeaponUpgrades.Branch.values()) CollectorWeaponUpgrades.setLevel(sword, branch, 200);

                for (var skill:PedestalSkills.branches(sword)) PedestalSkills.setLevel(sword,skill,100);

                deliver(target, sword);

                CollectorSwordProgress.remember(target, sword);

            }

            default -> { return false; }

        }

        target.containerMenu.broadcastChanges();

        return true;

    }



    static void handleGrant(ServerPlayer actor, Grant request) {

        if (!open(actor, request.menu)) return;

        if (request.group == CollectorAdminCatalog.Group.WORLD && request.amount == 1) {

            var outcome = locate(actor, request.id);

            report(actor, request, locateReading(actor, request.id, outcome.message()));

            return;

        }

        if (request.group == CollectorAdminCatalog.Group.BUILD) {

            var build = Build.byId(request.id);

            if (build == null || request.amount != 1) { feedback(actor, "invalid_grant", request.id); return; }

            runBuild(actor, build);

            return;

        }

        var target = player(actor.level().getServer(), actor, request.target);

        if (target == null) { feedback(actor, "player_missing", request.target); return; }

        if (request.group == CollectorAdminCatalog.Group.ENCOUNTER && request.amount == 1) {

            var operation = ExpeditionAdmin.operation(request.id);

            if (operation == null) { feedback(actor, "invalid_grant", request.id); return; }

            var outcome = ExpeditionAdmin.invoke(target, operation);

            report(actor, request, outcome.message());

            if (outcome.success() && operation.action() != ExpeditionAdmin.Action.STATE)

                LOG.info("{} ran encounter {} near {} ({})", actor.getGameProfile().name(), request.id, target.getScoreboardName(), target.getUUID());

            return;

        }

        var restriction = CollectorAdminCatalog.recipeRestriction(target, request.group, request.id, request.amount);

        if (restriction != null) {

            actor.sendSystemMessage(restriction);

            report(actor, request, restriction);

            return;

        }

        if (!CollectorAdminCatalog.apply(target, request.group, request.id, request.amount)) {

            feedback(actor, "invalid_grant", request.id);

            return;

        }

        target.containerMenu.broadcastChanges();

        LOG.info("{} applied {} {} ×{} for {} ({})", actor.getGameProfile().name(),

                request.group.id(), request.id, request.amount, target.getGameProfile().name(), target.getUUID());

        feedback(actor, "applied_grant", request.id + " · " + target.getGameProfile().name());

        readFor(actor, new Probe(request.menu, request.target, request.group, request.id));

    }



    private static void report(ServerPlayer actor, Grant request, Component value) {

        Networking.sendToPlayer(actor, new Reading(new Probe(request.menu, request.target, request.group, request.id), value));

    }



    private static Component locateReading(ServerPlayer actor, String id, Component message) {

        if (!(message.getContents() instanceof TranslatableContents located)

                || !located.getKey().equals("commands.locate.structure.success") || located.getArgs().length != 3)

            return message;

        String dimension = ExpeditionAdmin.locateDimension(id);

        if (dimension == null) dimension = actor.level().dimension().identifier().toString();

        return CollectorAdminCatalog.text("locate_result", located.getArgs()[1], located.getArgs()[2]).copy()

                .append("\n").append(CollectorAdminCatalog.text("locate_dimension", dimension));

    }



    static ExpeditionAdmin.Outcome locate(ServerPlayer actor, String id) {

        var key = Identifier.tryParse(id);

        if (!available(actor) || key == null || !key.getNamespace().equals(MDKCosmetic.MOD_ID)

                || !actor.registryAccess().lookupOrThrow(Registries.STRUCTURE).containsKey(key))

            return new ExpeditionAdmin.Outcome(false, CollectorAdminCatalog.text("locate_failed"));



        var output = new LocateOutput(actor);

        try {

            actor.level().getServer().getCommands().getDispatcher().execute(ExpeditionAdmin.locateCommand(key.toString()).substring(1),

                    actor.createCommandSourceStack().withSource(output).withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER));

            return output.message == null ? new ExpeditionAdmin.Outcome(false, CollectorAdminCatalog.text("locate_failed"))

                    : new ExpeditionAdmin.Outcome(true, output.message);

        } catch (CommandSyntaxException error) {

            var message = ComponentUtils.fromMessage(error.getRawMessage());

            actor.sendSystemMessage(message);

            return new ExpeditionAdmin.Outcome(false, message);

        }

    }



    private static final class LocateOutput implements CommandSource {

        private final ServerPlayer actor;

        private Component message;



        private LocateOutput(ServerPlayer actor) { this.actor = actor; }

        @Override public void sendSystemMessage(Component result) { message = result; actor.sendSystemMessage(result); }

        @Override public boolean acceptsSuccess() { return true; }

        @Override public boolean acceptsFailure() { return true; }

        @Override public boolean shouldInformAdmins() { return false; }

    }



    static ServerPlayer player(net.minecraft.server.MinecraftServer server, ServerPlayer self, String target) {

        String value = target.strip();

        if (value.isEmpty() || value.equals("@s")) return self;

        if (value.length() == TARGET_LENGTH) {

            try {

                var uuid = UUID.fromString(value);

                if (uuid.toString().equalsIgnoreCase(value)) return server.getPlayerList().getPlayer(uuid);

            } catch (IllegalArgumentException invalid) {

                return null;

            }

        }

        return server.getPlayerList().getPlayerByName(value);

    }



    static boolean runBuild(ServerPlayer actor, Build choice) {

        var forward = actor.getDirection();

        var front = forward.getOpposite();

        var section = actor.blockPosition();

        BlockPos base;

        BlockPos conflict;

        if (choice.ordinal() <= Build.SPIRES.ordinal()) {

            int variant = choice.ordinal() + 1;

            base = section.relative(forward, 6).above(variant == 1 ? 1 : 2);

            conflict = build(actor.level(), base, front, variant);

            if (conflict == null && actor.level().getBlockEntity(CollectorMemoryStructure.memoryCorePos(base))

                    instanceof CollectorMemoryCoreBlockEntity memory) memory.access().placedBy(actor);

        } else {

            int distance = switch (choice) {

                case TREE_FARM -> 16;

                case INDUSTRY -> 13;

                case CROP_FARM -> 11;

                default -> 8;

            };

            base = section.relative(forward, distance);

            conflict = switch (choice) {

                case PEDESTAL -> CollectorWeaponPedestal.place(actor.level(), base, forward) ? null : base;

                case EXTRACTOR -> CollectorAdminIndustry.extractor(actor, base, forward);

                case INDUSTRY -> CollectorAdminIndustry.industry(actor, base, forward);

                case CROP_FARM, TREE_FARM -> CollectorAdminIndustry.farm(actor, base, front, choice == Build.TREE_FARM);

                default -> CollectorAdminIndustry.build(actor, choice, base, front);

            };

        }

        if (conflict == null) LOG.info("{} placed {} at {}", actor.getGameProfile().name(), choice.id, base.toShortString());

        feedback(actor, conflict == null ? "built" : "occupied", (conflict == null ? base : conflict).toShortString());

        return conflict == null;

    }



    private static void feedback(ServerPlayer player,String key,Object value) {

        player.sendSystemMessage(Component.translatable("screen.mdkcosmetic.admin.feedback."+key,value));

    }



    static BlockPos build(ServerLevel level,BlockPos center,Direction front,int size) {

        var blocks = structure(center,front,size);

        for (var entry : blocks.entrySet()) {

            var pos = entry.getKey();

            if (!clear(level,pos)

                    || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(pos)).isEmpty()) return pos;

        }

        if (size >= 2) for (int y=-2;y<=2;y++) for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {

            if (!CollectorMemoryStructure.isOpenSpace(x,y,z)) continue;

            var pos = center.offset(x,y,z);

            if (!blocks.containsKey(pos) && !clear(level,pos)) return pos;

        }

        for (var entry : blocks.entrySet()) level.setBlockAndUpdate(entry.getKey(),entry.getValue());

        return null;

    }



    private static boolean clear(ServerLevel level,BlockPos pos) {

        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)

                && level.getBlockState(pos).isAir();

    }



    static Map<BlockPos,BlockState> structure(BlockPos center,Direction front,int size) {

        var layout = new LinkedHashMap<BlockPos,BlockState>();

        var casing = MDKCosmetic.COLLECTOR_CASING.get().defaultBlockState();

        for(int y=-1;y<=1;y++) for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++)

            layout.put(center.offset(x,y,z),casing);

        layout.put(center,MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState());

        layout.put(center.relative(front),MDKCosmetic.COLLECTOR_LINK.get().defaultBlockState().setValue(CollectorLinkBlock.FACING,front));

        if (size < 2) return layout;



        var memoryCasing = MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState();

        var meteor = MDKCosmetic.COLLECTOR_METEOR_BLOCK.get().defaultBlockState();

        for(int y=-2;y<=2;y++) for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {

            var pos = center.offset(x,y,z);

            if (CollectorMemoryStructure.isCasing(x,y,z)) layout.put(pos,memoryCasing);

            else if (size >= 3 && Math.abs(y) <= 1) {

                int depth = x*front.getStepX()+z*front.getStepZ();

                int lateral = x*front.getStepZ()+z*front.getStepX();

                if (depth == -2 && Math.abs(lateral) <= 1 || Math.abs(lateral) == 2 && Math.abs(depth) <= 1)

                    layout.put(pos,meteor);

            }

        }

        var base = CollectorMemoryStructure.memoryCorePos(center);

        layout.put(base,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());

        if (size == 4) {

            var spire = MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE.get().defaultBlockState();

            for (var side : List.of(front.getClockWise(),front.getOpposite(),front.getCounterClockWise())) {

                var pos = base.relative(side,5);

                layout.put(pos,spire);

                layout.put(pos.above(),spire.setValue(CollectorAutocraftSpire.PART,CollectorAutocraftSpire.Part.CHAMBER));

                layout.put(pos.above(2),spire.setValue(CollectorAutocraftSpire.PART,CollectorAutocraftSpire.Part.CROWN));

            }

        }

        return layout;

    }



    private static void allAdvancements(ServerPlayer target) {

        for (var holder : target.level().getServer().getAdvancements().getAllAdvancements()) {

            if (!holder.id().getNamespace().equals(MDKCosmetic.MOD_ID)) continue;

            var progress = target.getAdvancements().getOrStartProgress(holder);

            for (String criterion : progress.getRemainingCriteria()) target.getAdvancements().award(holder,criterion);

        }

        CollectorStyleNetwork.sync(target);

    }



    static void grantEquipment(ServerPlayer target,int tier) {

        for (var slot : ARMOR) {

            var armor = new ItemStack(CollectorArmorTiers.piece(tier,slot));

            enchant(target,armor,Enchantments.PROTECTION,4);

            enchant(target,armor,Enchantments.THORNS,3);

            RunicProgression.prepareKit(armor,tier);

            finishEnchantments(target,armor);

        }

        var sword = CollectorSwordProgress.create(tier);

        enchant(target,sword,Enchantments.SHARPNESS,5);

        enchant(target,sword,Enchantments.SWEEPING_EDGE,3);

        enchant(target,sword,Enchantments.LOOTING,3);

        enchant(target,sword,CollectorEssenceDrops.COLLECTOR,1);

        RunicProgression.prepareKit(sword,tier);

        finishEnchantments(target,sword);

        for (boolean silk : new boolean[]{false,true}) {

            var tool = new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get());

            enchant(target,tool,Enchantments.EFFICIENCY,5);

            enchant(target,tool,silk?Enchantments.SILK_TOUCH:Enchantments.FORTUNE,silk?1:3);

            RunicProgression.prepareKit(tool,tier);

            finishEnchantments(target,tool);

        }

        CollectorSwordProgress.remember(target,sword);

    }



    private static void enchant(ServerPlayer player,ItemStack stack,ResourceKey<Enchantment> id,int level) {

        player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(id).ifPresent(holder -> stack.enchant(holder,level));

    }



    private static void finishEnchantments(ServerPlayer target,ItemStack stack) {

        enchant(target,stack,Enchantments.UNBREAKING,3);

        enchant(target,stack,Enchantments.MENDING,1);

        deliver(target,stack);

    }



    static ItemStack maxSpawner() {

        var owned = new CompoundTag();

        for (var entry : CollectorSpawnerCatalog.entries()) owned.putBoolean(entry.id().toString(),true);

        int[] upgrades = new int[CollectorSpawnerCatalog.UPGRADES.length];

        for (int i=0;i<upgrades.length;i++) upgrades[i] = CollectorSpawnerCatalog.max(i);

        return configuredSpawner(owned, upgrades);

    }



    static ItemStack configuredSpawner(CompoundTag owned, int[] upgrades) {

        var item = new ItemStack(CollectorSpawnerRegistry.ITEM.get());

        var data = new CompoundTag();

        int available = 0;

        for (int i=0;i<upgrades.length;i++) if (upgrades[i] > 0) available |= 1 << i;

        data.put("Owned",owned);

        data.putInt("Available",available);

        data.putIntArray("Purchased",upgrades);

        data.putIntArray("Values",upgrades);

        data.putInt("Flags",0);

        item.set(DataComponents.CUSTOM_DATA,CustomData.of(data));

        return item;

    }



    static void deliver(ServerPlayer target,ItemStack stack) {

        target.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);

    }

}

