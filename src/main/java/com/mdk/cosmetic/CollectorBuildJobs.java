package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CollectorBuildJobs {
    private static final int GROUP = 512;
    private static final net.minecraft.world.level.saveddata.SavedDataType<Jobs> JOB_FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdkcosmetic_helper_builds", Jobs::new, Jobs::load);
    public record Cell(BlockPos pos, String state) {}
    private record Part(BlockPos pos, String raw, BlockState state) {}
    private record WorkEvent(long time, String action, String detail, String position) {}
    private static final int HISTORY_PAGE=8, DETAIL_PAGE=12, PREVIEW_LIMIT=4096;
    private static final class Job {
        final List<Part> parts=new ArrayList<>();
        final Map<BlockPos,BlockState> paired=new HashMap<>();
        final Map<String,Integer> placed=new LinkedHashMap<>();
        final List<WorkEvent> events=new ArrayList<>();
        BlockPos origin;
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        int id,cursor,expected,rotation,skipped,deferredWithoutProgress;
        long nextWork;
        boolean running,clear,ignore;
        String name="", missing="";

        void log(String action,String detail,BlockPos pos){
            events.add(new WorkEvent(System.currentTimeMillis(),action,detail,pos==null?"":pos.toShortString()));
        }
    }

    private static final class Jobs extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
        final Map<UUID,Job> selected=new HashMap<>();
        final Map<UUID,Job> uploads=new HashMap<>();
        final Map<UUID,LinkedHashMap<Integer,Job>> history=new HashMap<>();
        int nextId=1;

        LinkedHashMap<Integer,Job> history(UUID owner){return history.computeIfAbsent(owner,key->new LinkedHashMap<>());}

        static Jobs load(CompoundTag root,HolderLookup.Provider registries){
            var data=new Jobs();
            data.nextId=Math.max(1,root.getIntOr("NextId", 0));
            var registry=registries.lookupOrThrow(Registries.BLOCK);
            var rows=root.getListOrEmpty("Jobs");
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompoundOrEmpty(i);
                if(!row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent())continue;
                var dimension=net.minecraft.resources.Identifier.tryParse(row.getStringOr("Dimension", ""));
                if(dimension==null)continue;
                long[] positions=row.getLongArray("Positions").orElse(new long[0]);
                int[] states=row.getIntArray("States").orElse(new int[0]);
                if(positions.length!=states.length||positions.length==0||positions.length>2_000_000)continue;
                var palette=new ArrayList<String>();
                if((row.get("StateNames") instanceof net.minecraft.nbt.ListTag)){
                    var names=row.getListOrEmpty("StateNames");
                    for(int j=0;j<names.size();j++)palette.add(names.getStringOr(j, ""));
                }else{
                    var old=row.getListOrEmpty("Palette");
                    for(int j=0;j<old.size();j++){
                        var item=old.getCompoundOrEmpty(j);
                        var state=NbtUtils.readBlockState(registry,item);
                        palette.add(state.isAir()?item.getStringOr("Name", ""):net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
                    }
                }
                var supported=new ArrayList<BlockState>(palette.size());
                for(var state:palette)supported.add(readState(registry,state,Rotation.NONE));
                var job=new Job();
                job.id=row.contains("Id")?row.getIntOr("Id", 0):data.nextId++;
                data.nextId=Math.max(data.nextId,job.id+1);
                job.name=row.getStringOr("Name", "");
                job.origin=BlockPos.of(row.getLongOr("Origin", 0L));
                job.dimension=net.minecraft.resources.ResourceKey.create(Registries.DIMENSION,dimension);
                job.clear=row.contains("Clear")?row.getBooleanOr("Clear", false):row.getBooleanOr("Replace", false);
                job.ignore=!row.contains("Ignore")||row.getBooleanOr("Ignore", false);
                job.rotation=Math.floorMod(row.getIntOr("Rotation", 0),4);
                job.expected=positions.length;
                job.cursor=Math.clamp(row.getIntOr("Cursor", 0),0,positions.length);
                job.skipped=row.getIntOr("Skipped", 0);
                job.missing=row.getStringOr("Missing", "");
                var counts=row.getCompoundOrEmpty("Placed");
                for(String name:counts.keySet())job.placed.put(name,counts.getIntOr(name, 0));
                var events=row.getListOrEmpty("Events");
                for(int j=0;j<events.size();j++){
                    var event=events.getCompoundOrEmpty(j);
                    job.events.add(new WorkEvent(event.getLongOr("Time", 0L),event.getStringOr("Action", ""),event.getStringOr("Detail", ""),event.getStringOr("Position", "")));
                }
                if(row.getBooleanOr("Running", false))job.log("server_stop","",null);
                for(int j=0;j<positions.length;j++){
                    int index=states[j];
                    if(index<0||index>=palette.size())break;
                    job.parts.add(new Part(BlockPos.of(positions[j]),palette.get(index),supported.get(index)));
                }
                if(job.parts.size()!=job.expected)continue;
                pairError(job);
                UUID owner=row.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null);
                data.history(owner).put(job.id,job);
                if(job.cursor<job.expected&&(!row.contains("Id")||row.getBooleanOr("Selected", false)))data.selected.put(owner,job);
            }
            return data;
        }

        @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider registries){
            var rows=new ListTag();
            history.forEach((owner,entries)->entries.values().forEach(job->{
                var row=new CompoundTag();
                row.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);
                row.putInt("Id",job.id);
                row.putString("Name",job.name);
                row.putString("Dimension",job.dimension.identifier().toString());
                row.putLong("Origin",job.origin.asLong());
                row.putBoolean("Clear",job.clear);
                row.putBoolean("Ignore",job.ignore);
                row.putBoolean("Selected",selected.get(owner)==job);
                row.putBoolean("Running",job.running);
                row.putInt("Cursor",job.cursor);
                row.putInt("Rotation",job.rotation);
                row.putInt("Skipped",job.skipped);
                row.putString("Missing",job.missing);
                var palette=new LinkedHashMap<String,Integer>();
                long[] positions=new long[job.expected];
                int[] states=new int[job.expected];
                for(int i=0;i<job.expected;i++){
                    var part=job.parts.get(i);
                    positions[i]=part.pos.asLong();
                    states[i]=palette.computeIfAbsent(part.raw,unused->palette.size());
                }
                var names=new ListTag();
                for(var name:palette.keySet())names.add(net.minecraft.nbt.StringTag.valueOf(name));
                row.put("StateNames",names);
                row.putLongArray("Positions",positions);
                row.putIntArray("States",states);
                var counts=new CompoundTag();
                job.placed.forEach(counts::putInt);
                row.put("Placed",counts);
                var events=new ListTag();
                job.events.forEach(event->{
                    var tag=new CompoundTag();
                    tag.putLong("Time",event.time);tag.putString("Action",event.action);
                    tag.putString("Detail",event.detail);tag.putString("Position",event.position);
                    events.add(tag);
                });
                row.put("Events",events);
                rows.add(row);
            }));
            root.putInt("NextId",nextId);
            root.put("Jobs",rows);
            return root;
        }
    }

    private static Jobs jobs(ServerPlayer p){
        return p.level().getServer().overworld().getDataStorage().computeIfAbsent(JOB_FACTORY);
    }

    public record Upload(int command,int size,int rotation,boolean clear,boolean ignore,String name,BlockPos origin,List<Cell> cells)
            implements CustomPacketPayload {
        static final Type<Upload> TYPE=new Type<>(CollectorHelpers.id("helper_build"));
        static final StreamCodec<RegistryFriendlyByteBuf,Upload> CODEC=StreamCodec.of((b,p)->{
            b.writeByte(p.command);b.writeVarInt(p.size);b.writeVarInt(p.rotation);b.writeBoolean(p.clear);b.writeBoolean(p.ignore);
            b.writeUtf(p.name,120);b.writeBlockPos(p.origin);b.writeVarInt(p.cells.size());
            for(var cell:p.cells){b.writeBlockPos(cell.pos);b.writeUtf(cell.state,256);}
        },b->{
            int cmd=b.readUnsignedByte(),size=b.readVarInt(),rotation=b.readVarInt();
            boolean clear=b.readBoolean(),ignore=b.readBoolean();
            var name=b.readUtf(120);var origin=b.readBlockPos();int n=b.readVarInt();
            if(n<0||n>GROUP)throw new IllegalArgumentException("Invalid schematic batch");
            var cells=new ArrayList<Cell>(n);
            for(int i=0;i<n;i++)cells.add(new Cell(b.readBlockPos(),b.readUtf(256)));
            return new Upload(cmd,size,rotation,clear,ignore,name,origin,cells);
        });
        @Override public Type<Upload> type(){return TYPE;}
    }

    public record Status(int done,int total,boolean running,String missing,BlockPos work,int id,boolean clear,boolean ignore)
            implements CustomPacketPayload {
        public static final Status EMPTY=new Status(0,0,false,"",BlockPos.ZERO,0,true,true);
        static final Type<Status> TYPE=new Type<>(CollectorHelpers.id("helper_build_status"));
        static final StreamCodec<RegistryFriendlyByteBuf,Status> CODEC=StreamCodec.of((b,p)->{
            b.writeVarInt(p.done);b.writeVarInt(p.total);b.writeBoolean(p.running);b.writeUtf(p.missing,512);b.writeBlockPos(p.work);
            b.writeVarInt(p.id);b.writeBoolean(p.clear);b.writeBoolean(p.ignore);
        },b->new Status(b.readVarInt(),b.readVarInt(),b.readBoolean(),b.readUtf(512),b.readBlockPos(),b.readVarInt(),b.readBoolean(),b.readBoolean()));
        @Override public Type<Status> type(){return TYPE;}
    }

    public record History(CompoundTag data) implements CustomPacketPayload {
        static final Type<History> TYPE=new Type<>(CollectorHelpers.id("helper_build_history"));
        static final StreamCodec<RegistryFriendlyByteBuf,History> CODEC=StreamCodec.of((b,p)->b.writeNbt(p.data),b->new History(b.readNbt()));
        @Override public Type<History> type(){return TYPE;}
    }

    private CollectorBuildJobs(){}

    static void register(net.neoforged.neoforge.network.registration.PayloadRegistrar reg){
        reg.playToServer(Upload.TYPE,Upload.CODEC,(msg,ctx)->{if(ctx.player() instanceof ServerPlayer p)upload(p,msg);});
        reg.playToClient(Status.TYPE,Status.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorHelpersClient.buildStatus(msg));
        reg.playToClient(History.TYPE,History.CODEC,(msg,ctx)->com.mdk.cosmetic.client.CollectorHelpersClient.buildHistory(msg.data));
    }

    public static void sendSchematic(BlockPos origin,int rotation,boolean clear,List<Cell> cells){
        sendSchematic(origin,rotation,clear,true,"",cells);
    }
    public static void sendSchematic(BlockPos origin,int rotation,boolean clear,boolean ignore,String name,List<Cell> cells){
        com.mdk.cosmetic.client.CollectorHelpersClient.queueSchematic(origin,rotation,clear,ignore,name,cells);
    }
    public static void beginUpload(BlockPos origin,int rotation,boolean clear,boolean ignore,String name,int size){
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Upload(0,size,rotation,clear,ignore,name,origin,List.of()));
    }
    public static int uploadNext(List<Cell> cells,int start){
        int end=Math.min(cells.size(),start+GROUP);
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Upload(1,0,0,false,false,"",BlockPos.ZERO,cells.subList(start,end)));
        if(end==cells.size())control(9);
        return end;
    }
    public static void control(int command){control(command,0,0,true,true);}
    public static void control(int command,int id,int page,boolean clear,boolean ignore){
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new Upload(command,id,page,clear,ignore,"",BlockPos.ZERO,List.of()));
    }

    private static void upload(ServerPlayer p,Upload msg){
        if(p.isSpectator()||!p.isAlive()||!CollectorHelpers.enabled(p,0)||!(p.containerMenu instanceof CollectorEquipmentMenu))return;
        UUID owner=p.getUUID();
        var store=jobs(p);
        var job=store.selected.get(owner);
        switch(msg.command){
            case 0->{
                if(msg.size<1||msg.size>2_000_000||job!=null&&job.running
                        ||p.distanceToSqr(Vec3.atCenterOf(msg.origin))>Math.pow(64+8*HelperSkills.training(CollectorHelpers.data(p),0),2))return;
                var draft=new Job();
                draft.origin=msg.origin;draft.dimension=p.level().dimension();draft.expected=msg.size;draft.clear=msg.clear;draft.ignore=msg.ignore;
                draft.rotation=Math.floorMod(msg.rotation,4);draft.name=msg.name;
                store.uploads.put(owner,draft);
            }
            case 1->{append(p,store,msg.cells);return;}
            case 2,9->{
                if(msg.command==9){
                    var draft=store.uploads.remove(owner);
                    if(draft==null||draft.parts.size()!=draft.expected||job!=null&&job.running)return;
                    if(!p.level().dimension().equals(draft.dimension))return;
                    job=draft;job.id=store.nextId++;
                    store.history(owner).put(job.id,job);
                    store.selected.put(owner,job);
                    job.log("started","",null);
                }else{
                    if(job==null||job.running||job.cursor==job.expected)return;
                    if(msg.size==job.id){job.clear=msg.clear;job.ignore=msg.ignore;}
                    job.log("resumed","",null);
                }
                var malformed=pairError(job);
                if(malformed!=null){pause(p,job,"invalid_pair",malformed.raw,malformed.pos);return;}
                job.deferredWithoutProgress=0;
                job.running=true;job.missing="";job.nextWork=0;
                store.setDirty();
                CollectorHelpers.data(p).putBoolean("Away0",true);
                CollectorHelpers.sync(p);
            }
            case 3->{if(job!=null&&job.running)pause(p,job,"player_pause","",null);}
            case 4->{
                store.uploads.remove(owner);
                if(job!=null&&job.cursor<job.expected)pause(p,job,"player_cancel","",null);
                store.selected.remove(owner);store.setDirty();
            }
            case 5->{history(p,store,msg.size,msg.rotation);return;}
            case 6->{
                var old=store.history(owner).get(msg.size);
                if(old==null||old.cursor==old.expected||job!=null&&job.running)return;
                store.uploads.remove(owner);
                store.selected.put(owner,old);store.setDirty();
                restored(p,old);
            }
            case 7->{
                var old=store.history(owner).get(msg.size);
                if(old!=null&&!old.running){
                    if(job==old)store.selected.remove(owner);
                    store.history(owner).remove(old.id);store.setDirty();
                }
                history(p,store,0,msg.rotation);
            }
            case 8->{history(p,store,-msg.size,msg.rotation);return;}
            default->{return;}
        }
        status(p);
    }

    private static void append(ServerPlayer p,Jobs store,List<Cell> cells){
        var draft=store.uploads.get(p.getUUID());
        if(draft==null||!p.level().dimension().equals(draft.dimension)||draft.parts.size()+cells.size()>draft.expected)return;
        var turn=Rotation.values()[draft.rotation];
        var registry=p.registryAccess().lookupOrThrow(Registries.BLOCK);
        for(var cell:cells){
            var relative=cell.pos.rotate(turn);
            long x=(long)relative.getX()+draft.origin.getX(),z=(long)relative.getZ()+draft.origin.getZ(),y=(long)relative.getY()+draft.origin.getY();
            var pos=new BlockPos((int)x,(int)y,(int)z);
            if(x!=pos.getX()||y!=pos.getY()||z!=pos.getZ()||!p.level().getWorldBorder().isWithinBounds(pos)||p.level().isOutsideBuildHeight(pos)){
                store.uploads.remove(p.getUUID());
                CollectorHelpers.message(p,"invalid_position",cell.state,pos.toShortString());
                status(p);
                return;
            }
            var state=readState(registry,cell.state,turn);
            String raw=state==null?cell.state:net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state);
            draft.parts.add(new Part(pos,raw,state));
        }
    }

    private static BlockState readState(HolderLookup<Block> registry,String raw,Rotation rotation){
        try{
            var state=BuilderBlocks.parse(registry,raw).rotate(rotation);
            return allowed(state)?state:null;
        }catch(com.mojang.brigadier.exceptions.CommandSyntaxException invalid){return null;}
    }

    private static void history(ServerPlayer p,Jobs store,int id,int page){
        var entries=store.history(p.getUUID());
        var payload=new CompoundTag();
        if(id==0){
            var rows=new ListTag();
            int pages=Math.max(1,(entries.size()+HISTORY_PAGE-1)/HISTORY_PAGE);
            page=Math.clamp(page,0,pages-1);
            var reverse=new ArrayList<>(entries.values()).reversed();
            for(int i=page*HISTORY_PAGE;i<Math.min(reverse.size(),(page+1)*HISTORY_PAGE);i++)rows.add(summary(reverse.get(i)));
            payload.put("Rows",rows);payload.putInt("Page",page);payload.putInt("Pages",pages);
        }else{
            var job=entries.get(Math.abs(id));
            if(job==null)return;
            boolean log=id>0;
            payload=summary(job);
            payload.putBoolean("Log",log);
            var lines=new ListTag();
            int size=log?job.events.size():job.placed.size();
            int pages=Math.max(1,(size+DETAIL_PAGE-1)/DETAIL_PAGE);
            page=Math.clamp(page,0,pages-1);
            int start=page*DETAIL_PAGE,end=Math.min(size,start+DETAIL_PAGE);
            if(log){
                for(var event:job.events.reversed().subList(start,end)){
                    var line=new CompoundTag();
                    line.putLong("Time",event.time);line.putString("Action",event.action);
                    line.putString("Detail",event.detail);line.putString("Position",event.position);lines.add(line);
                }
            }else{
                var items=job.placed.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
                for(var item:items.subList(start,end)){
                    var line=new CompoundTag();
                    line.putString("Item",item.getKey());line.putInt("Count",item.getValue());lines.add(line);
                }
            }
            payload.put("Lines",lines);payload.putInt("Page",page);payload.putInt("Pages",pages);
        }
        PacketDistributor.sendToPlayer(p,new History(payload));
    }

    private static CompoundTag summary(Job job){
        var row=new CompoundTag();
        row.putInt("Id",job.id);row.putString("Name",job.name);row.putLong("Origin",job.origin.asLong());
        row.putInt("Done",job.cursor);row.putInt("Total",job.expected);row.putInt("Skipped",job.skipped);
        row.putString("Dimension",job.dimension.identifier().toString());row.putBoolean("Running",job.running);
        return row;
    }

    private static void restored(ServerPlayer p,Job job){
        var payload=summary(job);
        payload.putBoolean("Restored",true);payload.putInt("Rotation",job.rotation);
        long[] preview=new long[Math.min(PREVIEW_LIMIT,job.expected-job.cursor)];
        int length=0;
        for(int i=job.cursor;i<job.expected&&length<preview.length;i++){
            var part=job.parts.get(i);
            if(part.state!=null)preview[length++]=part.pos.asLong();
        }
        payload.putLongArray("Preview",java.util.Arrays.copyOf(preview,length));
        PacketDistributor.sendToPlayer(p,new History(payload));
    }

    public static boolean allowed(BlockState state) { return BuilderBlocks.allowed(state); }

    private static Part pairError(Job job) {
        job.paired.clear();
        for(var part:job.parts) {
            if(part.state==null||BuilderBlocks.otherHalf(part.pos,part.state)==null)continue;
            if(job.paired.putIfAbsent(part.pos,part.state)!=null)return part;
        }
        for(var part:job.parts) {
            if(part.state==null)continue;
            var other=BuilderBlocks.otherHalf(part.pos,part.state);
            if(other==null)continue;
            var opposite=job.paired.get(other);
            if(opposite==null || !BuilderBlocks.matchingHalf(part.state,opposite)
                    || !part.pos.equals(BuilderBlocks.otherHalf(other,opposite)))return part;
        }
        return null;
    }

    static boolean running(ServerPlayer p) {
        var job = jobs(p).selected.get(p.getUUID());
        return job != null && job.running;
    }

    static void tick(ServerPlayer p) {
        var store=jobs(p);
        var job=store.selected.get(p.getUUID());
        if(job==null || !job.running) return;
        if(!p.level().dimension().equals(job.dimension)){pause(p,job,"dimension",job.dimension.identifier().toString(),null);return;}
        if(!p.isAlive()||p.isSpectator()||!CollectorHelpers.enabled(p,0)){pause(p,job,"helper_unavailable","",null);return;}
        var level=p.level();
        long time=level.getGameTime()*50;
        if(time<job.nextWork)return;
        long interval=1900L-140L*CollectorHelpers.rank(p,0,0);
        job.nextWork=job.nextWork==0 || time-job.nextWork>interval?time+interval:job.nextWork+interval;
        int remainingBatch=1+CollectorHelpers.rank(p,0,2);
        for (int skipped=0;skipped<128+32*CollectorHelpers.rank(p,0,3) && job.cursor<job.parts.size() && remainingBatch>0;skipped++) {
            var part=job.parts.get(job.cursor);
            var pos=part.pos;
            if(part.state==null){
                if(!job.ignore){pause(p,job,"unsupported",part.raw,pos);return;}
                job.log("skipped_block",part.raw,pos);
                job.skipped++;job.cursor++;store.setDirty();
                CollectorHelpers.message(p,"skipped_block",part.raw,pos.toShortString());
                continue;
            }
            if(!level.hasChunkAt(pos)){pause(p,job,"chunk","",pos);return;}
            var other=BuilderBlocks.otherHalf(pos,part.state);
            if(BuilderBlocks.isSecondary(part.state)) {
                job.cursor++;
                store.setDirty();
                continue;
            }
            if(other!=null && !level.hasChunkAt(other)){pause(p,job,"chunk","",other);return;}
            var otherState=job.paired.get(other);
            var existing=level.getBlockState(pos);
            if(existing==part.state && (other==null || level.getBlockState(other)==otherState)) {
                job.cursor++; job.deferredWithoutProgress=0; store.setDirty(); continue;
            }
            if(other!=null&&otherState==null){pause(p,job,"invalid_pair",part.raw,pos);return;}
            if(!canPlace(p,job,pos,part.state) || other!=null && !canPlace(p,job,other,otherState)) {
                pause(p,job,"blocked","",pos); return;
            }
            if(!part.state.canSurvive(level,pos)) {
                if(++job.deferredWithoutProgress>=job.parts.size()-job.cursor) {
                    pause(p,job,"support",part.raw,pos);return;
                }
                job.parts.remove(job.cursor);
                job.parts.add(part);
                continue;
            }
            var materials=p.isCreative()?List.<net.minecraft.world.item.ItemStack>of():BuilderBlocks.materials(part.state);
            var memory=materials.stream().anyMatch(stack->p.getInventory().countItem(stack.getItem())<stack.getCount())?ArchonEffects.foodMemory(p):null;
            var fromMemory=new ArrayList<net.minecraft.world.item.ItemStack>();
            for(var stack:materials) {
                int deficit=stack.getCount()-p.getInventory().countItem(stack.getItem());
                if(deficit<=0)continue;
                long stored=0;
                if(memory!=null)for(int type=0;type<memory.types() && stored<deficit;type++)
                    if(memory.view(type).is(stack.getItem()))stored+=memory.countAt(type);
                if(stored<deficit){pause(p,job,"materials",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),pos);return;}
                fromMemory.add(stack.copyWithCount(deficit));
            }
            var previousOther=other==null?null:level.getBlockState(other);
            boolean clearPrimary=needsClearing(existing,part.state);
            boolean clearOther=other!=null&&needsClearing(previousOther,otherState);
            if(clearPrimary||clearOther){
                if(!job.clear||clearPrimary&&!mayBreak(p,pos,existing)||clearOther&&!mayBreak(p,other,previousOther)){
                    pause(p,job,"blocked","",clearPrimary?pos:other);return;
                }
                if(clearPrimary){if(!clearBlock(p,job,pos,existing)){pause(p,job,"blocked","",pos);return;}}
                else if(!clearBlock(p,job,other,previousOther)){pause(p,job,"blocked","",other);return;}
                store.setDirty();
                remainingBatch--;
                continue;
            }
            boolean placedOther=other==null || previousOther==otherState || level.setBlock(other,otherState,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            if(!placedOther || existing!=part.state && !level.setBlock(pos,part.state,other==null?Block.UPDATE_ALL:Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)) {
                if(placedOther && other!=null)level.setBlock(other,previousOther,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                pause(p,job,"blocked","",pos); return;
            }
            for(var stack:fromMemory)memory.consumeStored(stack.getItem(),stack.getCount());
            for(var stack:materials)CollectorHelpers.consume(p,stack.getItem(),stack.getCount()-fromMemory.stream().filter(s->s.is(stack.getItem())).mapToInt(net.minecraft.world.item.ItemStack::getCount).sum());
            if(other!=null){
                level.updateNeighborsAt(pos,part.state.getBlock());
                level.updateNeighborsAt(other,otherState.getBlock());
            }
            if(existing!=part.state)job.placed.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(part.state.getBlock()).toString(),1,Integer::sum);
            if(other!=null&&previousOther!=otherState)job.placed.merge(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(otherState.getBlock()).toString(),1,Integer::sum);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,8,.18,.18,.18,.025);
            job.cursor++;
            job.deferredWithoutProgress=0;
            store.setDirty();
            remainingBatch--;
        }
        if(job.cursor==job.parts.size()) pause(p,job,"completed","",null);
        else status(p);
    }

    private static boolean canPlace(ServerPlayer p,Job job,BlockPos pos,BlockState state) {
        var level=p.level();
        if(!level.getWorldBorder().isWithinBounds(pos)||level.isOutsideBuildHeight(pos)||!p.mayInteract(level,pos)
                || p.distanceToSqr(Vec3.atCenterOf(pos))>Math.pow(96+8*CollectorHelpers.rank(p,0,1),2)
                || !level.isUnobstructed(state,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()))return false;
        var existing=level.getBlockState(pos);
        if(needsClearing(existing,state)&&!job.clear)return false;
        if(existing==state)return true;
        var snapshot=net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(),level,pos);
        var event=new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(snapshot,level.getBlockState(pos.below()),p);
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();
    }

    private static boolean needsClearing(BlockState existing,BlockState target){
        return existing!=target&&!existing.isAir();
    }

    private static boolean mayBreak(ServerPlayer p,BlockPos pos,BlockState existing){
        var level=p.level();
        if(existing.getDestroySpeed(level,pos)<0||p.blockActionRestricted(level,pos,p.gameMode.getGameModeForPlayer())
                || existing.getBlock() instanceof net.minecraft.world.level.block.GameMasterBlock&&!p.canUseGameMasterBlocks())return false;
        var paired=BuilderBlocks.otherHalf(pos,existing);
        if(paired!=null&&level.hasChunkAt(paired)){
            var half=level.getBlockState(paired);
            if(BuilderBlocks.matchingHalf(existing,half)
                    && (!level.getWorldBorder().isWithinBounds(paired)||!p.mayInteract(level,paired)||!breakAllowed(p,paired,half)))return false;
        }
        return breakAllowed(p,pos,existing);
    }

    private static boolean breakAllowed(ServerPlayer p,BlockPos pos,BlockState existing){
        var level=p.level();
        var event=new net.neoforged.neoforge.event.level.block.BreakBlockEvent(level,pos,existing,p);
        return !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()
                && level.getBlockState(pos)==existing;
    }

    private static boolean clearBlock(ServerPlayer p,Job job,BlockPos pos,BlockState original){
        var level=p.level();
        if(level.getBlockState(pos).isAir())return true;
        if(level.getBlockState(pos)!=original||!level.destroyBlock(pos,!p.isCreative(),p))return false;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL,
                pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,5,.18,.18,.18,.025);
        job.log("cleared",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(original.getBlock()).toString(),pos);
        return true;
    }

    private static void pause(ServerPlayer p,Job job,String action,String detail,BlockPos pos){
        job.running=false;
        job.log(action,detail,pos);
        boolean automatic=!action.startsWith("player_")&&!action.equals("completed");
        job.missing=automatic?action+"\n"+detail+"\n"+(pos==null?"":pos.toShortString()):"";
        jobs(p).setDirty();
        CollectorHelpers.data(p).putBoolean("Away0",false);
        CollectorHelpers.sync(p);
        if(automatic)CollectorHelpers.message(p,"build_paused",eventText(action,detail,pos==null?"":pos.toShortString()));
        status(p);
    }

    public static net.minecraft.network.chat.Component eventText(String action,String detail,String pos){
        return net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.helpers.log_"+action,detail,pos);
    }

    static void status(ServerPlayer p){
        var job=jobs(p).selected.get(p.getUUID());
        if(job==null){PacketDistributor.sendToPlayer(p,Status.EMPTY);return;}
        var work=job.cursor<job.parts.size()?job.parts.get(job.cursor).pos:BlockPos.ZERO;
        PacketDistributor.sendToPlayer(p,new Status(job.cursor,job.expected,job.running,job.missing,work,job.id,job.clear,job.ignore));
    }
    static void logout(ServerPlayer p){
        var store=jobs(p);
        store.uploads.remove(p.getUUID());
        var job=store.selected.get(p.getUUID());
        if(job==null||!job.running)return;
        job.running=false;
        job.log("logout","",null);
        store.setDirty();
    }
}
