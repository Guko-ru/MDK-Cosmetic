package com.mdk.cosmetic.endcity;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.progression.EncounterBoss;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;




public final class ArchonDialogue {

    private ArchonDialogue() {}

    public static final int FRIENDLY=100;

    private static final int CROWN=-1;

    private static final String[] ELEMENTS={"ghost_jade","frostglass","lapidary","tidepearl","windglass","aurorite","sunamber","dune_glass","flint_glass","spark_resin","abyssal_flux","diamond_matrix"};

    private static final List<Item> SAMPLES=List.of(Items.AMETHYST_SHARD,Items.ENDER_PEARL,Items.LAPIS_LAZULI,Items.POPPED_CHORUS_FRUIT,Items.OBSIDIAN,Items.QUARTZ,Items.GOLD_INGOT,Items.REDSTONE,Items.IRON_INGOT,Items.END_ROD,Items.GLOWSTONE_DUST,Items.PURPUR_BLOCK,Items.CHORUS_FLOWER,Items.PHANTOM_MEMBRANE,Items.PRISMARINE_SHARD,Items.COPPER_INGOT,Items.DIAMOND,Items.ECHO_SHARD,Items.SHULKER_SHELL,Items.EMERALD);

    private record Session(Mob npc, long ticket, long expires, Set<Integer> options, int greeting){}

    private static final Map<ServerPlayer,Session> SESSIONS=new WeakHashMap<>();

    private static final Map<Mob, Set<ServerPlayer>> AUDIENCES = new IdentityHashMap<>();

    public static boolean conversing(Mob npc) { return AUDIENCES.containsKey(npc); }



    private static void release(ServerPlayer player, boolean closeWindow) {

        var session = SESSIONS.remove(player);

        if (session == null) return;

        var audience = AUDIENCES.get(session.npc);

        if (audience != null) {

            audience.remove(player);

            if (audience.isEmpty()) AUDIENCES.remove(session.npc);

        }

        if (closeWindow && !player.hasDisconnected())

            ForgePayloads.sendToPlayer(player,new Dismiss(session.ticket));

    }

    static void interrupt(Mob npc) {

        var audience = AUDIENCES.get(npc);

        if (audience != null) for (var player : List.copyOf(audience)) release(player,true);

    }

    private static void leavesLevel(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {

        if (event.getLevel().isClientSide()) return;

        if (event.getEntity() instanceof ServerPlayer player) release(player,false);

        else if (event.getEntity() instanceof Mob mob && conversing(mob)) interrupt(mob);

    }

    private static void checkConversations(net.minecraftforge.event.TickEvent.ServerTickEvent.Post event) {

        if (SESSIONS.isEmpty() || event.server().getTickCount()%10!=0) return;

        for (var player : List.copyOf(SESSIONS.keySet())) {

            var session=SESSIONS.get(player);

            if (session==null || com.mdk.cosmetic.platform.ServerAccess.get(player)!=event.server()) continue;

            if (session.expires<=player.level().getGameTime() || !canTalk(player,session.npc)) release(player,true);

        }

    }

    public record Row(int action,Component label,ItemStack icon,boolean enabled){}

    public record View(long ticket,Component speaker,Component story,int reputation,List<Row> rows) implements CustomPacketPayload {

        static final Type<View> TYPE=new Type<>(EndCityRegistry.id("archon_dialogue"));

        private static final StreamCodec<RegistryFriendlyByteBuf, List<Row>> ROWS = StreamCodec.<RegistryFriendlyByteBuf, Row>of(
                (buf, row) -> {
                    buf.writeVarInt(row.action());
                    ComponentSerialization.STREAM_CODEC.encode(buf, row.label());
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, row.icon());
                    buf.writeBoolean(row.enabled());
                },
                buf -> new Row(buf.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(buf),
                        ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readBoolean()))
                .apply(net.minecraft.network.codec.ByteBufCodecs.list(1024));

        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of((b,v)->{

            b.writeLong(v.ticket); ComponentSerialization.STREAM_CODEC.encode(b,v.speaker);

            ComponentSerialization.STREAM_CODEC.encode(b,v.story); b.writeVarInt(v.reputation);

            ROWS.encode(b, v.rows);

        },b->new View(b.readLong(),ComponentSerialization.STREAM_CODEC.decode(b),ComponentSerialization.STREAM_CODEC.decode(b),b.readVarInt(),

            ROWS.decode(b)));

        public Type<View> type(){return TYPE;}

    }

    public record Choice(long ticket,int action) implements CustomPacketPayload {

        static final Type<Choice> TYPE=new Type<>(EndCityRegistry.id("archon_reply"));

        static final StreamCodec<RegistryFriendlyByteBuf,Choice> CODEC=StreamCodec.of((b,v)->{b.writeLong(v.ticket);b.writeVarInt(v.action);},b->new Choice(b.readLong(),b.readVarInt()));

        public Type<Choice> type(){return TYPE;}

    }

    public record Dismiss(long ticket) implements CustomPacketPayload {

        static final Type<Dismiss> TYPE=new Type<>(EndCityRegistry.id("archon_dismiss"));

        static final StreamCodec<RegistryFriendlyByteBuf,Dismiss> CODEC=StreamCodec.of((buf,msg)->buf.writeLong(msg.ticket),buf->new Dismiss(buf.readLong()));

        public Type<Dismiss> type(){return TYPE;}

    }

    static void register(BusGroup bus){

        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener(ArchonDialogue::network);

        net.minecraftforge.event.entity.EntityLeaveLevelEvent.BUS.addListener(ArchonDialogue::leavesLevel);

        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(ArchonDialogue::checkConversations);

    }

    static void network(Registration e){

        var r=e.registrar("1");

        r.playToClient(Dismiss.TYPE,Dismiss.CODEC,(v,c)->com.mdk.cosmetic.client.ArchonDialogueScreen.dismiss(v.ticket));

        r.playToClient(View.TYPE,View.CODEC,(v,c)->com.mdk.cosmetic.client.ArchonDialogueScreen.show(v));

        r.playToServer(Choice.TYPE,Choice.CODEC,(v,c)->{if(c.player() instanceof ServerPlayer p) reply(p,v);});

    }

    public static Component text(String key,Object... args){return Component.translatable("archon.mdkcosmetic."+key,args);}

    public static Component name(int station){return text("name."+Math.floorMod(station,23));}

    private static BlockPos home(Mob m){return m instanceof EncounterBoss b?b.encounterHome():((ArchonCitizen)m).city();}

    private static int station(Mob m){return m instanceof ArchonCitizen c?c.station():CROWN;}

    private static boolean canTalk(ServerPlayer p,Mob m){

        if(!p.isAlive()||p.isSpectator()||!m.isAlive()||m.isRemoved()||m.level()!=p.level()||!p.isWithinEntityInteractionRange(m,2)||!p.hasLineOfSight(m))return false;

        var center=home(m);

        if(center==null)return false;

        var state=EndCityData.get(p.level()).existing(center);

        return state!=null&&!state.evacuated && state.attackers.isEmpty() && (m instanceof ArchonCitizen || m.getUUID().equals(state.boss));

    }

    public static void open(ServerPlayer p,Mob m){

        if(!canTalk(p,m))return;

        render(p,m,0,p.getRandom().nextInt(m instanceof EncounterBoss?12:100),null);

    }

    private static int job(Mob m,int completed){

        return Math.floorMod(Long.hashCode(home(m).asLong())+31*station(m)+37*completed,100);

    }

    private static int recipient(int job,int issuer){

        int size=ArchonCityPlan.POSTS.size();

        return Math.floorMod(issuer+1+job%(size-1),size);

    }

    private static Item sample(int job){return job%5<2?SAMPLES.get(job/5):CollectorEssenceIndustry.element(ELEMENTS[(job/5+5*(job%5))%ELEMENTS.length]);}

    private static int amount(int job,boolean boss){return boss?16+4*(job%4):2+job%7;}

    private static boolean courier(int job,boolean boss){return !boss&&job%5==4;}

    private static Component brief(int job,int issuer,BlockPos city){

        var heading=text("project."+job/5);

        if(courier(job,issuer==CROWN)){

            int target=recipient(job,issuer);

            var at=city.offset(ArchonCityPlan.POSTS.get(target).home());

            return text("letter",heading,name(target),at.getX(),at.getZ());

        }

        return text("request",heading,text("assay."+(issuer==CROWN?4:job%5)),amount(job,issuer==CROWN),sample(job).getDefaultInstance().getHoverName());

    }

    private static void row(List<Row> rows,int id,String key,Item icon,boolean enabled){rows.add(new Row(id,text(key),new ItemStack(icon),enabled));}

    private static Item stock(int i){return switch(i){

        case 0->RunicProgression.rune(3);case 1->CollectorEssenceIndustry.element("ghost_jade");

        case 2->CollectorEssenceIndustry.element("abyssal_flux");case 3->CollectorEssenceIndustry.element("diamond_matrix");

        case 4->CollectorEssenceIndustry.element("frostglass");case 5->CollectorEssenceIndustry.element("lapidary");

        default->MDKCosmetic.COLLECTOR_MEMORY_CASING_ITEM.get();};}

    public static int cost(int index){return index==0?12:index==6?6:2;}

    private static void render(ServerPlayer p,Mob m,int page,int greeting,Component notice){

        var center=home(m); var data=EndCityData.get(p.level()); var city=data.city(center);

        var v=city.visitor(p.getUUID());int rep=v.getIntOr("Rep", 0); int npc=station(m);

        boolean boss=npc==CROWN, active=v.contains("Quest");

        int issuer=active?v.getIntOr("Issuer", 0):npc;

        int job=active?v.getIntOr("Quest", 0):job(m,v.getIntOr("Completed", 0));

        long now=p.level().getGameTime(); List<Row> rows=new ArrayList<>();

        Component story;

        if(page==1){

            story=brief(job,issuer,center);

            if (!active) {

                long wait=v.getLongOr("BossQuest", 0L)-now;

                if(boss&&wait>0) story=text("waiting",story,(wait+1199)/1200);

                row(rows,3,"accept",Items.WRITABLE_BOOK,!boss||wait<=0);

            } else {

                boolean message=courier(job,issuer==CROWN);

                boolean valid=message?npc==recipient(job,issuer):issuer==npc && p.getInventory().countItem(sample(job))>=amount(job,issuer==CROWN);

                row(rows,4,message?"deliver":"submit",Items.WRITTEN_BOOK,valid);

                row(rows,5,"abandon",Items.PAPER,true);

            }

            row(rows,0,"return",Items.ENDER_EYE,true);

        } else if(page==2 && boss){

            story=text("market",FRIENDLY);

            for(int i=0;i<7;i++){

                long wait=Math.max(0,v.getLongOr("Stock"+i, 0L)-now);

                var item=new ItemStack(stock(i)); var label=text("offer",item.getHoverName(),cost(i));

                if(wait>0)label=text("wait_trade",label,(wait+1199)/1200);

                rows.add(new Row(10+i,label,item,rep>=FRIENDLY&&wait==0&&p.getInventory().countItem(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())>=cost(i)));

            }

            row(rows,0,"return",Items.ENDER_EYE,true);

        } else {

            story=text((boss?"ruler.":"lore.")+greeting);

            row(rows,1,active?"journal":"dialogue",Items.WRITABLE_BOOK,true);

            row(rows,2,"trade",MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),!boss||rep>=FRIENDLY);

            if(boss&&rep<FRIENDLY)story=text("locked",story,FRIENDLY);

        }

        if(notice!=null)story=Component.empty().append(notice).append("\n").append(story);

        long ticket=p.getRandom().nextLong();

        release(p,false);

        AUDIENCES.computeIfAbsent(m,ignored->new HashSet<>()).add(p);

        m.getNavigation().stop(); m.getLookControl().setLookAt(p);

        SESSIONS.put(p,new Session(m,ticket,now+2400,rows.stream().filter(Row::enabled).map(Row::action).collect(java.util.stream.Collectors.toSet()),greeting));

        ForgePayloads.sendToPlayer(p,new View(ticket,m.getDisplayName(),story,rep,rows));

    }

    public static void reply(ServerPlayer p,Choice input){

        var session=SESSIONS.get(p); int action=input.action;

        if(session==null || session.ticket!=input.ticket) return;

        if(action==-1){release(p,false);return;}

        if(session.expires<=p.level().getGameTime()||!canTalk(p,session.npc)){release(p,true);return;}

        if(!session.options.contains(action))return;

        release(p,false);

        var npc=session.npc;int source=station(npc);boolean boss=source==CROWN;var data=EndCityData.get(p.level());

        var v=data.city(home(npc)).visitor(p.getUUID());

        long now=p.level().getGameTime();int page=0; Component notice=null;

        if(action==1)page=1;

        if(action==2){

            if(!boss){((ArchonCitizen)npc).trade(p);return;}

            page=2;

        }

        if(action==3 && !v.contains("Quest") && (!boss||now>=v.getLongOr("BossQuest", 0L))){

            v.putInt("Quest",job(npc,v.getIntOr("Completed", 0))); v.putInt("Issuer",source);data.setDirty();page=1;

        }

        if(action==4 && v.contains("Quest")){

            int job=v.getIntOr("Quest", 0), issuer=v.getIntOr("Issuer", 0);

            boolean message=courier(job,issuer==CROWN);

            if(message?source==recipient(job,issuer):source==issuer && pay(p,sample(job),amount(job,issuer==CROWN))){

                v.remove("Quest");v.remove("Issuer");

                int gain=issuer==CROWN?15:4;

                v.putInt("Rep",Math.min(1000,v.getIntOr("Rep", 0)+gain));

                v.putInt("Completed",(v.getIntOr("Completed", 0)+1)%10000);

                if(issuer==CROWN)v.putLong("BossQuest",now+36000);

                data.setDirty();notice=text("reward",gain);

            }

        }

        if(action==5){v.remove("Quest");v.remove("Issuer");data.setDirty();}

        if(action>=10&&action<=16 && boss && v.getIntOr("Rep", 0)>=FRIENDLY){

            int i=action-10;page=2;

            if(now>=v.getLongOr("Stock"+i, 0L)&&pay(p,MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),cost(i))){

                v.putLong("Stock"+i,now+12000);data.setDirty();var item=new ItemStack(stock(i));

                if(!p.getInventory().add(item))p.drop(item, false, net.minecraft.util.Prediction.SERVER_ONLY);

            }

        }

        render(p,npc,page,session.greeting,notice);

    }

    private static boolean pay(ServerPlayer p,Item item,int cost){

        var inv=p.getInventory();

        if(inv.countItem(item)<cost)return false;

        for(int i=0;i<inv.getContainerSize()&&cost>0;i++){

            var stack=inv.getItem(i); if(!stack.is(item))continue;

            int take=Math.min(cost,stack.getCount());inv.removeItem(i,take);cost-=take;

        }

        inv.setChanged();p.containerMenu.broadcastChanges();return true;

    }

}

