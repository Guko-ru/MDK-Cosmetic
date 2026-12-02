package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;




public final class CollectorSacrificialFrameBlockEntity extends BlockEntity {

    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,

            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "sacrificial_field"));

    private static final WeakHashMap<LivingEntity, Long> LAST_HIT = new WeakHashMap<>();

    private static final ThreadLocal<Strike> ACTIVE_STRIKE = new ThreadLocal<>();

    private static final int BUFFER_LIMIT = 256;

    private record Strike(CollectorSacrificialFrameBlockEntity frame, LivingEntity victim, DamageSource source) {}



    private final CollectorTransferLink link = new CollectorTransferLink();

    private final List<ItemStack> buffer = new ArrayList<>();

    private int size, kills;

    private int awardAt = 2;



    CollectorSacrificialFrameBlockEntity(BlockPos pos, BlockState state) {

        super(CollectorSacrificialFrame.ENTITY.get(), pos, state);

    }



    public CollectorSacrificialFrame.Ring ring() {

        return size < 3 ? null : new CollectorSacrificialFrame.Ring(worldPosition,

                getBlockState().getValue(HorizontalDirectionalBlock.FACING), size);

    }



    void activate(ServerLevel server, CollectorSacrificialFrame.Ring ring) {

        size = ring.size();

        server.setBlock(worldPosition, getBlockState().setValue(HorizontalDirectionalBlock.FACING, ring.forward()),

                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);

        sync(server);

    }



    boolean mayConfigure(ServerPlayer player) {

        if (!link.linked()) return true;

        var destination = link.followingShip(player.level().getServer());

        return link.boundBy(player.getUUID())

                || destination != null && destination.access().permits(player, CollectorMemoryAccess.STORAGE);

    }



    void bind(CollectorMemoryCoreBlockEntity core, ServerPlayer player) {

        link.bind(core, player.getUUID());

        setChanged();

    }



    void tick(ServerLevel level) {

        long phase = level.getGameTime() + worldPosition.asLong();

        if (size < 3 && buffer.isEmpty() && phase % 10 != 0) return;

        var ship = CollectorShipWorkshop.at(level, worldPosition);

        if (CollectorShipWorkshop.DIMENSION.equals(level.dimension()) && (ship == null || ship.world() == null)) return;

        if (phase % 20 == 0 && !buffer.isEmpty()) flush();

        var ring = ring();

        if (ring == null) {

            if (phase % 10 != 0) return;

            var candidate = CollectorSacrificialFrame.findFromCorner(level, worldPosition);

            if (candidate == null || CollectorSacrificialFrame.controlled(level, candidate)) return;

            activate(level, candidate);

            ring = candidate;

        } else if (phase % 5 == 0 && !ring.valid(level)) {

            size = 0;

            sync(level);

            return;

        }

        damageOccupants(level, ship, ring.interior());

    }



    private void damageOccupants(ServerLevel level, CollectorShipWorkshop ship, AABB local) {

        // The one-block hazard follows the rotating hull. The search extends below it for falling mobs.

        ServerLevel world = ship == null ? level : ship.world();

        var search = ship == null ? local : ship.bounds(local);

        var targets = world.getEntitiesOfClass(LivingEntity.class, search.inflate(.4, 0, .4).expandTowards(0, -4, 0),

                target -> target.isAlive() && !target.isSpectator());

        if (targets.isEmpty()) return;

        CollectorShipDeck.Frame moving = ship == null ? null : new CollectorShipDeck.Frame(ship.shipPose(),

                List.of(local.move(Vec3.atCenterOf(ship.core()).scale(-1))));

        long now = world.getGameTime();

        for (var target : targets) {

            if (now < LAST_HIT.getOrDefault(target, Long.MIN_VALUE) + 20) continue;

            if (!touches(target, local, moving)) continue;

            var damage = new DamageSource(world.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DAMAGE));

            var previous = ACTIVE_STRIKE.get();

            ACTIVE_STRIKE.set(new Strike(this, target, damage));

            try {

                if (target.hurtOrSimulate(damage, 40)) LAST_HIT.put(target, now);

            } finally {

                if (previous == null) ACTIVE_STRIKE.remove(); else ACTIVE_STRIKE.set(previous);

            }

        }

    }



    private static boolean touches(LivingEntity target, AABB local, CollectorShipDeck.Frame moving) {

        var body = target.getBoundingBox();

        if (moving == null ? local.intersects(body) : moving.intersects(body)) return true;

        var traveled = target.position().subtract(new Vec3(target.xo, target.yo, target.zo));

        if (traveled.y >= 0 || traveled.lengthSqr() > 20) return false;

        var previous = body.move(traveled.scale(-1));

        if (moving != null) {

            return moving.intersects(previous) || moving.resolve(previous, traveled, 0).distanceToSqr(traveled) > 1e-8;

        }

        return local.intersects(previous) || local.inflate(body.getXsize() * .5, 0, body.getZsize() * .5)

                .clip(previous.getCenter().add(0, -body.getYsize() * .5, 0),

                        body.getCenter().add(0, -body.getYsize() * .5, 0)).isPresent();

    }



    static void collectDrops(LivingDropsEvent event) {

        var strike = ACTIVE_STRIKE.get();

        var victim = event.getEntity();

        if (strike == null || strike.victim() != victim || event.getSource() != strike.source()) return;

        var frame = strike.frame();

        if (victim instanceof Mob) {

            if (++frame.kills >= frame.awardAt) {

                frame.kills = 0;

                frame.awardAt = 2 + victim.getRandom().nextInt(2);

                var shard = new ItemEntity(victim.level(), victim.getX(), victim.getY(), victim.getZ(),

                        new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));

                event.getDrops().add(shard);

            }

            frame.setChanged();

        }

        var core = frame.destination();

        for (var iterator = event.getDrops().iterator(); iterator.hasNext();) {

            var drop = iterator.next();

            var stack = drop.getItem();

            if (core != null) stack.shrink(core.deposit(stack));

            if (!stack.isEmpty() && frame.link.linked()) frame.enqueue(stack);

            if (stack.isEmpty()) iterator.remove();

        }

    }



    private CollectorMemoryCoreBlockEntity destination() {

        var core = link.followingShip(level.getServer());

        return core != null && core.automationReady() ? core : null;

    }



    private void enqueue(ItemStack remainder) {

        for (var stack : buffer) {

            if (!ItemStack.isSameItemSameComponents(stack, remainder)) continue;

            int accepted = Math.min(remainder.getCount(), stack.getMaxStackSize() - stack.getCount());

            if (accepted <= 0) continue;

            stack.grow(accepted);

            remainder.shrink(accepted);

            setChanged();

            if (remainder.isEmpty()) return;

        }

        while (!remainder.isEmpty() && buffer.size() < BUFFER_LIMIT) {

            buffer.add(remainder.split(remainder.getMaxStackSize()));

            setChanged();

        }

    }



    private void flush() {

        var core = destination();

        if (core == null) return;

        boolean changed = false;

        for (var iterator = buffer.iterator(); iterator.hasNext();) {

            var stack = iterator.next();

            int accepted = core.deposit(stack);

            if (accepted == 0) continue;

            changed = true;

            stack.shrink(accepted);

            if (stack.isEmpty()) iterator.remove();

        }

        if (changed) setChanged();

    }



    void dropBuffer(ServerLevel level) {

        var ship = CollectorShipWorkshop.at(level, worldPosition);

        var at = Vec3.atCenterOf(worldPosition);

        if (ship != null && ship.world() != null) {

            level = ship.world();

            at = ship.worldPosition(at);

        }

        for (var stack : buffer) level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, stack));

        buffer.clear();

    }



    private void sync(ServerLevel level) {

        setChanged();

        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);

    }



    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registry = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();


        super.saveAdditional(output);

        tag.putInt("RingSize", size);

        tag.putInt("Kills", kills);

        tag.putInt("AwardAt", awardAt);

        tag.put("SacrificialLink", link.save());

        var contents = new ListTag();

        for (var stack : buffer) contents.add(com.mdk.cosmetic.platform.StackNbt.save(stack, registry));

        tag.put("Buffer", contents);

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }



    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registry = input.lookup();


        super.loadAdditional(input);

        size = Math.clamp(tag.getIntOr("RingSize", 0), 0, 12);

        awardAt = Math.clamp(tag.getIntOr("AwardAt", 0), 2, 3);

        kills = Math.clamp(tag.getIntOr("Kills", 0), 0, awardAt - 1);

        link.load(tag.getCompoundOrEmpty("SacrificialLink"));

        buffer.clear();

        for (var value : tag.getListOrEmpty("Buffer")) {

            if (buffer.size() == BUFFER_LIMIT) break;

            { var stack = com.mdk.cosmetic.platform.StackNbt.parse(registry, value); if (!stack.isEmpty()) buffer.add(stack); }

        }

    }



    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registry) {

        var tag = new CompoundTag();

        tag.putInt("RingSize", size);

        return tag;

    }



    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input) {
        var registry = input.lookup();
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);

        size = Math.clamp(tag.getIntOr("RingSize", 0), 0, 12);

    }



    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {

        return ClientboundBlockEntityDataPacket.create(this);

    }

}

