package com.mdk.cosmetic.gametest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.slf4j.LoggerFactory;

/** Client-only startup check, supplied solely by the separate integration-test mod. */
public final class ClientStartupSmoke implements ClientModInitializer {
    @Override public void onInitializeClient(){
        if(!Boolean.getBoolean("mdkcosmetic.clientSmoke"))return;
        int[] readyTicks={0}, phase={0}, worldTicks={0}, elapsed={0};
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            if (++elapsed[0] > 2400) throw new AssertionError("Client check stalled during phase "+phase[0]);
            if(phase[0]==1) {
                if(client.level==null||client.player==null||client.getSingleplayerServer()==null||client.screen!=null
                        ||++worldTicks[0]<40)return;
                client.setScreen(new PauseScreen(true));
                phase[0]=2;
                return;
            }
            if(phase[0]==2) {
                String title=I18n.get("screen.mdkcosmetic.wiki");
                var button=client.screen.children().stream().filter(AbstractWidget.class::isInstance)
                        .map(AbstractWidget.class::cast).filter(child->child.getMessage().getString().equals(title))
                        .findFirst().orElseThrow(()->new AssertionError("Pause-menu wiki button missing"));
                if(!button.mouseClicked(button.getX()+button.getWidth()/2.0,button.getY()+button.getHeight()/2.0,0))
                    throw new AssertionError("Pause-menu wiki button did not receive the click");
                phase[0]=3;
                return;
            }
            if(phase[0]==3) {
                if(!(client.screen instanceof com.mdk.cosmetic.client.CollectorWikiScreen))
                    throw new AssertionError("Pressing the wiki button did not open the wiki");
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FABRIC_WORLD_WIKI_OK");
                client.stop();
                phase[0]=4;
                return;
            }
            if(phase[0]!=0||client.getOverlay()!=null||client.screen==null||++readyTicks[0]<20)return;
            client.options.pauseOnLostFocus=false;
            if(!(client.screen instanceof TitleScreen))client.setScreen(new TitleScreen());
            int checked=0;
            var missing=client.getModelManager().getMissingModel();
            for(var item:BuiltInRegistries.ITEM){
                var id=BuiltInRegistries.ITEM.getKey(item);
                if(!id.getNamespace().equals("mdkcosmetic"))continue;
                var model=client.getItemRenderer().getModel(new ItemStack(item),null,null,0);
                if(model==missing)throw new AssertionError("Missing baked item model: "+id);
                checked++;
            }
            var random = net.minecraft.util.RandomSource.create(42);
            for (String name : java.util.List.of("collector_sword", "collector_sword_t1", "collector_sword_t2", "collector_sword_t3",
                    "collector_sword_t4", "collector_soul", "collector_memory", "collector_backpack_link_key", "power_essence",
                    "charged_power_essence", "purified_collector_coin")) {
                var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "item/" + name);
                var model = client.getModelManager().getModel(com.mdk.cosmetic.platform.client.ContextualModel.standalone(id));
                if (model == null || model.getQuads(null, null, random).size() < 20
                        || model.getParticleIcon() == missing.getParticleIcon())
                    throw new AssertionError("Missing Wavefront geometry: " + id);
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_OBJ_MODELS_OK: 11 models include textured quads");
            if (checked != 557) throw new AssertionError("Expected 557 registered item models, observed " + checked);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CLIENT_SMOKE_OK: {} item models, entity renderers, armor models and client mixins initialized",checked);
            String world="MDK Fabric release check "+System.currentTimeMillis();
            phase[0]=1;
            client.createWorldOpenFlows().createFreshLevel(world,
                    new LevelSettings(world,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(42L,false,false),
                    registries->registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions(),new TitleScreen());
        });
    }
}
