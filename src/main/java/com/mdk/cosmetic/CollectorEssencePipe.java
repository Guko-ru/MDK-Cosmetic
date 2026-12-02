package com.mdk.cosmetic;

import java.util.ArrayDeque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CollectorEssencePipe extends BlockEntity {
    private record Flow(int color, Direction input, Direction output, long start, int duration, int order) {
        long end() { return start + duration; }
    }
    private ArrayDeque<Flow> flows;
    CollectorEssencePipe(BlockPos pos, BlockState state) {
        super(CollectorEssenceIndustry.PIPE_BE.get(), pos, state);
    }
    long busyUntil(long ticks) {
        return flows == null ? ticks : Math.max(ticks, flows.getLast().end());
    }
    private Flow current() {
        if (level == null || flows == null) return null;
        long ticks = level.getGameTime();
        while (!flows.isEmpty() && flows.getFirst().end() <= ticks) flows.removeFirst();
        if (flows.isEmpty()) {
            flows = null;
            return null;
        }
        var next = flows.getFirst();
        return next.start() <= ticks ? next : null;
    }
    public int color() { var flow = current(); return flow == null ? -1 : flow.color(); }
    public Direction input() { var flow = current(); return flow == null ? Direction.DOWN : flow.input(); }
    public Direction output() { var flow = current(); return flow == null ? Direction.UP : flow.output(); }
    public double wave(float partial) {
        var flow = current();
        if (flow == null) return 0;
        // Adjacent segments share waves across the route, even as it bends.
        return (level.getGameTime() + partial - flow.start()) * .135 - flow.order();
    }
    void flow(int rgb, Direction in, Direction out, long time, int ticks, int sequence) {
        current();
        if (flows == null) flows = new ArrayDeque<>(2);
        flows.addLast(new Flow(rgb, in, out, time, ticks, sequence));
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        current();
        if (flows == null) return tag;
        var timeline = new ListTag();
        for (var flow : flows) {
            var pulse = new CompoundTag();
            pulse.putInt("Tint", flow.color());
            pulse.putInt("In", flow.input().get3DDataValue());
            pulse.putInt("Out", flow.output().get3DDataValue());
            pulse.putLong("Start", flow.start());
            pulse.putInt("Duration", flow.duration());
            pulse.putInt("Order", flow.order());
            timeline.add(pulse);
        }
        tag.put("Flows", timeline);
        return tag;
    }
    @Override public void handleUpdateTag(net.minecraft.world.level.storage.ValueInput input, HolderLookup.Provider registries) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        var timeline = tag.getListOrEmpty("Flows");
        flows = timeline.isEmpty() ? null : new ArrayDeque<>(timeline.size());
        for (int i = 0; i < timeline.size(); i++) {
            var pulse = timeline.getCompoundOrEmpty(i);
            flows.addLast(new Flow(pulse.getIntOr("Tint", 0), Direction.from3DDataValue(pulse.getIntOr("In", 0)),
                    Direction.from3DDataValue(pulse.getIntOr("Out", 0)), pulse.getLongOr("Start", 0L), pulse.getIntOr("Duration", 0),
                    pulse.getIntOr("Order", 0)));
        }
    }
    @Override public void onDataPacket(Connection connection, net.minecraft.world.level.storage.ValueInput input,
                                       HolderLookup.Provider registries) {
        handleUpdateTag(input, registries);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
