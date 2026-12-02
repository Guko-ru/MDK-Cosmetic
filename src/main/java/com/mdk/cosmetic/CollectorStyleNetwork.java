package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import com.mdk.cosmetic.combat.DualCombat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

public final class CollectorStyleNetwork {
    private static final String KEY = "MDKCollectorStyle";
    private static final java.util.Map<UUID, Visual> LAST_VISUAL = new java.util.HashMap<>();
    private CollectorStyleNetwork() {}

    public record Action(int action, int value) implements CustomPacketPayload {
        static final Type<Action> TYPE = new Type<>(id("style_action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, packet) -> { buf.writeVarInt(packet.action); buf.writeVarInt(packet.value); },
                buf -> new Action(buf.readVarInt(), buf.readVarInt()));
        @Override public Type<Action> type() { return TYPE; }
    }

    public record State(CompoundTag data) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(id("style_state"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeNbt(packet.data), buf -> new State(buf.readNbt()));
        @Override public Type<State> type() { return TYPE; }
    }

    public record Visual(UUID player, int skin, int offSkin, int carry, String effect, ItemStack main, ItemStack off) implements CustomPacketPayload {
        static final Type<Visual> TYPE = new Type<>(id("style_visual_pair"));
        static final StreamCodec<RegistryFriendlyByteBuf, Visual> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.player);
                    buf.writeByte(p.skin);
                    buf.writeByte(p.offSkin);
                    buf.writeByte(p.carry);
                    buf.writeUtf(p.effect);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.main);
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.off);
                }, buf -> new Visual(buf.readUUID(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                        buf.readUtf(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
        @Override public Type<Visual> type() { return TYPE; }

        boolean same(Visual previous) {
            return previous != null && skin == previous.skin && offSkin == previous.offSkin && carry == previous.carry
                    && effect.equals(previous.effect) && ItemStack.matches(main, previous.main) && ItemStack.matches(off, previous.off);
        }
        Visual snapshot() { return new Visual(player, skin, offSkin, carry, effect, main.copy(), off.copy()); }
    }

    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, name); }
    public static net.minecraft.network.chat.Component advancementTitle(String advancement) {
        String key = advancement.startsWith("weapon/tier_") ? advancement.replace('/', '.') : advancement + ".title";
        return net.minecraft.network.chat.Component.translatable("advancements.mdkcosmetic." + key);
    }
    private static CompoundTag style(ServerPlayer player) { return player.getPersistentData().getCompoundOrEmpty(KEY); }
    private static CompoundTag normalizedStyle(ServerPlayer player) {
        var style = style(player);
        var owned = style.getCompoundOrEmpty("Owned");
        boolean changed = false;
        for (String id : java.util.List.copyOf(owned.keySet())) {
            var effect = CollectorEffectsCatalog.effect(id);
            if (!owned.getBooleanOr(id, false) || effect == null || id.equals(effect.id())) continue;
            owned.putBoolean(effect.id(),true);
            owned.remove(id);
            changed = true;
        }
        var active = CollectorEffectsCatalog.effect(style.getStringOr("Effect", ""));
        if (active != null && !active.id().equals(style.getStringOr("Effect", ""))) {
            style.putString("Effect",active.id());
            owned.putBoolean(active.id(),true);
            changed = true;
        }
        if (changed) {
            style.put("Owned",owned);
            player.getPersistentData().put(KEY,style);
        }
        return style;
    }

    public static void grantAllEffects(ServerPlayer player) {
        var data = normalizedStyle(player);
        var owned = data.getCompoundOrEmpty("Owned");
        for (var effect : CollectorEffectsCatalog.EFFECTS) owned.putBoolean(effect.id(),true);
        data.put("Owned",owned);
        player.getPersistentData().put(KEY,data);
        sync(player);
    }
    static boolean owns(ServerPlayer player, String id) {
        return normalizedStyle(player).getCompoundOrEmpty("Owned").getBooleanOr(id, false);
    }

    static boolean grantEffect(ServerPlayer player, String id) {
        var effect = CollectorEffectsCatalog.effect(id);
        if (effect == null || !effect.id().equals(id)) return false;
        var data = normalizedStyle(player);
        var owned = data.getCompoundOrEmpty("Owned");
        owned.putBoolean(effect.id(), true);
        data.put("Owned", owned);
        player.getPersistentData().put(KEY, data);
        sync(player);
        return true;
    }
    public static int visibleSwordTier(ServerPlayer player, net.minecraft.world.item.ItemStack sword) {
        var tag = style(player);
        int selected = tag.getIntOr(sword == player.getOffhandItem() && tag.contains("OffSwordSkin") ? "OffSwordSkin" : "SwordSkin", 0);
        return selected > 0 ? selected : CollectorSwordProgress.tier(sword);
    }

    public static void sync(ServerPlayer player) {
        if (player.connection == null || !player.level().getServer().getPlayerList().getPlayers().contains(player)) return;
        var data = normalizedStyle(player).copy();
        var earned = new CompoundTag();
        for (var effect : CollectorEffectsCatalog.EFFECTS) if (effect.earned(player)) earned.putBoolean(effect.id(), true);
        data.put("Earned", earned);
        data.putInt("SwordUnlocked", CollectorEquipmentData.get(player, "SwordUnlocked"));
        for (int i = 1; i <= 3; i++) data.putInt("Cooldown" + i, CollectorSwordAbilities.remaining(player, i));
        data.putInt("Cooldown4", CollectorArmorFear.remaining(player));
        PedestalCombatPowers.writeCooldowns(player,data);
        ForgePayloads.sendToPlayer(player, new State(data));
    }

    static void syncWheel(ServerPlayer player) {
        var data = new CompoundTag();
        data.putBoolean("WheelOnly", true);
        data.putIntArray("CombatWheelSlots", style(player).getIntArray("CombatWheelSlots").orElse(new int[0]));
        for (int i = 1; i <= 3; i++) data.putInt("Cooldown" + i, CollectorSwordAbilities.remaining(player, i));
        data.putInt("Cooldown4", CollectorArmorFear.remaining(player));
        PedestalCombatPowers.writeCooldowns(player,data);
        ForgePayloads.sendToPlayer(player, new State(data));
    }

    private static Visual visual(ServerPlayer player) {
        var tag = style(player);
        int carry = tag.getIntOr("Carry", 0);
        var memory = Holsters.of(player);
        return new Visual(player.getUUID(), tag.getIntOr("SwordSkin", 0),
                tag.getIntOr(tag.contains("OffSwordSkin") ? "OffSwordSkin" : "SwordSkin", 0), carry, tag.getStringOr("Effect", ""),
                carry == 0 ? ItemStack.EMPTY : memory.carried(player, false),
                carry == 0 ? ItemStack.EMPTY : memory.carried(player, true));
    }

    // Only save when a weapon changes. Resolving the remembered hand against the actual
    // inventory avoids displaying a lost/traded weapon or duplicating the other hand's stack.
    private static final class Holsters {
        private static final String INVENTORY_KEY = "MDKHolsteredWeapons";
        private static final java.util.Map<ServerPlayer, Holsters> CACHE = new java.util.WeakHashMap<>();
        final ItemStack[] remembered = {ItemStack.EMPTY, ItemStack.EMPTY};
        final int[] slots = {-1, -1};

        static Holsters of(ServerPlayer player) {
            return CACHE.computeIfAbsent(player, p -> {
                var h = new Holsters();
                var saved = p.getPersistentData().getCompoundOrEmpty(INVENTORY_KEY);
                for (int i = 0; i < 2; i++) {
                    String key = i == 0 ? "Main" : "Off";
                    h.remembered[i] = com.mdk.cosmetic.platform.StackNbt.parse(p.registryAccess(), saved.getCompoundOrEmpty(key));
                    h.slots[i] = saved.contains(key + "Slot") ? saved.getIntOr(key + "Slot", 0) : -1;
                }
                return h;
            });
        }

        void update(ServerPlayer player) {
            var bag = player.getInventory();
            ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
            boolean changed = false;
            for (int i = 0; i < 2; i++) {
                var held = i == 0 ? main : off;
                if (DualCombat.weapon(held)) {
                    int slot = i == 0 ? bag.getSelectedSlot() : 40;
                    if (slots[i] != slot || !ItemStack.matches(held, remembered[i])) {
                        remembered[i] = held.copy();
                        slots[i] = slot;
                        changed = true;
                    }
                } else if (!remembered[i].isEmpty()) {
                    int slot = find(player, i);
                    if (slot != slots[i]) {
                        slots[i] = slot;
                        changed = true;
                    }
                }
            }
            if (!changed) return;
            var saved = new CompoundTag();
            for (int i = 0; i < 2; i++) {
                if (remembered[i].isEmpty()) continue;
                String key = i == 0 ? "Main" : "Off";
                saved.put(key, com.mdk.cosmetic.platform.StackNbt.save(remembered[i], player.registryAccess()));
                saved.putInt(key + "Slot", slots[i]);
            }
            player.getPersistentData().put(INVENTORY_KEY, saved);
        }

        private int find(ServerPlayer player, int hand) {
            var bag = player.getInventory();
            // Worn weapons are never holstered. Reserve the other holster's slot only
            // when it still contains the actual weapon remembered there.
            int reserved = slots[1 - hand];
            if (reserved < 0 || reserved >= bag.getNonEquipmentItems().size() || !ItemStack.isSameItemSameComponents(
                    remembered[1 - hand], bag.getItem(reserved))) reserved = -1;
            int old = slots[hand];
            if (old >= 0 && old < bag.getNonEquipmentItems().size() && old != bag.getSelectedSlot() && old != reserved
                    && ItemStack.isSameItemSameComponents(remembered[hand], bag.getItem(old))) return old;
            for (int slot = 0; slot < bag.getNonEquipmentItems().size(); slot++) {
                if (slot != bag.getSelectedSlot() && slot != reserved && ItemStack.isSameItemSameComponents(remembered[hand], bag.getItem(slot))) return slot;
            }
            return -1;
        }

        ItemStack carried(ServerPlayer p, boolean off) {
            int hand = off ? 1 : 0, slot = slots[hand];
            if (DualCombat.weapon(off ? p.getOffhandItem() : p.getMainHandItem())) return ItemStack.EMPTY;
            if (slot >= 0 && slot < p.getInventory().getNonEquipmentItems().size() && slot != p.getInventory().getSelectedSlot()
                    && ItemStack.isSameItemSameComponents(remembered[hand], p.getInventory().getItem(slot))) return p.getInventory().getItem(slot);
            // Keep the previous single-sword appearance on first login into an existing world.
            if (!off && remembered[0].isEmpty() && remembered[1].isEmpty() && !DualCombat.weapon(p.getOffhandItem())) {
                ItemStack best = ItemStack.EMPTY;
                for (var stack : p.getInventory().getNonEquipmentItems()) if (stack.is(MDKCosmetic.COLLECTOR_SWORD.get())
                        && (best.isEmpty() || CollectorSwordProgress.tier(stack) > CollectorSwordProgress.tier(best))) best = stack;
                return best;
            }
            return ItemStack.EMPTY;
        }
    }

    private static void syncVisual(ServerPlayer player) {
        Holsters.of(player).update(player);
        var packet = visual(player);
        if (packet.same(LAST_VISUAL.get(player.getUUID()))) return;
        LAST_VISUAL.put(player.getUUID(), packet.snapshot());
        ForgePayloads.sendToPlayersTrackingEntityAndSelf(player, packet);
        if (!packet.main.isEmpty() && !packet.off.isEmpty()) CollectorAdvancementEvents.award(player, "weapon/crossed_blades");
    }

    private static void action(ServerPlayer player, Action packet) {
        int value = packet.value;
        if (packet.action == CollectorCombatWheel.CAST || packet.action == CollectorCombatWheel.ASSIGN) {
            if (!player.isAlive() || player.isSpectator()) return;
            var data = normalizedStyle(player);
            if (packet.action == CollectorCombatWheel.CAST) {
                CollectorCombatWheel.choice(data, value).cast(player);
            } else if (CollectorCombatWheel.assign(player, data, value)) {
                player.getPersistentData().put(KEY, data);
                syncWheel(player);
            }
            return;
        }
        if (packet.action == 4) {
            CollectorSwordAbilities.activate(player, value);
            return;
        }
        if (packet.action == 0) {
            if (player.containerMenu instanceof CollectorEquipmentMenu) sync(player);
            else syncWheel(player);
            return;
        }
        if (player.isSpectator() || !(player.containerMenu instanceof CollectorEquipmentMenu menu) || !menu.stillValid(player)) return;
        var data = normalizedStyle(player).copy();
        if (packet.action == 1) {
            if (value == -1) data.remove("Effect");
            else {
                if (value < 0 || value >= CollectorEffectsCatalog.EFFECTS.size()) return;
                var effect = CollectorEffectsCatalog.EFFECTS.get(value);
                var owned = data.getCompoundOrEmpty("Owned");
                if (!owned.getBooleanOr(effect.id(), false)) {
                    if (effect.advancement() != null && !effect.earned(player)) return;
                    if (effect.price() > 0 && !pay(player, effect)) {
                        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.style.funds"), true);
                        var failure = new CompoundTag();
                        failure.putBoolean("FundsError", true);
                        ForgePayloads.sendToPlayer(player, new State(failure));
                        return;
                    }
                    owned.putBoolean(effect.id(), true);
                    data.put("Owned", owned);
                }
                data.putString("Effect", effect.id());
            }
        } else if ((packet.action == 2 || packet.action == 5) && value >= 0 && value <= CollectorEquipmentData.get(player, "SwordUnlocked")) {
            if (!data.contains("OffSwordSkin")) data.putInt("OffSwordSkin", data.getIntOr("SwordSkin", 0));
            data.putInt(packet.action == 5 ? "OffSwordSkin" : "SwordSkin", value);
        } else if (packet.action == 3 && value >= 0 && value <= 2) {
            data.putInt("Carry", value);
        } else return;
        player.getPersistentData().put(KEY, data);
        sync(player);
        syncVisual(player);
    }

    private static boolean pay(ServerPlayer player, CollectorEffectsCatalog.Effect effect) {
        var inventory = player.getInventory();
        int count = inventory.countItem(effect.payment());
        int needed = effect.price();
        if (count < needed) {
            var core = ArchonEffects.foodMemory(player);
            if (core == null || !core.consumeStored(effect.payment(), needed - count)) return false;
        }
        for (int i = 0; i < inventory.getContainerSize() && needed > 0; i++) {
            var stack = inventory.getItem(i);
            if (!stack.is(effect.payment())) continue;
            int take = Math.min(stack.getCount(), needed);
            stack.shrink(take);
            needed -= take;
        }
        inventory.setChanged();
        return true;
    }

    public static void register(BusGroup bus) {
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> {
            var reg = event.registrar("3");
            reg.playToServer(Action.TYPE, Action.CODEC, (packet, context) -> {
                if (context.player() instanceof ServerPlayer player) action(player, packet);
            });
            reg.playToClient(State.TYPE, State.CODEC, (packet, context) -> com.mdk.cosmetic.client.CollectorStyleClient.receive(packet));
            reg.playToClient(Visual.TYPE, Visual.CODEC, (packet, context) -> com.mdk.cosmetic.client.CollectorStyleClient.receive(packet));
        });
        net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent.BUS.addListener((net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent e) -> {
            if(e.getEntity() instanceof ServerPlayer p && (e.getSlot()==net.minecraft.world.entity.EquipmentSlot.HEAD
                    || e.getSlot()==net.minecraft.world.entity.EquipmentSlot.CHEST)
                    && CollectorArmorTiers.tier(e.getTo(),e.getSlot())>0) CollectorArmorFear.migrate(p);
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CollectorArmorFear.migrate(p);
                sync(p);
                syncVisual(p);
            }
        });
        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getTarget() instanceof ServerPlayer other) {
                ForgePayloads.sendToPlayer(p, visual(other));
            }
        });
        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener((PlayerEvent.Clone e) -> {
            var old = e.getOriginal().getPersistentData();
            var next = e.getEntity().getPersistentData();
            if (old.contains(KEY)) next.put(KEY, old.getCompoundOrEmpty(KEY).copy());
            next.putLong(CollectorArmorFear.TAUNT_CD, old.getLongOr(CollectorArmorFear.TAUNT_CD, 0L));
            next.putLong(CollectorArmorFear.FEAR_CD, old.getLongOr(CollectorArmorFear.FEAR_CD, 0L));
            if (old.contains(Holsters.INVENTORY_KEY)) next.put(Holsters.INVENTORY_KEY, old.getCompoundOrEmpty(Holsters.INVENTORY_KEY).copy());
            for (int i = 1; i <= 3; i++) next.putLong("MDKSwordCooldown" + i, old.getLongOr("MDKSwordCooldown" + i, 0L));
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> LAST_VISUAL.remove(e.getEntity().getUUID()));
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.player() instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()) return;
            if (p.tickCount % 3 == 0) syncVisual(p);
        });
    }
}
