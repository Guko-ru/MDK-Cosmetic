package com.mdk.cosmetic;

import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

/** Sends poses only after a native world interaction or inventory transfer has taken effect. */
public final class CollectorInteractionMotion {
    public enum Motion {
        CHEST_OPEN, BARREL_OPEN, ENDER_CHEST_OPEN, SHULKER_OPEN,
        FURNACE_OPEN, FURNACE_FUEL, FURNACE_SMELT_INPUT, FURNACE_TAKE,
        CRAFT_TABLE, LEVER, BUTTON, DOOR, BED,
        COLLECTOR_MEMORY, COLLECTOR_EXTRACTOR, COLLECTOR_PIPE, COLLECTOR_FARM,
        COLLECTOR_SPAWNER, COLLECTOR_MONITOR, COLLECTOR_CONTROL, COLLECTOR_MACHINE, COLLECTOR_FUEL
    }

    public record Action(UUID actor, Motion motion, InteractionHand hand, ResourceLocation dimension, UUID ship,
                         Vec3 anchor, long start, int revision, Item prop) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "interaction_pose"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of((out, action) -> {
            out.writeUUID(action.actor);
            out.writeEnum(action.motion);
            out.writeEnum(action.hand);
            out.writeResourceLocation(action.dimension);
            out.writeBoolean(action.ship != null);
            if (action.ship != null) out.writeUUID(action.ship);
            out.writeDouble(action.anchor.x);
            out.writeDouble(action.anchor.y);
            out.writeDouble(action.anchor.z);
            out.writeVarLong(action.start);
            out.writeVarInt(action.revision);
            out.writeVarInt(action.prop == null ? -1 : BuiltInRegistries.ITEM.getId(action.prop));
        }, in -> new Action(in.readUUID(), in.readEnum(Motion.class), in.readEnum(InteractionHand.class),
                in.readResourceLocation(), in.readBoolean() ? in.readUUID() : null,
                new Vec3(in.readDouble(), in.readDouble(), in.readDouble()), in.readVarLong(), in.readVarInt(),
                readProp(in)));

        private static Item readProp(RegistryFriendlyByteBuf in) {
            int id = in.readVarInt();
            return id < 0 ? null : BuiltInRegistries.ITEM.byId(id);
        }

        @Override public Type<Action> type() { return TYPE; }
    }

    private record Target(ServerLevel level, ServerLevel realLevel, BlockPos at, BlockState before, BlockHitResult hit,
                          CollectorShipWorkshop ship, Motion motion, InteractionHand hand, int tick) {}
    private record OpenMenu(AbstractContainerMenu menu, Target target) {}
    private static final class PlayerMotion {
        Target candidate;
        OpenMenu open;
        Action last;
        int revision;
    }

    public record SlotChange(int fuel, Item fuelType, int input, Item inputType, int result, Item resultType) {}

    private static final Map<ServerPlayer, PlayerMotion> PLAYERS = new WeakHashMap<>();

    private CollectorInteractionMotion() {}

    public static void register(BusGroup bus) {
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> event.registrar("1")
                .playToClient(Action.TYPE, Action.CODEC, (action, context) ->
                        com.mdk.cosmetic.client.eyes.BodyInteractions.receive(action)));
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener(Priority.HIGHEST, CollectorInteractionMotion::aimed);
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener(CollectorInteractionMotion::unclicked);
        net.minecraftforge.event.entity.player.PlayerContainerEvent.Open.BUS.addListener(CollectorInteractionMotion::opened);
        net.minecraftforge.event.entity.player.PlayerContainerEvent.Close.BUS.addListener(CollectorInteractionMotion::closed);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorInteractionMotion::updated);
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) PLAYERS.remove(player);
        });
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener((PlayerEvent.Clone event) -> PLAYERS.remove(event.getOriginal()));
    }

    private static void aimed(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || !player.isAlive() || player.isSpectator() || player.isPassenger() || !enabled(player)) return;
        var existing = PLAYERS.get(player);
        if (existing != null) existing.candidate = null;
        BlockPos at = event.getPos().immutable();
        if (!level.hasChunkAt(at)) return;
        var before = level.getBlockState(at);
        var motion = motion(before);
        if (motion == null) return;
        var ship = CollectorShipWorkshop.at(level, at);
        var realLevel = ship == null ? level : ship.world();
        if (realLevel == null) return;
        PLAYERS.computeIfAbsent(player, ignored -> new PlayerMotion()).candidate = new Target(level, realLevel, at, before,
                event.getHitVec(), ship, motion, event.getHand(), player.tickCount);
    }

    private static void opened(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var state = PLAYERS.get(player);
        if (state == null || state.candidate == null) return;
        var target = state.candidate;
        if (player.tickCount - target.tick() > 2 || !matches(event.getContainer(), target.motion())) return;
        state.candidate = null;
        state.open = new OpenMenu(event.getContainer(), target);
        publish(player, state, target, target.motion());
    }

    private static void unclicked(PlayerInteractEvent.RightClickBlock event, boolean canceled) {
        if (canceled && event.getEntity() instanceof ServerPlayer player) {
            var state = PLAYERS.get(player);
            if (state != null) state.candidate = null;
        }
    }

    private static void closed(PlayerContainerEvent.Close event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var state = PLAYERS.get(player);
        if (state != null && state.open != null && state.open.menu() == event.getContainer()) state.open = null;
    }

    static void confirmedPanel(ServerPlayer player, Motion motion) {
        var state = PLAYERS.get(player);
        if (state == null || state.candidate == null || state.candidate.motion() != motion) return;
        var target = state.candidate;
        if (player.tickCount - target.tick() > 2) return;
        state.candidate = null;
        publish(player, state, target, motion);
    }

    public static void confirmedBedTouch(ServerPlayer player) {
        if (player.isAlive() && !player.isSleeping()) confirmedPanel(player, Motion.BED);
    }

    static void confirmedShipControl(ServerPlayer player, CollectorShipWorkshop ship, BlockHitResult hit, InteractionHand hand) {
        if (player.isPassenger() || !enabled(player)) return;
        var pos = hit.getBlockPos();
        var state = PLAYERS.computeIfAbsent(player, ignored -> new PlayerMotion());
        var target = new Target(ship.level(), ship.world(), pos, ship.level().getBlockState(pos), hit,
                ship, Motion.COLLECTOR_CONTROL, hand, player.tickCount);
        publish(player, state, target, target.motion());
    }

    private static boolean enabled(ServerPlayer player) {
        return BodyNetwork.enabled(player, Feature.BODY) && BodyNetwork.enabled(player, Feature.BLOCK_ACTIONS);
    }

    private static void updated(PlayerTickEvent.Post event) {
        if (!(event.player() instanceof ServerPlayer player)) return;
        var state = PLAYERS.get(player);
        if (state == null || state.candidate == null) return;
        var target = state.candidate;
        if (player.tickCount - target.tick() > 2) {
            state.candidate = null;
            return;
        }
        var property = switch (target.motion()) {
            case LEVER, BUTTON -> BlockStateProperties.POWERED;
            case DOOR -> BlockStateProperties.OPEN;
            default -> null;
        };
        if (property == null || !target.level().hasChunkAt(target.at())) return;
        var current = target.level().getBlockState(target.at());
        if (current.getBlock() == target.before().getBlock() && current.hasProperty(property)
                && target.before().getValue(property) != current.getValue(property)) {
            state.candidate = null;
            publish(player, state, target, target.motion());
        }
    }

    private static boolean matches(AbstractContainerMenu menu, Motion motion) {
        return switch (motion) {
            case CHEST_OPEN, BARREL_OPEN, ENDER_CHEST_OPEN -> menu instanceof ChestMenu;
            case SHULKER_OPEN -> menu instanceof ShulkerBoxMenu;
            case FURNACE_OPEN -> menu instanceof AbstractFurnaceMenu;
            case CRAFT_TABLE -> menu instanceof CraftingMenu;
            case COLLECTOR_MEMORY -> menu instanceof CollectorLinkMenu || menu instanceof CollectorMemoryMenu;
            case COLLECTOR_EXTRACTOR -> menu instanceof CollectorExtractorMenu;
            case COLLECTOR_FARM -> menu instanceof CollectorFarmMenu;
            case COLLECTOR_SPAWNER -> menu instanceof CollectorSpawnerMenu;
            case COLLECTOR_MACHINE -> menu instanceof CollectorGeologyMenu || menu instanceof CollectorLiquidProcessorMenu
                    || menu instanceof CollectorRecyclerMenu || menu instanceof CollectorTransferMenu || menu instanceof EssenceWorktableMenu;
            case LEVER, BUTTON, DOOR, BED, COLLECTOR_PIPE, FURNACE_FUEL, FURNACE_SMELT_INPUT,
                    FURNACE_TAKE, COLLECTOR_FUEL, COLLECTOR_MONITOR, COLLECTOR_CONTROL -> false;
        };
    }

    public static Motion motion(BlockState state) {
        var block = state.getBlock();
        if (block instanceof EnderChestBlock) return Motion.ENDER_CHEST_OPEN;
        if (block instanceof ChestBlock) return Motion.CHEST_OPEN;
        if (block instanceof BarrelBlock) return Motion.BARREL_OPEN;
        if (block instanceof ShulkerBoxBlock) return Motion.SHULKER_OPEN;
        if (block instanceof AbstractFurnaceBlock) return Motion.FURNACE_OPEN;
        if (block instanceof LeverBlock) return Motion.LEVER;
        if (block instanceof ButtonBlock) return Motion.BUTTON;
        if (block instanceof DoorBlock || block instanceof TrapDoorBlock) return Motion.DOOR;
        if (block instanceof BedBlock) return Motion.BED;
        if (state.is(Blocks.CRAFTING_TABLE)) return Motion.CRAFT_TABLE;
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (!id.getNamespace().equals(MDKCosmetic.MOD_ID)) return null;
        var path = id.getPath();
        if (path.endsWith("_mystery_button")) return Motion.BUTTON;
        if (path.endsWith("_mystery_door") || path.endsWith("_mystery_trapdoor")) return Motion.DOOR;
        return switch (path) {
            case "collector_link", "collector_memory_core", "collector_soul_storage", "collector_memory_casing",
                    "collector_casing", "collector_meteor_block" -> Motion.COLLECTOR_MEMORY;
            case "collector_extractor", "collector_extract_casing" -> Motion.COLLECTOR_EXTRACTOR;
            case "collector_essence_pipe", "collector_essence_tank", "collector_essence_tank_glass" -> Motion.COLLECTOR_PIPE;
            case "collector_crop_farm", "collector_tree_farm", "collector_farm_casing" -> Motion.COLLECTOR_FARM;
            case "collector_spawner", "empty_spawner" -> Motion.COLLECTOR_SPAWNER;
            case "collector_monitor" -> Motion.COLLECTOR_MONITOR;
            case "collector_ship_control", "collector_ship_helm" -> Motion.COLLECTOR_CONTROL;
            case "essence_worktable", "essence_worktable_upper", "collector_recycler", "collector_import_bus", "collector_export_bus",
                    "collector_geology_generator", "collector_geology_casing", "collector_ore_compressor", "collector_ore_crusher", "collector_plant_press",
                    "collector_plant_press_casing", "collector_wood_press", "collector_wood_press_casing" -> Motion.COLLECTOR_MACHINE;
            default -> null;
        };
    }

    public static Direction operatingFace(BlockState state, BlockHitResult hit) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        if (state.hasProperty(BlockStateProperties.FACING)) return state.getValue(BlockStateProperties.FACING);
        return hit.getDirection();
    }

    private static Vec3 anchor(Target target, Motion motion) {
        var face = operatingFace(target.before(), target.hit());
        var middle = Vec3.atCenterOf(target.at());
        if (motion == Motion.CHEST_OPEN && target.before().hasProperty(ChestBlock.TYPE)
                && target.before().getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
            middle = middle.relative(ChestBlock.getConnectedDirection(target.before()), .5);
        }
        return switch (motion) {
            case CHEST_OPEN, ENDER_CHEST_OPEN -> middle.relative(face, .4625).add(0, .3125, 0);
            case BARREL_OPEN, SHULKER_OPEN -> middle.relative(face, .502);
            case FURNACE_OPEN -> middle.relative(face, .502).add(0, .27, 0);
            case FURNACE_FUEL, COLLECTOR_FUEL -> middle.relative(face, .503).add(0, -.17, 0);
            case FURNACE_SMELT_INPUT, FURNACE_TAKE -> middle.relative(face, .503).add(0, .04, 0);
            case CRAFT_TABLE -> middle.add(0, .502, 0);
            default -> target.hit().getLocation().relative(target.hit().getDirection(), .014);
        };
    }

    private static void publish(ServerPlayer player, PlayerMotion state, Target target, Motion motion) {
        publish(player, state, target, motion, null);
    }

    private static void publish(ServerPlayer player, PlayerMotion state, Target target, Motion motion, Item prop) {
        if (!enabled(player)) return;
        Vec3 point = anchor(target, motion);
        var ship = target.ship();
        if (ship != null && CollectorShipWorkshop.at(target.level(), target.at()) != ship) return;
        long now = target.realLevel().getGameTime();
        if (state.last != null && state.last.motion() == motion && state.last.prop() == prop && now - state.last.start() < 5) return;
        if (ship != null) point = point.subtract(Vec3.atCenterOf(ship.pos(BlockPos.ZERO)));
        var action = new Action(player.getUUID(), motion, target.hand(), target.realLevel().dimension().location(),
                ship == null ? null : ship.identity(), point, now, ++state.revision, prop);
        state.last = action;
        if (player.connection != null && com.mdk.cosmetic.platform.ForgePayloads.available(player.connection.getConnection(), Action.TYPE)) {
            CollectorShipInteraction.outside(() -> {
                ForgePayloads.sendToPlayersTrackingEntityAndSelf(player, action);
                return null;
            });
        }
    }

    private static int fuelSlot(AbstractContainerMenu menu) {
        if (menu instanceof AbstractFurnaceMenu || menu instanceof CollectorGeologyMenu || menu instanceof CollectorLiquidProcessorMenu) return 1;
        return menu instanceof CollectorExtractorMenu ? CollectorExtractor.FUEL : -1;
    }

    /** A token is cheap to sample and describes the authoritative slots before a real container packet. */
    public static SlotChange beforeClick(ServerPlayer player, AbstractContainerMenu menu) {
        var state = PLAYERS.get(player);
        if (state == null || state.open == null || state.open.menu() != menu) return null;
        int slot = fuelSlot(menu);
        if (slot < 0) return null;
        var fuel = menu.getSlot(slot).getItem();
        var input = menu.getSlot(0).getItem();
        var result = menu instanceof AbstractFurnaceMenu ? menu.getSlot(2).getItem() : ItemStack.EMPTY;
        return new SlotChange(fuel.getCount(), fuel.getItem(), input.getCount(), input.getItem(), result.getCount(), result.getItem());
    }

    public static void afterClick(ServerPlayer player, AbstractContainerMenu menu, SlotChange before) {
        if (before == null) return;
        var state = PLAYERS.get(player);
        if (state == null || state.open == null || state.open.menu() != menu) return;
        var target = state.open.target();
        int fuel = fuelSlot(menu);
        ItemStack stack = menu.getSlot(fuel).getItem();
        if (!stack.isEmpty() && (stack.getCount() > before.fuel() || stack.getItem() != before.fuelType())) {
            publish(player, state, target, menu instanceof AbstractFurnaceMenu ? Motion.FURNACE_FUEL : Motion.COLLECTOR_FUEL,
                    stack.getItem());
        } else if (menu instanceof AbstractFurnaceMenu) {
            var input = menu.getSlot(0).getItem();
            if (!input.isEmpty() && (input.getCount() > before.input() || input.getItem() != before.inputType())) {
                publish(player, state, target, Motion.FURNACE_SMELT_INPUT, input.getItem());
            } else if (menu.getSlot(2).getItem().getCount() < before.result()) {
                publish(player, state, target, Motion.FURNACE_TAKE, before.resultType());
            }
        }
    }
}
