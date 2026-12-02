package com.mdk.cosmetic.progression;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import com.mdk.cosmetic.platform.Networking;
import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;

public final class TraderContract {
    public enum Stage { OFFER, REPLACE, HUNT, RETURN, OPEN }

    private static CompoundTag data(ServerPlayer player) {
        CompoundTag root = com.mdk.cosmetic.platform.PersistentData.of(player);
        if (!root.contains(com.mdk.cosmetic.platform.PersistentData.PLAYER_PERSISTED)) root.put(com.mdk.cosmetic.platform.PersistentData.PLAYER_PERSISTED, new CompoundTag());
        CompoundTag saved = root.getCompoundOrEmpty(com.mdk.cosmetic.platform.PersistentData.PLAYER_PERSISTED);
        if (!saved.contains("MDKIslandPacts")) saved.put("MDKIslandPacts", new CompoundTag());
        return saved.getCompoundOrEmpty("MDKIslandPacts");
    }

    static Stage stage(ServerPlayer player, VoidTrader trader) {
        CompoundTag data = data(player);
        if (data.getBooleanOr(trader.getStringUUID(), false)) return Stage.OPEN;
        if (!data.read("Issuer",net.minecraft.core.UUIDUtil.CODEC).isPresent()) return Stage.OFFER;
        if (!data.read("Issuer",net.minecraft.core.UUIDUtil.CODEC).orElseThrow().equals(trader.getUUID())) return Stage.REPLACE;
        return data.getBooleanOr("Defeated",false) ? Stage.RETURN : Stage.HUNT;
    }

    static void accept(ServerPlayer player, VoidTrader trader) {
        var book = data(player);
        book.store("Issuer",net.minecraft.core.UUIDUtil.CODEC,trader.getUUID());
        book.putLong("Island", trader.homeIsland().asLong());
        book.putString("World", trader.level().dimension().location().toString());
        book.remove("Defeated");
    }

    static void defeat(ServerPlayer player, VoidTrader rival) {
        var book = data(player);
        if (!book.read("Issuer",net.minecraft.core.UUIDUtil.CODEC).isPresent() || book.read("Issuer",net.minecraft.core.UUIDUtil.CODEC).orElseThrow().equals(rival.getUUID()) || book.getBooleanOr("Defeated",false)) return;
        if (!rival.isIslandResident() || !rival.level().dimension().location().toString().equals(book.getStringOr("World",""))
                || rival.homeIsland().asLong() == book.getLongOr("Island",0L)) return;
        book.putBoolean("Defeated", true);
        var island = BlockPos.of(book.getLongOr("Island",0L));
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("dialog.mdkcosmetic.trader.return")
            .append(" ("+island.getX()+", "+island.getY()+", "+island.getZ()+")"), false);
    }

    static void unlock(ServerPlayer player, VoidTrader trader) {
        var book = data(player);
        book.putBoolean(trader.getStringUUID(), true);
        book.remove("Issuer");
        book.remove("Defeated");
    }

    public record Prompt(int id, UUID trader, Stage stage) implements CustomPacketPayload {
        static final Type<Prompt> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","island_prompt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prompt> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.id); b.writeUUID(p.trader); b.writeEnum(p.stage); },
            b -> new Prompt(b.readVarInt(), b.readUUID(), b.readEnum(Stage.class)));
        public Type<Prompt> type() { return TYPE; }
    }

    public record Answer(int id, UUID trader, boolean replace) implements CustomPacketPayload {
        static final Type<Answer> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","island_answer"));
        static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.id); b.writeUUID(p.trader); b.writeBoolean(p.replace); },
            b -> new Answer(b.readVarInt(), b.readUUID(), b.readBoolean()));
        public Type<Answer> type() { return TYPE; }
    }

    static void prompt(ServerPlayer player, VoidTrader trader, Stage stage) {
        Networking.sendToPlayer(player, new Prompt(trader.getId(), trader.getUUID(), stage));
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Prompt.TYPE, Prompt.CODEC, (p,ctx) -> com.mdk.cosmetic.client.VoidPactScreen.open(p));
        registrar.playToServer(Answer.TYPE, Answer.CODEC, (p,ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer player) || !(player.level().getEntity(p.id) instanceof VoidTrader trader)
                    || !trader.getUUID().equals(p.trader) || !player.isAlive() || player.isSpectator() || !trader.isAlive()
                    || player.distanceToSqr(trader) > 36 || !player.hasLineOfSight(trader) || trader.hostile()) return;
            Stage current = stage(player,trader);
            if (current == Stage.OFFER || current == Stage.REPLACE && p.replace) {
                accept(player, trader);
                var island = trader.homeIsland();
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("dialog.mdkcosmetic.trader.hunt")
                    .append(" ("+island.getX()+", "+island.getY()+", "+island.getZ()+")"), false);
            }
        });
    }
    private TraderContract() {}
}
