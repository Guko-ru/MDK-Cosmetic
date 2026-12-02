package com.mdk.cosmetic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A physical monitor tile. Exactly one tile publishes the visual frame for each rectangle. */
public final class CollectorMonitorBlockEntity extends BlockEntity {
    private static final int MAX_COMPONENT = 256;
    private static final int MAX_EDGE = 24;
    private static final int LAYOUT_REFRESH_TICKS = 20;

    public record Layout(BlockPos anchor, Direction facing, int width, int height) {
        public Direction right() { return facing.getCounterClockWise(); }
        public BlockPos tile(int column, int row) { return anchor.relative(right(), column).above(row); }

        void forEach(Consumer<BlockPos> action) {
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) action.accept(tile(column, row));
            }
        }
    }

    private @Nullable UUID owner;
    private @Nullable UUID pageId;
    private CompoundTag page = new CompoundTag();
    private CompoundTag frame = new CompoundTag();
    private @Nullable Layout cachedLayout;
    private long cachedUntil = Long.MIN_VALUE;
    private @Nullable Layout renderLayout;

    public CollectorMonitorBlockEntity(BlockPos pos, BlockState state) {
        super(CollectorMonitorRegistry.ENTITY.get(), pos, state);
    }

    private Direction facing() { return getBlockState().getValue(CollectorMonitorBlock.FACING); }

    public @Nullable UUID owner() { return owner; }

    public boolean mayEdit(ServerPlayer player) {
        return owner == null || owner.equals(player.getUUID());
    }

    public void claim(ServerPlayer player) {
        if (owner != null) return;
        for (var tile : members(layout())) tile.setOwner(player.getUUID());
    }

    void setOwner(UUID owner) {
        if (owner.equals(this.owner)) return;
        this.owner = owner;
        setChanged();
        if (level != null) invalidateAround(level, worldPosition, facing());
    }

    public CompoundTag page() {
        if (pageId == null && level != null && !level.isClientSide()) adoptPage(layout());
        return page.copy();
    }

    public void setPage(CompoundTag data) {
        if (!(level instanceof ServerLevel server)) return;
        Layout layout = layout();
        UUID id = data.isEmpty() ? null : UUID.randomUUID();
        for (var tile : members(layout)) tile.copyPage(id, data);
        for (var tile : members(layout)) invalidateAround(server, tile.worldPosition, layout.facing());
        var anchor = tileAt(server,layout.anchor());
        if (anchor != null) anchor.publishFrame();
    }

    private void copyPage(@Nullable UUID id, CompoundTag data) {
        pageId = id;
        page = data.copy();
        frame = new CompoundTag();
        setChanged();
    }

    public CompoundTag frame() { return frame; }

    public void setFrame(CompoundTag data) {
        if (!data.equals(frame)) {
            frame = data.copy();
            publishFrame();
        }
    }

    public @Nullable Layout renderLayout() { return renderLayout; }

    public Layout layout() {
        if (!(level instanceof ServerLevel server)) return renderLayout != null ? renderLayout : single();
        if (cachedLayout == null || cachedUntil <= server.getGameTime()) recompute(server);
        return cachedLayout != null ? cachedLayout : single();
    }

    public static @Nullable Layout layout(Level world, BlockPos pos) {
        var tile = tileAt(world, pos);
        return tile == null ? null : tile.layout();
    }

    public CollectorMonitorBlockEntity resolvedAnchor() {
        var tile = level == null ? null : tileAt(level, layout().anchor());
        return tile == null ? this : tile;
    }

    private Layout single() { return new Layout(worldPosition, facing(), 1, 1); }

    void serverTick(ServerLevel server) {
        Layout layout = layout();
        if (!layout.anchor().equals(worldPosition)) {
            if (renderLayout != null) {
                renderLayout = null;
                frame = new CompoundTag();
                publishFrame();
            }
            return;
        }

        if (!layout.equals(renderLayout)) {
            renderLayout = layout;
            adoptPage(layout);
            publishFrame();
            CollectorMonitor.tick(server, this);
        } else if ((server.getGameTime() + worldPosition.asLong()) % 10 == 0) {
            adoptPage(layout);
            CollectorMonitor.tick(server, this);
        }
    }

    private void publishFrame() {
        if (level instanceof ServerLevel server) {
            var state = getBlockState();
            server.sendBlockUpdated(worldPosition, state, state, 2);
        }
    }

    private void adoptPage(Layout layout) {
        var tiles = members(layout);
        var origin = pageId != null ? this : tiles.stream().filter(tile -> tile.pageId != null).findFirst().orElse(null);
        if (origin == null) return;
        for (var tile : tiles) {
            if (tile.pageId == null) tile.copyPage(origin.pageId, origin.page);
        }
    }

    private List<CollectorMonitorBlockEntity> members(Layout layout) {
        var tiles = new ArrayList<CollectorMonitorBlockEntity>(layout.width() * layout.height());
        layout.forEach(pos -> {
            var tile = tileAt(level, pos);
            if (tile != null && tile.facing() == layout.facing() && Objects.equals(owner, tile.owner)) tiles.add(tile);
        });
        return tiles;
    }

    private static @Nullable CollectorMonitorBlockEntity tileAt(@Nullable Level world, BlockPos pos) {
        if (world == null || !world.hasChunkAt(pos)) return null;
        return world.getBlockEntity(pos) instanceof CollectorMonitorBlockEntity monitor ? monitor : null;
    }

    static void invalidateAround(Level world, BlockPos pos, Direction facing) {
        var old = new LinkedHashSet<Layout>();
        var right = facing.getCounterClockWise();
        for (var point : List.of(pos, pos.above(), pos.below(), pos.relative(right), pos.relative(right.getOpposite()))) {
            var tile = tileAt(world, point);
            if (tile == null || tile.facing() != facing || tile.cachedLayout == null) continue;
            old.add(tile.cachedLayout);
        }
        for (var layout : old) layout.forEach(point -> {
            var tile = tileAt(world, point);
            if (tile != null && layout.equals(tile.cachedLayout)) tile.cachedLayout = null;
        });
    }

    private void recompute(ServerLevel server) {
        Direction facing = facing();
        Direction right = facing.getCounterClockWise();
        var component = new HashMap<BlockPos, CollectorMonitorBlockEntity>();
        var queue = new ArrayDeque<BlockPos>();
        var directions = List.of(Direction.UP, Direction.DOWN, right, right.getOpposite());
        component.put(worldPosition, this);
        queue.add(worldPosition);
        while (!queue.isEmpty() && component.size() <= MAX_COMPONENT) {
            var next = queue.removeFirst();
            for (var direction : directions) {
                var pos = next.relative(direction);
                if (component.containsKey(pos)) continue;
                var neighbor = tileAt(server, pos);
                if (neighbor == null || neighbor.facing() != facing || !Objects.equals(owner, neighbor.owner)) continue;
                component.put(pos, neighbor);
                queue.add(pos);
            }
        }
        long validUntil = server.getGameTime() + LAYOUT_REFRESH_TICKS;
        if (component.size() > MAX_COMPONENT) {
            component.values().forEach(tile -> tile.cache(tile.single(), validUntil));
            return;
        }

        var positionOrder = Comparator.<BlockPos>comparingInt(BlockPos::getY)
                .thenComparingInt(pos -> pos.getX() * right.getStepX() + pos.getZ() * right.getStepZ());
        for (var pivot : component.keySet().stream().sorted(positionOrder).toList()) {
            if (!component.containsKey(pivot)) continue;
            var best = largestRectangle(component, pivot, facing, right);
            best.forEach(pos -> component.remove(pos).cache(best, validUntil));
        }
    }

    private static Layout largestRectangle(Map<BlockPos, CollectorMonitorBlockEntity> tiles, BlockPos pivot,
            Direction facing, Direction right) {
        int bestWidth = 1, bestHeight = 1;
        for (int width = 1; width <= MAX_EDGE; width++) {
            if (!tiles.containsKey(pivot.relative(right,width - 1))) break;
            UUID affiliation = null;
            heightSearch: for (int height = 1; height <= MAX_EDGE; height++) {
                var row = pivot.above(height - 1);
                for (int column = 0; column < width; column++) {
                    var tile = tiles.get(row.relative(right,column));
                    if (tile == null) break heightSearch;
                    if (tile.pageId == null) continue;
                    if (affiliation != null && !affiliation.equals(tile.pageId)) break heightSearch;
                    affiliation = tile.pageId;
                }
                int area = width * height;
                int bestArea = bestWidth * bestHeight;
                if (area > bestArea || area == bestArea && width > bestWidth) {
                    bestWidth = width;
                    bestHeight = height;
                }
            }
        }
        return new Layout(pivot, facing, bestWidth, bestHeight);
    }

    private void cache(Layout layout, long validUntil) {
        cachedLayout = layout;
        cachedUntil = validUntil;
    }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider registries = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();

        super.saveAdditional(output);
        if (owner != null) tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC, owner);
        if (pageId != null) {
            tag.store("PageId", net.minecraft.core.UUIDUtil.CODEC, pageId);
            tag.put("Page", page.copy());
        }
    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider registries = input.lookup();

        super.loadAdditional(input);
        owner = tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        pageId = tag.read("PageId", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? tag.read("PageId", net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        page = pageId == null ? new CompoundTag() : tag.getCompoundOrEmpty("Page").copy();
        page.remove("Video");
        page.remove("Mode");
        cachedLayout = null;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        if (renderLayout != null) {
            tag.putInt("Width", renderLayout.width());
            tag.putInt("Height", renderLayout.height());
            tag.put("Frame", frame.copy());
        }
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        int width = tag.getIntOr("Width", 0), height = tag.getIntOr("Height", 0);
        renderLayout = width > 0 && width <= MAX_EDGE && height > 0 && height <= MAX_EDGE
                ? new Layout(worldPosition, facing(), width, height) : null;
        frame = renderLayout == null ? new CompoundTag() : tag.getCompoundOrEmpty("Frame");
    }

    @Override public void onDataPacket(Connection connection, net.minecraft.world.level.storage.ValueInput input,
            HolderLookup.Provider registries) {
        handleUpdateTag(input, registries);
    }
}
