package com.mdk.cosmetic.client;

import com.google.gson.*;
import com.mdk.cosmetic.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** The settings tab edits the server document; export writes a portable JSON and copies it to the clipboard. */
public final class CollectorAdminSettingsPanel {
    private static CollectorAdminSettingsPanel active;
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final int ROWS=8,ROW=17;
    private final EquipmentResonanceTheme theme;
    private final int menu;
    private final EditBox search,value;
    private JsonObject document=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();
    private int category,offset;
    private String selected="ship.maximum_blocks",currency="coin",status="loading",filter="";
    private List<String> entries=List.of();
    private boolean dragging;
    private CollectorAdminSettingsPanel(EquipmentResonanceTheme theme,int menu){
        this.theme=theme;this.menu=menu;
        var font=Minecraft.getInstance().font;
        search=new EditBox(font,35,86,207,12,tr("search"));search.setBordered(false);search.setMaxLength(80);search.setHint(tr("search"));
        value=new EditBox(font,286,135,172,12,tr("value"));value.setBordered(false);value.setMaxLength(24);
        search.setResponder(text->{
            offset=0;
            rebuild();
            if (!entries.contains(selected)) {
                boolean focused = search.isFocused();
                select(entries.isEmpty() ? "" : entries.getFirst());
                search.setFocused(focused);
            }
        });rebuild();select(selected);
    }
    static CollectorAdminSettingsPanel open(EquipmentResonanceTheme theme){
        var player=Minecraft.getInstance().player;
        active=new CollectorAdminSettingsPanel(theme,player.containerMenu.containerId);
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorGameSettings.Request(active.menu,false,""));return active;
    }
    public static void receive(CollectorGameSettings.Snapshot packet){
        if(active==null || packet.menu()!=active.menu)return;
        try{active.document=JsonParser.parseString(packet.json()).getAsJsonObject();active.status=packet.status();active.rebuild();
            active.select(active.entries.contains(active.selected) ? active.selected : active.entries.isEmpty() ? "" : active.entries.getFirst());}
        catch(RuntimeException ignored){active.status="invalid";}
    }
    private static Component tr(String key,Object... arguments){return Component.translatable("screen.mdkcosmetic.admin.settings."+key,arguments);}
    private void rebuild(){
        filter=search.getValue().strip().toLowerCase(Locale.ROOT);
        var all=new ArrayList<String>();
        if(category==0)for(var key:CollectorGameSettings.KEYS)all.add(key.path());
        else for(int i=0;i<CollectorOffers.COUNT;i++)if(category==1?CollectorOffers.baseCost(i)>0:CollectorRoulette.eligible(i))all.add(CollectorOffers.id(i));
        entries=all.stream().filter(key->filter.isEmpty()||key.toLowerCase(Locale.ROOT).contains(filter)||label(key).getString().toLowerCase(Locale.ROOT).contains(filter)).toList();
        offset=Math.clamp(offset,0,Math.max(0,entries.size()-ROWS));
    }
    private Component label(String key){
        if(category==0)return tr("key."+key);
        int offer=CollectorOffers.indexOfId(key);return offer<0?Component.literal(key):new ItemStack(CollectorOffers.product(offer)).getHoverName();
    }
    private JsonObject overrides(){String key=category==1?"shop_prices":"roulette_percent";return document.getAsJsonObject(key);}
    private void select(String key){
        selected=key;search.setFocused(false);value.setFocused(false);
        if (key.isEmpty()) { value.setValue(""); return; }
        if(category==0){value.setValue(document.has(key)?document.get(key).getAsString():"");return;}
        int offer=CollectorOffers.indexOfId(key);if(offer<0)return;
        if(category==1){
            if(overrides().has(key)){var data=overrides().getAsJsonObject(key);value.setValue(data.get("amount").getAsString());currency=data.get("currency").getAsString();}
            else{double price=Math.ceil(CollectorOffers.baseCost(offer)*document.get("economy.shop_multiplier").getAsDouble());
                boolean purified=CollectorOffers.basePurifiedPrice(offer);if(!purified&&price>64){purified=true;price=Math.ceil(price/64);}
                value.setValue(Integer.toString((int)Math.clamp(price,1,64)));currency=purified?"purified":"coin";}
        }else value.setValue(overrides().has(key)?overrides().get(key).getAsString():String.format(Locale.ROOT,"%.8f",CollectorRoulette.baseChance(offer,false)));
    }
    void render(GuiGraphicsExtractor g,int mx,int my,double time){
        var font=Minecraft.getInstance().font;
        for(int index=0;index<3;index++)button(g,25+index*151,55,145,19,tr("category_"+index),mx,my,time,index==category);
        theme.panel(g,25,80,238,172);theme.panel(g,270,80,205,172);
        field(g,search,31,83,217,19);search.extractRenderState(g,mx,my,0);
        for(int row=0;row<ROWS;row++){
            int i=offset+row;if(i>=entries.size())break;String key=entries.get(i);int y=108+row*ROW;
            theme.button(g,31,y,214,16,key.equals(selected),mx>=31&&mx<245&&my>=y&&my<y+16,time);
            int textX=36;
            if(category!=0){int offer=CollectorOffers.indexOfId(key);g.item(new ItemStack(CollectorOffers.product(offer)),34,y);textX=54;}
            g.text(font,font.plainSubstrByWidth(label(key).getString(),238-textX),textX,y+4,0xFFE7F1FA,false);
        }
        if (entries.isEmpty()) g.text(font,tr("no_matches"),36,111,0xFFA8BECD,false);
        g.fill(251,108,257,244,0xFF0B111B);int max=Math.max(0,entries.size()-ROWS);
        int thumb=Math.max(17,136*ROWS/Math.max(ROWS,entries.size()));int y=108+(max==0?0:(136-thumb)*offset/max);
        g.fill(251,y,257,y+thumb,theme.accent());
        if (!selected.isEmpty()) renderSelection(g,mx,my,time);
        g.text(font,font.plainSubstrByWidth(tr("status_"+status).getString(),450),25,255,status.equals("invalid")||status.equals("file_error")?0xFFFF9A92:0xFFA8BECD,false);
        button(g,25,272,100,18,tr("save"),mx,my,time,false);button(g,131,272,100,18,tr("reload"),mx,my,time,false);
        button(g,237,272,113,18,tr("export"),mx,my,time,false);button(g,356,272,119,18,tr("import"),mx,my,time,false);
        if(my>=272&&my<290 && mx>=237)g.setTooltipForNextFrame(font,font.split(tr(mx<350?"export_help":"import_help",file().toString()),420),mx,my);
    }
    private void renderSelection(GuiGraphicsExtractor g,int mx,int my,double time) {
        var font=Minecraft.getInstance().font;
        var lines=font.split(label(selected),178);for(int i=0;i<Math.min(2,lines.size());i++)g.text(font,lines.get(i),282,88+i*11,0xFFEAF5FF,false);
        g.text(font,tr(category==2?"percent":"value"),282,118,0xFFABC2D5,false);
        field(g,value,281,131,183,20);value.extractRenderState(g,mx,my,0);
        if(category==1)button(g,282,157,181,18,tr("currency_"+currency),mx,my,time,false);
        else if(category==0){
            var key=CollectorGameSettings.KEYS.stream().filter(k->k.path().equals(selected)).findFirst();
            if(key.isPresent())g.text(font,font.plainSubstrByWidth(tr("range",number(key.get().minimum()),number(key.get().maximum())).getString(),180),282,162,0xFF819BAF,false);
        }
        else if(category==2){var help=font.split(tr("odds_help"),180);for(int i=0;i<Math.min(2,help.size());i++)g.text(font,help.get(i),282,157+i*10,0xFF819BAF,false);}
        button(g,282,183,181,18,tr("set"),mx,my,time,false);
        button(g,282,207,181,18,tr("reset_entry"),mx,my,time,false);
        g.text(font,font.plainSubstrByWidth(selected,181),282,237,0xFF71899D,false);
    }
    private static String number(double number){return number==Math.rint(number)?Long.toString((long)number):Double.toString(number);}
    private void field(GuiGraphicsExtractor g,EditBox input,int x,int y,int w,int h){g.fill(x,y,x+w,y+h,0xFF0C1420);g.outline(x,y,w,h,input.isFocused()?theme.accent():0xFF42576C);}
    private void button(GuiGraphicsExtractor g,int x,int y,int w,int h,Component label,int mx,int my,double time,boolean selected){
        theme.button(g,x,y,w,h,selected,mx>=x&&mx<x+w&&my>=y&&my<y+h,time);
        var font=Minecraft.getInstance().font;g.centeredText(font,font.plainSubstrByWidth(label.getString(),w-8),x+w/2,y+(h-9)/2+1,0xFFEAF4FF);
    }
    boolean click(double x,double y,int button){
        if(button!=0)return true;
        search.setFocused(x>=31&&x<248&&y>=83&&y<102);value.setFocused(!selected.isEmpty()&&x>=281&&x<464&&y>=131&&y<151);
        if(search.isFocused()){search.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);return true;}if(value.isFocused()){value.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);return true;}
        if(y>=55&&y<74&&x>=25&&x<473){category=Math.clamp((int)((x-25)/151),0,2);offset=0;rebuild();select(entries.isEmpty()?"":entries.getFirst());return true;}
        if(x>=251&&x<258&&y>=108&&y<244){dragging=true;seek(y);return true;}
        if(x>=31&&x<245&&y>=108&&y<244){int index=offset+(int)((y-108)/ROW);if(index<entries.size())select(entries.get(index));return true;}
        if(!selected.isEmpty()&&x>=282&&x<463){
            if(y>=157&&y<175&&category==1){currency=switch(currency){case "coin"->"purified";case "purified"->"shard";default->"coin";};return true;}
            if(y>=183&&y<201){set();return true;}
            if(y>=207&&y<225){if(category==0){var defaults=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();document.add(selected,defaults.get(selected));}else overrides().remove(selected);select(selected);status="draft";return true;}
        }
        if(y>=272&&y<290){
            if(x>=25&&x<125)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorGameSettings.Request(menu,true,GSON.toJson(document)));
            else if(x>=131&&x<231)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorGameSettings.Request(menu,false,""));
            else if(x>=237&&x<350)exportJson();else if(x>=356&&x<475)importJson();
        }
        return true;
    }
    private void set(){
        try{
            double amount=Double.parseDouble(value.getValue().strip());if(!Double.isFinite(amount))throw new IllegalArgumentException();
            if(category==0){var key=CollectorGameSettings.KEYS.stream().filter(k->k.path().equals(selected)).findFirst().orElseThrow();if(amount<key.minimum()||amount>key.maximum()||key.integer()&&amount!=Math.rint(amount))throw new IllegalArgumentException();document.addProperty(selected,key.integer()?(Number)(int)amount:amount);}
            else if(category==1){if(amount<1||amount>64||amount!=Math.rint(amount))throw new IllegalArgumentException();var price=new JsonObject();price.addProperty("amount",(int)amount);price.addProperty("currency",currency);overrides().add(selected,price);}
            else {if(amount<0||amount>100)throw new IllegalArgumentException();overrides().addProperty(selected,amount);}
            status="draft";
        }catch(RuntimeException invalid){status="invalid";}
    }
    private static Path file(){return Minecraft.getInstance().gameDirectory.toPath().resolve("config/mdkcosmetic/collector-game-settings.json");}
    private void exportJson(){
        try{String json=GSON.toJson(document);Minecraft.getInstance().keyboardHandler.setClipboard(json);Path path=file();Files.createDirectories(path.getParent());Files.writeString(path,json,StandardCharsets.UTF_8);status="exported";}
        catch(Exception invalid){status="file_error";}
    }
    private void importJson(){
        try{if((com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT) || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT))&&Files.size(file())>CollectorGameSettings.MAX_JSON)throw new IllegalArgumentException();
            String json=(com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT) || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT))?Files.readString(file(),StandardCharsets.UTF_8):Minecraft.getInstance().keyboardHandler.getClipboard();
            if(json.length()>CollectorGameSettings.MAX_JSON)throw new IllegalArgumentException();
            JsonParser.parseString(json).getAsJsonObject();net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorGameSettings.Request(menu,true,json));status="loading";
        }catch(Exception invalid){status="file_error";}
    }
    boolean key(int key,int scan,int modifiers){if(search.isFocused())search.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,modifiers));else if(value.isFocused())value.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,modifiers));return true;}
    boolean type(char letter,int modifiers){if(search.isFocused())search.charTyped(new net.minecraft.client.input.CharacterEvent(letter));else if(value.isFocused())value.charTyped(new net.minecraft.client.input.CharacterEvent(letter));return true;}
    boolean scroll(double dy){offset=Math.clamp(offset-(int)Math.signum(dy)*3,0,Math.max(0,entries.size()-ROWS));return true;}
    boolean drag(double y){if(dragging)seek(y);return true;}
    boolean release(){dragging=false;return true;}
    private void seek(double y){offset=(int)Math.round(Math.clamp((y-108)/136D,0,1)*Math.max(0,entries.size()-ROWS));}
}
