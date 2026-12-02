package com.mdk.cosmetic;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;




/** The first backpack binder owns only the visual resonance, independent of storage access. */

public final class CollectorResonanceData {

    private final CollectorMemoryCoreBlockEntity core;

    private UUID owner;

    private boolean powered;

    public boolean powered(){return powered;}

    public void clientPower(boolean v){powered=v;}

    public void updatePower(){if(core.getLevel() instanceof net.minecraft.server.level.ServerLevel l){boolean value=CollectorMemoryStructure.ready(l,core.getBlockPos().above(2));if(powered!=value){powered=value;CollectorMemoryAutomation.invalidate(core);sync(core);}}}

    public static void invalidateNearby(Level l,BlockPos pos){if(l.isClientSide())return;for(int y=0;y>=-4;y--)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){var at=pos.offset(x,y,z);if(l.hasChunkAt(at)&&l.getBlockEntity(at) instanceof CollectorMemoryCoreBlockEntity c&&c.resonance().powered){c.resonance().powered=false;CollectorMemoryAutomation.invalidate(c);sync(c);}}}

    private int[] colors={0xFFFFFF},weights={1};

    public CollectorResonanceData(CollectorMemoryCoreBlockEntity core){this.core=core;}

    public UUID owner(){return owner;}

    public boolean linked(){return owner!=null;}

    public int dominant(){return colors[0];}

    public double weight(int rgb){int total=Arrays.stream(weights).sum();for(int i=0;i<colors.length;i++)if(colors[i]==(rgb&0xFFFFFF))return weights[i]/(double)total;return 0;}

    public boolean bind(Player player){

        if(core.getLevel()==null||core.getLevel().isClientSide()||owner!=null&&!owner.equals(player.getUUID()))return false;

        boolean first=owner==null;owner=player.getUUID();boolean changed=updateFrom(player);if(first&&!changed)changed();return true;

    }

    public static int nameColor(ItemStack stack){

        Style rarity=Style.EMPTY.applyFormat(stack.getRarity().color());

        return stack.getHoverName().visit((style,text)->!text.isBlank()&&style.getColor()!=null?Optional.of(style.getColor().getValue()):Optional.<Integer>empty(),rarity).orElse(0xFFFFFF);

    }

    public boolean updateFrom(Player player){

        if(owner==null||!owner.equals(player.getUUID())||player.level().isClientSide())return false;

        Map<Integer,Integer> votes=new HashMap<>();

        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){var stack=player.getItemBySlot(slot);if(!stack.isEmpty())votes.merge(nameColor(stack),1,Integer::sum);}

        if(votes.isEmpty())votes.put(0xFFFFFF,1);

        var sorted=new ArrayList<>(votes.entrySet());sorted.sort(Comparator.<Map.Entry<Integer,Integer>>comparingInt(Map.Entry::getValue).reversed().thenComparingInt(Map.Entry::getKey));

        int[] next=sorted.stream().mapToInt(Map.Entry::getKey).toArray(),counts=sorted.stream().mapToInt(Map.Entry::getValue).toArray();

        if(Arrays.equals(colors,next)&&Arrays.equals(weights,counts))return false;colors=next;weights=counts;changed();return true;

    }

    private void changed(){core.setChanged();sync(core);}

    public void tick(){updatePower();if(core.getLevel() instanceof net.minecraft.server.level.ServerLevel level&&owner!=null&&level.getGameTime()%10==0){ServerPlayer player=level.getServer().getPlayerList().getPlayer(owner);if(player!=null)updateFrom(player);}}

    public CompoundTag save(){var t=new CompoundTag();if(owner!=null)t.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);t.putIntArray("Colors",colors);t.putIntArray("Weights",weights);return t;}

    public void load(CompoundTag tag){

        owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;int[] c=tag.getIntArray("Colors").orElse(new int[0]),w=tag.getIntArray("Weights").orElse(new int[0]);

        if(owner==null||c.length==0||c.length>4||w.length!=c.length||Arrays.stream(w).anyMatch(v->v<1||v>4)){colors=new int[]{0xFFFFFF};weights=new int[]{1};return;}

        colors=c.clone();weights=w.clone();for(int i=0;i<colors.length;i++)colors[i]&=0xFFFFFF;

    }

    public int palette(double phase){

        if(colors.length==1)return colors[0];double p=(phase-Math.floor(phase))*Arrays.stream(weights).sum();

        for(int i=0;i<colors.length;i++){if(p<weights[i]||i==colors.length-1){double f=Math.clamp((p/weights[i]-.55)/.45,0,1);f=f*f*(3-2*f);return mix(colors[i],colors[(i+1)%colors.length],f);}p-=weights[i];}return colors[0];

    }

    public static int mix(int a,int b,double t){int c=0;for(int s=0;s<=16;s+=8)c|=(int)Math.round(((a>>s)&255)*(1-t)+((b>>s)&255)*t)<<s;return c;}

    public static void sync(net.minecraft.world.level.block.entity.BlockEntity entity){if(entity.getLevel() instanceof net.minecraft.server.level.ServerLevel level){var state=entity.getBlockState();level.sendBlockUpdated(entity.getBlockPos(),state,state,net.minecraft.world.level.block.Block.UPDATE_CLIENTS);}}

    /** Bounded, loaded-chunk-only lookup for stand-alone block ambience. */

    public static CollectorMemoryCoreBlockEntity nearby(Level level,BlockPos pos){

        for(int y=0;y>=-4;y--)for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){BlockPos at=pos.offset(x,y,z);if(level.hasChunkAt(at)&&level.getBlockEntity(at) instanceof CollectorMemoryCoreBlockEntity memory)return memory;}return null;

    }

    public static void ambient(Level level,BlockPos pos,net.minecraft.util.RandomSource random,boolean meteor){

        if(random.nextInt(3)!=0)return;int color=0xFFFFFF;

        var memory=nearby(level,pos);if(memory!=null&&memory.resonance().linked()&&memory.resonance().powered())color=memory.resonance().palette(level.getGameTime()*.002);else if(meteor)color=0xF47AC5;



        level.addParticle(new net.minecraft.core.particles.DustParticleOptions(color, .45F),pos.getX()+.22+random.nextDouble()*.56,pos.getY()+.22+random.nextDouble()*.56,pos.getZ()+.22+random.nextDouble()*.56,0,.002,0);

    }

}

