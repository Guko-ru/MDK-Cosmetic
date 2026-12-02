package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.CollectorLinkBlockEntity;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.EssenceWorktableBlock;
import com.mdk.cosmetic.EssenceWorktableBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.EssenceWorktableScreen;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ExchangeClientTest implements LegacyClientContext.Fixture {
    private static final BlockPos POS = new BlockPos(0, 104, 0);

    @Override
    public void runTest(LegacyClientContext context) {
        if (ExpeditionAdminLanTest.runIfRequested(context) || EncounterBossLanTest.runIfRequested(context)
                || RegistryLanClientTest.runIfRequested(context) || AdminLanClientTest.runIfRequested(context)
                || ShipLanClientTest.runIfRequested(context)) return;
        boolean mixingOnly = "true".equalsIgnoreCase(System.getenv("MDK_MIXING_CLIENT"));
        try (var world = mixingOnly ? context.worldBuilder().create() : context.worldBuilder().createNormal(835179L)) {
            context.runOnClient(client -> {
                client.options.languageCode = "ru_ru";
                client.getLanguageManager().setSelected("ru_ru");
                client.reloadResourcePacks();
            });
            context.waitFor(client -> client.getOverlay() == null);
            if (mixingOnly) {
                MixingAutocraftClientTest.run(context, world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.sacrificeOnly")) {
                SacrificialFrameClientChecks.run(context, world);
                return;
            }
            if(Boolean.getBoolean("mdkcosmetic.glueOnly")){
                MysteryAttachmentClientChecks.run(context,world);
                return;
            }
            if(Boolean.getBoolean("mdkcosmetic.accessOnly")){
                openOwnedMemory(context,world);
                verifyAccessControls(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.mechanismsOnly")) {
                verifyMechanismRecipes(context,world);
                return;
            }
            if(Boolean.getBoolean("mdkcosmetic.aimOnly")){
                CollectorCannonAimClientChecks.run(context,world);
                return;
            }
            if(Boolean.getBoolean("mdkcosmetic.viewOnly")){
                CollectorShipViewClientChecks.run(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.mountedCameraOnly")) {
                CollectorShipClientChecks.run(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.largeShipOnly")) {
                LargeShipClientChecks.run(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.shipCatchUpOnly")) {
                CollectorShipClientChecks.run(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.shipOnly")) {
                MonitorClientChecks.run(context,world);
                CollectorShipClientChecks.run(context,world);
                return;
            }
            if (Boolean.getBoolean("mdkcosmetic.autocraftOnly")) {
                verifyAutocraft(context,world);
                verifyAutosmelt(context,world);
                SmelterClientChecks.run(context,world);
                SpirePreview.capture(context,world);
                verifyEffects(context,world);
                AdminClientChecks.run(context,world);
                MonitorClientChecks.run(context,world);
                CollectorShipClientChecks.run(context,world);
                world.getServer().runOnServer(server -> VoidDimensionGameTests.verify(server.overworld()));
                return;
            }
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                var holder = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(CollectorEssenceDrops.COLLECTOR);
                check(holder.is(EnchantmentTags.IN_ENCHANTING_TABLE), "Collector enchantment belongs to the table pool");
                var random = net.minecraft.util.RandomSource.create(5);
                boolean rolled = false;
                for (int i = 0; i < 500 && !rolled; i++) {
                    rolled = net.minecraft.world.item.enchantment.EnchantmentHelper.selectEnchantment(
                            random, new ItemStack(Items.BOOK), 30,
                            level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                                    .getTag(EnchantmentTags.IN_ENCHANTING_TABLE).orElseThrow().stream())
                            .stream().anyMatch(choice -> choice.enchantment.equals(holder));
                }
                check(rolled, "The enchantment table can roll Collector on a real book");
                check(CollectorMeteorRecipes.recipes().stream().map(CollectorMeteorRecipes.Recipe::id).distinct().count()
                        == CollectorMeteorRecipes.recipes().size(), "Every meteor recipe has a unique registry ID");
                check(CollectorMeteorRecipes.recipes().stream().anyMatch(r -> r.id().equals("mystery_coin_mint")),
                        "The meteor catalogue includes the new minting recipe");
                for (var recipe : CollectorMeteorRecipes.recipes()) {
                    var inputs = new ArrayList<>(recipe.cells().stream().map(cell -> cell.examples().getFirst().copy()).toList());
                    if (inputs.get(13).has(net.minecraft.core.component.DataComponents.MAX_DAMAGE)) inputs.get(13).setDamageValue(10);
                    var match = CollectorMeteorRecipes.match(inputs);
                    check(match != null && match.output().is(recipe.output().getItem()), "Recipe " + recipe.id());
                    if (recipe.swapCenters()) {
                        java.util.Collections.swap(inputs, 4, 22);
                        check(CollectorMeteorRecipes.match(inputs) != null, "Interchangeable centers for " + recipe.id());
                    }
                    inputs.set(0, new ItemStack(Items.DIRT));
                    check(CollectorMeteorRecipes.match(inputs) == null, "Wrong cell for " + recipe.id());
                }
                var helmet = CollectorMeteorRecipes.recipes().stream().filter(recipe -> recipe.id().equals("t2_head")).findFirst().orElseThrow();
                var inputs = new ArrayList<>(helmet.cells().stream().map(cell -> cell.examples().getFirst().copy()).toList());
                inputs.set(9, PotionContents.createItemStack(Items.POTION, Potions.WATER));
                check(CollectorMeteorRecipes.match(inputs) == null, "Water must not replace Night Vision");

                for (int x = -4; x <= 4; x++) for (int z = -5; z <= 3; z++) {
                    var floor = POS.offset(x, -1, z);
                    level.getChunkAt(floor);
                    level.setBlock(floor, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                }
                player.connection.teleport(.5, POS.getY(), -2.3, 0, 2);
                level.setBlock(POS.above(), Blocks.STONE.defaultBlockState(), 3);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.ESSENCE_WORKTABLE_ITEM.get()));
                place(player);
                check(level.isEmptyBlock(POS), "The lower half must not place below a blocked top");
                level.removeBlock(POS.above(), false);
                place(player);
                check(level.getBlockState(POS).getValue(EssenceWorktableBlock.PART) == EssenceWorktableBlock.Part.LOWER
                        && level.getBlockState(POS.above()).getValue(EssenceWorktableBlock.PART) == EssenceWorktableBlock.Part.UPPER,
                        "Placed two correctly linked halves");
                check(level.getBlockEntity(POS.above()) == null, "Upper part has no separate inventory");
                var table = (EssenceWorktableBlockEntity) level.getBlockEntity(POS);
                table.setItem(0, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 13));
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                    player.setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(2, slot)));
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_SWORD.get()));
            });
            context.waitTicks(40);
            context.runOnClient(client -> {
                client.options.hideGui = true;
                client.getToasts().clear();
            });
            context.takeScreenshot("exchange-terminal");
            context.runOnClient(client -> client.options.hideGui = false);
            world.getServer().runOnServer(server -> use(server.getPlayerList().getPlayers().getFirst(), POS.above()));
            context.waitForScreen(EssenceWorktableScreen.class);
            context.runOnClient(client -> {
                var screen = (EssenceWorktableScreen) client.screen;
                check(screen.getTitle().getString().equals("Обменник"), "Localized exchange title");
                check(screen.getMenu().getSlot(0).getItem().getCount() == 13, "Upper interaction opens lower inventory");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.closeContainer();
                use(player, POS);
            });
            context.waitForScreen(EssenceWorktableScreen.class);
            context.runOnClient(client -> check(client.player.containerMenu.getSlot(0).getItem().getCount() == 13,
                    "Lower interaction opens the same inventory"));
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.closeContainer();
                var level = player.serverLevel();
                check(level.destroyBlock(POS.above(), true), "Upper part breaks");
                check(level.isEmptyBlock(POS) && level.isEmptyBlock(POS.above()), "Breaking upper removes both halves");
                var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(POS).inflate(3));
                check(drops.stream().filter(drop -> drop.getItem().is(MDKCosmetic.ESSENCE_WORKTABLE_ITEM.get()))
                        .mapToInt(drop -> drop.getItem().getCount()).sum() == 1, "Only one exchange item drops");
                check(drops.stream().filter(drop -> drop.getItem().is(MDKCosmetic.POWER_ESSENCE.get()))
                        .mapToInt(drop -> drop.getItem().getCount()).sum() == 13, "Stored shards drop once");
                level.setBlock(POS, MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState(), 3);
                ((EssenceWorktableBlockEntity) level.getBlockEntity(POS)).setItem(0, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 7));
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 600));
            });
            context.waitTicks(15);
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                check(level.getBlockState(POS.above()).getValue(EssenceWorktableBlock.PART) == EssenceWorktableBlock.Part.UPPER
                        && ((EssenceWorktableBlockEntity) level.getBlockEntity(POS)).getItem(0).getCount() == 7,
                        "Legacy exchange grows a top and keeps its inventory");
            });
            context.runOnClient(client -> {
                client.options.guiScale().set(2);
                client.resizeDisplay();
                client.getToasts().clear();
                client.setScreen(new InventoryScreen(client.player));
            });
            context.waitTicks(8);
            context.getInput().setCursorPos(260, 400);
            context.takeScreenshot("collector-t2-inventory");
            context.runOnClient(client -> {
                var runtime = ExchangeJeiProbe.runtime;
                check(runtime != null, "JEI runtime available");
                var manager = runtime.getRecipeManager();
                var type = com.mdk.cosmetic.jei.MDKJeiPlugin.METEOR;
                var recipes = manager.createRecipeLookup(type).get().toList();
                check(recipes.size() == CollectorMeteorRecipes.recipes().size(), "JEI registered the complete meteorite catalogue");
                var recipe = recipes.stream().filter(r -> r.id().equals("t2_head")).findFirst().orElseThrow();
                runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(type), List.of(recipe), List.of());
            });
            context.waitTicks(10);
            context.takeScreenshot("meteor-jei");
            context.runOnClient(client -> client.setScreen(null));
            var center = POS.offset(6, 3, 0);
            var meteor = CollectorMeteorRecipes.recipes().stream().filter(r -> r.id().equals("t2_head")).findFirst().orElseThrow();
            world.getServer().runOnServer(server -> CinderGameTests.shell(server.overworld(), center));
            context.waitTicks(35);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var core = (com.mdk.cosmetic.CollectorMemoryCoreBlockEntity) server.overworld().getBlockEntity(center.below(2));
                CinderGameTests.insert(core, player, meteor.cells().stream().map(cell -> cell.examples().getLast()).toList());
                check(core.assembly().working(), "Filled meteorite panels begin crafting");
            });
            context.waitTicks(140);
            world.getServer().runOnServer(server -> {
                var core = (com.mdk.cosmetic.CollectorMemoryCoreBlockEntity) server.overworld().getBlockEntity(center.below(2));
                check(core.assembly().isEmpty() && CinderGameTests.count(core, MDKCosmetic.COLLECTOR_HELMET.get()) == 1,
                        "T2 meteorite assembly consumes all ingredients and deposits one helmet in memory");
                var player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.connection.teleport(.5, POS.getY(), -2.3, 0, 2);
                var sword = com.mdk.cosmetic.CollectorSwordProgress.create();
                player.setItemInHand(InteractionHand.MAIN_HAND, sword);
                var mob = net.minecraft.world.entity.EntityType.COW.create(server.overworld());
                mob.moveTo(.5, POS.getY(), -3.5);
                server.overworld().addFreshEntity(mob);
                for (int tier = 1; tier < 4; tier++) {
                    final int required = com.mdk.cosmetic.CollectorSwordProgress.goal(tier);
                    net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                            sword, tag -> tag.putInt("CollectorSwordKills", required - 1));
                    com.mdk.cosmetic.CollectorSwordProgress.onDeath(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(
                            mob, player.damageSources().playerAttack(player)));
                    check(com.mdk.cosmetic.CollectorSwordProgress.tier(sword) == tier + 1
                            && com.mdk.cosmetic.CollectorSwordProgress.kills(sword) == 0, "Sword upgrades at threshold " + required);
                }
                player.getInventory().setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 30));
                player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, owner) -> new com.mdk.cosmetic.CollectorEquipmentMenu(id, inv),
                        net.minecraft.network.chat.Component.literal("Style")));
            });
            context.waitForScreen(com.mdk.cosmetic.client.CollectorEquipmentScreen.class);
            world.getServer().runOnServer(server -> {
                var p=server.getPlayerList().getPlayers().getFirst();
                p.getInventory().setItem(2,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()));
                p.getInventory().setItem(3,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            });
            context.runOnClient(client->clickEquipment(client,149,142));
            context.waitTicks(5);
            context.runOnClient(client->clickEquipment(client,132,277));
            context.waitTicks(5);
            context.runOnClient(client->clickEquipment(client,132,277));
            context.waitTicks(5);
            context.runOnClient(client->{
                selectHelperNode(client,0);
                clickEquipment(client,400,223);
            });
            context.waitTicks(8);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var tag=com.mdk.cosmetic.CollectorHelpers.data(p);
                check(tag.getBoolean("Core")&&tag.getInt("builder")==1,"Helper core payments and builder purchase");
            });
            context.runOnClient(client->client.getToasts().clear());
            context.getInput().setCursorPos(0,0);
            for(int branch=0;branch<4;branch++){
                int selectedBranch=branch;
                context.runOnClient(client->{
                    clickEquipment(client,75+114*selectedBranch,54);
                    selectHelperNode(client,new int[]{0,38,49,29}[selectedBranch]);
                });
                context.waitTicks(2);
                context.takeScreenshot("helper-map-"+branch);
            }
            context.runOnClient(client -> client.getToasts().clear());
            context.getInput().setCursorPos(0,0);
            context.waitTicks(3);
            context.takeScreenshot("collector-helpers");
            var files=context.computeOnClient(client-> {
                var temp=client.gameDirectory.toPath().resolve("helper-test-schematics");
                try {
                    java.nio.file.Files.createDirectories(temp);
                    var sponge=new net.minecraft.nbt.CompoundTag();
                    sponge.putInt("Version",3);
                    for(var side:List.of("Width","Height","Length"))sponge.putShort(side,(short)1);
                    var blocks=new net.minecraft.nbt.CompoundTag();
                    var palette=new net.minecraft.nbt.CompoundTag();
                    palette.putInt("minecraft:smooth_quartz",0);
                    blocks.put("Palette",palette);
                    blocks.putByteArray("Data",new byte[]{0});
                    sponge.put("Blocks",blocks);
                    var wrapped=new net.minecraft.nbt.CompoundTag();
                    wrapped.put("Schematic",sponge);
                    var schem=temp.resolve("quartz.schem");
                    net.minecraft.nbt.NbtIo.writeCompressed(wrapped,schem);
                    var litematic=new net.minecraft.nbt.CompoundTag();
                    litematic.putInt("Version",6);
                    var regions=new net.minecraft.nbt.CompoundTag();
                    var region=new net.minecraft.nbt.CompoundTag();
                    var size=new net.minecraft.nbt.CompoundTag();
                    for(var axis:List.of("x","y","z"))size.putInt(axis,1);
                    region.put("Size",size);
                    region.put("Position",new net.minecraft.nbt.CompoundTag());
                    var entry=new net.minecraft.nbt.CompoundTag();
                    entry.putString("Name","minecraft:smooth_quartz");
                    var entries=new net.minecraft.nbt.ListTag();
                    entries.add(entry);
                    region.put("BlockStatePalette",entries);
                    region.putLongArray("BlockStates",new long[]{0});
                    regions.put("Quartz",region);
                    litematic.put("Regions",regions);
                    var lite=temp.resolve("quartz.litematic");
                    net.minecraft.nbt.NbtIo.writeCompressed(litematic,lite);
                    return List.of(schem,lite);
                } catch(java.io.IOException error) { throw new AssertionError(error); }
            });
            var importer=Class.forName("com.mdk.cosmetic.client.HelperSchematics").getDeclaredMethod("load",java.nio.file.Path.class);
            importer.setAccessible(true);
            var block = new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO, "minecraft:smooth_quartz");
            for(var file:files)check(importer.invoke(null,file).equals(List.of(block)),"Import exact block in "+file);
            var fixtureDir=java.nio.file.Path.of("helper-test-schematics");
            var planImport=importer.getDeclaringClass().getDeclaredMethod("plan",List.class,net.minecraft.core.HolderLookup.class);
            planImport.setAccessible(true);
            var registry=context.computeOnClient(client->client.level.registryAccess().lookupOrThrow(Registries.BLOCK));
            for(String name:List.of("31831.schem","32249.schem")){
                var file=fixtureDir.resolve(name);
                if(java.nio.file.Files.isRegularFile(file)) {
                    var plan=planImport.invoke(null,importer.invoke(null,file),registry);
                    var size=plan.getClass().getDeclaredMethod("cells");
                    size.setAccessible(true);
                    int expected=name.equals("31831.schem")?332:143;
                    check(((List<?>)size.invoke(plan)).size()==expected,"Real schematic retains every non-air cell: "+name);
                    org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SCHEM_REAL_OK {} cells={}",name,expected);
                }
            }
            var buildAt = new BlockPos(-3, POS.getY()+2, -4);
            world.getServer().runOnServer(server -> {
                server.getPlayerList().getPlayers().getFirst().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                server.overworld().setBlockAndUpdate(buildAt, Blocks.AIR.defaultBlockState());
            });
            context.runOnClient(client -> com.mdk.cosmetic.CollectorBuildJobs.sendSchematic(buildAt, 0, false,
                    List.of(block)));
            context.waitTicks(45);
            world.getServer().runOnServer(server -> {
                check(server.overworld().isEmptyBlock(buildAt), "Builder pauses when there are no materials");
                server.getPlayerList().getPlayers().getFirst().getInventory().setItem(5,new ItemStack(Blocks.SMOOTH_QUARTZ));
            });
            context.runOnClient(client -> com.mdk.cosmetic.CollectorBuildJobs.control(2));
            context.waitTicks(45);
            world.getServer().runOnServer(server -> {
                var inventory=server.getPlayerList().getPlayers().getFirst().getInventory();
                check(server.overworld().getBlockState(buildAt).is(Blocks.SMOOTH_QUARTZ) && inventory.countItem(Blocks.SMOOTH_QUARTZ.asItem())==0,
                        "Builder places only after resuming with a matching material");
            });
            var floor = new BlockPos(-3, POS.getY()+4, -4);
            var door=List.of(new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO,"minecraft:spruce_door[half=lower]"),
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO.above(),"minecraft:spruce_door[half=upper]"),
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO.east(),"minecraft:chest[facing=west]"),
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO.east(2),"minecraft:spruce_slab[type=double]"));
            world.getServer().runOnServer(server -> {
                var p=server.getPlayerList().getPlayers().getFirst();
                com.mdk.cosmetic.CollectorHelpers.data(p).putLong("Skills0",(1L<<50)-1);
                com.mdk.cosmetic.CollectorHelpers.data(p).putInt("builder",50);
                p.getInventory().setItem(5,new ItemStack(Blocks.SPRUCE_DOOR));
                p.getInventory().setItem(6,new ItemStack(Blocks.CHEST));
                p.getInventory().setItem(7,new ItemStack(Blocks.SPRUCE_SLAB,2));
                for(int i=0;i<3;i++)server.overworld().setBlockAndUpdate(floor.east(i).below(),Blocks.STONE.defaultBlockState());
            });
            context.runOnClient(client -> com.mdk.cosmetic.CollectorBuildJobs.sendSchematic(floor,0,false,door));
            context.waitTicks(27);
            world.getServer().runOnServer(server -> {
                var level=server.overworld();
                var inventory=server.getPlayerList().getPlayers().getFirst().getInventory();
                check(level.getBlockState(floor).is(Blocks.SPRUCE_DOOR) && level.getBlockState(floor.above()).is(Blocks.SPRUCE_DOOR)
                        && inventory.countItem(Blocks.SPRUCE_DOOR.asItem())==0,"Two door halves charge just one door");
                check(level.getBlockEntity(floor.east()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest && chest.isEmpty(),"Imported chests are empty");
                check(level.getBlockState(floor.east(2)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE)
                        ==net.minecraft.world.level.block.state.properties.SlabType.DOUBLE && inventory.countItem(Blocks.SPRUCE_SLAB.asItem())==0,"Double slabs cost two slabs");
            });
            var creativeAt=floor.east(3);
            world.getServer().runOnServer(server -> {
                var p=server.getPlayerList().getPlayers().getFirst();
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                check(p.getInventory().countItem(Blocks.DIAMOND_BLOCK.asItem())==0,"Creative test has no matching materials");
            });
            context.runOnClient(client -> com.mdk.cosmetic.CollectorBuildJobs.sendSchematic(creativeAt,0,false,List.of(
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO,"minecraft:diamond_block"))));
            context.waitTicks(8);
            world.getServer().runOnServer(server -> check(server.overworld().getBlockState(creativeAt).is(Blocks.DIAMOND_BLOCK),"Creative Builder needs no materials"));
            var historyAt=creativeAt.east(2);
            world.getServer().runOnServer(server->{
                server.overworld().setBlockAndUpdate(historyAt.east(),Blocks.COBBLESTONE.defaultBlockState());
            });
            context.runOnClient(client->com.mdk.cosmetic.CollectorBuildJobs.sendSchematic(historyAt,0,true,false,"Validation house",List.of(
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO,"missing_mod:retired_block"),
                    new com.mdk.cosmetic.CollectorBuildJobs.Cell(BlockPos.ZERO.east(),"minecraft:gold_block"))));
            context.waitTicks(12);
            world.getServer().runOnServer(server->check(server.overworld().getBlockState(historyAt.east()).is(Blocks.COBBLESTONE),
                    "Strict mode pauses before removing the obstacle or placing anything"));
            context.runOnClient(client->com.mdk.cosmetic.CollectorBuildJobs.control(5));
            context.waitTicks(4);
            int historicId=context.computeOnClient(client->{
                var data=(net.minecraft.nbt.CompoundTag)staticHelperField("buildHistory");
                var row=data.getList("Rows",net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);
                check(row.getString("Name").equals("Validation house")&&row.getInt("Done")==0,"Paused project is published in the history");
                return row.getInt("Id");
            });
            context.runOnClient(client->{
                com.mdk.cosmetic.CollectorBuildJobs.control(4);
                com.mdk.cosmetic.CollectorBuildJobs.control(6,historicId,0,true,true);
            });
            context.waitTicks(6);
            context.runOnClient(client->com.mdk.cosmetic.CollectorBuildJobs.control(2,historicId,0,true,true));
            context.waitTicks(18);
            world.getServer().runOnServer(server->{
                check(server.overworld().isEmptyBlock(historyAt)&&server.overworld().getBlockState(historyAt.east()).is(Blocks.GOLD_BLOCK),
                        "Restored plan skips missing blocks, clears obstructions, and continues");
                server.overworld().getDataStorage().save();
                net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
                try{
                    var root=net.minecraft.nbt.NbtIo.readCompressed(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                            .resolve("data/mdkcosmetic_helper_builds.dat"),net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                    var rows=root.getCompound("data").getList("Jobs",net.minecraft.nbt.Tag.TAG_COMPOUND);
                    boolean found=false;
                    for(int i=0;i<rows.size();i++){
                        var row=rows.getCompound(i);
                        if(row.getInt("Id")!=historicId)continue;
                        check(row.getInt("Skipped")==1&&row.getInt("Cursor")==2&&row.getCompound("Placed").getInt("minecraft:gold_block")==1,
                                "Saved history records skipped cells and placed block counts");
                        var events=row.getList("Events",net.minecraft.nbt.Tag.TAG_COMPOUND);
                        var actions=new java.util.HashSet<String>();
                        for(int j=0;j<events.size();j++)actions.add(events.getCompound(j).getString("Action"));
                        check(actions.containsAll(List.of("started","unsupported","player_cancel","resumed","skipped_block","cleared","completed")),
                                "Saved history distinguishes helper and player stops and completion");
                        found=true;
                    }
                    check(found,"Completed project persisted");
                }catch(java.io.IOException ex){throw new AssertionError(ex);}
            });
            context.runOnClient(client->com.mdk.cosmetic.CollectorBuildJobs.control(7,historicId,0,true,true));
            context.waitTicks(6);
            context.runOnClient(client->{
                var rows=((net.minecraft.nbt.CompoundTag)staticHelperField("buildHistory")).getList("Rows",net.minecraft.nbt.Tag.TAG_COMPOUND);
                for(int i=0;i<rows.size();i++)check(rows.getCompound(i).getInt("Id")!=historicId,"Deleted job was removed from history");
            });
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BUILD_HISTORY_OK skip, strict pause, clear, restore, persisted counts/events and delete");
            context.runOnClient(client->clickEquipment(client,465,25));
            context.runOnClient(client -> {
                client.getToasts().clear();
                clickEquipment(client, 149, 96);
            });
            context.waitTicks(10);
            context.runOnClient(client -> {
                clickEquipment(client, 386, 64);
                clickEquipment(client, 319, 88);
            });
            context.waitTicks(4);
            context.takeScreenshot("collector-effects");
            context.runOnClient(client -> clickEquipment(client, 340, 230));
            context.waitTicks(12);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var state = player.getPersistentData().getCompound("MDKCollectorStyle");
                check(!state.getString("Effect").isEmpty()
                        && player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) < 30, "Effects modal purchases and equips through server");
            });
            context.runOnClient(client -> {
                clickEquipment(client, 465, 25);
                clickEquipment(client, 149, 119);
                clickEquipment(client, 427, 78);
            });
            context.waitTicks(10);
            context.takeScreenshot("collector-weapon");
            context.runOnClient(client -> {
                clickEquipment(client, 339, 192);
                clickEquipment(client, 347, 241);
            });
            context.waitTicks(10);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var state = player.getPersistentData().getCompound("MDKCollectorStyle");
                check(state.getInt("SwordSkin") == 4 && state.getInt("Carry") == 1, "Weapons modal saves skin and carry");
                player.closeContainer();
            });
            context.waitForScreen(null);
            context.runOnClient(client -> {
                var key = com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL;
                key.setDown(true);
                net.minecraft.client.KeyMapping.click(key.getKey());
            });
            context.waitFor(client -> com.mdk.cosmetic.client.CollectorRadial.isOpen());
            context.runOnClient(client -> com.mdk.cosmetic.client.CollectorRadial.move(0,-155));
            context.waitTicks(2);
            context.takeScreenshot("collector-wheel");
            context.runOnClient(client -> com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL.setDown(false));
            context.waitFor(client -> !com.mdk.cosmetic.client.CollectorRadial.isOpen());
            var dummyId = new java.util.UUID[1];
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.connection.teleport(.5, POS.getY(), -2.3, 0, 23);
                var dummy = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(server.overworld());
                dummy.setNoAi(true);
                dummy.setNoGravity(true);
                dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
                dummy.setHealth(200);
                dummy.moveTo(.5, POS.getY(), .5);
                server.overworld().addFreshEntity(dummy);
                dummyId[0] = dummy.getUUID();
                var sword = com.mdk.cosmetic.CollectorSwordProgress.create(4);
                com.mdk.cosmetic.PedestalSkills.setLevel(sword,com.mdk.cosmetic.PedestalSkills.Skill.STORM,1);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,sword);
                com.mdk.cosmetic.CollectorSwordAbilities.activate(player, 3);
                check(com.mdk.cosmetic.CollectorSwordAbilities.remaining(player, 3) > 0
                        && com.mdk.cosmetic.CollectorSwordAbilities.remaining(player, 2) == 0, "Independent ability cooldowns");
            });
            context.waitTicks(70);
            world.getServer().runOnServer(server -> {
                var dummy = (net.minecraft.world.entity.LivingEntity) server.overworld().getEntity(dummyId[0]);
                check(dummy != null && dummy.getHealth() == 190, "Learned rank one storm deals four pulses of 2.5 damage");
            });
            var pigId = new java.util.UUID[1];
            var body = new Vec3[1];
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                com.mdk.cosmetic.CollectorHelpers.data(p).putInt("phantom", 50);
                body[0] = p.position();
                var pig = net.minecraft.world.entity.EntityType.PIG.create(server.overworld());
                pig.setNoAi(true);
                pig.getPersistentData().putUUID("MDKSpawner", java.util.UUID.randomUUID());
                pig.moveTo(2.5, POS.getY()+5, -.5);
                server.overworld().addFreshEntity(pig);
                pigId[0] = pig.getUUID();
            });
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8, 0)));
            context.waitFor(client -> client.getCameraEntity() instanceof com.mdk.cosmetic.CollectorHelperEntities.Phantom);
            context.runOnClient(client -> client.options.keyUp.setDown(true));
            context.waitTicks(10);
            context.runOnClient(client -> client.options.keyUp.setDown(false));
            context.waitFor(client -> client.getCameraEntity().position().distanceToSqr(body[0]) > 2.8);
            world.getServer().runOnServer(server -> {
                var p = server.getPlayerList().getPlayers().getFirst();
                check(p.position().distanceToSqr(body[0]) < .02, "Phantom must leave player's body behind");
            });
            world.getServer().runOnServer(server -> {
                var p=server.getPlayerList().getPlayers().getFirst();
                var phantom=p.level().getEntitiesOfClass(com.mdk.cosmetic.CollectorHelperEntities.Phantom.class,p.getBoundingBox().inflate(28)).getFirst();
                phantom.moveTo(10.5,POS.getY()+2,10.5,0,0);
                server.overworld().setBlockAndUpdate(new BlockPos(10,POS.getY()+2,12),Blocks.BARREL.defaultBlockState());
            });
            context.runOnClient(client -> {
                float angle=com.mdk.cosmetic.client.CollectorHelpersClient.cameraYaw(0);
                com.mdk.cosmetic.client.CollectorHelpersClient.turn((0-angle)/.15, (0-com.mdk.cosmetic.client.CollectorHelpersClient.cameraPitch(0))/.15);
            });
            context.waitTicks(4);
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8, 1)));
            context.waitTicks(6);
            context.runOnClient(client->check(client.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen,"Remote barrel opens from Phantom, beyond body reach"));
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            world.getServer().runOnServer(server->{
                var level=server.overworld();var pos=new BlockPos(10,POS.getY()+2,12);
                level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
            });
            context.getInput().pressMouse(1);
            context.waitTicks(6);
            context.runOnClient(client->check(client.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen,
                    "Real right click opens a remote chest while controlling Phantom"));
            context.waitTicks(6);
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            world.getServer().runOnServer(server->{
                var level=server.overworld();var pos=new BlockPos(10,POS.getY()+2,12);
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                var cart=new net.minecraft.world.entity.vehicle.MinecartChest(level,10.5,POS.getY()+1.9,12.5);
                cart.setNoGravity(true);level.addFreshEntity(cart);
            });
            context.getInput().pressMouse(1);
            context.waitTicks(6);
            context.runOnClient(client->check(client.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen,
                    "Entity interaction opens the remote chest minecart and keeps its menu valid"));
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            if(net.neoforged.fml.ModList.get().isLoaded("corpse")){
                world.getServer().runOnServer(server->{
                    var p=server.getPlayerList().getPlayers().getFirst();
                    var level=server.overworld();
                    for(var cart:level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.MinecartChest.class,
                            new net.minecraft.world.phys.AABB(new BlockPos(10,POS.getY()+2,12)).inflate(2)))cart.discard();
                    try{
                        var deathType=Class.forName("de.maxhenkel.corpse.corelib.death.Death");
                        var death=deathType.getMethod("fromPlayer",net.minecraft.world.entity.player.Player.class).invoke(null,p);
                        var contents=(net.minecraft.core.NonNullList<?>)deathType.getMethod("getMainInventory").invoke(death);
                        check(!contents.isEmpty(),"Corpse fixture contains inventory");
                        var corpseType=Class.forName("de.maxhenkel.corpse.entities.CorpseEntity");
                        var corpse=(net.minecraft.world.entity.Entity)corpseType.getMethod("createFromDeath",net.minecraft.world.entity.player.Player.class,deathType)
                                .invoke(null,p,death);
                        corpse.moveTo(10.5,POS.getY()+2,12.2,0,0);
                        corpse.setNoGravity(true);level.addFreshEntity(corpse);
                    }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
                });
                context.waitTicks(8);
                context.runOnClient(client->{
                    double delta=14-com.mdk.cosmetic.client.CollectorHelpersClient.cameraPitch(0);
                    com.mdk.cosmetic.client.CollectorHelpersClient.turn(0,delta/.15);
                });
                context.getInput().pressMouse(1);
                context.waitTicks(8);
                context.runOnClient(client->check(client.screen!=null&&client.screen.getClass().getName().startsWith("de.maxhenkel.corpse."),
                        "Phantom opens the player's real Corpse inventory"));
                context.runOnClient(client->client.player.closeContainer());
                context.waitForScreen(null);
                org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_PHANTOM_CORPSE_OK native Corpse mod inventory opens remotely");
            }
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8, 3)));
            context.waitFor(client->client.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen && client.screen.getTitle().getString().equals("Груз Фантома"));
            context.takeScreenshot("phantom-cargo");
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            var spectralStart=new Vec3[1];
            var viewTarget=new int[1];
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var data=com.mdk.cosmetic.CollectorHelpers.data(p);
                com.mdk.cosmetic.HelperSkills.acquire(data,3,60);
                com.mdk.cosmetic.HelperSkills.acquire(data,3,65);
                var ghost=p.level().getEntitiesOfClass(com.mdk.cosmetic.CollectorHelperEntities.Phantom.class,p.getBoundingBox().inflate(32)).getFirst();
                spectralStart[0]=Vec3.atBottomCenterOf(p.blockPosition().above(5));
                var at=spectralStart[0];
                ghost.moveTo(at.x,at.y,at.z,0,0);
                var level=server.overworld();
                var wall=BlockPos.containing(at.add(0,0,1));
                level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(wall.above(),Blocks.STONE.defaultBlockState());
                var cow=net.minecraft.world.entity.EntityType.COW.create(level);
                cow.setNoAi(true);cow.setNoGravity(true);
                cow.moveTo(at.x,at.y,at.z+5,0,0);
                level.addFreshEntity(cow);
                viewTarget[0]=cow.getId();
                com.mdk.cosmetic.CollectorHelpers.sync(p);
            });
            context.runOnClient(client->{
                double yaw=com.mdk.cosmetic.client.CollectorHelpersClient.cameraYaw(0);
                double pitch=com.mdk.cosmetic.client.CollectorHelpersClient.cameraPitch(0);
                com.mdk.cosmetic.client.CollectorHelpersClient.turn(-yaw/.15,-pitch/.15);
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8,4));
            });
            context.waitTicks(5);
            context.runOnClient(client->client.options.keyUp.setDown(true));
            context.waitTicks(13);
            context.runOnClient(client->client.options.keyUp.setDown(false));
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var ghost=p.level().getEntitiesOfClass(com.mdk.cosmetic.CollectorHelperEntities.Phantom.class,p.getBoundingBox().inflate(32)).getFirst();
                check(com.mdk.cosmetic.CollectorHelperEntities.phantomSpectating(p)&&ghost.getZ()>spectralStart[0].z+2,
                        "Spectral Phantom flies through a solid wall");
            });
            context.runOnClient(client->net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8,3)));
            context.waitTicks(5);
            context.runOnClient(client->check(client.screen==null,"Spectral form cannot open cargo"));
            context.runOnClient(client->net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8,5)));
            context.waitFor(client->client.getCameraEntity()!=null&&client.getCameraEntity().getId()==viewTarget[0]);
            context.runOnClient(client->net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8,6)));
            context.waitFor(client->client.getCameraEntity() instanceof com.mdk.cosmetic.CollectorHelperEntities.Phantom);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SPECTRAL_PHANTOM_OK wall traversal, restricted cargo, creature camera and return");
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(8, 0)));
            context.waitFor(client -> client.getCameraEntity() == client.player);
            context.waitTicks(25);
            world.getServer().runOnServer(server -> {
                var pig = (net.minecraft.world.entity.Mob) server.overworld().getEntity(pigId[0]);
                check(pig != null && pig.isNoAi() && pig.getY() < POS.getY()+1, "Spawner pig still falls with NoAI");
                var level=server.overworld();
                var source=POS.offset(-3,0,-4);
                for(int offset=0;offset<=6;offset++) {
                    var cell=source.east(offset);
                    level.setBlockAndUpdate(cell.below(),Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(cell.north(),Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(cell.south(),Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(cell,Blocks.AIR.defaultBlockState());
                }
                level.setBlockAndUpdate(source.west(),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(source.east(7),Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(source,Blocks.WATER.defaultBlockState());
            });
            context.waitTicks(42);
            world.getServer().runOnServer(server -> {
                var pig=(net.minecraft.world.entity.Mob)server.overworld().getEntity(pigId[0]);
                pig.moveTo(-1.4,POS.getY(),-3.5);
                pig.setDeltaMovement(Vec3.ZERO);
            });
            context.waitTicks(22);
            world.getServer().runOnServer(server -> {
                var pig=(net.minecraft.world.entity.Mob)server.overworld().getEntity(pigId[0]);
                check(pig.isNoAi() && pig.getX()>-.95,"Water current transports mobs with AI disabled");
                var p=server.getPlayerList().getPlayers().getFirst();
                var tag=com.mdk.cosmetic.CollectorHelpers.data(p);
                for(var branch:com.mdk.cosmetic.CollectorHelpers.BRANCHES)tag.putInt(branch,1);
                com.mdk.cosmetic.CollectorHelpers.sync(p);
                p.connection.teleport(.5,POS.getY(),-2.3,20,4);
            });
            context.runOnClient(client->{
                client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                client.options.hideGui=true;
            });
            context.waitTicks(20);
            context.takeScreenshot("collector-helpers-orbit");
            context.runOnClient(client->{client.options.hideGui=false;client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);});
            var rivalId=new java.util.UUID[1];
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var armor=com.mdk.cosmetic.CollectorHelpers.data(p);
                armor.putLong("Skills2",(1L<<50)-1);
                armor.putInt("guardian",50);
                armor.putLong("Skills1",15L|511L<<28);
                armor.putInt("mimic",12);
                var level=server.overworld();
                for(int x=12;x<=27;x++)for(int z=10;z<=23;z++)level.setBlock(new BlockPos(x,POS.getY()-1,z),Blocks.STONE.defaultBlockState(),3);
                level.setDayTime(18000);
                p.connection.teleport(20.5,POS.getY(),15.5,0,0);
                com.mdk.cosmetic.CollectorHelpers.data(p).putInt("MimicKills",16);
                var skeleton=net.minecraft.world.entity.EntityType.SKELETON.create(level);
                skeleton.moveTo(21.5,POS.getY(),18.5);
                skeleton.setPersistenceRequired();
                level.addFreshEntity(skeleton);
                rivalId[0]=skeleton.getUUID();
                p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,who)->new com.mdk.cosmetic.CollectorEquipmentMenu(id,inv),
                        net.minecraft.network.chat.Component.literal("Helpers")));
            });
            context.waitForScreen(com.mdk.cosmetic.client.CollectorEquipmentScreen.class);
            context.runOnClient(client->{
                clickEquipment(client,149,157);
                clickEquipment(client,174,54);
            });
            context.getInput().setCursorPos(0,0);
            context.waitTicks(3);
            context.takeScreenshot("collector-helper-abilities");
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(9, 4)));
            context.waitTicks(10);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var wolf=p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class,p.getBoundingBox().inflate(20),
                        w->w.getPersistentData().hasUUID("MDKMimicDecoy")).getFirst();
                check(wolf.getMaxHealth()==10 && !wolf.isNoAi() && !wolf.hasCustomName(),"Wolf manifestation is a five-heart decoy");
            });
            var chaseTarget=new java.util.UUID[1];
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var level=server.overworld();
                var wolf=level.getEntitiesOfClass(net.minecraft.world.entity.animal.Wolf.class,p.getBoundingBox().inflate(20),
                        w->w.getPersistentData().hasUUID("MDKMimicDecoy")).getFirst();
                var zombie=net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                zombie.setNoAi(true);
                zombie.moveTo(wolf.getX()+4,wolf.getY(),wolf.getZ());
                level.addFreshEntity(zombie);
                chaseTarget[0]=zombie.getUUID();
                wolf.setTarget(null);
                var skeleton=(net.minecraft.world.entity.Mob)level.getEntity(rivalId[0]);
                if(skeleton!=null)skeleton.moveTo(p.getX(),p.getY(),p.getZ()+13);
            });
            context.waitTicks(70);
            world.getServer().runOnServer(server->{
                var zombie=(net.minecraft.world.entity.LivingEntity)server.overworld().getEntity(chaseTarget[0]);
                check(zombie==null||zombie.getHealth()<zombie.getMaxHealth(),"Mimic closes a four-block gap and uses the form's native attack");
                if(zombie!=null)zombie.discard();
                var p=server.getPlayerList().getPlayers().getFirst();
                var skeleton=server.overworld().getEntity(rivalId[0]);
                if(skeleton!=null)skeleton.moveTo(p.getX()+1,p.getY(),p.getZ()+4);
            });
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(9, -1)));
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(7, 2)));
            context.waitTicks(24);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var guard=p.level().getEntitiesOfClass(com.mdk.cosmetic.CollectorHelperEntities.Guard.class,p.getBoundingBox().inflate(20)).getFirst();
                check(guard.getTarget()==server.overworld().getEntity(rivalId[0]),"Guardian attacks nearby hostile mob");
                check(guard.getMaxHealth()==800&&guard.getHealth()==800,"Guardian spawns with 400 hearts");
            });
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(7, 4)));
            context.waitTicks(12);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var guard=p.level().getEntitiesOfClass(com.mdk.cosmetic.CollectorHelperEntities.Guard.class,p.getBoundingBox().inflate(20)).getFirst();
                check(guard.getTarget()==null,"Passive Guardian clears its target");
            });
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(7, 3)));
            context.waitTicks(6);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var state=com.mdk.cosmetic.CollectorHelpers.data(p);
                state.putLong("Skills1",15L|2047L<<28);
                state.putInt("mimic",15);
                p.closeContainer();
                p.connection.teleport(16.5,POS.getY(),12.5,0,24);
                com.mdk.cosmetic.CollectorHelpers.sync(p);
            });
            context.waitForScreen(null);
            context.runOnClient(client->com.mdk.cosmetic.client.CollectorRadial.companionBinding().setDown(true));
            context.waitFor(client->com.mdk.cosmetic.client.CollectorRadial.isOpen());
            context.runOnClient(client->{
                double angle=14*Math.PI*2/25-Math.PI/2;
                com.mdk.cosmetic.client.CollectorRadial.move(Math.cos(angle)*160,Math.sin(angle)*160);
            });
            context.waitTicks(2);
            context.takeScreenshot("helper-wheel-warden");
            context.runOnClient(client->com.mdk.cosmetic.client.CollectorRadial.companionBinding().setDown(false));
            context.waitTicks(10);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var spawned=p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.warden.Warden.class,
                        p.getBoundingBox().inflate(20),warden->warden.getPersistentData().hasUUID("MDKMimicDecoy"));
                check(spawned.size()==1,"Previously learned Warden remains available from the wheel");
            });
            context.runOnClient(client->net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(9,-1)));
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_HELPER_TREE_OK creation, creative builder, remote Phantom cargo/container, wolf decoy, Guardian aggression/passive mode");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_HELPERS_OK core, .schem/.litematic import, builder pause/resume with payment, phantom camera, NoAI gravity and water current");
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();var tag=com.mdk.cosmetic.CollectorHelpers.data(p);
                tag.putBoolean("Power0",true);tag.putBoolean("Power3",true);com.mdk.cosmetic.CollectorHelpers.sync(p);
            });
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(6,0)));
            context.runOnClient(client -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.mdk.cosmetic.CollectorHelpers.Action(6,3)));
            context.waitTicks(5);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                check(com.mdk.cosmetic.CollectorHelpers.climbing(com.mdk.cosmetic.CollectorHelpers.data(p)),"Mimic ability button toggles climbing");
                check(p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) && !p.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION),"Rabbit ability gives slow falling");
                p.horizontalCollision=true;
                check(p.onClimbable(),"The wall counts as climbable with the Mimic power");
            });
            var existingOutputs=com.mdk.cosmetic.CollectorMeteorRecipes.recipes().stream().map(com.mdk.cosmetic.CollectorMeteorRecipes.Recipe::id).toList();
            check(existingOutputs.containsAll(List.of("collector_multitool","greed_orb","productivity_orb")),"Meteor recipes for all three items");
            for(int tier=1;tier<=4;tier++){
                double total=0;double expected=new double[]{0,.2,.05,.01,.001}[tier];
                for(var slot:List.of("head","chest","legs","feet")){
                    int index=com.mdk.cosmetic.CollectorOffers.indexOfId("armor_t"+tier+"_"+slot);
                    check(com.mdk.cosmetic.CollectorOffers.prizes(index,1).size()==1 && com.mdk.cosmetic.CollectorOffers.prizes(index,1).getFirst().getCount()==1,"Roulette awards one armor piece");
                    total+=com.mdk.cosmetic.CollectorRoulette.chance(index,false);
                }
                check(Math.abs(total-expected)<1e-10,"Exact shared tier chance");
            }
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,owner)->new com.mdk.cosmetic.CollectorLinkMenu(id,inv),net.minecraft.network.chat.Component.literal("Collector")));
            });
            context.waitForScreen(com.mdk.cosmetic.client.CollectorLinkScreen.class);
            context.waitTicks(5);
            context.takeScreenshot("collector-shop-new");
            clickLink(context, 239, 62);
            context.takeScreenshot("collector-shop-filter-layer");
            clickLink(context, 132, 96);
            context.runOnClient(client->check(!((com.mdk.cosmetic.client.CollectorLinkScreen)client.screen).marketEnabled(),"Private integrated server disables marketplace"));
            world.getServer().runOnServer(server->{
                try(var socket=new java.net.ServerSocket(0)){
                    int port=socket.getLocalPort();socket.close();
                    check(server.publishServer(net.minecraft.world.level.GameType.CREATIVE,false,port),"Test world opens to LAN");
                }catch(java.io.IOException error){throw new AssertionError(error);}
            });
            context.waitFor(client->client.screen instanceof com.mdk.cosmetic.client.CollectorLinkScreen screen && screen.marketEnabled());
            context.runOnClient(client->{
                var screen=(com.mdk.cosmetic.client.CollectorLinkScreen)client.screen;
                float scale=Math.max(.25F,Math.min(1F,Math.min((screen.width-8F)/606,(screen.height-8F)/308)));
                int left=Math.round((screen.width/scale-606)/2),top=Math.round((screen.height/scale-308)/2);
                screen.mouseClicked((left+214)*scale,(top+40)*scale,0);
            });
            context.waitTicks(3);
            context.takeScreenshot("collector-market-lan");
            world.getServer().runOnServer(server->{
                var p=server.getPlayerList().getPlayers().getFirst();
                var buyerMenu=(com.mdk.cosmetic.CollectorLinkMenu)p.containerMenu;
                var seller=net.neoforged.neoforge.common.util.FakePlayerFactory.get(p.serverLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"market_seller"));
                var sellerMenu=new com.mdk.cosmetic.CollectorLinkMenu(2,seller.getInventory());
                int source=com.mdk.cosmetic.CollectorLinkMenu.PLAYER_END-9;
                seller.getInventory().setItem(0,new ItemStack(Items.OAK_LOG,64));
                p.getInventory().setItem(2,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),13));
                try{
                    var marketClass=com.mdk.cosmetic.CollectorMarket.class;
                    var get=marketClass.getDeclaredMethod("get",net.minecraft.server.level.ServerPlayer.class);get.setAccessible(true);
                    var type=com.mdk.cosmetic.CollectorMarket.Request.class;
                    var add=marketClass.getDeclaredMethod("add",net.minecraft.server.level.ServerPlayer.class,com.mdk.cosmetic.CollectorLinkMenu.class,type);
                    var change=marketClass.getDeclaredMethod("change",net.minecraft.server.level.ServerPlayer.class,com.mdk.cosmetic.CollectorLinkMenu.class,type);
                    var collect=marketClass.getDeclaredMethod("collect",net.minecraft.server.level.ServerPlayer.class,com.mdk.cosmetic.CollectorLinkMenu.class,int.class);
                    add.setAccessible(true);change.setAccessible(true);collect.setAccessible(true);
                    var market=get.invoke(null,p);
                    var lot=new com.mdk.cosmetic.CollectorMarket.Request(2,1,source,64,1,13,false,new ItemStack(Items.OAK_LOG));
                    check(add.invoke(market,seller,sellerMenu,lot).equals("listed")&&seller.getInventory().getItem(0).isEmpty(),"Listing moves the goods into escrow");
                    var edit=new com.mdk.cosmetic.CollectorMarket.Request(2,2,1,0,1,11,false,ItemStack.EMPTY);
                    check(change.invoke(market,seller,sellerMenu,edit).equals("edited"),"Seller can edit a listed price");
                    var saved=((com.mdk.cosmetic.CollectorMarket)market).save(new net.minecraft.nbt.CompoundTag(),p.registryAccess());
                    var reload=marketClass.getDeclaredMethod("load",net.minecraft.nbt.CompoundTag.class,net.minecraft.core.HolderLookup.Provider.class);
                    reload.setAccessible(true);market=reload.invoke(null,saved,p.registryAccess());
                    var purchase=new com.mdk.cosmetic.CollectorMarket.Request(buyerMenu.containerId,4,2,64,1,11,false,ItemStack.EMPTY);
                    check(change.invoke(market,p,buyerMenu,purchase).equals("bought")&&p.getInventory().countItem(Items.OAK_LOG)==64&&p.getInventory().getItem(2).getCount()==2,"Buyer receives only the paid lot");
                    check(change.invoke(market,p,buyerMenu,purchase).equals("source_changed"),"A stale purchase cannot buy the same lot twice");
                    saved=((com.mdk.cosmetic.CollectorMarket)market).save(new net.minecraft.nbt.CompoundTag(),p.registryAccess());
                    market=reload.invoke(null,saved,p.registryAccess());
                    check(collect.invoke(market,seller,sellerMenu,1).equals("claimed")&&seller.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==11,"Seller can claim exact proceeds");
                    seller.getInventory().setItem(0,new ItemStack(Items.SPRUCE_LOG,64));
                    var second=new com.mdk.cosmetic.CollectorMarket.Request(2,1,source,64,2,17,true,new ItemStack(Items.SPRUCE_LOG));
                    check(add.invoke(market,seller,sellerMenu,second).equals("listed"),"Seller can escrow another listing");
                    var remove=new com.mdk.cosmetic.CollectorMarket.Request(2,3,3,0,2,0,true,ItemStack.EMPTY);
                    check(change.invoke(market,seller,sellerMenu,remove).equals("removed")&&seller.getInventory().countItem(Items.SPRUCE_LOG)==64,"Cancelled listing returns the exact stock");
                }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            });
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            verifyAutocraft(context, world);
            verifyAutosmelt(context,world);
            SmelterClientChecks.run(context, world);
            context.runOnClient(client->client.player.closeContainer());
            context.waitForScreen(null);
            context.runOnClient(client->com.mdk.cosmetic.client.CollectorRadial.companionBinding().setDown(true));
            context.waitFor(client->com.mdk.cosmetic.client.CollectorRadial.isOpen());
            context.runOnClient(client->com.mdk.cosmetic.client.CollectorRadial.move(0,-120));
            context.waitTicks(2);
            context.takeScreenshot("collector-companion-wheel");
            context.runOnClient(client->com.mdk.cosmetic.client.CollectorRadial.companionBinding().setDown(false));
            context.waitForScreen(com.mdk.cosmetic.client.CollectorEquipmentScreen.class);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MARKET_OK LAN gate, escrow, edit, save/load, purchase, replay rejection, payout, cancellation and exact roulette tier odds");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_STYLE_OK effect purchases, sword tiers, appearances, wheel and lightning");
            SpirePreview.capture(context, world);
        } catch(ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void verifyMechanismRecipes(LegacyClientContext context, LegacyClientContext.World world) {
        var moved = List.of("collector_ship_control", "collector_ship_helm", "collector_ship_ladder",
                "collector_ship_cannon", "collector_ship_harpoon", "collector_ship_view",
                "collector_monitor", "collector_import_bus", "collector_export_bus");
        var center = POS.above(3);
        world.getServer().runOnServer(server -> {
            var level = server.overworld();
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(center.getX() + .5,center.getY(),center.getZ() - 4);
            CinderGameTests.shell(level,center);
            for (String id : moved) {
                var oldId = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic",id);
                check(level.getRecipeManager().byKey(oldId).isEmpty(), "Vanilla recipe removed for " + id);
                var recipe = CollectorMeteorRecipes.recipes().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
                var slots = new ArrayList<>(recipe.cells().stream().map(cell -> cell.examples().getFirst().copy()).toList());
                check(slots.size() == 27 && slots.get(13).is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()), "All panels powered for " + id);
                var match = CollectorMeteorRecipes.match(slots);
                check(match != null && match.id().equals(id) && match.output().getCount() == (id.equals("collector_monitor") ? 2 : 1),
                        "Unique mechanism and correct output count for " + id);
                slots.set(26,ItemStack.EMPTY);
                check(CollectorMeteorRecipes.match(slots) == null, "Every slot is required for " + id);
            }
            for (String id : List.of("collector_autocraft_spire","collector_spawner","collector_recycler","essence_worktable",
                    "collector_link","collector_memory_core")) {
                check(level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic",id)).isPresent(),
                        "Original workbench recipe remains for " + id);
            }
        });
        context.waitTicks(35);
        world.getServer().runOnServer(server -> {
            var core = (CollectorMemoryCoreBlockEntity)server.overworld().getBlockEntity(center.below(2));
            var recipe = CollectorMeteorRecipes.recipes().stream().filter(r -> r.id().equals("collector_monitor")).findFirst().orElseThrow();
            var owner = server.getPlayerList().getPlayers().getFirst();
            core.access().placedBy(owner);
            CinderGameTests.insert(core,owner,
                    recipe.cells().stream().map(cell -> cell.examples().getFirst()).toList());
            check(core.assembly().working(),"The monitor starts on the physical meteor panels");
        });
        context.waitTicks(com.mdk.cosmetic.CollectorMeteorAssembly.DURATION + 10);
        world.getServer().runOnServer(server -> {
            var core = (CollectorMemoryCoreBlockEntity)server.overworld().getBlockEntity(center.below(2));
            check(core.assembly().isEmpty() && CinderGameTests.count(core,com.mdk.cosmetic.CollectorMonitorRegistry.ITEM.get()) == 2,
                    "One physical assembly consumes 27 items and deposits two monitors");
        });
        context.waitFor(client -> ExchangeJeiProbe.runtime != null);
        context.runOnClient(client -> {
            var manager = ExchangeJeiProbe.runtime.getRecipeManager();
            var category = com.mdk.cosmetic.jei.MDKJeiPlugin.METEOR;
            var registered = manager.createRecipeLookup(category).get().map(CollectorMeteorRecipes.Recipe::id).toList();
            check(registered.containsAll(moved) && registered.contains("collector_sacrificial_frame"),
                    "All mechanism pages are registered in live JEI");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MECHANISM_RECIPES_OK nineMeteorOnly retainedWorkbench twoMonitors liveJei");
    }

    static void buildOwnedMemory(LegacyClientContext context, LegacyClientContext.World world) {
        var center = new BlockPos(30, 110, 0);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.serverLevel();
            MachineGameTests.build(level, center, true);
            for (int z : new int[] {-5, -28}) {
                level.setBlock(center.offset(0, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y < 3; y++) level.setBlock(center.offset(0, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            player.setDeltaMovement(Vec3.ZERO);
            // Formation throws every nearby player away once. Remain beyond the wave until the link is active.
            player.connection.teleport(30.5, 110, -27.5, 0, 0);
            var memory = (CollectorMemoryCoreBlockEntity)level.getBlockEntity(center.below(2));
            memory.access().placedBy(player);
            memory.deposit(new ItemStack(Items.OAK_LOG));
            memory.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),32));
        });
        context.waitTicks(60);
    }

    private static void openOwnedMemory(LegacyClientContext context, LegacyClientContext.World world) {
        buildOwnedMemory(context, world);
        var center = new BlockPos(30, 110, 0);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.serverLevel();
            var link = (CollectorLinkBlockEntity)level.getBlockEntity(center.north());
            check(link != null && link.memoryCore() != null, "Fixture requires a formed Phase II memory "
                    + com.mdk.cosmetic.CollectorMemoryStructure.inspect(level, center));
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(30.5, 110, -4.5, 0, 0);
            player.openMenu(link);
        });
        context.waitFor(client -> client.screen instanceof CollectorLinkScreen screen && screen.getMenu().isMemoryReady());
    }

    private static void verifyAccessControls(LegacyClientContext context,LegacyClientContext.World world) {
        clickLink(context,495,226);
        clickLink(context,305,118);
        typeLink(context,"GuestPilot");
        clickLink(context,361,159);
        clickLink(context,337,208);
        context.waitTicks(10);
        world.getServer().runOnServer(server->{
            var owner=server.getPlayerList().getPlayers().getFirst();
            var core=(CollectorMemoryCoreBlockEntity)owner.serverLevel().getBlockEntity(new BlockPos(30,108,0));
            var members=core.exportMemory(owner.registryAccess()).getCompound("Access").getList("Members",10);
            check(members.size()==1 && members.getCompound(0).getString("Name").equals("GuestPilot")
                    && members.getCompound(0).getInt("Flags")==3,"Owner UI saved storage and engine rights");
        });
        context.takeScreenshot("collector-memory-access");
        clickLink(context,164,117);
        clickLink(context,438,207);
        context.waitTicks(10);
        world.getServer().runOnServer(server->{
            var owner=server.getPlayerList().getPlayers().getFirst();
            var core=(CollectorMemoryCoreBlockEntity)owner.serverLevel().getBlockEntity(new BlockPos(30,108,0));
            check(core.exportMemory(owner.registryAccess()).getCompound("Access").getList("Members",10).isEmpty(),
                    "Owner UI revoked selected account");
        });
        clickLink(context,479,65);
        clickLink(context,495,259);
        context.waitFor(client->client.screen instanceof CollectorLinkScreen s && s.getMenu().smelterOpen());
        clickLink(context,540,194);
        context.waitFor(client->client.screen instanceof CollectorLinkScreen s && !s.getMenu().smelterOpen());
        clickLink(context,495,280);
        context.waitFor(client->autocraftState(client)!=null && autocraftState(client).smelt());
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MEMORY_ACCESS_CLIENT_OK member engine grant revoke smelter autosmelt");
    }

    static void verifyAutocraft(LegacyClientContext context, LegacyClientContext.World world) {
        openOwnedMemory(context,world);
        var center = new BlockPos(30,110,0);
        clickLink(context, 365, 280);
        context.waitFor(client -> {
            var state = autocraftState(client);
            return state != null && state.ready() && !(boolean)autocraftField(client, "catalogLoading");
        });
        clickLink(context, 75, 57); // Create task
        clickLink(context, 47, 56);
        typeLink(context, "Oak planks");
        clickLink(context, 140, 77); // Uninstalled spires keep the meteoric mode locked
        context.runOnClient(client -> check(autocraftField(client, "draftMode").toString().equals("TABLE"),
                "Meteoric mode requires the spire installation"));
        clickLink(context, 81, 177); // Add step
        clickLink(context, 25, 56);
        typeLink(context, "minecraft:oak_planks");
        clickLink(context, 25, 80);
        clickLink(context, 122, 173);
        context.runOnClient(client -> client.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, 0, 0));
        typeLink(context, "8");
        context.runOnClient(client -> client.getToasts().clear());
        context.waitTicks(2);
        context.takeScreenshot("collector-autocraft-recipe");
        clickLink(context, 230, 173); // Save step
        clickLink(context, 217, 177); // Save task
        context.waitFor(client -> {
            var state = autocraftState(client);
            return state != null && state.tasks().size() == 1;
        });
        clickLink(context, 54, 80); // Open task progress
        context.waitFor(client -> autocraftState(client) != null && autocraftState(client).detail() != null);
        clickLink(context, 218, 58); // Start job
        context.waitFor(client -> {
            var state = autocraftState(client);
            if (state == null || state.detail() == null) return false;
            var step = state.detail().steps().getFirst();
            return step.completed() == 4 && step.status().equals("waiting") && !step.missing().isEmpty();
        });
        context.runOnClient(client -> client.getToasts().clear());
        pointLink(context, 90, 83);
        context.takeScreenshot("collector-autocraft-waiting");
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var memory = (CollectorMemoryCoreBlockEntity)player.level().getBlockEntity(center.below(2));
            memory.deposit(new ItemStack(Items.OAK_LOG));
        });
        context.waitFor(client -> {
            var state = autocraftState(client);
            if (state == null || state.detail() == null) return false;
            var task = state.detail();
            return !task.running() && task.status().equals("done") && task.steps().getFirst().completed() == 8;
        });
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var memory = (CollectorMemoryCoreBlockEntity)player.level().getBlockEntity(center.below(2));
            check(memory.types() == 1 && memory.view(0).is(Items.OAK_PLANKS) && memory.countAt(0) == 8,
                    "Eight requested items consume exactly two logs and leave the result in memory");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AUTOCRAFT_CLIENT_OK name, recipe search, exact count, spire gate, wait and auto-resume verified");
        clickLink(context, 268, 37);
    }

    static void verifyEffects(LegacyClientContext context,LegacyClientContext.World world) {
        var saved = new net.minecraft.nbt.CompoundTag[1];
        var inventoryBefore = new ArrayList<ItemStack>();
        var funds = new int[1];
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            if (player.containerMenu != player.inventoryMenu) player.closeContainer();
            saved[0] = player.getPersistentData().getCompound("MDKCollectorStyle").copy();
            var data = new net.minecraft.nbt.CompoundTag();
            var owned = new net.minecraft.nbt.CompoundTag();
            owned.putBoolean("vanilla_explosion_emitter",true);
            data.put("Owned",owned);
            data.putString("Effect","vanilla_explosion_emitter");
            player.getPersistentData().put("MDKCollectorStyle",data);
            for (int i=0;i<player.getInventory().getContainerSize();i++)
                inventoryBefore.add(player.getInventory().getItem(i).copy());
            player.getInventory().setItem(14,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),30));
            funds[0] = player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get());
            player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,owner) -> new com.mdk.cosmetic.CollectorEquipmentMenu(id,inv),
                    net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.equipment.title")));
        });
        context.waitForScreen(com.mdk.cosmetic.client.CollectorEquipmentScreen.class);
        context.runOnClient(client -> {
            client.getToasts().clear();
            for (var effect : com.mdk.cosmetic.CollectorEffectsCatalog.EFFECTS) {
                String key = "screen.mdkcosmetic.style.effect." + effect.id();
                check(net.minecraft.client.resources.language.I18n.exists(key),"Every effect name resolves: " + key);
            }
            clickEquipment(client,149,96);
        });
        context.waitTicks(8);
        world.getServer().runOnServer(server -> {
            var data = server.getPlayerList().getPlayers().getFirst().getPersistentData().getCompound("MDKCollectorStyle");
            check(data.getString("Effect").equals("vanilla_explosion") && data.getCompound("Owned").getBoolean("vanilla_explosion"),
                    "Opening the catalog restores a purchased and equipped duplicate under its retained visual");
        });
        context.runOnClient(client -> {
            clickEquipment(client,439,64);
            clickEquipment(client,319,88);
        });
        context.waitTicks(5);
        context.takeScreenshot("collector-effect-rewards");
        context.runOnClient(client -> {
            clickEquipment(client,386,64);
            clickEquipment(client,319,88);
            clickEquipment(client,340,230);
        });
        context.waitTicks(10);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var data = player.getPersistentData().getCompound("MDKCollectorStyle");
            check(data.getString("Effect").equals("notes")
                            && player.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get()) == funds[0]-12,
                    "The red filter sells an ordinary effect and equips it exactly once");
            player.getPersistentData().put("MDKCollectorStyle",saved[0]);
            for (int i=0;i<inventoryBefore.size();i++) player.getInventory().setItem(i,inventoryBefore.get(i));
            player.closeContainer();
            com.mdk.cosmetic.CollectorStyleNetwork.sync(player);
        });
        context.waitForScreen(null);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EFFECTS_CLIENT_OK");
    }

    private static void verifyAutosmelt(LegacyClientContext context, LegacyClientContext.World world) {
        var pos = new BlockPos(30,108,0);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            ((CollectorMemoryCoreBlockEntity)player.level().getBlockEntity(pos)).deposit(new ItemStack(Items.DARK_OAK_LOG,2));
        });
        clickLink(context,495,280);
        context.waitFor(client -> {
            var state = autocraftState(client);
            return state != null && state.smelt() && state.ready() && !(boolean)autocraftField(client,"catalogLoading");
        });
        clickLink(context,75,57);
        clickLink(context,47,56);
        typeLink(context,"Oak charcoal");
        clickLink(context,81,177);
        clickLink(context,25,56);
        typeLink(context,"minecraft:oak_log");
        clickLink(context,25,80);
        clickLink(context,122,173);
        context.runOnClient(client -> client.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE,0,0));
        typeLink(context,"2");
        clickLink(context,230,173);
        clickLink(context,217,177);
        context.waitFor(client -> autocraftState(client) != null && autocraftState(client).smeltUsed()==1);
        clickLink(context,54,80);
        context.waitFor(client -> autocraftState(client) != null && autocraftState(client).detail() != null);
        clickLink(context,218,58);
        context.waitFor(client -> {
            var state = autocraftState(client);
            if (state == null || state.detail() == null) return false;
            var step = state.detail().steps().getFirst();
            return step.status().equals("waiting") && net.minecraft.resources.ResourceLocation.withDefaultNamespace("oak_log").equals(step.ingredient())
                    && step.missing().stream().anyMatch(item -> item.is(Items.OAK_LOG));
        });
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            ((CollectorMemoryCoreBlockEntity)player.level().getBlockEntity(pos)).deposit(new ItemStack(Items.OAK_LOG,2));
        });
        context.waitFor(client -> {
            if (!(client.screen instanceof CollectorLinkScreen screen)) return false;
            var menu = screen.getMenu();
            return menu.smelterOpen() && menu.isSmelterRowLocked(0) && menu.getSmeltProgress(0)>0;
        });
        context.getInput().setCursorPos(0,0);
        context.runOnClient(client -> client.getToasts().clear());
        context.waitTicks(24);
        context.takeScreenshot("collector-autosmelting");
        context.waitFor(client -> autocraftState(client) != null && autocraftState(client).detail() != null
                && autocraftState(client).detail().status().equals("done"));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var core = (CollectorMemoryCoreBlockEntity)player.level().getBlockEntity(pos);
            check(com.mdk.cosmetic.CollectorMemoryAutomation.count(core,new ItemStack(Items.CHARCOAL))==2
                    && com.mdk.cosmetic.CollectorMemoryAutomation.count(core,new ItemStack(Items.OAK_LOG))==0
                    && com.mdk.cosmetic.CollectorMemoryAutomation.count(core,new ItemStack(Items.DARK_OAK_LOG))==2
                    && !core.smelter().autoLocked(0), "Autosmelting yields exact quantity and unlocks the native slots");
        });
        clickLink(context,268,37);
        clickLink(context,540,194);
        context.waitFor(client -> client.screen instanceof CollectorLinkScreen screen && !screen.getMenu().smelterOpen());
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_AUTOSMELT_CLIENT_OK");
    }

    static Object autocraftField(net.minecraft.client.Minecraft client, String field) {
        try {
            var holder = CollectorLinkScreen.class.getDeclaredField("autocraft");
            holder.setAccessible(true);
            var panel = holder.get(client.screen);
            var value = panel.getClass().getDeclaredField(field);
            value.setAccessible(true);
            return value.get(panel);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    static CollectorAutocraft.Snapshot autocraftState(net.minecraft.client.Minecraft client) {
        return (CollectorAutocraft.Snapshot)autocraftField(client, "snapshot");
    }

    private static void typeLink(LegacyClientContext context, String term) {
        context.runOnClient(client -> {
            for (int i = 0; i < term.length(); i++) client.screen.charTyped(term.charAt(i), 0);
        });
    }

    private static void clickLink(LegacyClientContext context, int x, int y) {
        context.runOnClient(client -> {
            var screen = (CollectorLinkScreen)client.screen;
            float scale = Math.max(.25F, Math.min(1F, Math.min((screen.width - 8F) / 606, (screen.height - 8F) / 308)));
            var mouseX = (Math.round((screen.width / scale - 606) / 2f) + x) * scale;
            var mouseY = (Math.round((screen.height / scale - 308) / 2f) + y) * scale;
            screen.mouseClicked(mouseX, mouseY, 0);
            screen.mouseReleased(mouseX, mouseY, 0);
        });
    }

    static void pointLink(LegacyClientContext context, int x, int y) {
        var point = context.computeOnClient(client -> {
            var screen = (CollectorLinkScreen)client.screen;
            float scale = Math.max(.25F, Math.min(1F, Math.min((screen.width - 8F) / 606, (screen.height - 8F) / 308)));
            double pixels = scale * client.getWindow().getGuiScale();
            return new double[] {(Math.round((screen.width / scale - 606) / 2f) + x) * pixels,
                    (Math.round((screen.height / scale - 308) / 2f) + y) * pixels};
        });
        context.getInput().setCursorPos(point[0], point[1]);
        context.waitTicks(2);
    }

    private static void place(net.minecraft.server.level.ServerPlayer player) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(POS), Direction.UP, POS.below(), false);
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static void use(net.minecraft.server.level.ServerPlayer player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -.5), Direction.NORTH, pos, false);
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static void selectHelperNode(net.minecraft.client.Minecraft client,int node){
        try{
            var overlayField=client.screen.getClass().getDeclaredField("helpers");
            overlayField.setAccessible(true);
            var overlay=overlayField.get(client.screen);
            var treeField=overlay.getClass().getDeclaredField("tree");
            treeField.setAccessible(true);
            var tree=treeField.get(overlay);
            var x=tree.getClass().getDeclaredMethod("x",int.class);
            var y=tree.getClass().getDeclaredMethod("y",int.class);
            x.setAccessible(true);
            y.setAccessible(true);
            clickEquipment(client,(int)x.invoke(tree,node),(int)y.invoke(tree,node));
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }

    private static void clickEquipment(net.minecraft.client.Minecraft client, int x, int y) {
        var screen = (com.mdk.cosmetic.client.CollectorEquipmentScreen) client.screen;
        int w = com.mdk.cosmetic.CollectorEquipmentMenu.WIDTH, h = com.mdk.cosmetic.CollectorEquipmentMenu.HEIGHT;
        float scale = Math.max(.25F, Math.min(1F, Math.min((screen.width - 12F) / w, (screen.height - 12F) / h)));
        double mouseX=(Math.round((screen.width/scale-w)/2)+x)*scale;
        double mouseY=(Math.round((screen.height/scale-h)/2)+y)*scale;
        screen.mouseClicked(mouseX,mouseY,0);
        screen.mouseReleased(mouseX,mouseY,0);
    }

    private static Object staticHelperField(String name){
        try{
            var field=com.mdk.cosmetic.client.CollectorHelpersClient.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
