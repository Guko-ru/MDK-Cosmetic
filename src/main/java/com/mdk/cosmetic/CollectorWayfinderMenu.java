package com.mdk.cosmetic;

import net.minecraft.world.entity.player.*;

import net.minecraft.world.inventory.*;

import net.minecraft.world.item.ItemStack;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.core.BlockPos;

import net.minecraft.network.chat.Component;

import net.minecraft.sounds.*;

import net.minecraft.world.phys.*;

/** A coordinate is a request; the server retains the locked axes, fee and safe-landing decision. */

public final class CollectorWayfinderMenu extends AbstractContainerMenu {

    private final CollectorWayfinderBlockEntity device;

    private final ContainerData data;

    private long nextUse;

    private int error;

    public CollectorWayfinderMenu(int id,Inventory inv){this(id,inv,null);}

    public CollectorWayfinderMenu(int id,Inventory inv,CollectorWayfinderBlockEntity be){

        super(CollectorDevices.MENU.get(),id);device=be;

        data=be==null?new SimpleContainerData(3):new ContainerData(){public int get(int i){return i==0?be.axis():i==2?error:CollectorDeviceConnection.find(be.getLevel(),be.getBlockPos())!=null?1:0;}public void set(int i,int v){}public int getCount(){return 3;}};

        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,17+col*18,171+row*18));

        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,17+col*18,229));addDataSlots(data);

    }

    public int axis(){return data.get(0);}public boolean connected(){return data.get(1)!=0;}

    public int error(){return data.get(2);}

    @Override public boolean stillValid(Player p){return device==null||!device.isRemoved()&&p.level()==device.getLevel()&&p.distanceToSqr(Vec3.atCenterOf(device.getBlockPos()))<=64;}

    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}

    public boolean teleport(ServerPlayer p,int x,int y,int z){

        if(device==null||!stillValid(p)||p.isSpectator()||!p.isAlive()||p.isPassenger()||p.isSleeping()||p.level().getGameTime()<nextUse)return false;

        var l=p.level();int axis=device.axis();double X=axis==0||axis==3?x+.5:p.getX(),Y=axis==1||axis==3?y:p.getY(),Z=axis==2||axis==3?z+.5:p.getZ();

        if(!Double.isFinite(X)||!Double.isFinite(Y)||!Double.isFinite(Z)||Math.abs(X)>29999984||Math.abs(Z)>29999984||Y<l.getMinY()||Y+p.getBbHeight()>=l.getMaxY()||!l.getWorldBorder().isWithinBounds(BlockPos.containing(X,Y,Z))){message(p,"wayfinder_bounds");return false;}

        // The destination contents are deliberately unrestricted.

        l.getChunkAt(BlockPos.containing(X,Y,Z));

        boolean free=CollectorDeviceConnection.find(l,device.getBlockPos())!=null;int coin=-1;

        if(!free){for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())){coin=i;break;}if(coin<0){message(p,"wayfinder_coin");return false;}}

        if(coin>=0){p.getInventory().getItem(coin).shrink(1);p.getInventory().setChanged();}

        nextUse=l.getGameTime()+20;p.closeContainer();l.playSound(null,p.blockPosition(),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.8F,.85F);

        p.connection.teleport(X,Y,Z,p.getYRot(),p.getXRot());p.fallDistance=0;p.setDeltaMovement(Vec3.ZERO);

        l.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,X,Y+.8,Z,40,.4,.7,.4,.05);l.playSound(null,BlockPos.containing(X,Y,Z),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.8F,1.15F);return true;

    }

    private void message(Player p,String key){error=switch(key){case "wayfinder_bounds"->1;case "wayfinder_unsafe"->2;default->3;};broadcastChanges();p.displayClientMessage(Component.translatable("message.mdkcosmetic."+key),true);}

}

