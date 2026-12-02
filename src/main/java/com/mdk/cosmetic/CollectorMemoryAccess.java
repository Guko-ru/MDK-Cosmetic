package com.mdk.cosmetic;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** The account UUID survives renames, docking and moving a mined core. Unclaimed invitations
 * are resolved the first time the named server player accesses this memory. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = MDKCosmetic.MOD_ID)
public final class CollectorMemoryAccess {
    public static final int STORAGE = 1, ENGINE = 2, PORTAL = 4;
    private final CollectorMemoryCoreBlockEntity core;
    private String ownerName = "";
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private final Map<String, Member> invited = new LinkedHashMap<>();
    private record Member(String name, int flags) {}

    CollectorMemoryAccess(CollectorMemoryCoreBlockEntity core) { this.core = core; }

    public void placedBy(Player player) {
        if (core.resonance().owner() == null) core.resonance().bind(player);
        isOwner(player);
    }

    public boolean isOwner(Player player) {
        if (player == null || !player.getUUID().equals(core.resonance().owner())) return false;
        String name = player.getGameProfile().getName();
        if (!ownerName.equals(name)) { ownerName = name; core.setChanged(); }
        return true;
    }

    public boolean permits(Player player, int flag) {
        if (isOwner(player)) return true;
        if (player == null) return false;
        var uuid = player.getUUID();
        var name = player.getGameProfile().getName();
        Member entry = members.get(uuid);
        if (entry == null && (entry = invited.remove(name.toLowerCase(Locale.ROOT))) != null) {
            members.put(uuid, entry);
            core.setChanged();
        }
        if (entry != null && !name.equals(entry.name())) {
            entry = new Member(name, entry.flags());
            members.put(uuid, entry);
            core.setChanged();
        }
        return entry != null && (entry.flags() & flag) != 0;
    }

    @net.minecraftforge.eventbus.api.listener.SubscribeEvent
    public static boolean protectCore(net.minecraftforge.event.level.BlockEvent.BreakEvent event) {
        boolean canceled = false;
        listener: {
            if (event.getLevel().getBlockEntity(event.getPos()) instanceof CollectorMemoryCoreBlockEntity core
                    && core.resonance().owner() != null && !core.access().isOwner(event.getPlayer())) {
                canceled = true;
                denied(event.getPlayer());
            }
        
        }
        return canceled;
    }

    boolean permitsId(UUID uuid) {
        return uuid != null && (uuid.equals(core.resonance().owner()) || members.containsKey(uuid));
    }

    boolean permitsId(UUID uuid,int flag) {
        if(uuid==null)return false;
        if(uuid.equals(core.resonance().owner()))return true;
        var entry=members.get(uuid);
        return entry!=null && (entry.flags()&flag)!=0;
    }

    static void denied(Player player) {
        if (player != null) player.displayClientMessage(Component.translatable("memory_access.mdkcosmetic.denied"), true);
    }

    boolean edit(ServerPlayer actor, String name, int flags) {
        if (!isOwner(actor) || !name.matches("[A-Za-z0-9_]{1,16}") || name.equalsIgnoreCase(ownerName)
                || flags != 0 && ((flags & STORAGE) == 0 || (flags & ~7) != 0)) return false;
        String key = name.toLowerCase(Locale.ROOT);
        var online = actor.level().getServer().getPlayerList().getPlayerByName(name);
        var uuid = online != null ? online.getUUID() : members.entrySet().stream()
                .filter(e -> e.getValue().name().equalsIgnoreCase(name)).map(Map.Entry::getKey).findFirst().orElse(null);
        if (uuid != null && uuid.equals(core.resonance().owner())) return false;
        invited.remove(key);
        if (flags == 0) {
            if (uuid != null) members.remove(uuid);
        } else if (uuid != null) members.put(uuid, new Member(online == null ? name : online.getGameProfile().getName(), flags));
        else invited.put(key, new Member(name, flags));
        core.setChanged();
        return true;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("OwnerName", ownerName);
        var entries = new ListTag();
        members.forEach((uuid, member) -> entries.add(entryTag(uuid, member)));
        invited.values().forEach(member -> entries.add(entryTag(null, member)));
        tag.put("Members", entries);
        return tag;
    }

    private static CompoundTag entryTag(UUID uuid, Member member) {
        var tag = new CompoundTag();
        if (uuid != null) tag.store("Id", net.minecraft.core.UUIDUtil.CODEC, uuid);
        tag.putString("Name", member.name());
        tag.putInt("Flags", member.flags());
        return tag;
    }

    void load(CompoundTag tag) {
        ownerName = tag.getStringOr("OwnerName", "");
        members.clear();
        invited.clear();
        for (var element : tag.getListOrEmpty("Members")) {
            var e = (CompoundTag) element;
            var member = new Member(e.getStringOr("Name", ""), e.getIntOr("Flags", 0) & 7);
            if ((member.flags() & STORAGE) == 0 || member.name().isBlank()) continue;
            if (e.read("Id", net.minecraft.core.UUIDUtil.CODEC).isPresent()) members.put(e.read("Id", net.minecraft.core.UUIDUtil.CODEC).orElse(null), member);
            else invited.put(member.name().toLowerCase(Locale.ROOT), member);
        }
    }
}
