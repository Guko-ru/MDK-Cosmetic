package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorTransferLink;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CollectorMemoryAccessTests {
    @GameTest(template="automation_empty")
    public static void accountsKeepSeparatePermissionsAcrossCoreRelocation(GameTestHelper helper) throws ReflectiveOperationException {
        var level=helper.getLevel();
        var registry=level.registryAccess();
        var owner=CombatPlayerFactory.create(level,UUID.randomUUID(),"Builder");
        var guest=CombatPlayerFactory.create(level,UUID.randomUUID(),"Navigator");
        var outsider=CombatPlayerFactory.create(level,UUID.randomUUID(),"Stranger");
        var edit=CollectorMemoryAccess.class.getDeclaredMethod("edit",ServerPlayer.class,String.class,int.class);
        edit.setAccessible(true);
        var base=helper.absolutePos(new BlockPos(5,3,5));
        level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
        owner.setPos(Vec3.atCenterOf(base.north(3)));
        var held=new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get());
        var hit=new BlockHitResult(Vec3.atCenterOf(base).add(0,.5,0),Direction.UP,base,false);
        var ctx=new BlockPlaceContext(owner,InteractionHand.MAIN_HAND,held,hit);
        helper.assertTrue(((BlockItem)held.getItem()).place(ctx).consumesAction(),"Actual core placement");
        var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(base.above());
        var access=core.access();
        int storage=CollectorMemoryAccess.STORAGE, engine=CollectorMemoryAccess.ENGINE, portal=CollectorMemoryAccess.PORTAL;
        helper.assertTrue(access.isOwner(owner) && access.permits(owner,engine) && !access.permits(guest,storage),"Private on placement");
        helper.assertTrue(!((boolean)edit.invoke(access,guest,"Navigator",7)) && !((boolean)edit.invoke(access,owner,"Builder",0)),
                "Guests cannot grant access, and owner cannot revoke ownership");
        helper.assertTrue((boolean)edit.invoke(access,owner,"nAvIgAtOr",storage|engine),"Offline invitation saved");
        helper.assertTrue(access.permits(guest,storage) && access.permits(guest,engine) && !access.permits(guest,portal)
                && !access.permits(outsider,storage),"Guest can operate engine independently of portal access");
        var renamed=CombatPlayerFactory.create(level,guest.getUUID(),"NewNavigator");
        helper.assertTrue(access.permits(renamed,storage),"Verified player retains access after rename");
        var impersonator=CombatPlayerFactory.create(level,UUID.randomUUID(),"Navigator");
        helper.assertTrue(!access.permits(impersonator,storage),"Old nickname does not grant access to another UUID");
        helper.assertTrue((boolean)edit.invoke(access,owner,"NewNavigator",storage|portal)
                && !access.permits(renamed,engine) && access.permits(renamed,portal),"Changed scope takes effect immediately");
        var bus=new CollectorTransferLink();
        bus.bind(core,owner.getUUID());
        var packed=bus.save();
        var installed=new CollectorTransferLink();
        installed.load(packed);
        installed.placedBy(outsider);
        helper.assertTrue(installed.core(level.getServer())==null,"A carried bus cannot confer its former binder's rights");
        installed.load(packed);
        installed.placedBy(renamed);
        helper.assertTrue(installed.core(level.getServer())==core,"Authorized crew member may place the same saved bus");
        core.deposit(new ItemStack(Items.DIAMOND,13));
        var saved=core.exportMemory(registry);
        var visual=core.getUpdateTag(registry);
        helper.assertTrue(!visual.contains("Access") && !visual.contains("Entries"),"Visual synchronization excludes account list and inventory");
        var copy=new CollectorMemoryCoreBlockEntity(base.above(),core.getBlockState());
        copy.setLevel(level);
        copy.importMemory(saved,registry);
        copy.access().placedBy(outsider);
        helper.assertTrue(copy.access().isOwner(owner) && !copy.access().isOwner(outsider)
                && copy.access().permits(renamed,portal) && !copy.access().permits(renamed,engine)
                && copy.countAt(0)==13,"Owner, inventory and guest scopes survive portable export/import");
        helper.assertTrue((boolean)edit.invoke(copy.access(),owner,"NewNavigator",0)
                && !copy.access().permits(renamed,storage) && !copy.access().permits(renamed,portal),"Revocation takes effect");
        helper.assertTrue((boolean)edit.invoke(access,owner,"NewNavigator",0) && installed.core(level.getServer())==null,
                "Live transfer permission follows revocation");
        saved.remove("Access");
        copy.importMemory(saved,registry);
        helper.assertTrue(copy.access().isOwner(owner) && !copy.access().permits(guest,storage) && copy.countAt(0)==13,
                "Legacy resonance owner is migrated without opening the inventory");
        saved.remove("VisualResonance");
        copy.importMemory(saved,registry);
        helper.assertTrue(!copy.access().permits(owner,storage) && !copy.access().permits(outsider,storage),"Unbound legacy core remains private");
        copy.access().placedBy(guest);
        helper.assertTrue(copy.access().isOwner(guest) && copy.countAt(0)==13,"Reinstalling an unbound legacy core safely claims it");
        helper.succeed();
    }
}
