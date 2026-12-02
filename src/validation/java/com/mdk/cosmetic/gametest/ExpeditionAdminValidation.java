package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid = "mdkcosmetic_validation")
public final class ExpeditionAdminValidation {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-expedition-admin-check");
    private static final List<String> ACTORS = List.of(
            "ash_sentry","ash_patrol","ash_colossus","archon_citizen","rift_archon","void_trader");
    private static final AABB TRIAL = new AABB(120,112,120,163,128,163);

    @SubscribeEvent
    public static void run(ServerStartedEvent event) {
        if (!Boolean.getBoolean("mdkcosmetic.expeditionAdminValidation")) return;
        var server = event.getServer();
        var failed = new ArrayList<String>();
        try {
            step(failed,"catalog",() -> catalogue(server));
            step(failed,"spawn-and-whitelist",() -> spawnAndWhitelist(server));
            step(failed,"spawn-collision-and-blocked-floor",() -> collision(server));
            step(failed,"native-citizen-initialization",() -> citizenEquipment(server));
            step(failed,"hazardous-floor",() -> lava(server));
            step(failed,"nether-locate",() -> locate(server,"nether_labyrinth","minecraft:the_nether",new Vec3(4400,91,3500)));
            step(failed,"end-locate",() -> locate(server,"archon_city","minecraft:the_end",new Vec3(2100,65,400)));
            step(failed,"void-locate",() -> locate(server,"void_island","mdkcosmetic:void",new Vec3(0,90,0)));
            if (failed.isEmpty()) LOG.info("MDK_EXPEDITION_ADMIN_OK");
            else LOG.error("MDK_EXPEDITION_ADMIN_FAILED {}",failed);
        } finally {
            server.halt(false);
        }
    }

    private static void catalogue(MinecraftServer server) {
        var entries = CollectorAdminCatalog.entries(server);
        var actors = entries.stream().filter(e -> e.group() == CollectorAdminCatalog.Group.ENTITY).toList();
        check(actors.size() == 6 && actors.stream().map(CollectorAdminCatalog.Entry::id).collect(Collectors.toSet())
                .equals(ACTORS.stream().map(name -> id(name).toString()).collect(Collectors.toSet())),"Exactly the six announced IDs");
        for (var entry : actors) {
            var actor = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(entry.id()));
            var icon = BuiltInRegistries.ITEM.get(ResourceLocation.parse(entry.icon()));
            check(icon instanceof SpawnEggItem egg && egg.getType(new ItemStack(egg)) == actor,
                    entry.id()+" resolves its actual matching spawn egg");
            check(entry.minimum() == 1 && entry.initial() == 1 && entry.maximum() == 1,entry.id()+" offers a single spawn");
        }
        Set<String> structures = entries.stream().filter(e -> e.group() == CollectorAdminCatalog.Group.WORLD)
                .map(CollectorAdminCatalog.Entry::id).collect(Collectors.toSet());
        check(structures.containsAll(List.of("mdkcosmetic:nether_labyrinth","mdkcosmetic:archon_city","mdkcosmetic:void_island")),
                "All three structure IDs are listed");
    }

    private static void spawnAndWhitelist(MinecraftServer server) {
        var level = server.overworld();
        var recipient = prepare(level);
        for (var name : ACTORS) {
            var key = id(name);
            check(ExpeditionAdmin.spawn(recipient,key),"Direct spawn accepted for "+key);
            validateAndClear(level,recipient,name,5);
            check(apply(recipient,key.toString(),1),"Admin catalog accepted "+key);
            validateAndClear(level,recipient,name,5);
            check(!apply(recipient,key.toString(),2),"Admin catalog rejects counts above one");
        }
        var pig = ResourceLocation.withDefaultNamespace("pig");
        check(!ExpeditionAdmin.spawn(recipient,pig) && !apply(recipient,pig.toString(),1),"Vanilla pig is outside the whitelist");
        var existingUnlisted = id("shard_sentinel");
        check(!ExpeditionAdmin.spawn(recipient,existingUnlisted) && !apply(recipient,existingUnlisted.toString(),1),
                "An existing mod entity absent from this catalogue is rejected");
        check(level.getEntitiesOfClass(LivingEntity.class,TRIAL).isEmpty(),"Disallowed IDs and counts create no actor");

        var command = "mdkadmin give \"@s\" entity \"mdkcosmetic:ash_sentry\"";
        check(!runCommand(server,recipient.createCommandSourceStack(),command),"A non-operator cannot invoke the normal command");
        server.getPlayerList().op(recipient.getGameProfile());
        try {
            check(runCommand(server,recipient.createCommandSourceStack().withPermission(4),command),"An operator can explicitly summon the listed sentry");
            validateAndClear(level,recipient,"ash_sentry",5);
            check(!runCommand(server,recipient.createCommandSourceStack().withPermission(4),
                    "mdkadmin give \"@s\" entity \"minecraft:pig\""),"Even the operator command rejects an uncontrolled ID");
            check(level.getEntitiesOfClass(LivingEntity.class,TRIAL).isEmpty(),"The rejected command creates no actor");
        } finally {
            server.getPlayerList().deop(recipient.getGameProfile());
        }
    }

    private static void collision(MinecraftServer server) {
        var level = server.overworld();
        var recipient = prepare(level);
        var first = recipient.blockPosition().relative(Direction.SOUTH,5);
        var occupant = EntityType.COW.create(level);
        check(occupant != null,"Cow fixture creates");
        occupant.moveTo(first.getX()+.5,first.getY(),first.getZ()+.5,0,0);
        check(level.addFreshEntity(occupant),"Cow fixture exists before summon");
        try {
            check(ExpeditionAdmin.spawn(recipient,id("ash_colossus")),"Spawn tries a second safe spot");
        } finally {
            occupant.discard();
        }
        validateAndClear(level,recipient,"ash_colossus",8);

        for (int offset : new int[]{5,8,11}) {
            var feet = recipient.blockPosition().relative(Direction.SOUTH,offset);
            for (int y = -1; y <= 6; y++) level.setBlock(feet.above(y),Blocks.STONE.defaultBlockState(),2);
        }
        check(!apply(recipient,"mdkcosmetic:ash_colossus",1),"A fully blocked corridor rejects the boss");
        check(level.getEntitiesOfClass(LivingEntity.class,TRIAL).isEmpty(),"A refused spawn leaves no entity");
    }

    private static void citizenEquipment(MinecraftServer server) {
        var level = server.overworld();
        var recipient = prepare(level);
        check(apply(recipient,"mdkcosmetic:archon_citizen",1),"Admin spawns the T3 citizen");
        var actors = level.getEntitiesOfClass(LivingEntity.class,TRIAL);
        try {
            check(actors.size() == 1,"The armoured citizen is the only entity in the trial: "+actors);
            check(CollectorArmorTiers.fullSet(actors.getFirst(),3),"Admin town citizen must wear the complete T3 kit");
        } finally {
            actors.forEach(LivingEntity::discard);
        }
    }

    private static void lava(MinecraftServer server) {
        var level = server.overworld();
        var recipient = prepare(level);
        for (int offset : new int[]{5,8,11}) {
            var feet = recipient.blockPosition().relative(Direction.SOUTH,offset);
            level.setBlock(feet,Blocks.LAVA.defaultBlockState(),2);
            level.setBlock(feet.above(),Blocks.LAVA.defaultBlockState(),2);
        }
        boolean accepted = apply(recipient,"mdkcosmetic:archon_citizen",1);
        level.getEntitiesOfClass(LivingEntity.class,TRIAL).forEach(LivingEntity::discard);
        check(!accepted,"Summon refuses a candidate submerged in lava");
    }

    private static ServerPlayer prepare(ServerLevel level) {
        var place = new BlockPos(140,120,140);
        for (int dx=-3; dx<=3; dx++) for (int dz=0; dz<=13; dz++) {
            var feet = place.offset(dx,0,dz);
            level.setBlock(feet.below(),Blocks.STONE.defaultBlockState(),2);
            for (int y=0; y<=6; y++) level.setBlock(feet.above(y),Blocks.AIR.defaultBlockState(),2);
        }
        var player = CombatPlayerFactory.create(level);
        player.moveTo(place.getX()+.5,place.getY(),place.getZ()+.5,0,0);
        return player;
    }

    private static void validateAndClear(ServerLevel level, ServerPlayer recipient, String name, int expectedDistance) {
        var actors = level.getEntitiesOfClass(LivingEntity.class,TRIAL);
        try {
            check(actors.size() == 1,"Exactly one summon for "+name+" in the trial: "+actors);
            var actor = actors.getFirst();
            check(EntityType.getKey(actor.getType()).equals(id(name)),"The intended "+name+" exists");
            check(actor.blockPosition().equals(recipient.blockPosition().relative(Direction.SOUTH,expectedDistance)),
                    "The spawn stays at a safe supported distance for "+name);
            check(level.noCollision(actor) && level.getBlockState(actor.blockPosition().below()).blocksMotion(),
                    "The "+name+" fits its supported landing pad");
        } finally {
            actors.forEach(LivingEntity::discard);
        }
    }

    private static void locate(MinecraftServer server, String name, String dimension, Vec3 position) {
        String command = ExpeditionAdmin.locateCommand(id(name).toString());
        check(command.equals("/execute in "+dimension+" run locate structure "+id(name)),"Generated command has the correct dimension");
        check(runCommand(server,server.createCommandSourceStack().withPosition(position),command),
                "Vanilla command finds "+id(name)+" in "+dimension);
    }

    private static boolean runCommand(MinecraftServer server,CommandSourceStack source,String command) {
        var success = new AtomicBoolean();
        server.getCommands().performPrefixedCommand(source.withCallback((ok,value) -> success.set(ok && value > 0)),command);
        return success.get();
    }

    private static boolean apply(ServerPlayer player, String id, int amount) {
        try {
            var method = CollectorAdminCatalog.class.getDeclaredMethod("apply",ServerPlayer.class,
                    CollectorAdminCatalog.Group.class,String.class,int.class);
            method.setAccessible(true);
            return (Boolean) method.invoke(null,player,CollectorAdminCatalog.Group.ENTITY,id,amount);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath("mdkcosmetic",name); }

    private static void step(List<String> failed,String label,Runnable test) {
        try {
            test.run();
            LOG.info("MDK_EXPEDITION_ADMIN_PASS {}",label);
        } catch (Throwable error) {
            failed.add(label);
            LOG.error("MDK_EXPEDITION_ADMIN_CASE_FAILED {}",label,error);
        }
    }

    private static void check(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
}
