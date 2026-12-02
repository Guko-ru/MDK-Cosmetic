package com.mdk.cosmetic.combat;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.PedestalSkills;
import com.mdk.cosmetic.SwordSkillValues;
import com.mdk.cosmetic.CollectorWeaponUpgrades;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import com.mdk.cosmetic.platform.ForgePayloads;
import com.mdk.cosmetic.platform.ForgePayloads.Registration;

/** Server-owned, non-overlapping three-input chains. Both hands use vanilla attack and one recovery clock. */
public final class DualCombat {
    private DualCombat() {}

    public enum Move {
        CUT("cut"), RETURN("return_cut"), DASH("dash"), AIR("air"),
        WHEEL("wheel"), SCISSORS("scissors"), VAULT("vault"), HOOK("hook"),
        PASS("pass"), REVERSE("reverse"), HAMMER("hammer"), WINDMILL("windmill");

        public final String clip;
        Move(String clip) { this.clip = clip; }
        public boolean circular() { return this == WHEEL || this == WINDMILL; }
        public boolean finisher() { return ordinal() >= WHEEL.ordinal(); }
    }

    public record Input(boolean secondary, int target) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"dual_input"));
        static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.of(
                (b,p) -> { b.writeBoolean(p.secondary); b.writeVarInt(p.target); }, b -> new Input(b.readBoolean(),b.readVarInt()));
        public Type<Input> type() { return TYPE; }
    }

    /** Launch geometry is authoritative for damage and the ribbon drawn by spectators. */
    public record SlashFlight(Vec3 eye, float pitch, float yaw, float length) {
        static SlashFlight launch(ServerPlayer player,int rank) {
            var eye=player.getEyePosition();
            double length=SwordSkillValues.reach(rank);
            var end=eye.add(player.getLookAngle().scale(length));
            var block=player.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if(block.getType()!=HitResult.Type.MISS) length=Math.min(length,eye.distanceTo(block.getLocation()));
            return new SlashFlight(eye,player.getXRot(),player.getYRot(),(float)length);
        }
        public Vec3 forward() { return Vec3.directionFromRotation(pitch,yaw); }
    }

    public record Swing(int actor, boolean secondary, Move move, int sequence, int radiusRank, int waves, SlashFlight flight) implements CustomPacketPayload {
        public static final Type<Swing> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"dual_swing"));
        static final StreamCodec<RegistryFriendlyByteBuf,Swing> CODEC=StreamCodec.of(Swing::write,Swing::read);
        private static void write(RegistryFriendlyByteBuf buf,Swing swing) {
            buf.writeVarInt(swing.actor);buf.writeBoolean(swing.secondary);buf.writeEnum(swing.move);
            buf.writeByte(swing.sequence);buf.writeByte(swing.radiusRank);buf.writeByte(swing.waves);
            if(swing.flight!=null) {
                var flight=swing.flight;
                net.minecraft.world.phys.Vec3.STREAM_CODEC.encode(buf, flight.eye);buf.writeFloat(flight.pitch);buf.writeFloat(flight.yaw);buf.writeFloat(flight.length);
            }
        }
        private static Swing read(RegistryFriendlyByteBuf buf) {
            int actor=buf.readVarInt();boolean secondary=buf.readBoolean();Move move=buf.readEnum(Move.class);
            int sequence=buf.readUnsignedByte(),radius=buf.readUnsignedByte(),waves=buf.readUnsignedByte();
            SlashFlight flight=move.finisher()&&!move.circular()
                    ?new SlashFlight(net.minecraft.world.phys.Vec3.STREAM_CODEC.decode(buf),buf.readFloat(),buf.readFloat(),buf.readFloat()):null;
            return new Swing(actor,secondary,move,sequence,radius,waves,flight);
        }
        public Type<Swing> type() { return TYPE; }
    }

    static final class Chain {
        int count, bits, sequence;
        long last = Long.MIN_VALUE;
        int recovery;
        ItemStack main, off;
        final ArrayDeque<Input> waiting = new ArrayDeque<>(2);

        Move next(long now, boolean right, boolean aerial, boolean sprint, ItemStack first, ItemStack second) {
            if (last != Long.MIN_VALUE && now - last < recovery) return null;
            if (now-last > 26 || main != first || off != second) count = bits = 0;
            main=first; off=second;
            last=now;
            bits = bits * 2 + (right ? 1 : 0);
            count++;
            sequence = (1 << count) | bits;
            if (count == 3) {
                Move finisher = switch (bits) {
                    case 0 -> Move.WHEEL; case 1 -> Move.SCISSORS; case 2 -> Move.VAULT; case 3 -> Move.HOOK;
                    case 4 -> Move.PASS; case 5 -> Move.REVERSE; case 6 -> Move.HAMMER; default -> Move.WINDMILL;
                };
                count=bits=0;
                recovery = finisher == Move.WHEEL || finisher == Move.WINDMILL ? 20 : 13;
                return finisher;
            }
            recovery=5;
            return aerial ? Move.AIR : sprint ? Move.DASH : count == 1 ? Move.CUT : Move.RETURN;
        }
    }

    private static final Map<ServerPlayer, Chain> CHAINS = new WeakHashMap<>();

    public static boolean equipped(Player p) { return weapon(p.getMainHandItem()) && weapon(p.getOffhandItem()); }

    public static double reach(Player player) { return player.entityInteractionRange()+3; }

    public static boolean weapon(ItemStack s) {
        if (s.getItem() instanceof com.mdk.cosmetic.CollectorMultitoolItem) return false;
        return s.getItem() instanceof com.mdk.cosmetic.CollectorSwordItem || s.getItem() instanceof AxeItem || s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES);
    }

    public static void register(BusGroup bus) {
        net.minecraftforge.event.entity.living.LivingHurtEvent.BUS.addListener(DualFinishers::addFinisherDamage);
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener(DualFinishers::tickWaves);
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener((Registration e) -> {
            var r=e.registrar("1");
            r.playToServer(Input.TYPE,Input.CODEC,(p,c) -> {
                if (c.player() instanceof ServerPlayer actor) submit(actor,p);
            });
            r.versioned("3").playToClient(Swing.TYPE,Swing.CODEC,(p,c) -> com.mdk.cosmetic.client.eyes.DualCombatClient.receive(p));
        });
        net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS.addListener((PlayerTickEvent.Post e) -> {
            if (e.player() instanceof ServerPlayer p && CHAINS.containsKey(p)) {
                var s=CHAINS.get(p);
                long elapsed=p.level().getGameTime()-s.last;
                if (!p.isAlive() || elapsed>26 || p.getMainHandItem()!=s.main || p.getOffhandItem()!=s.off) {
                    CHAINS.remove(p);
                } else if (!s.waiting.isEmpty() && elapsed>=s.recovery) {
                    attack(p,s.waiting.removeFirst());
                }
            }
        });
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent.BUS.addListener((net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) ->
                clear(e.getEntity()));
        net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.BUS.addListener((net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                clear(e.getEntity()));
    }

    private static void clear(Player player) {
        CHAINS.remove(player);
        DualFinishers.clear(player);
    }

    private static void submit(ServerPlayer p, Input input) {
        var chain=CHAINS.get(p);
        if (chain!=null && chain.main==p.getMainHandItem() && chain.off==p.getOffhandItem()) {
            long elapsed=p.level().getGameTime()-chain.last;
            if (!chain.waiting.isEmpty() || elapsed<chain.recovery) {
                // At most the rest of this three-hit chain can arrive together after a network stall.
                // Do not schedule a new chain during a finisher or execute old attacks on a different target by ray alone.
                if (chain.count>0 && chain.waiting.size()<3-chain.count)
                    chain.waiting.addLast(input);
                return;
            }
        }
        attack(p,input);
    }

    public static Move attack(ServerPlayer p, Input input) {
        if (!p.isAlive() || p.isSpectator() || p.isSleeping() || p.isUsingItem() || !equipped(p)
                || p.containerMenu != p.inventoryMenu || p.getVehicle() instanceof com.mdk.cosmetic.CollectorCannonOperatorSeat
                || p.getVehicle() instanceof com.mdk.cosmetic.CollectorShipSeat) return null;
        LivingEntity target = null;
        if (input.target != -1) {
            var entity=p.level().getEntity(input.target);
            if (!(entity instanceof LivingEntity victim) || victim == p || !victim.isAlive() || victim.isSpectator()
                    || !p.level().getWorldBorder().isWithinBounds(victim.blockPosition())
                    || victim instanceof Player other && !p.canHarmPlayer(other)) return null;
            var hit=pick(p,1);
            if (hit==null || hit.getEntity()!=victim) return null;
            target=victim;
        }
        boolean aerial=!p.onGround() && !p.onClimbable() && !p.isInWater() && !p.getAbilities().flying;
        var chain=CHAINS.computeIfAbsent(p,unused -> new Chain());
        var move=chain.next(p.level().getGameTime(),input.secondary,aerial,p.isSprinting(),p.getMainHandItem(),p.getOffhandItem());
        if (move==null) return null;
        double bonus=(double) CollectorWeaponUpgrades.level(p.getMainHandItem(), CollectorWeaponUpgrades.Branch.SPEED)
                + CollectorWeaponUpgrades.level(p.getOffhandItem(), CollectorWeaponUpgrades.Branch.SPEED);
        if (bonus > 0) {
            double speed = p.getAttributeValue(Attributes.ATTACK_SPEED);
            if (speed > 0) chain.recovery = Math.max(1, (int)Math.ceil(chain.recovery * Math.max(0, speed - bonus) / speed));
        }
        var hand=input.secondary ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var weapon = p.getItemInHand(hand);
        int radiusRank = move.finisher() ? PedestalSkills.level(weapon, PedestalSkills.Skill.WAVE_RADIUS) : 0;
        int countRank = move.finisher() ? PedestalSkills.level(weapon, PedestalSkills.Skill.WAVE_COUNT) : 0;
        int waves = countRank == 0 ? 1 : SwordSkillValues.rollWaves(countRank, p.getRandom().nextInt(100));
        var flight=move.finisher()&&!move.circular()
                ? SlashFlight.launch(p,PedestalSkills.level(weapon,PedestalSkills.Skill.WAVE_REACH)) : null;
        p.swing(hand,true);
        ForgePayloads.sendToPlayersTrackingEntityAndSelf(p,new Swing(p.getId(),input.secondary,move,chain.sequence,Math.min(100,radiusRank),waves,flight));
        var victim = target;
        Runnable attack = () -> {
            if (move.finisher()) DualFinishers.strike(p,victim,move,hand,SwordSkillValues.radius(radiusRank),waves,flight);
            else if (victim != null) strike(p,victim,move);
            else p.resetAttackStrengthTicker();
        };
        if (input.secondary && (target!=null || move.finisher())) withSecondaryWeapon(p,attack);
        else attack.run();
        return move;
    }

    static void strike(ServerPlayer p, LivingEntity target, Move move) {
        float before=target.getHealth()+target.getAbsorptionAmount();
        p.attack(target);
        if (target.getHealth()+target.getAbsorptionAmount() >= before) return;
        var toward=target.position().subtract(p.position()).multiply(1,0,1).normalize();
        switch (move) {
            case HOOK -> target.knockback(.4,toward.x,toward.z, p.damageSources().playerAttack(p), 0.0F);
            case REVERSE -> target.knockback(.65,toward.z,-toward.x, p.damageSources().playerAttack(p), 0.0F);
            case SCISSORS, HAMMER -> target.knockback(move==Move.HAMMER?.85:.5,-toward.x,-toward.z, p.damageSources().playerAttack(p), 0.0F);
            case VAULT -> {
                if (p.onGround()) {
                    p.push(toward.x*.11,.27,toward.z*.11);
                    p.hurtMarked=true;
                }
            }
            case PASS, DASH -> {
                p.push(toward.x*.18,0,toward.z*.18);
                p.hurtMarked=true;
            }
            default -> { }
        }
    }

    public static EntityHitResult pick(Player p, float partialTick) {
        var eye=p.getEyePosition(partialTick);
        var ray=p.getViewVector(partialTick).scale(reach(p));
        var end=eye.add(ray);
        var wall=p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if (wall.getType()!=HitResult.Type.MISS) end=wall.getLocation();
        double limit=eye.distanceToSqr(end);
        if (limit<1.0e-8) return null;
        return ProjectileUtil.getEntityHitResult(p,eye,end,p.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1),
                e -> e.isPickable() && !e.isSpectator(),limit);
    }

    private record Key(Holder<Attribute> attribute, Identifier id) {}

    // Vanilla and other mods read the active stack in attack callbacks. Expose the secondary stack for
    // exactly that call, preserving damage, enchantments, critical hits, cancelled hits and stack breakage.
    static void withSecondaryWeapon(ServerPlayer p, Runnable attack) {
        var inventory=p.getInventory();
        int slot=inventory.getSelectedSlot();
        var main=inventory.getItem(slot);
        var off=inventory.getEquipment().get(net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        var previous=new HashMap<Key,AttributeModifier>();
        inventory.setItem(slot,off);
        inventory.getEquipment().set(net.minecraft.world.entity.EquipmentSlot.OFFHAND,main);
        try {
            modifiers(p,main,EquipmentSlot.MAINHAND,previous,false);
            modifiers(p,off,EquipmentSlot.OFFHAND,previous,false);
            modifiers(p,off,EquipmentSlot.MAINHAND,previous,true);
            modifiers(p,main,EquipmentSlot.OFFHAND,previous,true);
            attack.run();
        } finally {
            var used=inventory.getItem(slot);
            inventory.setItem(slot,inventory.getEquipment().get(net.minecraft.world.entity.EquipmentSlot.OFFHAND));
            inventory.getEquipment().set(net.minecraft.world.entity.EquipmentSlot.OFFHAND,used);
            previous.forEach((key,value) -> {
                var instance=p.getAttribute(key.attribute);
                instance.removeModifier(key.id);
                if (value!=null) instance.addTransientModifier(value);
            });
        }
    }

    private static void modifiers(ServerPlayer p, ItemStack s, EquipmentSlot slot, Map<Key,AttributeModifier> previous, boolean apply) {
        s.forEachModifier(slot,(attribute,modifier) -> {
            var instance=p.getAttribute(attribute);
            if (instance==null) return;
            var key=new Key(attribute,modifier.id());
            if (!previous.containsKey(key)) previous.put(key,instance.getModifier(modifier.id()));
            instance.removeModifier(modifier.id());
            if (apply) instance.addTransientModifier(modifier);
        });
    }
}
