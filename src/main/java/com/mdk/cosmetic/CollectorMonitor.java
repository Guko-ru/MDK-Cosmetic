package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

public final class CollectorMonitor {
    private static final String SOURCE_ID = "MDKMonitorSource";
    private static final String HEART_SOURCE = "MDKMonitorHeartSource";
    private record ShipEditor(CollectorMonitorBlockEntity anchor,CollectorShipWorkshop ship){}
    private static final java.util.WeakHashMap<ServerPlayer,ShipEditor> SHIP_EDITORS=new java.util.WeakHashMap<>();

    private CollectorMonitor() {}

    public record Save(BlockPos pos,CompoundTag page) implements CustomPacketPayload {
        static final Type<Save> TYPE=new Type<>(CollectorHelpers.id("monitor_save"));
        static final StreamCodec<RegistryFriendlyByteBuf,Save> CODEC=StreamCodec.of(
                (b,p) -> {
                    b.writeBlockPos(p.pos);
                    writeDocument(b, CollectorMonitorDocument.normalize(p.page));
                }, b -> new Save(b.readBlockPos(), readDocument(b)));
        @Override public Type<Save> type(){return TYPE;}
    }

    private static void writeDocument(RegistryFriendlyByteBuf buf, CompoundTag page) {
        buf.writeUtf(page.getStringOr("Text", ""), CollectorMonitorDocument.MAX_TEXT);
        buf.writeMedium(page.getIntOr("Color", 0));
        buf.writeByte(page.getIntOr("Size", 0));
        var spans = page.getListOrEmpty("Spans");
        buf.writeVarInt(spans.size());
        for (var entry : spans) {
            var span = (CompoundTag) entry;
            buf.writeVarInt(span.getIntOr("Start", 0));
            buf.writeVarInt(span.getIntOr("End", 0));
            boolean color = span.contains("Color"), background = span.contains("Background"), size = span.contains("Size");
            buf.writeByte(span.getIntOr("Flags", 0) | (color ? 16 : 0) | (background ? 32 : 0) | (size ? 64 : 0));
            if (color) buf.writeMedium(span.getIntOr("Color", 0));
            if (background) buf.writeMedium(span.getIntOr("Background", 0));
            if (size) buf.writeByte(span.getIntOr("Size", 0));
        }
        int[] paragraphs = page.getIntArray("Paragraphs").orElse(new int[0]);
        buf.writeVarInt(paragraphs.length);
        for (int paragraph : paragraphs) buf.writeVarInt(paragraph);
    }

    private static CompoundTag readDocument(RegistryFriendlyByteBuf buf) {
        var page = new CompoundTag();
        page.putBoolean("Rich", true);
        page.putString("Text", buf.readUtf(CollectorMonitorDocument.MAX_TEXT));
        page.putInt("Color", buf.readUnsignedMedium());
        page.putInt("Size", buf.readUnsignedByte());
        var spans = new ListTag();
        int spanCount = readCount(buf, CollectorMonitorDocument.MAX_SPANS);
        for (int i = 0; i < spanCount; i++) {
            var span = new CompoundTag();
            span.putInt("Start", buf.readVarInt());
            span.putInt("End", buf.readVarInt());
            int flags = buf.readUnsignedByte();
            span.putInt("Flags", flags & 15);
            if ((flags & 16) != 0) span.putInt("Color", buf.readUnsignedMedium());
            if ((flags & 32) != 0) span.putInt("Background", buf.readUnsignedMedium());
            if ((flags & 64) != 0) span.putInt("Size", buf.readUnsignedByte());
            spans.add(span);
        }
        page.put("Spans", spans);
        int[] paragraphs = new int[readCount(buf, CollectorMonitorDocument.MAX_LINES)];
        for (int i = 0; i < paragraphs.length; i++) paragraphs[i] = buf.readVarInt();
        page.putIntArray("Paragraphs", paragraphs);
        return page;
    }

    private static int readCount(RegistryFriendlyByteBuf buf, int maximum) {
        int count = buf.readVarInt();
        if (count < 0 || count > maximum) throw new io.netty.handler.codec.DecoderException("Invalid monitor document length");
        return count;
    }

    public record Snapshot(BlockPos pos,boolean editable,int width,int height,CompoundTag page,CompoundTag frame)
            implements CustomPacketPayload {
        static final Type<Snapshot> TYPE=new Type<>(CollectorHelpers.id("monitor_snapshot"));
        static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{
            b.writeBlockPos(p.pos); b.writeBoolean(p.editable); b.writeVarInt(p.width); b.writeVarInt(p.height);
            b.writeNbt(p.page); b.writeNbt(p.frame);
        },b->new Snapshot(b.readBlockPos(),b.readBoolean(),b.readVarInt(),b.readVarInt(),b.readNbt(),b.readNbt()));
        @Override public Type<Snapshot> type(){return TYPE;}
    }

    static void register(Registration event) {
        var reg=event.registrar("3");
        reg.playToServer(Save.TYPE,Save.CODEC,(packet,ctx)->{
            if(ctx.player() instanceof ServerPlayer player) save(player,packet);
        });
        reg.playToClient(Snapshot.TYPE,Snapshot.CODEC,(packet,ctx)->com.mdk.cosmetic.client.CollectorMonitorScreen.open(packet));
    }

    public static void open(ServerPlayer player,CollectorMonitorBlockEntity anchor) {
        var at=anchor.layout();
        var ship=CollectorShipWorkshop.at(anchor.getLevel(),anchor.getBlockPos());
        if(ship==null ? !near(player,at) : !CollectorShipInteraction.outside(()->nearShip(player,ship,at)))return;
        if(ship==null)SHIP_EDITORS.remove(player);else SHIP_EDITORS.put(player,new ShipEditor(anchor,ship));
        if(anchor.getLevel() instanceof ServerLevel level)tick(level,anchor);
        boolean editable = anchor.mayEdit(player);
        var page = editable ? CollectorMonitorDocument.normalize(anchor.page()) : new CompoundTag();
        ForgePayloads.sendToPlayer(player,new Snapshot(at.anchor(),editable,at.width(),at.height(),page,anchor.frame()));
        CollectorInteractionMotion.confirmedPanel(player, CollectorInteractionMotion.Motion.COLLECTOR_MONITOR);
    }

    private static void save(ServerPlayer player,Save packet) {
        var editor=SHIP_EDITORS.get(player);
        if(editor!=null && editor.anchor().getBlockPos().equals(packet.pos)){
            var anchor=editor.anchor();
            var ship=editor.ship();
            if(ship.world()==null || ship.level().getBlockEntity(packet.pos)!=anchor
                    || !anchor.mayEdit(player) || !nearShip(player,ship,anchor.layout())){
                SHIP_EDITORS.remove(player);return;
            }
            updatePage(player,anchor,packet.page);
            open(player,anchor);
            return;
        }
        var world=player.level();
        if (!world.hasChunkAt(packet.pos) || !(world.getBlockEntity(packet.pos) instanceof CollectorMonitorBlockEntity node)) return;
        var anchor=node.resolvedAnchor();
        if (!anchor.mayEdit(player) || !near(player,anchor.layout()) || !player.mayInteract(world,node.getBlockPos())) return;
        updatePage(player,anchor,packet.page);
        open(player,anchor);
    }

    private static void updatePage(ServerPlayer player,CollectorMonitorBlockEntity anchor,CompoundTag page){
        var old = anchor.page();
        var next = CollectorMonitorDocument.normalize(page);
        if ((old.get("Sources") instanceof net.minecraft.nbt.CompoundTag)) next.put("Sources", old.getCompoundOrEmpty("Sources"));
        anchor.claim(player);
        anchor.setPage(next);
    }

    private static boolean nearShip(ServerPlayer player,CollectorShipWorkshop ship,CollectorMonitorBlockEntity.Layout area){
        for(int x=0;x<area.width();x++)for(int y=0;y<area.height();y++)
            if(ship.canReach(player,area.anchor().relative(area.facing().getCounterClockWise(),x).above(y),8))return true;
        return false;
    }

    private static boolean near(ServerPlayer player,CollectorMonitorBlockEntity.Layout area) {
        if (player.isSpectator()) return false;
        for(int x=0;x<area.width();x++) for(int y=0;y<area.height();y++) {
            var tile=area.anchor().relative(area.facing().getCounterClockWise(),x).above(y);
            if (player.distanceToSqr(Vec3.atCenterOf(tile))<64) return true;
        }
        return false;
    }

    static boolean heart(PlayerInteractEvent.RightClickBlock event) {
        boolean canceled = false;
        listener: {
            if (event.getHand()!=InteractionHand.MAIN_HAND || event.getUseBlock()==net.minecraftforge.common.util.Result.DENY
                    || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()
                    || !event.getItemStack().is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get())) break listener;
            if (!(event.getLevel() instanceof ServerLevel level)) break listener;
            var at=event.getPos();
            if (!player.mayInteract(level,at)) break listener;
            var entity=level.getBlockEntity(at);
            var heart = event.getItemStack();
            var selectedSource = heart.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty(HEART_SOURCE);
            if (entity==null && level.getBlockState(at).is(MDKCosmetic.ESSENCE_WORKTABLE.get()))
                entity=level.getBlockEntity(at.below());
            if (entity instanceof CollectorMonitorBlockEntity monitor) {
                var anchor=monitor.resolvedAnchor();
                if (!anchor.mayEdit(player)) { message(player,"denied"); }
                else if (selectedSource.isEmpty()) {
                    message(player,"source_first");
                }
                else {
                    var source=selectedSource;
                    var selected = resolve(player.level().getServer(),source);
                    if(selected==null) { message(player,"source_missing"); }
                    else if (selected instanceof CollectorMemoryCoreBlockEntity core
                            && !core.access().permits(player, CollectorMemoryAccess.STORAGE)) {
                        CollectorMemoryAccess.denied(player);
                    }
                    else {
                        var page=anchor.page().copy();
                        var links=page.getCompoundOrEmpty("Sources");
                        String kind=source.getStringOr("Kind", "");
                        links.put(kind,source);
                        if (kind.equals("import") || kind.equals("export")) links.put("transfer",source.copy());
                        page.put("Sources",links);
                        anchor.claim(player);
                        anchor.setPage(page);
                        tick(level,anchor);
                        message(player,"linked");
                    }
                }
            } else {
                String kind=kind(entity);
                if (kind.isEmpty()) break listener;
                // A normal click on the console is its link action. Sneaking selects it as a data source.
                if (kind.equals("ship") && !player.isShiftKeyDown()) break listener;
                if (entity instanceof CollectorMemoryCoreBlockEntity memory) {
                    if (!memory.access().permits(player, CollectorMemoryAccess.STORAGE)
                            && !memory.access().permits(player, CollectorMemoryAccess.ENGINE)) {
                        CollectorMemoryAccess.denied(player);
                    } else {
                        CollectorSacrificialFrame.selectMemory(heart, memory, player);
                        selectSource(heart, level, memory, kind);
                        player.displayClientMessage(Component.translatable("message.mdkcosmetic.heart_memory_selected"), true);
                    }
                } else if (entity instanceof CollectorTransferBlockEntity courier && !player.isShiftKeyDown()
                        && CollectorSacrificialFrame.selectedMemory(heart).linked()) {
                    var core = CollectorSacrificialFrame.selectedMemory(heart).followingShip(player.level().getServer());
                    if (core == null || !core.automationReady() || !core.access().permits(player, CollectorMemoryAccess.STORAGE)
                            || !courier.link.canConfigure(player)) {
                        CollectorMemoryAccess.denied(player);
                    } else {
                        courier.link.bind(core, player.getUUID());
                        courier.setChanged();
                        player.displayClientMessage(Component.translatable("message.mdkcosmetic.heart_device_linked"), true);
                    }
                } else {
                    selectSource(heart, level, entity, kind);
                    player.displayClientMessage(Component.translatable("message.mdkcosmetic.heart_source_selected"), true);
                }
            }
            canceled = true;
            event.setCancellationResult(InteractionResult.SUCCESS);
        
        }
        return canceled;
    }

    private static void selectSource(ItemStack heart, ServerLevel level, BlockEntity entity, String kind) {
        var source = new CompoundTag();
        source.putString("Kind", kind);
        source.putString("Dimension", level.dimension().location().toString());
        source.putLong("Pos", entity.getBlockPos().asLong());
        source.store("Id", net.minecraft.core.UUIDUtil.CODEC, identity(entity));
        CustomData.update(DataComponents.CUSTOM_DATA, heart, tag -> tag.put(HEART_SOURCE, source));
    }

    private static void message(ServerPlayer player,String action) {
        player.displayClientMessage(Component.translatable("screen.mdkcosmetic.monitor."+action),true);
    }

    private static String kind(BlockEntity entity) {
        if(entity instanceof CollectorMemoryCoreBlockEntity)return "memory";
        if(entity instanceof CollectorRecyclerBlockEntity)return "recycler";
        if(entity instanceof CollectorTransferBlockEntity courier)return courier.importer() ? "import" : "export";
        if(entity instanceof EssenceWorktableBlockEntity)return "exchange";
        if(entity instanceof CollectorShipStationBlockEntity && entity.getBlockState().is(CollectorShip.CONTROL_ITEM.get().getBlock()))return "ship";
        return "";
    }

    private static UUID identity(BlockEntity entity) {
        if(entity instanceof CollectorMemoryCoreBlockEntity memory)return memory.identity();
        var tag=com.mdk.cosmetic.platform.ForgeBlockData.of(entity);
        if(!tag.read(SOURCE_ID, net.minecraft.core.UUIDUtil.CODEC).isPresent()) { tag.store(SOURCE_ID, net.minecraft.core.UUIDUtil.CODEC,UUID.randomUUID()); entity.setChanged(); }
        return tag.read(SOURCE_ID, net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    private static BlockEntity resolve(MinecraftServer server,CompoundTag source) {
        var dimension=ResourceLocation.tryParse(source.getStringOr("Dimension", ""));
        if(dimension==null || !source.read("Id", net.minecraft.core.UUIDUtil.CODEC).isPresent())return null;
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,dimension));
        var pos=BlockPos.of(source.getLongOr("Pos", 0L));
        if(level==null || !level.hasChunkAt(pos))return null;
        var entity=level.getBlockEntity(pos);
        if(entity==null || !kind(entity).equals(source.getStringOr("Kind", "")))return null;
        UUID present=entity instanceof CollectorMemoryCoreBlockEntity memory ? memory.identity()
                : com.mdk.cosmetic.platform.ForgeBlockData.of(entity).read(SOURCE_ID, net.minecraft.core.UUIDUtil.CODEC).isPresent() ? com.mdk.cosmetic.platform.ForgeBlockData.of(entity).read(SOURCE_ID, net.minecraft.core.UUIDUtil.CODEC).orElse(null) : null;
        return source.read("Id", net.minecraft.core.UUIDUtil.CODEC).orElse(null).equals(present) ? entity : null;
    }

    public static void tick(ServerLevel level, CollectorMonitorBlockEntity anchor) {
        var page = anchor.page();
        var sources = new HashMap<String, BlockEntity>();
        var links = page.getCompoundOrEmpty("Sources");
        for (String name : links.keySet()) {
            var source = resolve(level.getServer(), links.getCompoundOrEmpty(name));
            if (source != null) sources.put(name, source);
        }
        var next = CollectorMonitorDocument.frame(page, token -> value(token, sources));
        if (!next.equals(anchor.frame())) anchor.setFrame(next);
    }

    private static ItemStack item(String id) {
        var key=ResourceLocation.tryParse(id);
        return key==null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private static String value(String expression,java.util.Map<String,BlockEntity> sources) {
        int dot=expression.indexOf('.');
        if(dot<0)return "{"+expression+"}";
        String kind=expression.substring(0,dot), field=expression.substring(dot+1);
        var source=sources.get(kind);
        if(source instanceof CollectorMemoryCoreBlockEntity memory) {
            if(field.equals("types"))return Integer.toString(memory.types());
            if(field.startsWith("count:")) {
                var sample=item(field.substring(6));
                if(sample.isEmpty())return "—";
                long sum=0;
                for(int i=0;i<memory.types();i++)if(memory.view(i).is(sample.getItem()))
                    sum+=Math.min(Long.MAX_VALUE-sum,memory.countAt(i));
                return Long.toString(sum);
            }
        } else if(source instanceof CollectorRecyclerBlockEntity recycler) {
            return switch(field) {
                case "raw"->CollectorRecyclingValues.format(recycler.raw());
                case "processed"->Long.toString(recycler.processed());
                case "produced"->Long.toString(recycler.produced());
                case "active"->recycler.locked() && !recycler.paused() ? "✓" : "—";
                default -> "—";
            };
        } else if(source instanceof CollectorTransferBlockEntity courier) {
            return switch(field) {
                case "moved"->Long.toString(courier.moved());
                case "last"->Integer.toString(courier.data.get(6));
                case "buffer"->Integer.toString(courier.getItem(0).getCount());
                case "status"->Integer.toString(courier.status());
                case "enabled"->courier.enabled() ? "✓" : "—";
                case "linked"->courier.link.linked() ? "✓" : "—";
                case "blacklist"->courier.blacklist() ? "✓" : "—";
                case "exact"->courier.exact() ? "✓" : "—";
                case "redstone"->Integer.toString(courier.redstone());
                case "filter" -> courier.filterItems().limit(24)
                        .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
                        .collect(java.util.stream.Collectors.joining(", ")) + (courier.filterCount() > 24 ? " …" : "");
                default->"—";
            };
        } else if(source instanceof EssenceWorktableBlockEntity exchange) {
            return switch(field) {
                case "progress"->Integer.toString(exchange.data.get(0));
                case "coin_progress"->Integer.toString(exchange.data.get(1));
                case "connected"->exchange.connected() ? "✓" : "—";
                default->"—";
            };
        } else if(kind.equals("ship") && source instanceof CollectorShipStationBlockEntity) {
            return shipValue(field,CollectorShip.monitorData(source.getLevel(),source.getBlockPos()));
        }
        return "—";
    }

    /** Compact translation markers are resolved on each viewer's client, before text wrapping. */
    private static String localized(String code){return "\uE100"+code+"\uE101";}
    private static String shipValue(String field,CompoundTag data){
        if(data.isEmpty())return "—";
        if(field.equals("engine") || field.equals("state"))return localized(data.getBooleanOr("Engine", false) ? "e:running" : "e:stopped");
        if(field.equals("enabled"))return data.getBooleanOr("Engine", false) ? "1" : "0";
        if(field.equals("fuel_cost"))return Integer.toString(data.getIntOr("FuelCost", 0));
        if(field.equals("fuel"))return Long.toString(data.getLongOr("Fuel", 0L));
        if(field.equals("fuel_interval"))return Integer.toString(data.contains("FuelInterval") ? data.getIntOr("FuelInterval", 0) : 600);
        if(field.equals("fuel_remaining"))return Integer.toString(data.getIntOr("FuelRemaining", 0));
        if(field.equals("gear"))return Integer.toString(data.getIntOr("Gear", 0));
        var installations=data.getListOrEmpty("Mechanisms");
        if(field.equals("mechanisms")){
            var entries=new java.util.ArrayList<String>();
            for(var tag:installations){var entry=(CompoundTag)tag;entries.add(entry.getIntOr("Slot", 0)+" · "+localized("k:"+entry.getStringOr("Kind", ""))+": "+localized("m:"+entry.getStringOr("State", "")));}
            return entries.isEmpty() ? "—" : String.join("; ",entries);
        }
        if(field.equals("mechanism_count"))return Integer.toString(installations.size());
        var parts=field.split("\\.");
        if(parts.length==3 && parts[0].equals("mechanism")){
            int slot;try{slot=Integer.parseInt(parts[1]);}catch(NumberFormatException invalid){return "—";}
            for(var tag:installations){var entry=(CompoundTag)tag;if(entry.getIntOr("Slot", 0)!=slot)continue;
                return switch(parts[2]){
                    case "state" -> localized("m:"+entry.getStringOr("State", ""));
                    case "kind" -> localized("k:"+entry.getStringOr("Kind", ""));
                    case "length", "extension" -> String.format(java.util.Locale.ROOT,"%.1f",entry.getDoubleOr("Extension", 0D));
                    case "id" -> entry.read("Id", net.minecraft.core.UUIDUtil.CODEC).isPresent() ? entry.read("Id", net.minecraft.core.UUIDUtil.CODEC).orElse(null).toString() : "—";
                    default -> "—";
                };
            }
        }
        return "—";
    }
}
