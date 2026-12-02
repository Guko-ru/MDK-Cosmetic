package com.mdk.cosmetic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import java.util.*;
/** The 27 public face attachments belong to the memory core; no item-frame entities or copied storage. */
public final class CollectorMeteorAssembly {
    public static final int DURATION=110;
    private final CollectorMemoryCoreBlockEntity core;
    private final List<ItemStack> items=new ArrayList<>(Collections.nCopies(27,ItemStack.EMPTY));
    private Direction front=Direction.NORTH;
    private long started=-1;
    private UUID operator;
    private String recipe="";
    public CollectorMeteorAssembly(CollectorMemoryCoreBlockEntity core){this.core=core;}
    public boolean working(){return started>=0;}
    public boolean isEmpty(){return items.stream().allMatch(ItemStack::isEmpty);}
    public ItemStack item(int index){return index>=0&&index<27?items.get(index):ItemStack.EMPTY;}
    public Direction side(int face){return face==0?front.getClockWise():face==1?front.getOpposite():front.getCounterClockWise();}
    public BlockPos position(int index){int face=index/9,cell=index%9,lateral=cell%3-1,y=1-cell/3;var s=side(face);return core.getBlockPos().above(2).offset(s.getStepX()*2+s.getStepZ()*lateral,y,s.getStepZ()*2+s.getStepX()*lateral);}
    public int index(BlockPos pos,Direction face){for(int i=0;i<27;i++)if(side(i/9)==face&&position(i).equals(pos))return i;return -1;}
    public float progress(double time){return started<0?0:(float)Math.clamp((time-started)/DURATION,0,1);}
    private void discoverFront(){if(core.getLevel()==null)return;var center=core.getBlockPos().above(2);for(var d:Direction.Plane.HORIZONTAL){var state=core.getLevel().getBlockState(center.relative(d));if(state.is(MDKCosmetic.COLLECTOR_LINK.get())&&state.getValue(CollectorLinkBlock.FACING)==d){front=d;return;}}}
    private void changed(){core.setChanged();CollectorResonanceData.sync(core);}
    private void cancel(){if(working()){started=-1;recipe="";changed();}}
    public boolean interact(ServerPlayer p,BlockPos pos,Direction face){
        discoverFront();int index=index(pos,face);if(index<0||p.isSpectator())return false;
        if(!core.access().permits(p,CollectorMemoryAccess.STORAGE)){CollectorMemoryAccess.denied(p);return true;}
        if(p.isShiftKeyDown()||p.getMainHandItem().isEmpty()){
            if(!items.get(index).isEmpty()){cancel();var taken=items.set(index,ItemStack.EMPTY);if(!p.getInventory().add(taken))p.drop(taken, false, net.minecraft.util.Prediction.SERVER_ONLY);changed();}return true;
        }
        if(working()){p.sendOverlayMessage(Component.translatable("message.mdkcosmetic.assembly_busy"));return true;}
        if(!(core.getLevel() instanceof ServerLevel level)||!CollectorVoidPortalController.hasFinalShell(level,core.getBlockPos().above(2))){p.sendOverlayMessage(Component.translatable("message.mdkcosmetic.assembly_inactive"));return true;}
        if(items.get(index).isEmpty()){items.set(index,p.getMainHandItem().split(1));operator=p.getUUID();p.getInventory().setChanged();changed();tick();}return true;
    }
    public static boolean onClick(PlayerInteractEvent.RightClickBlock e){
        boolean canceled = false;
        listener: {
            if(e.getHand()!=InteractionHand.MAIN_HAND||!e.getLevel().getBlockState(e.getPos()).is(MDKCosmetic.COLLECTOR_METEOR_BLOCK.get())||e.getFace()==null||!e.getFace().getAxis().isHorizontal())break listener;
            var memory=CollectorResonanceData.nearby(e.getLevel(),e.getPos());if(memory==null)break listener;var a=memory.assembly();a.discoverFront();if(a.index(e.getPos(),e.getFace())<0)break listener;
            if(e.getUseBlock()==net.minecraftforge.common.util.Result.DENY)break listener;
            e.setUseBlock(net.minecraftforge.common.util.Result.ALLOW);
            if(e.getEntity() instanceof ServerPlayer p&&a.interact(p,e.getPos(),e.getFace())){canceled = true;e.setCancellationResult(InteractionResult.SUCCESS);}
        
        }
        return canceled;
    }
    public void removedMeteor(BlockPos pos){
        if(!(core.getLevel() instanceof ServerLevel l))return;
        for(int i=0;i<27;i++)if(position(i).equals(pos)&&!items.get(i).isEmpty()){cancel();var stack=items.set(i,ItemStack.EMPTY);net.minecraft.world.Containers.dropItemStack(l,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,stack);changed();}
    }
    public void tick(){
        if(!(core.getLevel() instanceof ServerLevel level))return;discoverFront();
        if(!CollectorVoidPortalController.hasFinalShell(level,core.getBlockPos().above(2))){cancel();return;}
        var match=CollectorMeteorRecipes.match(items);if(match==null){cancel();return;}
        if(!working()){recipe=match.id();started=level.getGameTime();changed();return;}
        if(!recipe.equals(match.id())){cancel();return;}
        long elapsed=level.getGameTime()-started;
        if(elapsed==80||elapsed==90||elapsed==100)for(int face=0;face<3;face++){
            var s=side(face);var at=Vec3.atCenterOf(position(face*9+4)).add(s.getStepX()*.6,0,s.getStepZ()*.6);
            // Visual packets and sounds only: no Explosion, damage, fire or block removal.
            level.sendParticles(ParticleTypes.EXPLOSION,at.x,at.y,at.z,2,.25,.25,.25,0);level.sendParticles(ParticleTypes.END_ROD,at.x,at.y,at.z,26,.4,.4,.4,.08);
            level.playSound(null,at.x,at.y,at.z,SoundEvents.GENERIC_EXPLODE,SoundSource.BLOCKS,.45F,1.2F+(float)(elapsed-80)*.01F);
        }
        if(elapsed>=DURATION&&core.depositBatch(List.of(match.output()))){
            CollectorIndustryAchievements.minted(core,match.id(),operator);
            operator=null;
            Collections.fill(items,ItemStack.EMPTY);started=-1;recipe="";changed();
            level.playSound(null,core.getBlockPos(),SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.7F,1.3F);
        }
    }
    public CompoundTag save(HolderLookup.Provider provider){
        var tag=new CompoundTag();var list=new ListTag();for(int i=0;i<27;i++)if(!items.get(i).isEmpty()){var entry=new CompoundTag();entry.putInt("Slot",i);entry.put("Stack",com.mdk.cosmetic.platform.StackNbt.save(items.get(i), provider));list.add(entry);}tag.put("Items",list);tag.putString("Front",front.getName());
        if(operator!=null)tag.store("Operator", net.minecraft.core.UUIDUtil.CODEC,operator);
        return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider provider){
        Collections.fill(items,ItemStack.EMPTY);var direction=Direction.byName(tag.getStringOr("Front", ""));front=direction!=null&&direction.getAxis().isHorizontal()?direction:Direction.NORTH;var list=tag.getListOrEmpty("Items");
        for(int i=0;i<list.size();i++){var e=list.getCompoundOrEmpty(i);int slot=e.getIntOr("Slot", 0);if(slot>=0&&slot<27){var stack=com.mdk.cosmetic.platform.StackNbt.parse(provider,e.getCompoundOrEmpty("Stack"));if(!stack.isEmpty())items.set(slot,stack.copyWithCount(1));}}started=-1;recipe="";
        operator=tag.read("Operator", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Operator", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;
    }
    public CompoundTag visual(HolderLookup.Provider provider){var tag=save(provider);tag.remove("Operator");tag.putLong("Started",started);tag.putString("Recipe",recipe);return tag;}
    public void clientLoad(CompoundTag tag,HolderLookup.Provider provider){load(tag,provider);started=tag.contains("Started")?tag.getLongOr("Started", 0L):-1;recipe=tag.getStringOr("Recipe", "");}
}
