package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.eyes.*;
import java.util.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.item.ItemUseAnimation;




/** Tick-driven contextual selection, with per-player random idle spacing. */

public final class EyeAnimationController {

    public record Selection(EyeAnimation animation,float elapsed,boolean loop){}

    private final Random random;

    private EyeAnimation current=EyeAnimation.IDLE_BLINK;

    private float start=-1000,until=-1000,nextIdle,nextScan;

    private int lastHurt;

    private boolean sleeping,ground=true;

    private float fall;

    public EyeAnimationController(UUID uuid){random=new Random(uuid.getMostSignificantBits()^uuid.getLeastSignificantBits());nextIdle=35+random.nextInt(85);}

    private void play(EyeAnimation a,float tick,float duration){current=a;start=tick;until=tick+duration;}

    public void tick(AbstractClientPlayer player,EyeProfile profile,boolean busy){

        float t=player.tickCount;if(t<start){start=until=-1000;nextIdle=t+40;}

        boolean wake=sleeping&&!player.isSleeping(),land=!ground&&player.onGround()&&fall>2.7f;

        sleeping=player.isSleeping();ground=player.onGround();fall=ground?0:(float) Math.max(fall,player.fallDistance);

        boolean hurt=player.hurtTime>lastHurt;lastHurt=player.hurtTime;

        if(hurt&&profile.allows(EyeAnimation.HURT_STARTLE)){play(EyeAnimation.HURT_STARTLE,t,14);return;}

        if(current==EyeAnimation.HURT_STARTLE&&t<until)return;

        if(sleeping&&profile.allows(EyeAnimation.SLEEP_CLOSED)){if(current!=EyeAnimation.SLEEP_CLOSED)play(EyeAnimation.SLEEP_CLOSED,t,Float.MAX_VALUE);return;}

        if(wake&&profile.allows(EyeAnimation.WAKE_UP)){play(EyeAnimation.WAKE_UP,t,32);return;}

        if(current==EyeAnimation.WAKE_UP&&t<until)return;

        if(land&&profile.allows(EyeAnimation.LAND_BLINK)){play(EyeAnimation.LAND_BLINK,t,13);return;}

        if(current==EyeAnimation.LAND_BLINK&&t<until)return;

        double dx=player.getX()-player.xo,dz=player.getZ()-player.zo;

        // Remote players interpolate position updates without necessarily having walking velocity.

        boolean moving=dx*dx+dz*dz>.0001||player.getDeltaMovement().horizontalDistanceSqr()>.0001||player.walkAnimation.speed()>.035f;

        EyeAnimation context=null;

        if(busy)context=EyeAnimation.BUSY_FOCUS;

        else if(player.isUsingItem()&&(player.getUseItem().getUseAnimation()==ItemUseAnimation.EAT||player.getUseItem().getUseAnimation()==ItemUseAnimation.DRINK))context=EyeAnimation.EAT_CONTENT;

        else if(player.isSwinging())context=EyeAnimation.ATTACK_FOCUS;

        else if(player.isInWater()&&(moving||Math.abs(player.getDeltaMovement().y)>.02))context=EyeAnimation.SWIM_FOCUS;

        else if(player.isSprinting()&&moving)context=EyeAnimation.RUN_FOCUS;

        else if(player.isCrouching())context=EyeAnimation.SNEAK_PEEK;

        else if(moving&&t>=nextScan){context=EyeAnimation.WALK_SCAN;nextScan=t+100+random.nextInt(100);}

        if(context!=null&&profile.allows(context)){

            if(current!=context||t>=until)play(context,t,context==EyeAnimation.ATTACK_FOCUS?20:context==EyeAnimation.WALK_SCAN?55:Float.MAX_VALUE);return;

        }

        if(current==EyeAnimation.WALK_SCAN&&t<until&&moving)return;

        if(current==EyeAnimation.IDLE_BLINK||current==EyeAnimation.IDLE_DOUBLE||current==EyeAnimation.IDLE_SOFT_LOOK){if(t<until)return;}

        else {start=until=-1000;nextIdle=Math.min(nextIdle,t+20);}

        if(t>=nextIdle){int roll=random.nextInt(100);EyeAnimation idle=roll<12?EyeAnimation.IDLE_SOFT_LOOK:roll<28?EyeAnimation.IDLE_DOUBLE:EyeAnimation.IDLE_BLINK;

            if(profile.allows(idle))play(idle,t,idle==EyeAnimation.IDLE_SOFT_LOOK?64:idle==EyeAnimation.IDLE_DOUBLE?22:12);

            nextIdle=t+(profile.frequency()==0?130:profile.frequency()==2?55:90)+random.nextInt(profile.frequency()==0?100:80);

        }

    }

    public Selection select(float tick){if(start<-900||tick>=until)return null;boolean loop=switch(current){case BUSY_FOCUS,EAT_CONTENT,SWIM_FOCUS,RUN_FOCUS,SLEEP_CLOSED,SNEAK_PEEK->true;default->false;};return new Selection(current,Math.max(0,(tick-start)/20f),loop);}

}

