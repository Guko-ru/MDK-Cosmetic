package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CollectorHelperEntities {
    private static final Map<UUID, Phantom> PHANTOMS = new HashMap<>();
    private static final Map<UUID, Guard> GUARDS = new HashMap<>();
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<Phantom>> PHANTOM =
            MDKCosmetic.ENTITY_TYPES.register("helper_phantom", () -> EntityType.Builder.of(Phantom::new, MobCategory.MISC)
                    .sized(.36F,.36F).eyeHeight(.21F).noSave().clientTrackingRange(12).updateInterval(1).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:helper_phantom"))));
    public static final net.neoforged.neoforge.registries.DeferredHolder<EntityType<?>, EntityType<Guard>> GUARD =
            MDKCosmetic.ENTITY_TYPES.register("helper_guard", () -> EntityType.Builder.of(Guard::new, MobCategory.MISC)
                    .sized(.6F,1.95F).noSave().clientTrackingRange(10).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:helper_guard"))));
    private CollectorHelperEntities() {}

    public static void register(IEventBus bus) {
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(PHANTOM.get(), Mob.createMobAttributes().build());
            e.put(GUARD.get(), Zombie.createAttributes().add(Attributes.MAX_HEALTH, 800)
                    .add(Attributes.FOLLOW_RANGE, 16).add(Attributes.MOVEMENT_SPEED,.23).add(Attributes.SCALE, 2).build());
        });
    }

    public record Steering(int keys, float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<Steering> TYPE = new Type<>(CollectorHelpers.id("phantom_steering"));
        static final StreamCodec<RegistryFriendlyByteBuf, Steering> CODEC = StreamCodec.of(
                (b,p)-> { b.writeByte(p.keys); b.writeFloat(p.yaw); b.writeFloat(p.pitch); },
                b->new Steering(b.readUnsignedByte(),b.readFloat(),b.readFloat()));
        @Override public Type<Steering> type() { return TYPE; }
    }

    static void steer(ServerPlayer p, Steering input) {
        var phantom = PHANTOMS.get(p.getUUID());
        if (phantom == null || !phantom.isAlive() || phantom.owner != p || phantom.level() != p.level()
                || phantom.viewing != null || !Float.isFinite(input.yaw) || !Float.isFinite(input.pitch)) return;
        phantom.setYRot(input.yaw % 360);
        phantom.setXRot(Math.clamp(input.pitch,-90,90));
        phantom.setYHeadRot(phantom.getYRot());
        phantom.setYBodyRot(phantom.getYRot());
        phantom.keys = input.keys & 63;
        phantom.lastInput = p.level().getGameTime();
    }

    static boolean safe(ServerPlayer p, Vec3 dest) {
        var pos = BlockPos.containing(dest);
        var level = p.serverLevel();
        var bounds = p.getBoundingBox().move(dest.subtract(p.position()));
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos)
                && level.getWorldBorder().isWithinBounds(bounds) && level.noCollision(p, bounds)
                && !level.containsAnyLiquid(bounds) && level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP);
    }

    static void phantom(ServerPlayer p, int action) {
        var data = CollectorHelpers.data(p);
        var current = PHANTOMS.get(p.getUUID());
        if (current != null) {
            switch (action) {
                case 0 -> current.finish();
                case 1 -> current.interact(p);
                case 2 -> {
                    if (current.validAccess(p) && CollectorHelpers.rank(p,3,3) == HelperSkills.LENGTHS[3]
                            && safe(p,current.position())) {
                        var at = current.position();
                        current.finish();
                        p.teleportTo(at.x,at.y,at.z);
                    }
                }
                case 3 -> current.openCargo(p);
                case 4 -> { if (HelperSkills.has(data,3,60)) current.setSpectral(!current.spectral); }
                case 5 -> { if (HelperSkills.has(data,3,60)) current.lookThrough(); }
                case 6 -> current.resumePilot();
                default -> { }
            }
            return;
        }
        if (!p.isAlive() || p.isSpectator() || data.getLongOr("PhantomCooldown", 0L) > p.level().getGameTime()) return;
        boolean spectral = action == 4 && HelperSkills.has(data,3,60);
        if (action != 0 && !spectral) return;
        var puppet = PHANTOM.get().create(p.level(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (puppet == null) return;
        puppet.owner = p;
        puppet.body = p.position();
        puppet.spectralOrigin = p.getEyePosition();
        puppet.snapTo(p.getX(),p.getEyeY(),p.getZ(),p.getYRot(),p.getXRot());
        puppet.spectral = spectral;
        puppet.noPhysics = spectral;
        puppet.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2*CollectorHelpers.phantomHearts(data));
        puppet.setHealth(puppet.getMaxHealth());
        if (!p.serverLevel().addFreshEntity(puppet)) return;
        PHANTOMS.put(p.getUUID(), puppet);
        if (spectral) p.stopUsingItem();
        data.putBoolean("Away3", true);
        CollectorHelpers.sync(p);
        // Vanilla setCamera teleports the player to the viewed entity. Send the camera
        // packet directly and keep the owner's body and server targeting unchanged.
        p.connection.send(new ClientboundSetCameraPacket(puppet));
    }

    static void phantomState(ServerPlayer player, CompoundTag snapshot) {
        var phantom = PHANTOMS.get(player.getUUID());
        snapshot.putBoolean("PhantomSpectral", phantom != null && phantom.spectral);
        snapshot.putBoolean("PhantomViewing", phantom != null && phantom.viewing != null);
    }

    public static boolean phantomSpectating(ServerPlayer player) {
        var phantom = PHANTOMS.get(player.getUUID());
        return phantom != null && (phantom.spectral || phantom.viewing != null);
    }

    public static int phantomSpectralRange(CompoundTag data) {
        int range = 10;
        for (int step = 61; step <= 64; step++) {
            if (HelperSkills.has(data,3,step)) range += 10;
        }
        return range;
    }

    static void guard(ServerPlayer p) {
        if(GUARDS.containsKey(p.getUUID()))return;
        var level = p.serverLevel();
        var guard = GUARD.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (guard == null) return;
        guard.owner = p;
        if (HelperGuardianTraining.follow(CollectorHelpers.data(p))) {
            if (!guard.rejoinOwner(level)) {
                CollectorHelpers.message(p,"guard_no_space");
                return;
            }
            guard.anchor = guard.blockPosition();
        } else {
            var start = p.getEyePosition();
            var hit = level.clip(new ClipContext(start, start.add(p.getLookAngle().scale(24)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos().relative(hit.getDirection())
                    : p.blockPosition().relative(p.getDirection(), 3);
            if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !p.mayInteract(level,pos)) return;
            guard.anchor = pos;
            guard.snapTo(Vec3.atBottomCenterOf(pos));
            if (!level.noCollision(guard)) return;
        }
        guard.setPersistenceRequired();
        guard.setHealth(guard.getMaxHealth());
        guard.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE).setBaseValue(0);
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            guard.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(3,slot)));
            guard.setDropChance(slot,0);
        }
        guard.refreshTraining();
        if (!level.addFreshEntity(guard)) return;
        GUARDS.put(p.getUUID(),guard);
        CollectorHelpers.data(p).putBoolean("Away2",true);
        CollectorHelpers.signal(p,2);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,guard.getX(),guard.getY()+1.5,guard.getZ(),32,.65,1,.65,.06);
    }

    static void recallGuard(ServerPlayer p){var guard=GUARDS.get(p.getUUID());if(guard!=null)guard.finish();}
    static void setGuardFollowing(ServerPlayer player, boolean follow) {
        Guard guard = GUARDS.get(player.getUUID());
        if (guard == null || guard.isRemoved()) return;
        if (!follow) guard.anchor = guard.blockPosition();
        guard.movingToOwner = false;
        guard.failedFollowRoutes = 0;
        guard.getNavigation().stop();
        guard.setTarget(null);
    }
    static boolean isDecoy(net.minecraft.world.entity.Entity e){return HelperMimics.isDecoy(e);}
    static void mimic(ServerPlayer p,int form){HelperMimics.summon(p,form);}
    static void recallMimic(ServerPlayer p){HelperMimics.recall(p);}
    public static boolean canReachFromPhantom(ServerPlayer p,BlockPos pos) {
        var phantom=PHANTOMS.get(p.getUUID());
        if (phantom == null || !phantom.validAccess(p) || phantom.access == null
                || phantom.distanceToSqr(Vec3.atCenterOf(pos)) > 25 || !p.mayInteract(p.serverLevel(),pos)) return false;
        if (pos.equals(phantom.access)) return true;
        var state=p.level().getBlockState(phantom.access);
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE
                && pos.equals(phantom.access.relative(ChestBlock.getConnectedDirection(state)))
                && p.level().getBlockState(pos).is(state.getBlock());
    }

    public static boolean canReachFromPhantom(ServerPlayer p, AABB box) {
        var phantom=PHANTOMS.get(p.getUUID());
        var target=phantom==null?null:phantom.accessEntity;
        return target!=null && phantom.validAccess(p) && target.isAlive() && target.getBoundingBox().equals(box)
                && phantom.distanceToSqr(target)<=25 && p.mayInteract(p.serverLevel(),target.blockPosition());
    }

    public static Entity phantomMenuTarget(net.minecraft.world.entity.player.Player player,Entity target){
        if(!(player instanceof ServerPlayer p))return player;
        var phantom=PHANTOMS.get(p.getUUID());
        return phantom!=null&&phantom.accessEntity==target&&canReachFromPhantom(p,target.getBoundingBox())?phantom:player;
    }

    public static final class Phantom extends Mob {
        @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
            return com.mdk.cosmetic.progression.ActorSounds.WOUND.get();
        }
        @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {
            return com.mdk.cosmetic.progression.ActorSounds.FADE.get();
        }
        private ServerPlayer owner;
        private Vec3 body;
        private Vec3 spectralOrigin;
        private Vec3 materialPosition;
        private boolean spectral;
        private LivingEntity viewing;
        private int keys;
        private long lastInput;
        private long nextUse;
        private BlockPos access;
        private Entity accessEntity;
        private final net.minecraft.world.SimpleContainer cargo = new net.minecraft.world.SimpleContainer(36);
        public Phantom(EntityType<? extends Mob> type,Level level) { super(type,level); setNoGravity(true); }
        @Override public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel level)) return;
            if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.hasDisconnected() || owner.level()!=level
                    || !CollectorHelpers.enabled(owner,3) || !isAlive() || owner.position().distanceToSqr(body)>9) { finish(); return; }
            var data = CollectorHelpers.data(owner);
            if (viewing != null) {
                if (canView(viewing,data)) return;
                resumePilot();
            }
            if (spectral && !HelperSkills.has(data,3,60)) setSpectral(false);
            if (owner == null) return;
            if (spectral && !withinSpectralRange(position(),data)) setPos(spectralOrigin);
            if (level.getGameTime()-lastInput > 6) keys = 0;
            var forward = Vec3.directionFromRotation(0,getYRot());
            var right = Vec3.directionFromRotation(0,getYRot()+90);
            var delta = forward.scale(((keys&1)!=0?1:0)-((keys&2)!=0?1:0))
                    .add(right.scale(((keys&8)!=0?1:0)-((keys&4)!=0?1:0)))
                    .add(0,((keys&16)!=0?1:0)-((keys&32)!=0?1:0),0)
                    .normalize().scale(.24+CollectorHelpers.rank(owner,3,2)*.013);
            var next = position().add(delta);
            var pos = BlockPos.containing(next);
            if (spectral) {
                if (withinSpectralRange(next,data) && isLoadedAndInBounds(next)) {
                    move(MoverType.SELF,delta);
                    if (level.noCollision(this)) materialPosition = position();
                }
                return;
            }
            if (next.distanceToSqr(body) <= Math.pow(28+4*CollectorHelpers.rank(owner,3,3)+4*HelperSkills.training(data,3),2) && level.hasChunkAt(pos)
                    && !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)) move(MoverType.SELF,delta);
            if(owner.containerMenu==owner.inventoryMenu)clearAccess();
            int slots=CollectorHelpers.phantomSlots(data);
            if (slots>0 && tickCount%6==0) {
                for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,getBoundingBox().inflate(.6+CollectorHelpers.rank(owner,3,1)*.05))) {
                    if(item.hasPickUpDelay() || item.getOwner()!=null && item.getOwner()!=owner)continue;
                    var remainder=item.getItem().copy();
                    for(int slot=0;slot<slots && !remainder.isEmpty();slot++){
                        var stored=cargo.getItem(slot);
                        if(stored.isEmpty()){cargo.setItem(slot,remainder.split(remainder.getCount()));continue;}
                        if(ItemStack.isSameItemSameComponents(stored,remainder))stored.grow(remainder.split(Math.max(0,stored.getMaxStackSize()-stored.getCount())).getCount());
                    }
                    if(remainder.isEmpty())item.discard();else item.setItem(remainder);
                }
            }
        }
        void openCargo(ServerPlayer p) {
            if (!validAccess(p)) return;
            int slots=CollectorHelpers.phantomSlots(CollectorHelpers.data(p));
            if(slots==0){CollectorHelpers.message(p,"cargo_locked");return;}
            int rows=slots/9;
            var type=switch(rows){case 1->net.minecraft.world.inventory.MenuType.GENERIC_9x1;case 2->net.minecraft.world.inventory.MenuType.GENERIC_9x2;case 3->net.minecraft.world.inventory.MenuType.GENERIC_9x3;default->net.minecraft.world.inventory.MenuType.GENERIC_9x4;};
            p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,viewer)->new net.minecraft.world.inventory.ChestMenu(type,id,inventory,cargo,rows){
                @Override public boolean stillValid(Player player){return player==p && validAccess(p);}
            },net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.helpers.cargo")));
        }
        private boolean validAccess(ServerPlayer p) {
            return isAlive() && owner==p && p.level()==level() && !spectral && viewing == null;
        }
        private void clearAccess() {
            access=null;
            accessEntity=null;
        }
        void interact(ServerPlayer p) {
            if (!validAccess(p)) return;
            int rank=CollectorHelpers.rank(p,3,2);
            if (rank<1 || level().getGameTime()<nextUse || p.containerMenu!=p.inventoryMenu) return;
            nextUse=level().getGameTime()+5;
            double reach=2.6+rank*.13;
            var start=getEyePosition();
            var delta=Vec3.directionFromRotation(getXRot(),getYRot()).scale(reach);
            var hit=level().clip(new ClipContext(start,start.add(delta),ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,this));
            if(rank>=2){
                var entityHit=ProjectileUtil.getEntityHitResult(this,start,hit.getLocation(),getBoundingBox().expandTowards(delta).inflate(1),
                        entity->entity!=p && entity.isPickable() && !entity.isSpectator(),reach*reach);
                if(entityHit!=null){
                    var target=entityHit.getEntity();
                    if(!p.mayInteract(p.serverLevel(),target.blockPosition()))return;
                    accessEntity=target;
                    try {
                        var hand=InteractionHand.MAIN_HAND;
                        var relative=entityHit.getLocation().subtract(target.position());
                        var result=CommonHooks.onInteractEntityAt(p,target,relative,hand);
                        if(result==null)result=target.interactAt(p,relative,hand);
                        if(result==InteractionResult.PASS)p.interactOn(target,hand);
                    } finally {
                        if(p.containerMenu==p.inventoryMenu)clearAccess();
                    }
                    return;
                }
            }
            if(hit.getType()!=HitResult.Type.BLOCK)return;
            var pos=hit.getBlockPos();
            var block=level().getBlockState(pos).getBlock();
            boolean mechanism=block instanceof net.minecraft.world.level.block.ButtonBlock || block instanceof net.minecraft.world.level.block.DoorBlock
                    || block instanceof net.minecraft.world.level.block.LeverBlock || block instanceof net.minecraft.world.level.block.TrapDoorBlock;
            if((!mechanism && rank<2) || !p.mayInteract(p.serverLevel(),pos))return;
            access=pos.immutable();
            try {
                p.gameMode.useItemOn(p,level(),ItemStack.EMPTY,InteractionHand.MAIN_HAND,hit);
            } finally {
                if(p.containerMenu==p.inventoryMenu)clearAccess();
            }
        }

        private boolean isLoadedAndInBounds(Vec3 at) {
            var pos = BlockPos.containing(at);
            return level().hasChunkAt(pos) && !level().isOutsideBuildHeight(pos)
                    && level().getWorldBorder().isWithinBounds(getBoundingBox().move(at.subtract(position())));
        }

        private boolean canMaterialize(Vec3 at) {
            return at != null && isLoadedAndInBounds(at)
                    && level().noCollision(this,getBoundingBox().move(at.subtract(position())));
        }

        private boolean withinSpectralRange(Vec3 at, CompoundTag data) {
            int range = phantomSpectralRange(data);
            return at.distanceToSqr(spectralOrigin) <= range * range;
        }

        private void setSpectral(boolean active) {
            if (viewing != null) return;
            clearAccess();
            if (owner.containerMenu != owner.inventoryMenu) owner.closeContainer();
            keys = 0;
            setDeltaMovement(Vec3.ZERO);
            if (active) {
                owner.stopUsingItem();
                if (!withinSpectralRange(position(),CollectorHelpers.data(owner))) {
                    setPos(spectralOrigin);
                }
                materialPosition = canMaterialize(position()) ? position() : null;
            } else if (!canMaterialize(position())) {
                if (canMaterialize(materialPosition)) setPos(materialPosition);
                else if (canMaterialize(owner.getEyePosition())) setPos(owner.getEyePosition());
                else { finish(); return; }
            }
            spectral = active;
            noPhysics = active;
            CollectorHelpers.sync(owner);
        }

        private void lookThrough() {
            if (viewing != null || owner.containerMenu != owner.inventoryMenu) return;
            var data = CollectorHelpers.data(owner);
            int range = phantomSpectralRange(data);
            var eye = getEyePosition();
            var end = eye.add(getLookAngle().scale(range));
            if (!spectral) {
                end = level().clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,this)).getLocation();
            }
            var hit = ProjectileUtil.getEntityHitResult(this,eye,end,getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                    entity -> entity instanceof LivingEntity target && viewingSkill(target) != 0,range * range);
            if (hit == null || !(hit.getEntity() instanceof LivingEntity target) || !canView(target,data)) return;
            clearAccess();
            keys = 0;
            setDeltaMovement(Vec3.ZERO);
            owner.stopUsingItem();
            viewing = target;
            CollectorHelpers.sync(owner);
            owner.connection.send(new ClientboundSetCameraPacket(target));
        }

        private int viewingSkill(LivingEntity target) {
            if (target == owner || target == this || target instanceof Phantom || target instanceof Guard
                    || target instanceof CollectorEchoEntity || isDecoy(target) || target.isSpectator()) return 0;
            if (target instanceof Player) return 67;
            if (target.getType().is(Tags.EntityTypes.BOSSES) || target instanceof Warden || target instanceof ElderGuardian
                    || target instanceof CollectorSoulEntity || target instanceof CollectorHeartEntity || target instanceof UnoEntity
                    || target instanceof com.mdk.cosmetic.city.CityHumanoid city && city.isCityBoss()) return 68;
            if (target instanceof Enemy) return 66;
            return target instanceof Mob ? 65 : 0;
        }

        private boolean canView(LivingEntity target, CompoundTag data) {
            int skill = viewingSkill(target);
            return skill != 0 && HelperSkills.has(data,3,60) && HelperSkills.has(data,3,skill)
                    && target.isAlive() && target.level() == level() && target.broadcastToPlayer(owner)
                    && withinSpectralRange(target.position(),data)
                    && EntityTracking.watching(target).contains(owner);
        }

        private void resumePilot() {
            if (viewing == null) return;
            viewing = null;
            CollectorHelpers.sync(owner);
            owner.connection.send(new ClientboundSetCameraPacket(this));
        }

        void finish() {
            if (owner!=null) {
                owner.closeContainer();
                for (int i=0;i<cargo.getContainerSize();i++) {
                    var stack=cargo.removeItemNoUpdate(i);
                    if (!stack.isEmpty()&&!owner.getInventory().add(stack)) owner.drop(stack,false);
                }
                PHANTOMS.remove(owner.getUUID(),this);
                CollectorHelpers.data(owner).putBoolean("Away3",false);
                CollectorHelpers.data(owner).putLong("PhantomCooldown",owner.level().getGameTime()+80);
                if(!owner.hasDisconnected()){
                    owner.connection.send(new ClientboundSetCameraPacket(owner));
                    CollectorHelpers.sync(owner);
                }
                owner = null;
            }
            discard();
        }
        @Override public boolean isPushable() { return false; }
    }

    public static final class Guard extends Zombie {
        private static final int[] SEARCH_HEIGHTS = {0, 1, -1, 2, -2};
        private static final double FOLLOW_START_SQUARED = 36;
        private static final double FOLLOW_STOP_SQUARED = 16;
        private static final double TELEPORT_SQUARED = 24 * 24;
        private ServerPlayer owner;
        private BlockPos anchor;
        private int nextStep,lastDefense;
        private int failedFollowRoutes;
        private boolean movingToOwner;
        public Guard(EntityType<? extends Zombie> type,Level level) { super(type,level); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(2,new net.minecraft.world.entity.ai.goal.MeleeAttackGoal(this,1.35,true) {
                private long nextLunge;

                @Override protected void checkAndPerformAttack(net.minecraft.world.entity.LivingEntity target) {
                    if (!trained(HelperGuardianTraining.LUNGE)) {
                        super.checkAndPerformAttack(target);
                        return;
                    }
                    long now = level().getGameTime();
                    if (now < nextLunge || !canPerformAttack(target)) return;
                    nextLunge = now + 15;
                    swing(InteractionHand.MAIN_HAND);
                    if (level() instanceof ServerLevel server) doHurtTarget(server, target);
                }
            });
        }
        @Override public boolean convertsInWater(){return false;}
        @Override protected boolean isSunSensitive() { return false; }
        @Override protected net.minecraft.sounds.SoundEvent getAmbientSound(){return null;}
        @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source){return com.mdk.cosmetic.progression.ActorSounds.WOUND.get();}
        @Override protected net.minecraft.sounds.SoundEvent getDeathSound(){return com.mdk.cosmetic.progression.ActorSounds.FADE.get();}
        @Override protected void playStepSound(BlockPos pos,net.minecraft.world.level.block.state.BlockState state){
            if(level() instanceof ServerLevel level && tickCount>=nextStep){
                nextStep=tickCount+(getTarget()!=null?7:13);
                level.playSound(null,pos,com.mdk.cosmetic.progression.ActorSounds.STEP.get(),net.minecraft.sounds.SoundSource.HOSTILE,1.875F,.64F);
            }
        }
        @Override public boolean doHurtTarget(net.minecraft.server.level.ServerLevel serverWorld, net.minecraft.world.entity.Entity target){
            boolean hit=super.doHurtTarget(serverWorld, target);
            if(hit)playSound(com.mdk.cosmetic.progression.ActorSounds.IMPACT.get(),1,.7F);
            return hit;
        }
        @Override protected AABB getAttackBoundingBox() {
            AABB attack = super.getAttackBoundingBox();
            return trained(HelperGuardianTraining.LUNGE) ? attack.inflate(.8, .15, .8) : attack;
        }

        @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, net.minecraft.world.damagesource.DamageSource source, float amount) {
            float adjusted = trained(HelperGuardianTraining.TEMPERING)
                    && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount * .82f : amount;
            return super.hurtServer(serverWorld, source, adjusted);
        }

        private boolean trained(int node) {
            return HelperGuardianTraining.trained(owner, node);
        }

        private double detectionRange() {
            return trained(HelperGuardianTraining.VIGILANCE) ? 24 : 16;
        }

        private void refreshTraining() {
            getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(detectionRange());
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(trained(HelperGuardianTraining.STRIDE) ? .2875 : .23);
        }

        @Override public boolean removeWhenFarAway(double distance) { return false; }
        @Override public void tick() {
            if(owner!=null && CollectorHelpers.data(owner).getBooleanOr("GuardPassive", false) && getTarget()!=null){setTarget(null);getNavigation().stop();}
            super.tick();
            if (!(level() instanceof ServerLevel level)) return;
            if (owner==null || !owner.isAlive() || owner.hasDisconnected() || owner.level()!=level
                    || !CollectorHelpers.enabled(owner,2)) { finish(); return; }
            var data=CollectorHelpers.data(owner);
            boolean follows = HelperGuardianTraining.follow(data);
            if (!follows && owner.distanceToSqr(Vec3.atCenterOf(anchor)) > 96 * 96) {
                finish();
                return;
            }
            boolean passive=data.getBooleanOr("GuardPassive", false);
            if(tickCount%8!=0)return;
            refreshTraining();
            if (follows && keepUp(level)) return;
            movingToOwner = false;
            if(!passive){
                var attacker=owner.getLastHurtByMob();
                int hitTime=owner.getLastHurtByMobTimestamp();
                double range = detectionRange();
                if(hitTime!=lastDefense && owner.tickCount-hitTime<120 && targetable(attacker, follows) && distanceToSqr(owner)<=range*range){
                    lastDefense=hitTime;
                    setTarget(attacker);
                }
                if(!targetable(getTarget(), follows)){
                    var nearby=level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,getBoundingBox().inflate(range),
                            mob->mob instanceof net.minecraft.world.entity.monster.Enemy && targetable(mob, follows) && hasLineOfSight(mob));
                    setTarget(nearby.stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null));
                }
            }
            if(!follows && getTarget()==null && getNavigation().isDone()){
                int r=CollectorHelpers.guardRadius(data);
                int dx=random.nextInt(2*r+1)-r,dz=random.nextInt(2*r+1)-r;
                var next=distanceToSqr(Vec3.atCenterOf(anchor))>r*r?anchor:anchor.offset(dx,0,dz);
                if(dx*dx+dz*dz<=r*r || next.equals(anchor))getNavigation().moveTo(next.getX()+.5,next.getY(),next.getZ()+.5,.63);
            }
        }

        private boolean keepUp(ServerLevel level) {
            double distance = distanceToSqr(owner);
            double limit = movingToOwner ? FOLLOW_STOP_SQUARED : FOLLOW_START_SQUARED;
            if (distance <= limit) {
                if (movingToOwner) getNavigation().stop();
                failedFollowRoutes = 0;
                return false;
            }
            if (targetable(getTarget(), true) && distance <= 12 * 12) return false;
            setTarget(null);
            movingToOwner = true;
            if ((distance >= TELEPORT_SQUARED || failedFollowRoutes >= 4) && rejoinOwner(level)) {
                failedFollowRoutes = 0;
                return true;
            }
            var path = getNavigation().createPath(owner, 2);
            if (path != null && getNavigation().moveTo(path, 1.18) && path.canReach()) failedFollowRoutes = 0;
            else failedFollowRoutes++;
            return true;
        }

        private boolean rejoinOwner(ServerLevel level) {
            BlockPos base = owner.blockPosition();
            for (int radius = 2; radius <= 6; radius++) {
                for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy : SEARCH_HEIGHTS) {
                        BlockPos feet = base.offset(dx, dy, dz);
                        if (!level.hasChunkAt(feet) || level.isOutsideBuildHeight(feet) || !level.isPositionEntityTicking(feet)
                                || !owner.mayInteract(level,feet)) continue;
                        BlockPos floor = feet.below();
                        if (!level.getBlockState(floor).isFaceSturdy(level, floor, net.minecraft.core.Direction.UP)) continue;
                        Vec3 dest = Vec3.atBottomCenterOf(feet);
                        AABB box = getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(dest);
                        if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(this, box)
                                || level.containsAnyLiquid(box) || box.intersects(owner.getBoundingBox())) continue;
                        getNavigation().stop();
                        setTarget(null);
                        setDeltaMovement(Vec3.ZERO);
                        resetFallDistance();
                        if (isAddedToLevel()) teleportTo(dest.x, dest.y, dest.z);
                        else snapTo(dest.x, dest.y, dest.z);
                        return true;
                    }
                }
            }
            return false;
        }

        private boolean targetable(net.minecraft.world.entity.LivingEntity mob, boolean follows){
            double range = detectionRange();
            double radius = range + CollectorHelpers.guardRadius(CollectorHelpers.data(owner));
            return mob!=null && mob!=owner && mob.isAlive() && !(mob instanceof Guard || mob instanceof Phantom) && !isDecoy(mob)
                    && !owner.isAlliedTo(mob) && !mob.isAlliedTo(owner) && !mob.isSpectator()
                    && (!(mob instanceof net.minecraft.world.entity.player.Player p) || !p.getAbilities().invulnerable)
                    && distanceToSqr(mob)<=range*range && mob.distanceToSqr(follows ? owner.position() : Vec3.atCenterOf(anchor))<=radius*radius;
        }
        @Override public void die(net.minecraft.world.damagesource.DamageSource source) {
            if (!level().isClientSide) { playSound(com.mdk.cosmetic.progression.ActorSounds.FADE.get(),1,.82F); finish(); return; }
            super.die(source);
        }
        void finish() {
            if (owner!=null) {
                GUARDS.remove(owner.getUUID(),this);
                CollectorHelpers.data(owner).putBoolean("Away2",false);
                if(!owner.hasDisconnected()){
                    CollectorHelpers.message(owner,"guard_return");
                    CollectorHelpers.sync(owner);
                }
                owner=null;
            }
            discard();
        }
    }

    static void ownerTick(ServerPlayer p) {
        HelperMimics.tick(p);
        HelperGuardianTraining.refresh(p, CollectorHelpers.data(p));
        var guard = GUARDS.get(p.getUUID());
        if (guard != null) {
            if (guard.isRemoved() || p.level() != guard.level() || !p.isAlive() || !CollectorHelpers.enabled(p, 2)) {
                guard.finish();
            } else if (!p.serverLevel().isPositionEntityTicking(guard.blockPosition())) {
                if (!HelperGuardianTraining.follow(CollectorHelpers.data(p))) guard.finish();
                else if (p.tickCount % 10 == 0) guard.rejoinOwner(p.serverLevel());
            }
        }
        var phantom = PHANTOMS.get(p.getUUID());
        if (phantom!=null && (phantom.isRemoved() || p.level()!=phantom.level() || !p.isAlive())) phantom.finish();
    }
    static void logout(UUID owner){
        HelperMimics.discard(owner);
        var phantom=PHANTOMS.get(owner); if(phantom!=null)phantom.finish();
        var guard=GUARDS.get(owner); if(guard!=null)guard.finish();
    }
}
