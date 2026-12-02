package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorAutomationRegistry;
import com.mdk.cosmetic.CollectorTransferBlockEntity;
import com.mdk.cosmetic.CollectorMonitorBlock;
import com.mdk.cosmetic.CollectorMonitorBlockEntity;
import com.mdk.cosmetic.CollectorMonitorRegistry;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorMonitorScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

final class MonitorClientChecks {
    private static final BlockPos WEST_TILE = new BlockPos(86,160,42);
    private static final BlockPos ANCHOR = WEST_TILE.east(2);
    private static final BlockPos MEMORY = WEST_TILE.east(3).north();
    private static final BlockPos RECYCLER=WEST_TILE.west().north(2), IMPORT=WEST_TILE.west().north(3),
            EXPORT=WEST_TILE.east(3).north(2), EXCHANGE=WEST_TILE.east(3).north(3);
    private static final String COUNTER = "memory.count:minecraft:diamond";

    private MonitorClientChecks() {}

    static void run(LegacyClientContext context,LegacyClientContext.World world) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.closeContainer();
            player.setGameMode(GameType.CREATIVE);
            var level = player.serverLevel();
            var block = CollectorMonitorRegistry.BLOCK.get();
            var state = block.defaultBlockState().setValue(CollectorMonitorBlock.FACING,Direction.NORTH);
            for (int y=0;y<4;y++) for (int x=0;x<3;x++) {
                var at = WEST_TILE.east(x).above(y);
                level.getChunkAt(at);
                level.setBlockAndUpdate(at,state);
                block.setPlacedBy(level,at,state,player,ItemStack.EMPTY);
            }
            for (int x=-1;x<=3;x++) for (int z=-6;z<=0;z++)
                level.setBlockAndUpdate(WEST_TILE.offset(x,-1,z),Blocks.DEEPSLATE_TILES.defaultBlockState());
            level.setBlockAndUpdate(MEMORY,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());
            var memory = (CollectorMemoryCoreBlockEntity)level.getBlockEntity(MEMORY);
            check(memory != null && memory.deposit(new ItemStack(Items.DIAMOND,17)) == 17,"Memory accepts the initial diamonds");
            memory.access().placedBy(player);
            level.setBlockAndUpdate(RECYCLER,CollectorAutomationRegistry.RECYCLER.get().defaultBlockState());
            level.setBlockAndUpdate(IMPORT,CollectorAutomationRegistry.IMPORT.get().defaultBlockState());
            level.setBlockAndUpdate(EXPORT,CollectorAutomationRegistry.EXPORT.get().defaultBlockState());
            level.setBlockAndUpdate(EXCHANGE,MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState());
            ((CollectorTransferBlockEntity)level.getBlockEntity(IMPORT)).filter(0,new ItemStack(Items.EMERALD));
            ((CollectorTransferBlockEntity)level.getBlockEntity(EXPORT)).filter(0,new ItemStack(Items.DIAMOND));
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(WEST_TILE.getX()+1.5,WEST_TILE.getY(),WEST_TILE.getZ()-4.75,0,-4);
        });
        context.waitTicks(12);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var tile = (CollectorMonitorBlockEntity)player.serverLevel().getBlockEntity(WEST_TILE);
            var layout = tile.layout();
            check(layout.width()==3 && layout.height()==4 && layout.anchor().equals(ANCHOR),
                    "North-facing editor fixture assembles across twelve tiles");

            var previous = player.getMainHandItem();
            var heart = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get());
            try {
                player.setItemInHand(InteractionHand.MAIN_HAND,heart);
                for(var source : java.util.List.of(MEMORY,RECYCLER,IMPORT,EXPORT,EXCHANGE)) {
                    player.setShiftKeyDown(source.equals(IMPORT) || source.equals(EXPORT));
                    useBlock(player,source);
                    player.setShiftKeyDown(false);
                    useBlock(player,WEST_TILE);
                }
                var link = tile.resolvedAnchor().page().getCompound("Sources").getCompound("memory");
                check(link.hasUUID("Id") && link.getLong("Pos")==MEMORY.asLong(),
                        "Two Heart interactions link Memory to the whole monitor");
                check(player.getMainHandItem().is(heart.getItem()) && player.getMainHandItem().getCount()==1,
                        "Linking keeps the Heart in the player's hand");
                player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                useBlock(player,WEST_TILE);
            } finally {
                player.setItemInHand(InteractionHand.MAIN_HAND,previous);
            }
        });
        context.waitForScreen(CollectorMonitorScreen.class);
        context.runOnClient(client -> {
            client.getToasts().clear();
            click(client,35,109);
            type(client,"Хранилище");
            click(client,33,84);
            click(client,84,126);
            click(client,226,84);
            key(client,GLFW.GLFW_KEY_END);
            key(client,GLFW.GLFW_KEY_ENTER);
            click(client,206,84);
            type(client,"Важное обычное");
            key(client,GLFW.GLFW_KEY_HOME);
            for (int i=0;i<6;i++) key(client,GLFW.GLFW_KEY_RIGHT,GLFW.GLFW_MOD_SHIFT);
            click(client,161,84);
        });
        context.waitTicks(4);
        context.takeScreenshot("collector-monitor-palette");
        context.runOnClient(client -> {
            click(client,154,185);
            type(client,"#EC5467");
            key(client,GLFW.GLFW_KEY_ENTER);
            click(client,80,84);
            click(client,100,84);
            click(client,120,84);
            click(client,140,84);
            click(client,184,84);
            click(client,291,130);
            key(client,GLFW.GLFW_KEY_ENTER);
            key(client,GLFW.GLFW_KEY_END);
            key(client,GLFW.GLFW_KEY_ENTER);
            click(client,286,84);
            type(client,"Проверить склад");
            key(client,GLFW.GLFW_KEY_ENTER);
            type(client,"Сверить остаток");
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            type(client,"Продолжение без номера");
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            click(client,306,84);
            click(client,253,138);
            click(client,218,254);
            key(client,GLFW.GLFW_KEY_TAB);
            click(client,301,254);
            click(client,58,254);
            click(client,137,254);
            key(client,GLFW.GLFW_KEY_TAB,GLFW.GLFW_MOD_SHIFT);
            key(client,GLFW.GLFW_KEY_TAB,GLFW.GLFW_MOD_SHIFT);
            type(client,"Заменить");
            key(client,GLFW.GLFW_KEY_A,GLFW.GLFW_MOD_CONTROL);
            type(client,"Ресурс");
            key(client,GLFW.GLFW_KEY_TAB);
            type(client,"Остаток");
            key(client,GLFW.GLFW_KEY_TAB);
            type(client,"Алмазы");
            click(client,266,84);
            key(client,GLFW.GLFW_KEY_TAB);
            click(client,174,44);
            click(client,483,138);
            type(client," ");
            click(client,174,44);
            click(client,483,174);
            click(client,286,84);
            key(client,GLFW.GLFW_KEY_ENTER);
            type(client,"Пересчёт");
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            type(client,"Проверено");
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            key(client,GLFW.GLFW_KEY_ENTER,GLFW.GLFW_MOD_SHIFT);
            type(client,"Готово");
            key(client,GLFW.GLFW_KEY_TAB);
            key(client,GLFW.GLFW_KEY_BACKSPACE);
            click(client,246,84);
            click(client,57,84);
            click(client,164,131);
            type(client,"Под таблицей");
            key(client,GLFW.GLFW_KEY_ENTER);
            click(client,328,84);
            String[] dataLines={
                "Склад {memory.types}",
                "Обмен {exchange.progress} {exchange.coin_progress} {exchange.connected}",
                "Утилизация {recycler.raw} {recycler.processed} {recycler.produced} {recycler.active}",
                "Вход {import.moved} {import.filter}",
                "Выход {export.moved} {export.filter}",
                "Доставщик {transfer.moved} {transfer.filter} {transfer.last} {transfer.buffer}",
                "Статус {transfer.status} {transfer.enabled} {transfer.linked} {transfer.blacklist} {transfer.exact} {transfer.redstone}"
            };
            for(String line:dataLines) {
                type(client,line);
                key(client,GLFW.GLFW_KEY_ENTER);
            }
            click(client,490,291);
        });
        waitForCount(context,17);
        String[] published=new String[1];
        world.getServer().runOnServer(server -> {
            var level=server.getPlayerList().getPlayers().getFirst().serverLevel();
            var tile=(CollectorMonitorBlockEntity)level.getBlockEntity(ANCHOR);
            var page=tile.page();
            published[0]=page.getString("Text");
            check(page.getBoolean("Rich") && published[0].contains("Ресурс\tОстаток\nАлмазы\t{"+COUNTER+"}"),
                    "Editable table and dynamic API text persist: "+published[0]);
            check(!page.contains("Video") && !page.contains("Mode"),"Monitor page contains only data");
            var rows=tile.frame().getList("Lines",Tag.TAG_COMPOUND);
            check(rows.getCompound(0).getInt("Heading")==1 && rows.getCompound(0).getInt("Align")==1,
                    "Heading shortcut and paragraph alignment apply together");
            var runs=rows.getCompound(1).getList("Segments",Tag.TAG_COMPOUND);
            check(runs.size()>=2 && runs.getCompound(0).getString("Text").equals("Важное")
                    && runs.getCompound(0).getInt("Color")==0xEC5467 && runs.getCompound(0).getInt("Background")==0xF6E59C
                    && runs.getCompound(0).getInt("Flags")==15 && !runs.getCompound(1).contains("Background")
                    && runs.getCompound(1).getInt("Color")!=0xEC5467,
                    "Color, background and typography apply only to the selected word: "+runs);
            check(rows.getCompound(2).getString("Prefix").equals("1. ") && rows.getCompound(3).getString("Prefix").equals("2. "),
                    "Numbering increments through a list");
            var tables=rows.stream().map(entry->(net.minecraft.nbt.CompoundTag)entry)
                    .filter(row->row.contains("Cells")).toList();
            check(tables.size()==2,"Table row and column edits keep a 2×2 structure");
            var headings=tables.get(0).getList("Cells",Tag.TAG_COMPOUND);
            var values=tables.get(1).getList("Cells",Tag.TAG_COMPOUND);
            var details=values.getCompound(1).getList("CellLines",Tag.TAG_COMPOUND);
            check(headings.size()==2 && values.size()==2 && headings.getCompound(1).getString("Text").equals("Остаток")
                    && values.getCompound(1).getString("Item").equals("minecraft:diamond"),"Cell-only selection, data and icon");
            check(values.getCompound(0).getString("Prefix").equals("• ") && details.size()==4
                    && details.getCompound(1).getString("Prefix").equals("2. ") && details.getCompound(2).getString("Prefix").isEmpty()
                    && details.getCompound(3).getString("Text").equals("Готово"),"Cell list, soft break and exit");
            check(rows.stream().map(entry->(net.minecraft.nbt.CompoundTag)entry).anyMatch(row->row.getString("Text").equals("Под таблицей")
                    && row.getInt("Align")==2 && row.getInt("Size")==16),
                    "Backspace cannot erase the writing area below the table");
            var sources=tile.frame().getCompound("Values");
            check(sources.getAllKeys().size()==23 && sources.getString("import.filter").equals("minecraft:emerald")
                    && sources.getString("export.filter").equals("minecraft:diamond")
                    && sources.getString("exchange.progress").equals("0") && sources.getString("recycler.processed").equals("0"),
                    "Every monitor API is tried against linked live blocks: "+sources);
            var memory=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(MEMORY);
            check(memory.deposit(new ItemStack(Items.DIAMOND,8))==8,"Memory accepts the next deposit");
        });
        waitForCount(context,25);
        context.takeScreenshot("collector-monitor-editor");
        context.getInput().resizeWindow(750,540);
        context.takeScreenshot("collector-monitor-adaptive");
        context.getInput().resizeWindow(1280,800);
        context.runOnClient(client -> client.setScreen(null));
        world.getServer().runOnServer(server -> {
            var player=server.getPlayerList().getPlayers().getFirst();
            var tile=(CollectorMonitorBlockEntity)player.serverLevel().getBlockEntity(WEST_TILE.above());
            check(tile.page().getString("Text").equals(published[0]),"The shared page survives closing the editor");
            useBlock(player,WEST_TILE);
        });
        context.waitForScreen(CollectorMonitorScreen.class);
        waitForCount(context,25);
        context.runOnClient(client -> {
            client.setScreen(null);
            client.options.hideGui=true;
        });
        context.waitTicks(4);
        context.takeScreenshot("collector-monitor-wall");
        context.runOnClient(client -> client.options.hideGui=false);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MONITOR_CLIENT_OK");
    }

    private static void useBlock(ServerPlayer player,BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0,0,-.5),Direction.NORTH,pos,false);
        check(player.gameMode.useItemOn(player,player.serverLevel(),player.getMainHandItem(),InteractionHand.MAIN_HAND,hit)
                .consumesAction(),"The server handles right-click at "+pos);
    }

    private static void waitForCount(LegacyClientContext context,int count) {
        waitForFrame(context,tile -> Integer.toString(count).equals(tile.frame().getCompound("Values").getString(COUNTER)),
                "live diamond count "+count);
    }

    private static void waitForFrame(LegacyClientContext context,
            java.util.function.Predicate<CollectorMonitorBlockEntity> ready,String expected) {
        for (int tick=0;tick<80;tick++) {
            if (context.computeOnClient(client -> client.level.getBlockEntity(ANCHOR) instanceof CollectorMonitorBlockEntity tile
                    && ready.test(tile))) return;
            context.waitTick();
        }
        throw new AssertionError("The client monitor never displayed "+expected);
    }

    private static void key(Minecraft client,int key) {
        key(client,key,0);
    }

    private static void key(Minecraft client,int key,int mods) {
        check(client.screen.keyPressed(key,0,mods),"Editor accepts key "+key);
    }

    private static void type(Minecraft client,String value) {
        for (int i=0;i<value.length();i++) check(client.screen.charTyped(value.charAt(i),0),"Editor accepts character "+i);
    }

    private static void click(Minecraft client,int x,int y) {
        var screen = client.screen;
        float scale = Math.max(.20F,Math.min(1F,Math.min((screen.width-8F)/574,(screen.height-8F)/316)));
        int left = Math.round((screen.width/scale-574)/2);
        int top = Math.round((screen.height/scale-316)/2);
        double px = (left+x)*scale, py = (top+y)*scale;
        check(screen.mouseClicked(px,py,0),"Monitor control at "+x+","+y+" accepts input");
        screen.mouseReleased(px,py,0);
    }

    private static void check(boolean condition,String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
