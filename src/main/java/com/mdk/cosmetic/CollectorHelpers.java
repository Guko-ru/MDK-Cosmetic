package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.ForgePayloads.Registration;
import com.mdk.cosmetic.platform.ForgePayloads;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;




public final class CollectorHelpers {

    public static final int MAX = 50;

    public static final String[] BRANCHES = {"builder", "mimic", "guardian", "phantom"};

    public static final int[] COLORS = {0xC266F4, 0x5ED6F3, 0xFFCC62, 0x99E765};

    private static final String KEY = "MDKHelpers";

    private CollectorHelpers() {}



    public record Action(int button, int arg) implements CustomPacketPayload {

        static final Type<Action> TYPE = new Type<>(id("helpers_action"));

        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(

                (b,p) -> {b.writeVarInt(p.button); b.writeVarInt(p.arg);}, b -> new Action(b.readVarInt(), b.readVarInt()));

        @Override public Type<Action> type() { return TYPE; }

    }



    public record State(UUID player, CompoundTag data) implements CustomPacketPayload {

        static final Type<State> TYPE = new Type<>(id("helpers_state"));

        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(

                (b,p) -> {b.writeUUID(p.player); b.writeNbt(p.data);}, b -> new State(b.readUUID(), b.readNbt()));

        @Override public Type<State> type() { return TYPE; }

    }



    static Identifier id(String name) { return Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, name); }

    public static CompoundTag data(ServerPlayer p) { return p.getPersistentData().getCompoundOrEmpty(KEY); }

    public static boolean climbing(CompoundTag tag){return HelperSkills.has(tag,1,0) && !tag.getBooleanOr("Hidden1", false) && tag.getBooleanOr("Climb", false) && HelperSkills.power(tag,0);}

    public static boolean defeated(CompoundTag tag,net.minecraft.world.entity.EntityType<?> mob){return tag.getCompoundOrEmpty("Defeated").getBooleanOr(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob).toString(), false);}

    private static final Identifier MIMIC_HASTE=id("mimic_attack_speed");

    static int level(ServerPlayer p, int branch) { return data(p).getIntOr(BRANCHES[branch], 0); }

    static boolean enabled(ServerPlayer p, int branch) { return level(p, branch) > 0 && !data(p).getBooleanOr("Hidden" + branch, false); }

    static int rank(ServerPlayer p,int branch,int lane){return HelperSkills.rank(data(p),branch,lane);}

    public static int guardMaxRadius(CompoundTag tag){return 8+HelperSkills.rank(tag,2,3)*2;}

    public static int guardRadius(CompoundTag tag){return Math.clamp(tag.contains("GuardRadius")?tag.getIntOr("GuardRadius", 0):8,2,guardMaxRadius(tag));}

    public static int phantomHearts(CompoundTag tag){int rank=HelperSkills.rank(tag,3,0);return 1+rank*19/12;}

    public static int phantomSlots(CompoundTag tag){int rank=HelperSkills.rank(tag,3,1);return rank==0?0:9*Math.min(4,(rank+2)/3);}



    public static void register(BusGroup bus) {

        HelperWorker.register(bus);

        HelperMimics.register();

        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration event) -> {

            var reg = event.registrar("1");

            reg.playToServer(Action.TYPE, Action.CODEC, (msg, ctx) -> {

                if (ctx.player() instanceof ServerPlayer player) action(player, msg);

            });

            reg.playToClient(State.TYPE, State.CODEC, (msg, ctx) -> com.mdk.cosmetic.client.CollectorHelpersClient.receive(msg));

            CollectorBuildJobs.register(reg);

            reg.playToServer(CollectorHelperEntities.Steering.TYPE, CollectorHelperEntities.Steering.CODEC, (msg, ctx) -> {

                if (ctx.player() instanceof ServerPlayer player) CollectorHelperEntities.steer(player,msg);

            });

        });

        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent.BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {

            if(e.getEntity() instanceof ServerPlayer p){

                HelperSkills.migrate(data(p));

                awardProgress(p);

                for(int i=0;i<4;i++)data(p).remove("Away"+i);

                sync(p);

            }

        });

        net.minecraftforge.event.entity.player.PlayerEvent.StartTracking.BUS.addListener((PlayerEvent.StartTracking e) -> {

            if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer owner) {

                ForgePayloads.sendToPlayer(viewer, packet(owner));

            }

        });

        net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS.addListener((PlayerEvent.Clone e) -> {

            if (e.getOriginal().getPersistentData().contains(KEY)) e.getEntity().getPersistentData().put(KEY,

                    e.getOriginal().getPersistentData().getCompoundOrEmpty(KEY).copy());

        });

        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(CollectorHelpers::tick);

        net.minecraftforge.event.entity.living.LivingHurtEvent.BUS.addListener((java.util.function.Predicate<net.minecraftforge.event.entity.living.LivingHurtEvent>)CollectorHelpers::damage);

        net.minecraftforge.event.entity.living.LivingDeathEvent.BUS.addListener((net.minecraftforge.event.entity.living.LivingDeathEvent event)->{

            if(!(event.getSource().getEntity() instanceof ServerPlayer p) || CollectorHelperEntities.isDecoy(event.getEntity()))return;

            for(var form:java.util.stream.Stream.concat(HelperSkills.FORMS.stream(),HelperSkills.POWERS.stream()).distinct().toList()){

                if(event.getEntity().getType()==form.mob()){

                    var key=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(form.mob()).toString();

                    var defeated=data(p).getCompoundOrEmpty("Defeated");defeated.putBoolean(key,true);data(p).put("Defeated",defeated);

                    sync(p);

                }

            }

        });

        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {

            if(e.getEntity() instanceof ServerPlayer p) CollectorBuildJobs.logout(p);

            CollectorHelperEntities.logout(e.getEntity().getUUID());

        });

    }



    static void grantAllSkills(ServerPlayer p){

        var tag=data(p);

        HelperSkills.migrate(tag);

        tag.putBoolean("Key",true);

        tag.putBoolean("Core",true);

        for(int branch=0;branch<4;branch++){

            for(var node:HelperSkills.nodes(branch)){

                HelperSkills.acquire(tag,branch,node.id());

                int power=branch==1?HelperSkills.powerAt(node.id()):-1;

                if(power>=0)tag.putBoolean("Power"+power,true);

            }

            tag.remove("Hidden"+branch);

        }

        p.getPersistentData().put(KEY,tag);

        awardProgress(p);

        sync(p);

    }



    static boolean grantSkill(ServerPlayer player, int branch, int id) {

        if (branch < 0 || branch >= BRANCHES.length || HelperSkills.node(branch, id) == null) return false;

        var tag = data(player);

        HelperSkills.migrate(tag);

        tag.putBoolean("Key", true);

        tag.putBoolean("Core", true);

        HelperSkills.acquire(tag, branch, id);

        int power = branch == 1 ? HelperSkills.powerAt(id) : -1;

        if (power >= 0) tag.putBoolean("Power" + power, true);

        player.getPersistentData().put(KEY, tag);

        awardProgress(player);

        if (branch == 0) CollectorBuildJobs.status(player);

        sync(player);

        return true;

    }



    private static void awardProgress(ServerPlayer p){

        int opened=0,complete=0;

        for(int branch=0;branch<4;branch++){

            int count=HelperSkills.count(data(p),branch);

            if(count>0)opened++;

            if(HelperSkills.visibleCount(data(p),branch)==HelperSkills.total(branch)){complete++;CollectorAdvancementEvents.award(p,"helpers/"+BRANCHES[branch]);}

        }

        if(opened>0)CollectorAdvancementEvents.award(p,"helpers/first");

        if(opened==4)CollectorAdvancementEvents.award(p,"helpers/all");

        if(complete==4)CollectorAdvancementEvents.award(p,"helpers/master");

    }

    private static State packet(ServerPlayer player) {

        var source = data(player);

        var snapshot = source.copy();

        CollectorHelperEntities.phantomState(player,snapshot);

        var defeated=snapshot.getCompoundOrEmpty("Defeated");

        for(var form:java.util.stream.Stream.concat(HelperSkills.FORMS.stream(),HelperSkills.POWERS.stream()).distinct().toList())

            if(HelperSkills.hasDefeated(player,form.mob()))defeated.putBoolean(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(form.mob()).toString(),true);

        snapshot.put("Defeated",defeated);

        var defeats=new CompoundTag();

        for(var node:HelperSkills.nodes(1))if(node.mob()!=null){

            var id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(node.mob()).toString();

            defeats.putInt(id,HelperSkills.kills(player,node.mob()));

        }

        snapshot.put("CreatureDefeats",defeats);

        return new State(player.getUUID(), snapshot);

    }

    public static void sync(ServerPlayer p) { ForgePayloads.sendToPlayersTrackingEntityAndSelf(p, packet(p)); }

    private static boolean menu(ServerPlayer p) {

        return p.containerMenu instanceof CollectorEquipmentMenu && p.containerMenu.stillValid(p);

    }



    private static void action(ServerPlayer p, Action action) {

        if (p.isSpectator() || !p.isAlive()) return;

        var tag = data(p);

        int arg = action.arg;

        switch (action.button) {

            case 0 -> { if (menu(p)) { sync(p); CollectorBuildJobs.status(p); } return; }

            case 1 -> {

                if (!menu(p) || tag.getBooleanOr("Key", false) || !pay(p, MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 1, null, 0)) return;

                tag.putBoolean("Key", true);

            }

            case 2 -> {

                if (!menu(p) || !tag.getBooleanOr("Key", false) || tag.getBooleanOr("Core", false) || !pay(p, MDKCosmetic.POWER_ESSENCE.get(), 32, null, 0)) return;

                tag.putBoolean("Core", true);

            }

            case 3 -> {

                if(!menu(p)||arg<0||arg>=4*HelperSkills.NODE_STRIDE)return;

                int branch=arg/HelperSkills.NODE_STRIDE,id=arg%HelperSkills.NODE_STRIDE;

                if(!HelperSkills.available(tag,branch,id))return;

                var node=HelperSkills.node(branch,id);

                if(node.mob()!=null){

                    int defeats=HelperSkills.kills(p,node.mob());

                    if(defeats<node.kills()&&!(node.kills()==1&&defeated(tag,node.mob()))){

                        message(p,"kill_progress",node.mob().getDescription(),defeats,node.kills());

                        return;

                    }

                }

                int power=branch==1?HelperSkills.powerAt(id):-1;

                int shards=node.shards();

                boolean credit=branch==1&&tag.getIntOr("LegacyMimicCredit", 0)>0;

                if(!pay(p,MDKCosmetic.POWER_ESSENCE.get(),credit?0:shards,node.item(),node.quantity()))return;

                if(power>=0)tag.putBoolean("Power"+power,true);

                if(credit)tag.putInt("LegacyMimicCredit",tag.getIntOr("LegacyMimicCredit", 0)-1);

                HelperSkills.acquire(tag,branch,id);

                awardProgress(p);

                if (branch==0) CollectorBuildJobs.status(p);

            }

            case 4 -> {

                if (!menu(p) || arg < 0 || arg >= 4 || level(p, arg) == 0) return;

                tag.putBoolean("Hidden" + arg, !tag.getBooleanOr("Hidden" + arg, false));

            }

            case 6 -> {

                if(arg<0 || arg>10 || !enabled(p,1) || !HelperSkills.power(tag,arg))return;

                long now=p.level().getGameTime();

                if(tag.getLongOr("MimicCooldown"+arg, 0L)>now){p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.helpers.cooldown",(tag.getLongOr("MimicCooldown"+arg, 0L)-now+19)/20));return;}

                int duration=200+rank(p,1,1)*15;

                switch(arg){

                    case 0->{tag.putBoolean("Climb",!tag.getBooleanOr("Climb", false));p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.helpers.climb_"+tag.getBooleanOr("Climb", false)));}

                    case 1->{if(!blink(p,6+rank(p,1,1))){message(p,"blink_blocked");return;}}

                    case 2->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.STRENGTH,duration,1));

                    case 3->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING,duration,0));

                    case 4->tag.putLong("MimicHaste",now+duration);

                    case 5->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED,duration,1));

                    case 6->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION,Math.max(420,duration),0));

                    case 7->GreedOrbItem.applyGreed(p,GreedOrbItem.DURATION);

                    case 8->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE,duration*2,0));

                    case 9->p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE,duration,0));

                    case 10->{

                        p.removeEffect(net.minecraft.world.effect.MobEffects.POISON);

                        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION,duration,0));

                    }

                    default->throw new IllegalStateException();

                }

                if(arg!=0)tag.putLong("MimicCooldown"+arg,now+(arg==7?12_000:arg==1?460:900)-rank(p,1,0)*8-rank(p,1,3)*4-HelperSkills.training(tag,1)*10);

                signal(p,1);

            }

            case 7 -> {

                if (!enabled(p, 2)) return;

                long now = p.level().getGameTime();

                if (arg == 0 && tag.getLongOr("BarrierCooldown", 0L) <= now) {

                    tag.putLong("Barrier", now + 70 + rank(p,2,0)*4 + HelperSkills.training(tag,2)*5);

                    tag.putLong("BarrierCooldown", now + 360 - rank(p,2,0)*10);

                    signal(p, 2);

                } else if (arg == 1 && rank(p,2,1) >= 1 && tag.getLongOr("PushCooldown", 0L) <= now) {

                    int rank=rank(p,2,1);

                    double radius=5+rank*.25;

                    tag.putLong("PushCooldown",now+420-rank*16);

                    for(var mob:p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,

                            p.getBoundingBox().inflate(radius),target->target.distanceToSqr(p)<=radius*radius

                                    && !p.isAlliedTo(target)&&!CollectorHelperEntities.isDecoy(target))){

                        mob.knockback(1.3, p.getX()-mob.getX(), p.getZ()-mob.getZ(), p.damageSources().playerAttack(p), 0.0F);

                        mob.hurtOrSimulate(p.damageSources().playerAttack(p),2+rank*.5F);

                    }

                    signal(p, 2);

                } else if (arg == 2 && rank(p,2,3)==HelperSkills.LENGTHS[3]) CollectorHelperEntities.guard(p);

                else if(arg==3)CollectorHelperEntities.recallGuard(p);

                else if(arg==4)tag.putBoolean("GuardPassive",!tag.getBooleanOr("GuardPassive", false));

                else if(arg==7)HelperGuardianTraining.toggleFollow(p,tag);

                else if(arg==5 || arg==6)tag.putInt("GuardRadius",Math.clamp(guardRadius(tag)+(arg==5?-2:2),2,guardMaxRadius(tag)));

            }

            case 8 -> { if (enabled(p, 3)) CollectorHelperEntities.phantom(p, arg); return; }

            case 9 -> {

                if(!enabled(p,1))return;

                if(arg==-1)CollectorHelperEntities.recallMimic(p);

                else if(arg>=0 && arg<HelperSkills.FORMS.size() && HelperSkills.form(tag,arg))CollectorHelperEntities.mimic(p,arg);

            }

            case 10 -> {

                if(!enabled(p,0))return;

                p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,player)->new CollectorEquipmentMenu(id,inv),net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.equipment.title")));

                return;

            }

            case 11 -> {

                if(arg<0||arg>1||!enabled(p,0)||!HelperSkills.has(tag,0,91+arg))return;

                String key=arg==0?"WorkerAutoStress":"WorkerAutoRepair";

                tag.putBoolean(key,!tag.getBooleanOr(key, false));

            }

            default -> { return; }

        }

        p.getPersistentData().put(KEY, tag);

        sync(p);

    }



    static boolean pay(ServerPlayer p, Item first, int count, Item second, int extra) {

        var inv = p.getInventory();

        if (inv.countItem(first) < count || second != null && inv.countItem(second) < extra) {

            message(p, "funds");

            return false;

        }

        consume(p, first, count);

        if (second != null) consume(p, second, extra);

        return true;

    }

    static void consume(ServerPlayer p, Item item, int count) {

        var inv = p.getInventory();

        for (int slot = 0; slot < inv.getContainerSize() && count > 0; slot++) {

            var stack = inv.getItem(slot);

            if (!stack.is(item)) continue;

            int n = Math.min(count, stack.getCount());

            stack.shrink(n);

            count -= n;

        }

        inv.setChanged();

    }



    static void message(ServerPlayer p, String key, Object... args) {

        p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.helpers." + key, args));

    }



    static Vec3 aim(ServerPlayer p, double range) {

        Vec3 start = p.getEyePosition(), end = start.add(p.getLookAngle().scale(range));

        return p.level().clip(new net.minecraft.world.level.ClipContext(start, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,

                net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getLocation();

    }



    private static boolean blink(ServerPlayer p,double range){

        var rng=p.getRandom();

        for(int attempt=0;attempt<32;attempt++){

            double angle=rng.nextDouble()*Math.PI*2, dist=2+rng.nextDouble()*(range-2);

            var target=BlockPos.containing(p.getX()+Math.cos(angle)*dist,p.getY(),p.getZ()+Math.sin(angle)*dist);

            for(int dy:new int[]{0,1,-1,2,-2}){

                var pos=Vec3.atBottomCenterOf(target.above(dy));

                if(CollectorHelperEntities.safe(p,pos)){p.teleportTo(pos.x,pos.y,pos.z);return true;}

            }

        }

        return false;

    }

    static void signal(ServerPlayer p, int branch) {

        data(p).putLong("Working"+branch,p.level().getGameTime()+22);

        sync(p);

        p.level().sendParticles(new net.minecraft.core.particles.DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, ((COLORS[branch] >> 16) & 255) / 255F, ((COLORS[branch] >> 8) & 255) / 255F,

                        (COLORS[branch] & 255) / 255F), .95F), p.getX(), p.getEyeY(), p.getZ(), 12, .42, .28, .42, .02);

    }



    private static void tick(PlayerTickEvent.Post e) {

        if (!(e.player() instanceof ServerPlayer p)) return;

        CollectorHelperEntities.ownerTick(p);

        HelperShipMaintenance.tick(p);

        if (!p.isAlive() || p.isSpectator()) return;

        var attackSpeed=p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED);

        if(attackSpeed!=null){

            if(enabled(p,1) && data(p).getLongOr("MimicHaste", 0L)>p.level().getGameTime()){

                if(attackSpeed.getModifier(MIMIC_HASTE)==null)attackSpeed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(MIMIC_HASTE,.4,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

            }else attackSpeed.removeModifier(MIMIC_HASTE);

        }

        if (enabled(p, 1)) {

            var tag = data(p);

            if (climbing(tag) && p.horizontalCollision && !p.isShiftKeyDown() && !p.isInWater() && !p.getAbilities().flying && !p.isFallFlying()) {

                p.setDeltaMovement(p.getDeltaMovement().x, .19 + rank(p,1,1)*.012, p.getDeltaMovement().z);

                p.fallDistance = 0;

                p.syncVelocity = true;

            }



        }

        if (enabled(p,2) && rank(p,2,1)>=1 && p.tickCount % Math.max(14,45-rank(p,2,1)*2)==0

                && !data(p).getBooleanOr("Away2", false)) {

            var attacker=p.getLastHurtByMob();

            if(attacker instanceof net.minecraft.world.entity.monster.Monster && attacker.isAlive()

                    && !p.isAlliedTo(attacker) && attacker.distanceToSqr(p)<16 && p.hasLineOfSight(attacker)){

                attacker.hurtOrSimulate(p.damageSources().indirectMagic(p,p),1+rank(p,2,1)*.2F);

                signal(p,2);

            }

        }

        CollectorBuildJobs.tick(p);

    }



    private static boolean damage(LivingHurtEvent event) {
        boolean canceled = false;
        listener: {
            if (!(event.getEntity() instanceof ServerPlayer p) || !enabled(p, 2)) break listener;
    
            var tag = data(p);
    
            long now = p.level().getGameTime();
    
            int level = rank(p,2,2);
    
            if (level >= 1 && (event.getSource().is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)
    
                    || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.SONIC_BOOM))
    
                    && tag.getLongOr("InterceptCooldown", 0L) <= now) {
    
                tag.putLong("InterceptCooldown", now + 600 - level * 20);
    
                canceled = true;
    
                signal(p, 2);
    
            } else if (level >= 6 && event.getAmount() >= p.getHealth() + p.getAbsorptionAmount()
    
                    && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
    
                    && tag.getLongOr("SaveCooldown", 0L) <= now) {
    
                tag.putLong("SaveCooldown", now + 2400 - level*40);
    
                canceled = true;
    
                p.setHealth(Math.max(2, p.getHealth() / 2));
    
                signal(p, 2);
    
            } else if (tag.getLongOr("Barrier", 0L) > now && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR)) {
    
                event.setAmount(Math.max(0, event.getAmount() - 1 - rank(p,2,0) * .4F));
    
            }
    
        
        }
        return canceled;
    }

}

