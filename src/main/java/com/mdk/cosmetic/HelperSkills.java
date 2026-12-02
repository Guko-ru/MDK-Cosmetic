package com.mdk.cosmetic;

import net.minecraft.world.entity.EntityTypes;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class HelperSkills {
    public static final int[] LENGTHS={12,12,11,11};
    public static final int[] START={4,16,28,39};
    public static final int CAP=50;
    public record Form(EntityType<?> mob,Item offering,int count,int shards) {}
    public static final List<Form> FORMS=List.of(new Form(EntityTypes.SPIDER,Items.COBWEB,64,32),
            new Form(EntityTypes.ENDERMAN,Items.ENDER_PEARL,16,48),new Form(EntityTypes.VINDICATOR,Items.EMERALD,32,64),
            new Form(EntityTypes.HUSK,Items.ROTTEN_FLESH,64,80),new Form(EntityTypes.WOLF,Items.BONE,48,64),new Form(EntityTypes.WARDEN,Items.ECHO_SHARD,8,160),
            new Form(EntityTypes.BLAZE,Items.BLAZE_ROD,16,84),new Form(EntityTypes.SHULKER,Items.SHULKER_SHELL,12,104),
            new Form(EntityTypes.CAVE_SPIDER,Items.SPIDER_EYE,24,80));
    public static final List<Form> POWERS=List.of(FORMS.get(0),FORMS.get(1),FORMS.get(2),new Form(EntityTypes.RABBIT,Items.RABBIT_FOOT,16,80),
            new Form(EntityTypes.HUSK,Items.ROTTEN_FLESH,64,64),new Form(EntityTypes.STRAY,Items.BONE,64,64),
            new Form(EntityTypes.PHANTOM,Items.PHANTOM_MEMBRANE,16,80),
            new Form(EntityTypes.BLAZE,Items.BLAZE_POWDER,32,84),new Form(EntityTypes.SHULKER,Items.PURPUR_BLOCK,32,104),
            new Form(EntityTypes.CAVE_SPIDER,Items.FERMENTED_SPIDER_EYE,16,80));
    private static final int[] FORM_NODES={28,30,32,34,36,38,148,158,168};
    private HelperSkills() {}

    private static String key(int branch){return "Skills"+branch;}
    public static int lane(int node){for(int i=3;i>=0;i--)if(node>=START[i])return i;return -1;}
    public static int step(int node){int lane=lane(node);return lane<0?node:node-START[lane]+1;}
    public static final int NODE_STRIDE=512;
    public record Node(int id,int parent,String name,String detail,boolean active,int icon,int roman,
                       int lane,int rank,Item item,int quantity,int shards,EntityType<?> mob,int kills,int level) {}
    public static List<Node> nodes(int branch){return HelperCurriculum.TREES.get(branch);}
    public static Node node(int branch,int id){return HelperCurriculum.INDEX.get(branch).get(id);}
    public static Component title(int branch, int id) {
        var skill = node(branch, id);
        if (skill == null) return label("select_node");
        if (id == 0) return label("awaken", label(CollectorHelpers.BRANCHES[branch]));
        if (!skill.name().isBlank()) return label(skill.name());
        if (id == 49) {
            if (branch == 1) return label("mimic_ability_7");
            if (branch == 2) return label("guard");
            if (branch == 3) return label("teleport_key");
        }
        if (branch == 1 && id == 38) return label("summon_warden");
        if (branch == 3 && id == 28) return label("phantom_mechanisms");
        if (branch == 3 && id == 29) return label("phantom_containers");
        int form = branch == 1 ? formAt(id) : -1, power = branch == 1 ? powerAt(id) : -1;
        if (form >= 0) return label("form_named", FORMS.get(form).mob().getDescription());
        if (power >= 0) return label("mimic_ability_" + power);
        return label("rank_name", label(id < 4 ? "foundation" : "lane_" + branch + "_" + lane(id)), step(id));
    }
    private static Component label(String key, Object... values) {
        return Component.translatable("screen.mdkcosmetic.helpers." + key, values);
    }
    public static int parent(int branch,int id){var node=node(branch,id);return node==null?-1:node.parent();}
    public static int requiredRank(int branch,int id){return 0;}
    public static int kills(net.minecraft.server.level.ServerPlayer player,EntityType<?> mob){
        return player.getStats().getValue(net.minecraft.stats.Stats.ENTITY_KILLED.get(mob));
    }
    public static int powerAt(int node){return switch(node){case 16->0;case 18->1;case 20->2;case 24->3;case 22->4;case 25->5;case 27->6;case 149->8;case 159->9;case 169->10;default->-1;};}
    public static int powerNode(int power){
        if(power==7)return 276;
        for(var node:nodes(1))if(powerAt(node.id())==power)return node.id();
        return 0;
    }
    public static int formNode(int form){return FORM_NODES[form];}
    public static int training(CompoundTag tag,int branch){return Math.max(0,Long.bitCount(mask(tag,branch)&15)-1);}
    public static int formAt(int node){for(int i=0;i<FORM_NODES.length;i++)if(FORM_NODES[i]==node)return i;return -1;}
    public static boolean killed(CompoundTag tag,int form){return (tag.getIntOr("MimicKills", 0)&(1<<form))!=0;}
    public static boolean form(CompoundTag tag,int form){return has(tag,1,FORM_NODES[form]);}
    public static boolean power(CompoundTag tag,int power){return power==7?has(tag,1,276)||legacyBerserk(tag):tag.getBooleanOr("Power"+power, false);}
    static boolean hasDefeated(net.minecraft.server.level.ServerPlayer player,EntityType<?> mob){
        return player.getStats().getValue(net.minecraft.stats.Stats.ENTITY_KILLED.get(mob))>0;
    }
    public static int cost(int branch,int id){var node=node(branch,id);return node==null?0:node.shards();}
    private static boolean legacyBerserk(CompoundTag tag){return tag.getBooleanOr("LegacyBerserk", false);}

    private static final class RankNodes {
        static final List<List<List<Node>>> INDEX=java.util.stream.IntStream.range(0,4)
                .mapToObj(branch->java.util.stream.IntStream.range(0,4)
                        .mapToObj(lane->nodes(branch).stream().filter(n->n.lane()==lane&&n.rank()>0).toList())
                        .toList()).toList();
    }

    private static String learnedKey(int branch){return "HelperCurriculum"+branch;}
    public static boolean has(CompoundTag tag,int branch,int id){
        if(id<0)return false;
        return id<CAP?(mask(tag,branch)&1L<<id)!=0:tag.getCompoundOrEmpty(learnedKey(branch)).getBooleanOr(Integer.toString(id), false);
    }
    private static long mask(CompoundTag tag,int branch){
        if(tag.contains(key(branch)))return tag.getLongOr(key(branch), 0L);
        int level=Math.clamp(tag.getIntOr(CollectorHelpers.BRANCHES[branch], 0),0,CAP);
        if(level<=4)return (1L<<level)-1;
        long result=15;
        int remaining=level-4;
        for(int step=0;step<12;step++)for(int lane=0;lane<4;lane++)
            if(step<LENGTHS[lane]&&remaining-->0)result|=1L<<(START[lane]+step);
        return result;
    }
    public static int rank(CompoundTag tag,int branch,int lane){
        int rank=Long.bitCount((mask(tag,branch)>>>START[lane])&((1L<<LENGTHS[lane])-1));
        for(var node:RankNodes.INDEX.get(branch).get(lane))
            if(node.rank()>rank&&has(tag,branch,node.id()))rank=node.rank();
        return rank;
    }
    public static int count(CompoundTag tag,int branch){
        return Long.bitCount(mask(tag,branch))+tag.getCompoundOrEmpty(learnedKey(branch)).size();
    }
    public static int total(int branch){return nodes(branch).size();}
    public static int visibleCount(CompoundTag tag,int branch){
        return (int)nodes(branch).stream().filter(node->has(tag,branch,node.id())).count();
    }
    public static boolean available(CompoundTag tag,int branch,int id){
        var node=node(branch,id);
        return node!=null&&tag.getBooleanOr("Core", false)&&!has(tag,branch,id)
                &&(node.parent()<0||has(tag,branch,node.parent()))&&count(tag,branch)>=node.level();
    }
    public static void acquire(CompoundTag tag,int branch,int id){
        if(id<CAP)tag.putLong(key(branch),mask(tag,branch)|(1L<<id));
        else{
            var owned=tag.getCompoundOrEmpty(learnedKey(branch));
            owned.putBoolean(Integer.toString(id),true);
            tag.put(learnedKey(branch),owned);
        }
        tag.putInt(CollectorHelpers.BRANCHES[branch],count(tag,branch));
    }
    /** Legacy cumulative levels remain spendable progress. Old player powers remain unlocked. */
    static void migrate(CompoundTag tag){
        if(!tag.getBooleanOr("HelperCurriculumMigrated", false)){
            if(Long.bitCount(mask(tag,1))==CAP)tag.putBoolean("LegacyBerserk",true);
            tag.putBoolean("HelperCurriculumMigrated",true);
        }
        for(int branch=0;branch<4;branch++)if(!tag.contains(key(branch)) && tag.getIntOr(CollectorHelpers.BRANCHES[branch], 0)>0){
            long old=mask(tag,branch);
            if(branch==1){
                // Legacy levels bought personal powers only, not physical mob forms.
                int forms=rank(tag,branch,2);
                old&=~(((1L<<LENGTHS[2])-1)<<START[2]);
                for(int lane:new int[]{0,1,3})for(int i=0;i<LENGTHS[lane]&&forms>0;i++){
                    long bit=1L<<(START[lane]+i);
                    if((old&bit)==0){old|=bit;forms--;}
                }
                if(forms>0)tag.putInt("LegacyMimicCredit",forms);
            }
            tag.putLong(key(branch),old);
            tag.putInt(CollectorHelpers.BRANCHES[branch],Long.bitCount(old));
        }
    }
}
