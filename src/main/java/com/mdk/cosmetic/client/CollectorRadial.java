package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.CollectorCombatWheel;
import com.mdk.cosmetic.PedestalSkills;
import net.minecraft.world.entity.EquipmentSlot;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

public final class CollectorRadial {
    private static final KeyMapping.Category CATEGORY = CollectorEquipmentKeys.CATEGORY;
    private static final KeyMapping COMPANIONS=new KeyMapping("key.mdkcosmetic.helpers_wheel",InputConstants.Type.KEYBOARD,com.mojang.blaze3d.platform.InputConstants.KEY_H,CATEGORY);
    private record Entry(Component name,java.util.function.Supplier<ItemStack> icon,int color,BooleanSupplier enabled,Runnable activate,KeyMapping binding,int group,int sprite){}
    private static final List<Entry> HELPERS=new ArrayList<>();
    private static Component entryName(Entry entry){
        if(entry.group==0&&(entry.sprite==91||entry.sprite==92)){
            boolean stress=entry.sprite==91;
            return CollectorHelpersOverlay.tr((stress?"worker_auto_stress":"worker_auto_repair")
                    +(CollectorHelpersClient.local().getBooleanOr(stress?"WorkerAutoStress":"WorkerAutoRepair", false)?"_on":""));
        }
        return entry.name;
    }
    private static final List<KeyMapping> COMBAT_KEYS = new ArrayList<>();
    private static List<CombatWheelArt.Passive> passives = List.of();
    private static KeyMapping current;
    private static boolean upgraded, swordHeld, helpersHeld;
    private static List<Entry> options=List.of();
    private static final int OUTER_OPTIONS=25;
    private static final double INNER_THRESHOLD=48;
    private static double aimX,aimY;
    private static final double TAU=Math.PI*2;
    private CollectorRadial(){}

    public static void register(RegisterKeyMappingsEvent event){
        event.register(COMPANIONS);
        add("build_menu",Items.STRUCTURE_BLOCK,0,10,0,()->on(0),()->CollectorHelpersClient.quickBuilder=true);
        for(int i=0;i<8;i++){
            int power=i;
            var icon=i<7?HelperSkills.POWERS.get(i).offering():MDKCosmetic.GREED_ORB.get();
            add("mimic_ability_"+i,icon,1,6,i,()->on(1)&&HelperSkills.power(CollectorHelpersClient.local(),power)&&ready(power),()->{});
        }
        for(int i=0;i<6;i++){
            int form=i;var spec=HelperSkills.FORMS.get(i);
            add(CollectorHelpersOverlay.tr(i==5?"summon_warden":"form_named",spec.mob().getDescription()),
                    "form_"+i,spec.offering(),1,9,i,()->on(1)&&HelperSkills.form(CollectorHelpersClient.local(),form),()->{},HelperSkills.formNode(i));
        }
        add("recall_mimic",Items.LEAD,1,9,-1,()->CollectorHelpersClient.local().getBooleanOr("Away1", false),()->{});
        add("barrier",Items.SHIELD,2,7,0,()->on(2)&&ready("BarrierCooldown"),()->{});
        add("push",Items.WIND_CHARGE,2,7,1,()->on(2)&&HelperSkills.rank(CollectorHelpersClient.local(),2,1)>0&&ready("PushCooldown"),()->{});
        add("guard",Items.GOLDEN_CHESTPLATE,2,7,2,()->on(2)&&HelperSkills.has(CollectorHelpersClient.local(),2,49)&&!CollectorHelpersClient.local().getBooleanOr("Away2", false),()->{});
        add("recall_guard",Items.BELL,2,7,3,()->CollectorHelpersClient.local().getBooleanOr("Away2", false),()->{});
        add("guard_toggle",Items.GOLDEN_HORSE_ARMOR,2,7,4,()->on(2),()->{});
        add("fly_now",Items.ENDER_EYE,3,8,0,()->on(3),()->{});
        add("cargo_key",Items.CHEST,3,8,3,()->piloting()&&!spectral()&&CollectorHelpers.phantomSlots(CollectorHelpersClient.local())>0,()->{});
        add("interact_key",Items.LEVER,3,8,1,()->piloting()&&!spectral()&&HelperSkills.rank(CollectorHelpersClient.local(),3,2)>0,()->{});
        add("teleport_key",Items.ENDER_PEARL,3,8,2,()->piloting()&&!spectral()&&HelperSkills.has(CollectorHelpersClient.local(),3,49),()->{});
        add("worker_logging",Items.IRON_AXE,0,10,0,()->on(0)&&HelperSkills.has(CollectorHelpersClient.local(),0,80),
                ()->{CollectorHelpersClient.quickBuilder=false;CollectorHelpersClient.quickWorker=HelperWorkerPanel.LOGGING;},80);
        add("worker_mining",Items.IRON_PICKAXE,0,10,0,()->on(0)&&HelperSkills.has(CollectorHelpersClient.local(),0,60),
                ()->{CollectorHelpersClient.quickBuilder=false;CollectorHelpersClient.quickWorker=HelperWorkerPanel.MINING;},60);
        add("worker_auto_stress",Items.AMETHYST_SHARD,0,11,0,()->on(0)&&HelperSkills.has(CollectorHelpersClient.local(),0,91),()->{},91);
        add("worker_auto_repair",Items.ANVIL,0,11,1,()->on(0)&&HelperSkills.has(CollectorHelpersClient.local(),0,92),()->{},92);
        for(int i=8;i<=10;i++){
            int power=i;
            add("mimic_ability_"+i,HelperSkills.POWERS.get(i-1).offering(),1,6,i,
                    ()->on(1)&&HelperSkills.power(CollectorHelpersClient.local(),power)&&ready(power),()->{},HelperSkills.powerNode(i));
        }
        for(int i=6;i<HelperSkills.FORMS.size();i++){
            int form=i;
            var spec=HelperSkills.FORMS.get(i);
            add(CollectorHelpersOverlay.tr("form_named",spec.mob().getDescription()),"form_"+i,spec.offering(),1,9,i,
                    ()->on(1)&&HelperSkills.form(CollectorHelpersClient.local(),form),()->{},HelperSkills.formNode(i));
        }
        add("follow_guard",Items.LEAD,2,7,7,()->on(2)&&HelperSkills.has(CollectorHelpersClient.local(),2,60),()->{},60);
        add("spectral_flight",Items.PHANTOM_MEMBRANE,3,8,4,()->on(3)&&HelperSkills.has(CollectorHelpersClient.local(),3,60),()->{},60);
        add("creature_view",Items.SPYGLASS,3,8,5,()->piloting()&&HelperSkills.has(CollectorHelpersClient.local(),3,65),()->{},65);
        add("return_creature_view",Items.ENDER_EYE,3,8,6,()->CollectorHelpersClient.local().getBooleanOr("PhantomViewing", false),()->{},68);
        for(var entry:HELPERS)event.register(entry.binding);
        for (int i=1; i<=CollectorCombatWheel.SLOTS; i++) {
            var key = bind("sword_power_"+i);
            COMBAT_KEYS.add(key);
            event.register(key);
        }
    }

    private static List<Entry> combatEntries() {
        var player = Minecraft.getInstance().player;
        var entries = new ArrayList<Entry>(CollectorCombatWheel.SLOTS);
        for (int slot=0; slot<CollectorCombatWheel.SLOTS; slot++) {
            var choice = CollectorStyleClient.favorite(slot);
            int index = slot, rank = choice.rank(player);
            int color = switch (choice.ability) {
                case 2 -> 0xC88AFF; case 3 -> 0xF3CE6B; case 4 -> 0xFF885A; default -> 0x746C82;
            };
            entries.add(new Entry(choice.title(), () -> ItemStack.EMPTY, color, () -> rank>0 && CollectorStyleClient.cooldown(choice.ability)==0,
                    () -> CollectorStyleClient.send(CollectorCombatWheel.CAST,index), COMBAT_KEYS.get(slot), -1, -1));
        }
        return entries;
    }
    private static List<CombatWheelArt.Passive> passiveLines() {
        var player = Minecraft.getInstance().player;
        var lines = new ArrayList<CombatWheelArt.Passive>();
        for (var slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD)) {
            var item = player.getItemBySlot(slot);
            if (item.isEmpty()) continue;
            var powers = slot == EquipmentSlot.HEAD ? List.of(PedestalSkills.Skill.FEAR)
                    : List.of(PedestalSkills.Skill.ECHO, PedestalSkills.Skill.WAVE_RADIUS, PedestalSkills.Skill.WAVE_COUNT, PedestalSkills.Skill.WAVE_REACH);
            for (var skill : powers) {
                int rank = PedestalSkills.level(item, skill);
                if (rank > 0) lines.add(new CombatWheelArt.Passive(skill,slot,rank));
            }
        }
        return lines;
    }
    private static KeyMapping bind(String name){
        String key="key.mdkcosmetic.quick_"+name;
        return new KeyMapping(key,InputConstants.Type.KEYBOARD,InputConstants.UNKNOWN.getValue(),CATEGORY);
    }
    private static void add(String label,net.minecraft.world.item.Item item,int group,int action,int arg,BooleanSupplier condition,Runnable extra){
        int node=switch(action){
            case 6->HelperSkills.powerNode(arg);
            case 7->switch(arg){case 0->1;case 1->16;case 2->49;case 3->39;default->102;};
            case 8->switch(arg){case 1->29;case 2->49;case 3->16;default->0;};
            case 10->1;
            default->0;
        };
        add(label,item,group,action,arg,condition,extra,node);
    }
    private static void add(String label,net.minecraft.world.item.Item item,int group,int action,int arg,BooleanSupplier condition,Runnable extra,int node){
        add(CollectorHelpersOverlay.tr(label),label,item,group,action,arg,condition,extra,node);
    }
    private static void add(Component title,String key,net.minecraft.world.item.Item item,int group,int action,int arg,BooleanSupplier condition,Runnable extra,int sprite){
        HELPERS.add(new Entry(title,com.google.common.base.Suppliers.memoize(() -> new ItemStack(item)),CollectorHelpers.COLORS[group],condition,
                ()->{extra.run();CollectorHelpersClient.send(action,arg);},bind(key),group,sprite));
    }
    private static boolean on(int i){var tag=CollectorHelpersClient.local();return HelperSkills.has(tag,i,0)&&!tag.getBooleanOr("Hidden"+i, false);}
    private static boolean piloting(){return Minecraft.getInstance().getCameraEntity() instanceof com.mdk.cosmetic.CollectorHelperEntities.Phantom;}
    private static boolean spectral(){return CollectorHelpersClient.local().getBooleanOr("PhantomSpectral", false);}
    private static boolean ready(int power){return ready("MimicCooldown"+power);}
    private static boolean ready(String key){var level=Minecraft.getInstance().level;return level!=null && CollectorHelpersClient.local().getLongOr(key, 0L)<=level.getGameTime();}
    private static KeyMapping captured;
    private static int capturedCode;
    /** Wheel bindings own their press and repeats in-world. Other menus often share J or L. */
    public static boolean handleKey(long window, int key, int scan, int action) {
        var mc=Minecraft.getInstance();
        if(window!=mc.getWindow().handle()) return false;
        if(captured!=null && key==capturedCode) {
            if(action==com.mojang.blaze3d.platform.InputConstants.RELEASE) {
                captured.setDown(false);
                captured=null;
            }
            return true;
        }
        if(action!=com.mojang.blaze3d.platform.InputConstants.PRESS || captured!=null || mc.player==null || mc.gui.screen()!=null || !mc.isWindowActive()) return false;
        var sword=CollectorEquipmentKeys.SWORD_WHEEL;
        KeyMapping binding=matches(sword,key,scan)?sword:matches(COMPANIONS,key,scan)?COMPANIONS:null;
        if(binding==null) return false;
        captured=binding;
        capturedCode=key;
        binding.setDown(true);
        return true;
    }
    private static boolean matches(KeyMapping binding,int key,int scan) {
        return binding.matches(new net.minecraft.client.input.KeyEvent(key, scan, 0)) && binding.getKeyConflictContext().isActive()
                && binding.getKeyModifier().isActive(binding.getKeyConflictContext());
    }
    static void tick(){
        var mc=Minecraft.getInstance();
        if(mc.player!=null && !upgraded){
            upgraded=true;
            var marker=mc.gameDirectory.toPath().resolve("config/mdkcosmetic-helper-keys-v2");
            if(!java.nio.file.Files.exists(marker))try {
                var old=CollectorHelpersClient.PHANTOM;
                if(old.matches(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_H, 0, 0)) && old.getKeyModifier()==net.neoforged.neoforge.client.settings.KeyModifier.NONE){
                    old.setKey(InputConstants.UNKNOWN);KeyMapping.resetMapping();mc.options.save();
                }
                java.nio.file.Files.createDirectories(marker.getParent());java.nio.file.Files.writeString(marker,"phantom=unassigned\n");
            }catch(java.io.IOException error){org.slf4j.LoggerFactory.getLogger("mdkcosmetic").warn("Could not record Phantom key migration",error);}
        }
        boolean swordDown=CollectorEquipmentKeys.SWORD_WHEEL.isDown(), helpersDown=COMPANIONS.isDown();
        boolean swordPressed=swordDown && !swordHeld, helpersPressed=helpersDown && !helpersHeld;
        swordHeld=swordDown;helpersHeld=helpersDown;
        // GLFW repeat events accumulating while held must never reopen a released wheel.
        while(CollectorEquipmentKeys.SWORD_WHEEL.consumeClick()) {}
        while(COMPANIONS.consumeClick()) {}
        if(mc.player==null || !mc.isWindowActive()) {
            if(captured!=null) captured.setDown(false);
            captured=null;current=null;return;
        }
        if(mc.gui.screen()!=null){current=null;return;}
        if(current!=null){
            if(!current.isDown()){
                int choice=selected();var old=options;current=null;
                if(choice>=0 && old.get(choice).enabled.getAsBoolean())old.get(choice).activate.run();
            }
            return;
        }
        if (swordPressed && mc.options.keyShift.isDown() && !COMPANIONS.isDown()) {
            CollectorStyleClient.send(0,0);
            mc.gui.setScreen(new CombatWheelEditor());
            return;
        }
        if (helpersPressed || swordPressed) {
            current = helpersPressed ? COMPANIONS : CollectorEquipmentKeys.SWORD_WHEEL;
            options = current == COMPANIONS ? HELPERS : combatEntries();
            passives = current == COMPANIONS ? List.of() : passiveLines();
            aimX=aimY=0;
            if(current!=COMPANIONS)CollectorStyleClient.send(0,0);
            return;
        }
        for (var entry : HELPERS) if(entry.binding.consumeClick() && entry.enabled.getAsBoolean()) entry.activate.run();
        for (int i=0; i<COMBAT_KEYS.size(); i++) if(COMBAT_KEYS.get(i).consumeClick()) {
            var choice = CollectorStyleClient.favorite(i);
            if (choice.rank(mc.player)>0 && CollectorStyleClient.cooldown(choice.ability)==0)
                CollectorStyleClient.send(CollectorCombatWheel.CAST,i);
        }
    }
    public static boolean isOpen(){return current!=null;}
    public static KeyMapping companionBinding(){return COMPANIONS;}
    public static boolean move(double dx,double dy){
        if(current==null)return false;
        aimX+=dx*.48;aimY+=dy*.48;
        double radius=Math.hypot(aimX,aimY);
        if(radius>105){aimX*=105/radius;aimY*=105/radius;}
        return true;
    }
    private static double angle(){return (Math.atan2(aimY,aimX)+Math.PI/2+TAU)%TAU;}
    private static int selected(){
        double radius=Math.hypot(aimX,aimY);
        if(options.isEmpty()||radius<9)return -1;
        boolean nested=current==COMPANIONS&&options.size()>OUTER_OPTIONS;
        int start=nested&&radius<INNER_THRESHOLD?OUTER_OPTIONS:0;
        int count=start>0?options.size()-start:nested?OUTER_OPTIONS:options.size();
        return start+(int)Math.floor(angle()/TAU*count+.5)%count;
    }
    static void render(RenderGuiEvent.Post event){
        if(current==null||options.isEmpty())return;
        var g=event.getGuiGraphics();var mc=Minecraft.getInstance();
        int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight(),cx=w/2,cy=h/2;
        if (current != COMPANIONS) {
            g.pose().pushMatrix();
            g.nextStratum();
            CombatWheelArt.draw(g,w,h,selected(),passives);
            g.pose().popMatrix();
            return;
        }
        int outer=Math.min(169,Math.min(w,h)/2-14);
        if(outer<62)return;
        int selected=selected();
        g.fillGradient(0,0,w,h,0x88090913,0xB00B0814);
        if(current==COMPANIONS&&options.size()>OUTER_OPTIONS){
            int split=(int)(outer*.76);
            drawRing(g,cx,cy,split+4,outer,0,OUTER_OPTIONS,selected);
            drawRing(g,cx,cy,Math.max(27,(int)(outer*.52)),split,OUTER_OPTIONS,options.size()-OUTER_OPTIONS,selected);
        }else drawRing(g,cx,cy,Math.max(19,outer-40),outer,0,options.size(),selected);
        var name=selected<0?(current==COMPANIONS?CollectorHelpersOverlay.tr("abilities_title"):CollectorCombatWheel.label("title")):entryName(options.get(selected));
        g.centeredText(mc.font,name,cx,cy-10,0xFFF2E1FF);
        if(selected>=0){
            var entry=options.get(selected);
            String status=entry.enabled.getAsBoolean()?"wheel_release":entry.group==1&&entry.sprite==38&&!HelperSkills.form(CollectorHelpersClient.local(),5)
                    ?"warden_wheel_locked":"wheel_locked";
            g.centeredText(mc.font,CollectorHelpersOverlay.tr(status),cx,cy+7,0xFFCEB6DF);
        }
        else g.centeredText(mc.font,CollectorHelpersOverlay.tr(current==COMPANIONS?"wheel_rings":"wheel_move"),cx,cy+7,0xFFCEB6DF);
    }
    private static void drawRing(GuiGraphicsExtractor g,int cx,int cy,int inner,int outer,int start,int count,int selected){
        double step=TAU/count;
        int[] tints=new int[count];
        boolean[] usable=new boolean[count];
        for(int i=0;i<count;i++){
            var entry=options.get(start+i);
            usable[i]=entry.enabled.getAsBoolean();
            tints[i]=usable[i]?0xFF000000|entry.color:0xFF7B7586;
        }
        int glow=(int)(20+9*Math.sin(net.minecraft.util.Util.getMillis()/145D));
        for(int y=-outer;y<=outer;y++){
            int active=0,last=-outer;
            for(int x=-outer;x<=outer+1;x++){
                int color=0,distance=x*x+y*y;
                if(distance>=inner*inner&&distance<=outer*outer){
                    double a=(Math.atan2(y,x)+Math.PI/2+TAU)%TAU;
                    int slice=(int)Math.floor(a/step+.5)%count;
                    if(Math.abs(a/step-Math.rint(a/step))<.477){
                        boolean edge=distance>=(outer-2)*(outer-2)||distance<=(inner+2)*(inner+2);
                        color=edge?EquipmentResonanceTheme.mix(0xFF191522,tints[slice],usable[slice]?.78:.45):
                                EquipmentResonanceTheme.mix(0xEE181324,tints[slice],start+slice==selected?(usable[slice]?.58+glow/225D:.36):.18);
                    }
                }
                if(color!=active){
                    if(active!=0)g.fill(cx+last,cy+y,cx+x,cy+y+1,active);
                    last=x;active=color;
                }
            }
        }
        double radius=(outer+inner)/2.0;
        for(int i=0;i<count;i++){
            var entry=options.get(start+i);
            double a=i*step-Math.PI/2;
            int x=(int)(cx+Math.cos(a)*radius),y=(int)(cy+Math.sin(a)*radius);
            float scale=(float)Math.clamp(radius*step*.8/16,.45,1.42);
            g.pose().pushMatrix();g.pose().translate(x-8*scale,y-8*scale);g.pose().scale(scale,scale);
            if(entry.group>=0&&entry.sprite>=0)HelperSkillIcons.draw(g,entry.group,entry.sprite,0,0,16);
            else if (entry.icon.get().isEmpty()) g.centeredText(Minecraft.getInstance().font,Integer.toString(i+1),8,4,0xFFB2A7B7);
            else g.item(entry.icon.get(),0,0);
            if(!usable[i]){g.nextStratum();g.fill(0,0,16,16,0x9A31283D);}
            g.pose().popMatrix();
        }
    }
}
