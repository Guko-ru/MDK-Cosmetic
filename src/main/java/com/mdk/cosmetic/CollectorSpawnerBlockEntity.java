package com.mdk.cosmetic;

import java.util.Arrays;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.joml.Vector3f;

public final class CollectorSpawnerBlockEntity extends BlockEntity implements MenuProvider {
    static final int ACTIVE = 1, BORDERS = 2, SYMBIOSIS = 4;
    private static final DustParticleOptions VIOLET = new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, .54F, .18F, .91F), 1.2F);
    private UUID identity = UUID.randomUUID();
    private CompoundTag unlocked = new CompoundTag();
    private final int[] purchased = new int[7];
    private final int[] values = new int[7];
    private final int[] species = {-1, -1, -1};
    private final int[] portions = new int[3];
    private int flags = ACTIVE;
    private int available;
    private int chosen = -1;
    private int remaining = 600;
    private boolean ticket;
    private boolean ticketInitialized;
    private boolean running;
    private int burst;
    public double spin, previousSpin;

    public CollectorSpawnerBlockEntity(BlockPos pos, BlockState state) { super(CollectorSpawnerRegistry.ENTITY.get(), pos, state); }

    boolean owned(int index) {
        return valid(index) && unlocked.getBooleanOr(CollectorSpawnerCatalog.entries().get(index).id().toString(), false);
    }
    private static boolean valid(int index) { return index >= 0 && index < CollectorSpawnerCatalog.entries().size(); }
    private boolean flag(int bit) { return (flags & bit) != 0; }
    public int radius() { return 4 + values[2]; }
    public boolean borders() { return flag(BORDERS); }
    public boolean active() { return running; }
    public int count() { return 4 + values[0]; }
    public int time() { return 20 * CollectorSpawnerCatalog.SECONDS[values[1]]; }
    public UUID identity() { return identity; }
    public int remaining() { return remaining; }
    public int burst() { return burst; }
    int flags() { return flags; }
    int available() { return available; }
    int purchased(int i) { return purchased[i]; }
    int value(int i) { return values[i]; }
    int chosen() { return chosen; }
    int species(int i) { return species[i]; }
    int portion(int i) { return portions[i]; }

    boolean unlock(Player player, int id, ItemStack offering) {
        if (!valid(id) || owned(id)) return false;
        var entry = CollectorSpawnerCatalog.entries().get(id);
        int count = entry.offeringCount();
        if (count > 0) {
            boolean accepted = offering.is(entry.drop())
                    || entry.type() == net.minecraft.world.entity.EntityTypes.SHEEP && offering.is(net.minecraft.tags.ItemTags.WOOL);
            if (!accepted || offering.getCount() < count) return false;
        }
        if (!pay(player, entry.currency(), entry.price())) return false;
        offering.shrink(count);
        unlocked.putBoolean(entry.id().toString(), true);
        changed();
        return true;
    }

    boolean upgrade(Player player, int index) {
        if (index < 0 || index >= values.length) return false;
        int bit = 1 << index;
        if ((available & bit) == 0) {
            if (!pay(player, MDKCosmetic.POWER_ESSENCE.get(), 5)) return false;
            available |= bit;
        } else {
            if (purchased[index] >= CollectorSpawnerCatalog.max(index)) return false;
            var price = CollectorSpawnerCatalog.price(index, purchased[index]);
            if (!pay(player, price.currency(), price.amount())) return false;
            purchased[index]++;
            tune(index, purchased[index]);
        }
        changed();
        return true;
    }

    private static boolean pay(Player player, Item currency, int amount) {
        Inventory inventory = player.getInventory();
        if (inventory.countItem(currency) < amount) return false;
        for (int i = 0; i < inventory.getContainerSize() && amount > 0; i++) {
            var stack = inventory.getItem(i);
            if (!stack.is(currency)) continue;
            int paid = Math.min(amount, stack.getCount());
            stack.shrink(paid);
            amount -= paid;
        }
        inventory.setChanged();
        return true;
    }

    void tune(int index, int value) {
        if (index < 0 || index >= values.length) return;
        int old = values[index];
        values[index] = Math.clamp(value, 0, purchased[index]);
        if (index == 0) trimPortions(-1);
        if (index == 1 && old != values[1]) remaining = Math.min(remaining, time());
        changed();
    }

    boolean select(int id) {
        if (!owned(id)) return false;
        chosen = id;
        flags &= ~SYMBIOSIS;
        changed();
        return true;
    }

    boolean mix(int slot, int id) {
        if (slot < 0 || slot >= species.length || (id != -1 && !owned(id))) return false;
        for (int i = 0; i < species.length; i++) if (i != slot && species[i] == id && id != -1) return false;
        species[slot] = id;
        if (id == -1) portions[slot] = 0;
        else if (portions[slot] == 0 && Arrays.stream(portions).sum() < count()) portions[slot] = 1;
        changed();
        return true;
    }

    boolean portion(int slot, int amount) {
        if (slot < 0 || slot >= portions.length || species[slot] < 0) return false;
        portions[slot] = Math.clamp(amount, 0, count());
        trimPortions(slot);
        changed();
        return true;
    }

    private void trimPortions(int keep) {
        int excess = Arrays.stream(portions).sum() - count();
        for (int i = portions.length - 1; i >= 0 && excess > 0; i--) {
            if (i == keep) continue;
            int removed = Math.min(portions[i], excess);
            portions[i] -= removed;
            excess -= removed;
        }
    }

    boolean toggle(int bit) {
        if (bit == SYMBIOSIS && !flag(SYMBIOSIS) && Arrays.stream(portions).filter(amount -> amount > 0).count() < 2) return false;
        flags ^= bit;
        changed();
        return true;
    }

    private boolean configured() {
        return flag(SYMBIOSIS) ? Arrays.stream(portions).anyMatch(n -> n > 0) : chosen >= 0;
    }

    void tick() {
        if (level == null) return;
        if (level.isClientSide()) {
            tickVisual();
            return;
        }
        var server = (ServerLevel) level;
        var ship=CollectorShipWorkshop.at(server,worldPosition);
        if(CollectorShipWorkshop.DIMENSION.equals(server.dimension()) && (ship==null || ship.world()==null))return;
        var spawningWorld=ship!=null && ship.world()!=null ? ship.world() : server;
        var origin=ship!=null && ship.world()!=null ? ship.worldPosition(Vec3.atCenterOf(worldPosition)) : Vec3.atCenterOf(worldPosition);
        if (!ticketInitialized) {
            ticketInitialized = true;
            refreshTicket();
        }
        boolean run = flag(ACTIVE) && configured() && (values[5] != 0
                || spawningWorld.hasNearbyAlivePlayer(origin.x,origin.y,origin.z,16));
        if (running != run) {
            running = run;
            syncAnimation();
        }
        if (burst > 0) burst--;
        if (!running) return;
        if (--remaining <= 0) {
            boolean spawned = spawnBatch(spawningWorld,ship);
            remaining = spawned ? time() : 40;
            if (spawned) {
                burst = 20;
                server.blockEvent(worldPosition, getBlockState().getBlock(), 2, 20);
            }
            setChanged();
            syncAnimation();
        } else if (remaining % 40 == 0) {
            setChanged();
            syncAnimation();
        }
    }

    /** Detached render copies have no world ticker, but share the ordinary visual clock. */
    public void tickVisual(){
        previousSpin=spin;
        spin+=burst>0 ? 25+burst*.85 : running ? 3+13.0/(1+remaining*.028) : 1.15;
        if(burst>0)burst--;
        if(running && remaining>0)remaining--;
    }

    private void syncAnimation() {
        level.blockEvent(worldPosition, getBlockState().getBlock(), 1, running ? remaining + 1 : 0);
    }

    @Override public boolean triggerEvent(int id, int value) {
        if (level != null && level.isClientSide()) {
            if (id == 1) { running = value > 0; if (running) remaining = value - 1; }
            if (id == 2) burst = value;
        }
        return id == 1 || id == 2;
    }

    private boolean spawnBatch(ServerLevel server,CollectorShipWorkshop ship) {
        var center=ship==null ? Vec3.atCenterOf(worldPosition) : ship.worldPosition(Vec3.atCenterOf(worldPosition));
        var area = new AABB(center,center).inflate(radius() + 3, 5, radius() + 3);
        int crowd = server.getEntitiesOfClass(Mob.class, area, mob -> mob.getPersistentData().read("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC).isPresent()
                && identity.equals(mob.getPersistentData().read("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC).orElse(null))).size();
        int budget = Math.min(count(), Math.max(0, 2 * count() - crowd));
        int spawned = 0;
        if (flag(SYMBIOSIS)) {
            for (int round = 0; round < count() && spawned < budget; round++) {
                for (int i = 0; i < species.length && spawned < budget; i++) {
                    if (portions[i] > round && spawn(server, species[i],ship)) spawned++;
                }
            }
        } else {
            for (int i = 0; i < budget; i++) if (spawn(server, chosen,ship)) spawned++;
        }
        return spawned > 0;
    }

    private boolean spawn(ServerLevel server, int entry,CollectorShipWorkshop ship) {
        if (!owned(entry)) return false;
        var type = CollectorSpawnerCatalog.entries().get(entry).type();
        if (server.getDifficulty() == Difficulty.PEACEFUL && type.getCategory() == MobCategory.MONSTER) return false;
        var random = server.getRandom();
        for (int attempt = 0; attempt < 10; attempt++) {
            var local = worldPosition.offset(random.nextIntBetweenInclusive(-radius(), radius()),
                    random.nextIntBetweenInclusive(-1, 1), random.nextIntBetweenInclusive(-radius(), radius()));
            var point=ship==null ? Vec3.atBottomCenterOf(local) : ship.worldPosition(Vec3.atBottomCenterOf(local));
            var pos=BlockPos.containing(point);
            if (server.isOutsideBuildHeight(pos) || !server.hasChunkAt(pos) || !server.getWorldBorder().isWithinBounds(pos)) continue;
            if (values[6] == 0 && type.getCategory() == MobCategory.MONSTER && !Monster.isDarkEnoughToSpawn(server, pos, random)) continue;
            if (!(type.create(server, EntitySpawnReason.SPAWNER) instanceof Mob mob)) return false;
            mob.snapTo(point.x,point.y,point.z,random.nextFloat() * 360,0);
            if (!server.noCollision(mob) || !server.isUnobstructed(mob)
                    || server.containsAnyLiquid(mob.getBoundingBox()) && !mob.canBreatheUnderwater()) continue;
            EventHooks.finalizeMobSpawn(mob, server, server.getCurrentDifficultyAt(pos), EntitySpawnReason.SPAWNER, null);
            if (mob.isSpawnCancelled()) continue;
            mob.setNoAi(values[3] != 0);
            mob.setSilent(values[4] != 0);
            mob.getPersistentData().store("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC, identity);
            mob.getPersistentData().putLong("MDKSpawnerOrigin", worldPosition.asLong());
            if(ship!=null)mob.getPersistentData().putString("MDKSpawnerDimension",level.dimension().identifier().toString());
            if (!server.addFreshEntity(mob)) continue;
            mob.getPersistentData().putInt("MDKSpawnerBurst", 20);
            server.sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + .65, mob.getZ(), 10, .3, .44, .3, .026);
            return true;
        }
        return false;
    }

    private void changed() {
        setChanged();
        if (level instanceof ServerLevel server) {
            refreshTicket();
            server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void refreshTicket() {
        if (!(level instanceof ServerLevel server)) return;
        boolean force = wantsTicket();
        if (ticket == force) return;
        if (!force) {
            removeTicket();
            return;
        }
        var chunk = net.minecraft.world.level.ChunkPos.containing(worldPosition);
        server.getChunkSource().addTicketWithRadius(CollectorSpawnerRegistry.CHUNK_LOADER.get(), chunk, 2);
        ticket = true;
    }

    private boolean wantsTicket() { return flag(ACTIVE) && configured() && values[5] != 0; }

    void removeTicket() {
        if (level instanceof ServerLevel server) {
            var chunk = net.minecraft.world.level.ChunkPos.containing(worldPosition);
            var loaded = server.getChunkSource().getChunkNow(chunk.x(), chunk.z());
            boolean stillNeeded = loaded != null && loaded.getBlockEntities().values().stream()
                    .anyMatch(entity -> entity != this && entity instanceof CollectorSpawnerBlockEntity other && other.wantsTicket());
            if (!stillNeeded) server.getChunkSource().removeTicketWithRadius(CollectorSpawnerRegistry.CHUNK_LOADER.get(), chunk, 2);
            ticket = false;
        }
    }

    CompoundTag settings() {
        var tag = new CompoundTag();
        tag.store("Identity", net.minecraft.core.UUIDUtil.CODEC, identity);
        tag.put("Owned", unlocked.copy());
        tag.putIntArray("Purchased", purchased);
        tag.putIntArray("Values", values);
        tag.putIntArray("Portions", portions);
        tag.putInt("Available", available);
        tag.putInt("Flags", flags);
        tag.putInt("Remaining", remaining);
        tag.putString("Chosen", key(chosen));
        for (int i = 0; i < species.length; i++) tag.putString("Species" + i, key(species[i]));
        return tag;
    }

    private static String key(int id) { return valid(id) ? CollectorSpawnerCatalog.entries().get(id).id().toString() : ""; }
    private static int index(String id) {
        var entries = CollectorSpawnerCatalog.entries();
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).id().toString().equals(id)) return i;
        return -1;
    }

    void restore(CompoundTag tag) {
        if (tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).isPresent()) identity = tag.read("Identity", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
        unlocked = tag.getCompoundOrEmpty("Owned").copy();
        int[] savedPurchased = tag.getIntArray("Purchased").orElse(new int[0]), savedValues = tag.getIntArray("Values").orElse(new int[0]), savedPortions = tag.getIntArray("Portions").orElse(new int[0]);
        for (int i = 0; i < values.length; i++) {
            purchased[i] = i < savedPurchased.length ? Math.clamp(savedPurchased[i], 0, CollectorSpawnerCatalog.max(i)) : 0;
            values[i] = i < savedValues.length ? Math.clamp(savedValues[i], 0, purchased[i]) : 0;
        }
        chosen = index(tag.getStringOr("Chosen", ""));
        if (!owned(chosen)) chosen = -1;
        for (int i = 0; i < species.length; i++) {
            species[i] = index(tag.getStringOr("Species" + i, ""));
            if (!owned(species[i])) species[i] = -1;
            portions[i] = species[i] < 0 || i >= savedPortions.length ? 0 : Math.clamp(savedPortions[i], 0, count());
        }
        trimPortions(-1);
        available = tag.getIntOr("Available", 0) & 127;
        flags = tag.contains("Flags") ? tag.getIntOr("Flags", 0) & 7 : ACTIVE;
        remaining = tag.contains("Remaining") ? Math.clamp(tag.getIntOr("Remaining", 0), 1, time()) : time();
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
 super.saveAdditional(output); tag.put("Settings", settings()); 
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();
 super.loadAdditional(input); restore(tag.getCompoundOrEmpty("Settings")); running = tag.getBooleanOr("Spinning", false);burst=Math.clamp(tag.getIntOr("Burst", 0),0,20); }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = saveWithoutMetadata(registries);
        tag.putBoolean("Spinning", running);
        tag.putInt("Burst",burst);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public Component getDisplayName() { return Component.translatable("block.mdkcosmetic.collector_spawner"); }
    @Override public CollectorSpawnerMenu createMenu(int id, Inventory inv, Player player) { return new CollectorSpawnerMenu(id, inv, this); }

    static void animateSpawn(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel server)) return;
        var data = mob.getPersistentData();
        int tick = data.getIntOr("MDKSpawnerBurst", 0);
        if (tick <= 0) return;
        if (tick % 4 == 0) {
            server.sendParticles(VIOLET, mob.getX(), mob.getY() + mob.getBbHeight() * .45, mob.getZ(), 5, .33, .46, .33, 0);
            server.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + .28, mob.getZ(), 4, .25, .27, .25, .015);
        }
        if (tick == 1) data.remove("MDKSpawnerBurst");
        else data.putInt("MDKSpawnerBurst", tick - 1);
    }

    static void despawn(net.neoforged.neoforge.event.entity.living.MobDespawnEvent event) {
        var mob = event.getEntity();
        var data = mob.getPersistentData();
        if (!data.contains("MDKSpawnerOrigin") || !data.read("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC).isPresent()
                || !(mob.level() instanceof ServerLevel server) || server.getDifficulty() == Difficulty.PEACEFUL) return;
        var origin = BlockPos.of(data.getLongOr("MDKSpawnerOrigin", 0L));
        var sourceWorld=server;
        if(data.contains("MDKSpawnerDimension")){
            var key=net.minecraft.resources.Identifier.tryParse(data.getStringOr("MDKSpawnerDimension", ""));
            if(key==null)return;
            sourceWorld=server.getServer().getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,key));
            if(sourceWorld==null)return;
            var ship=CollectorShipWorkshop.at(sourceWorld,origin);
            if(ship==null || ship.world()!=server || ship.worldPosition(Vec3.atCenterOf(origin)).distanceToSqr(mob.position())>1024)return;
        }else if(origin.distSqr(mob.blockPosition())>1024)return;
        if (!sourceWorld.hasChunkAt(origin)) return;
        if (sourceWorld.getBlockEntity(origin) instanceof CollectorSpawnerBlockEntity spawner
                && spawner.values[5] != 0 && spawner.flag(ACTIVE) && spawner.identity.equals(data.read("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC).orElse(null))) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobDespawnEvent.Result.DENY);
        }
    }
}
