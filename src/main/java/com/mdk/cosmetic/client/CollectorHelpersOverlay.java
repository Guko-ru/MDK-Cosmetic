package com.mdk.cosmetic.client;



import com.mdk.cosmetic.CollectorBuildJobs;

import com.mdk.cosmetic.CollectorHelpers;

import com.mdk.cosmetic.HelperSkills;

import java.nio.file.Path;

import java.util.List;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.core.BlockPos;

import net.minecraft.network.chat.Component;

import net.minecraft.world.item.ItemStack;



final class CollectorHelpersOverlay {

    private final EquipmentResonanceTheme theme;

    private final HelperWorkerPanel worker;

    boolean open;

    private int branch, rotation, materialOffset;

    private boolean abilities, choosing;

    private static final int PICK_X=86, PICK_Y=94, PICK_W=328, PICK_H=120;

    private static final int CARD_Y=PICK_Y+39, CARD_W=146, CARD_H=64;

    private final HelperSkillTree tree=new HelperSkillTree();

    private boolean building, clear=true, ignore=true, pathFocus, history, showLog=true;

    private int historyId, confirmDelete, configuredJob=-1;

    private boolean newDraft;

    private List<CollectorBuildJobs.Cell> draft=List.of();

    private String path="", note="";

    private java.util.Map<String,Integer> materials=java.util.Map.of();

    static List<CollectorBuildJobs.Cell> schematic=List.of();

    static BlockPos anchor;

    static boolean projection;

    static int angle;

    static Object dimension;

    static void clearDraft(){anchor=null;schematic=List.of();projection=false;angle=0;dimension=null;}

    CollectorHelpersOverlay(EquipmentResonanceTheme theme){this.theme=theme;this.worker=new HelperWorkerPanel(theme);}

    static Component tr(String key,Object... args){return Component.translatable("screen.mdkcosmetic.helpers."+key,args);}

    void openBuild(){branch=0;show(true);building=true;}

    void openWorker(int mode){branch=0;show(true);worker.open(mode);}

    void choose(){

        choosing=true;

        open=true;

        worker.close();

        tree.release();

    }

    void show(boolean abilities){choosing=false;worker.close();this.abilities=abilities;open=true;building=false;history=false;pathFocus=false;CollectorHelpersClient.send(0,0);}

    private void button(GuiGraphicsExtractor g,int x,int y,int w,int h,String key,boolean active,Object... args){

        CollectorStyleOverlay.button(g,x,y,w,h,tr(key,args),theme.accent(),active);

    }

    private static void text(GuiGraphicsExtractor g,Component text,int x,int y,int color){

        g.text(Minecraft.getInstance().font,text,x,y,color,false);

    }

    void render(GuiGraphicsExtractor g,int left,int top,int mouseX,int mouseY){

        if(!open)return;

        g.pose().pushMatrix();g.nextStratum(); g.pose().translate(left, top);

        if(choosing){

            renderChoice(g,mouseX-left,mouseY-top);

            g.pose().popMatrix();

            return;

        }

        g.fill(0,0,500,308,0xF3090814);

        theme.background(g,10,10,480,288,net.minecraft.util.Util.getMillis()/1000D);

        g.outline(10,10,480,288,theme.accent());

        text(g,tr(abilities?"abilities_title":"skills_title"),24,22,0xFFF0E7FF);

        button(g,451,15,26,20,"close",false);

        if(worker.isOpen()){

            worker.render(g,mouseX-left,mouseY-top);

            g.pose().popMatrix();return;

        }

        if(building){

            applyRestored();

            if(history)renderHistory(g,mouseX-left,mouseY-top);else renderBuild(g);

            g.pose().popMatrix();return;

        }

        var data=CollectorHelpersClient.local();

        int mx=mouseX-left,my=mouseY-top;

        for(int i=0;i<4;i++){

            int color=0xFF000000|CollectorHelpers.COLORS[i];

            CollectorStyleOverlay.button(g,22+i*114,42,108,24,tr(CollectorHelpers.BRANCHES[i]),color,branch==i);

            HelperSkillIcons.draw(g,i,0,27+i*114,46,16);

        }

        if(abilities)renderAbilities(g,mx,my,data);

        else renderSkills(g,left,top,mx,my,data);

        g.pose().popMatrix();

    }

    private void renderChoice(GuiGraphicsExtractor g,int mouseX,int mouseY){

        g.fill(0,0,500,308,0xdd090d16);

        theme.background(g,PICK_X,PICK_Y,PICK_W,PICK_H,net.minecraft.util.Util.getMillis()/1000D);

        EquipmentResonanceTheme.frame(g,PICK_X,PICK_Y,PICK_W,PICK_H,theme.accent());

        text(g,tr("overview_entry"),PICK_X+13,PICK_Y+15,0xffedf2ff);

        button(g,PICK_X+PICK_W-31,PICK_Y+7,22,20,"close",false);

        var mc=Minecraft.getInstance();

        for(int i=0;i<2;i++){

            int x=PICK_X+12+i*157;

            int ink=hit(mouseX,mouseY,x,CARD_Y,CARD_W,CARD_H)?theme.accent():0xff655875;

            theme.panel(g,x,CARD_Y,CARD_W,CARD_H);

            EquipmentResonanceTheme.frame(g,x,CARD_Y,CARD_W,CARD_H,ink);

            HelperSkillIcons.draw(g,i*2,0,x+12,CARD_Y+10,20);

            text(g,tr(i==0?"skills_entry":"overview_abilities"),x+39,CARD_Y+17,0xffedf2ff);

            wrap(g,tr(i==0?"overview_train":"overview_manage"),x+12,CARD_Y+37,CARD_W-24,0xffadc0ce);

        }

    }



    private void wrap(GuiGraphicsExtractor g,Component value,int x,int y,int width,int color){

        var font=Minecraft.getInstance().font;

        for(var line:font.split(value,width)){g.text(font,line,x,y,color,false);y+=12;}

    }

    private void renderSkills(GuiGraphicsExtractor g,int left,int top,int mx,int my,net.minecraft.nbt.CompoundTag data){

        tree.draw(g,left,top,mx,my,data);

        theme.panel(g,326,79,152,185);

        int node=tree.selected<0?tree.hovered(mx,my):tree.selected;

        int color=0xFF000000|CollectorHelpers.COLORS[branch];

        if(node>=0){

            HelperSkillIcons.draw(g,branch,node,335,87,29);

            wrap(g,HelperSkillTree.title(branch,node),371,89,98,color);

        }else wrap(g,tr("select_node"),335,90,134,color);

        wrap(g,HelperSkillTree.detail(branch,node,data),335,125,134,0xFFDECDEB);

        clipped(g,tr("level",HelperSkills.count(data,branch),HelperSkills.visibleCount(data,branch),HelperSkills.total(branch)),335,244,134,0xFFB39AC8);

        int actual=tree.selected;

        if(actual>=0){

            if(HelperSkills.has(data,branch,actual))button(g,334,214,135,21,"skill_owned",false);

            else if(!HelperSkills.available(data,branch,actual)){

                int parent=HelperSkills.parent(branch,actual);

                int requiredLevel=HelperSkills.node(branch,actual).level();

                var reason=!data.getBooleanOr("Core",false)?tr("core_locked_hint")

                        :parent>=0&&!HelperSkills.has(data,branch,parent)?tr("prerequisite_hint",HelperSkillTree.title(branch,parent))

                        :tr("level_gate",requiredLevel);

                wrap(g,reason,335,180,134,0xFFBFA8CE);

                button(g,334,214,135,21,"skill_locked",false);

            }

            else {

                var spec=HelperSkills.node(branch,actual);

                int price=branch==1&&data.getIntOr("LegacyMimicCredit",0)>0?0:spec.shards();

                if(spec.mob()!=null){

                    var id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(spec.mob()).toString();

                    int kills=data.getCompoundOrEmpty("CreatureDefeats").getIntOr(id, 0);

                    if(spec.kills()==1&&CollectorHelpers.defeated(data,spec.mob()))kills=1;

                    clipped(g,tr("kill_progress",spec.mob().getDescription(),kills,spec.kills()),335,172,134,

                            kills>=spec.kills()?0xFFB7DCA5:0xFFF0A99E);

                }

                if(spec.item()!=null){

                    var stack=new ItemStack(spec.item(),spec.quantity());

                    g.item(stack,336,192);g.itemDecorations(Minecraft.getInstance().font,stack,336,192);

                    clipped(g,stack.getHoverName(),357,196,110,0xFFE5D1FC);

                }

                button(g,334,214,135,21,"skill_cost",true,price);

            }

        }

        String core=data.getBooleanOr("Core",false)?"core_ready":data.getBooleanOr("Key",false)?"core_offer":"core_key";

        button(g,22,270,188,19,core,!data.getBooleanOr("Core",false));

        text(g,tr("map_controls"),224,276,0xFFAF9CBF);

        button(g,411,270,67,19,"map_center",false);

    }

    private void renderAbilities(GuiGraphicsExtractor g,int mx,int my,net.minecraft.nbt.CompoundTag data){

        theme.panel(g,22,79,290,185);theme.panel(g,321,79,157,185);

        int rank=HelperSkills.count(data,branch);

        wrap(g,tr(CollectorHelpers.BRANCHES[branch]),331,90,135,0xFF000000|CollectorHelpers.COLORS[branch]);

        if(rank==0){wrap(g,tr("enable_first"),331,114,135,0xFFD5C0EA);return;}

        var rows=abilityRows(data);

        for(int i=abilityRow;i<Math.min(rows.size(),abilityRow+9);i++){

            var row=rows.get(i);int yy=86+(i-abilityRow)*18;

            CollectorStyleOverlay.button(g,29,yy,275,17,row.title,theme.accent(),row.active);

            if(hit(mx,my,29,yy,275,17))wrap(g,row.detail,331,116,135,0xFFE8D6F4);

        }

        button(g,326,270,151,19,data.getBooleanOr("Hidden"+branch,false)?"show":"hide",!data.getBooleanOr("Hidden"+branch,false));

    }

    private int abilityRow;

    private record Ability(Component title,Component detail,int action,int arg,boolean active){}

    private Ability ability(String label,String detail,int action,int arg,boolean active,Object... labelArgs){return new Ability(tr(label,labelArgs),tr(detail),action,arg,active);}

    private List<Ability> abilityRows(net.minecraft.nbt.CompoundTag tag){

        var rows=new java.util.ArrayList<Ability>();

        switch(branch){

            case 0 -> {

                rows.add(ability("build_menu","builder_action_desc",-1,0,true));

                rows.add(new Ability(HelperWorkerPanel.tr("logger"),HelperWorkerPanel.tr("logger_desc"),-2,

                        HelperWorkerPanel.LOGGING,com.mdk.cosmetic.HelperWorker.unlocked(tag,HelperWorkerPanel.LOGGING,0)));

                rows.add(new Ability(HelperWorkerPanel.tr("miner"),HelperWorkerPanel.tr("miner_desc"),-2,

                        HelperWorkerPanel.MINING,com.mdk.cosmetic.HelperWorker.unlocked(tag,HelperWorkerPanel.MINING,0)));

                rows.add(ability(tag.getBooleanOr("WorkerAutoStress",false)?"worker_auto_stress_on":"worker_auto_stress","worker_auto_stress_desc",11,0,HelperSkills.has(tag,0,91)));

                rows.add(ability(tag.getBooleanOr("WorkerAutoRepair",false)?"worker_auto_repair_on":"worker_auto_repair","worker_auto_repair_desc",11,1,HelperSkills.has(tag,0,92)));

            }

            case 1->{

                for(int i=0;i<=10;i++)if(HelperSkills.power(tag,i))rows.add(ability("mimic_ability_"+i,"power_desc_"+i,6,i,true));

                for(int i=0;i<HelperSkills.FORMS.size();i++)if(HelperSkills.form(tag,i))rows.add(ability(i==5?"summon_warden":"form_named",i==5?"mimic_form_5":i==4?"wolf_desc":"decoy_desc",9,i,true,HelperSkills.FORMS.get(i).mob().getDescription()));

                if(tag.getBooleanOr("Away1",false))rows.add(ability("recall_mimic","recall_mimic_desc",9,-1,true));

            }

            case 2->{

                rows.add(ability("barrier","barrier_desc",7,0,true));

                rows.add(ability("push","push_desc",7,1,HelperSkills.rank(tag,2,1)>0));

                rows.add(ability("guard","guard_desc",7,2,HelperSkills.has(tag,2,49)&&!tag.getBooleanOr("Away2",false)));

                rows.add(ability("recall_guard","recall_guard_desc",7,3,tag.getBooleanOr("Away2",false)));

                rows.add(ability(tag.getBooleanOr("GuardPassive",false)?"guard_passive":"guard_aggressive","guard_mode_desc",7,4,true));

                rows.add(ability("guard_minus","guard_radius_desc",7,5,CollectorHelpers.guardRadius(tag)>2,CollectorHelpers.guardRadius(tag)));

                rows.add(ability("guard_plus","guard_radius_desc",7,6,CollectorHelpers.guardRadius(tag)<CollectorHelpers.guardMaxRadius(tag),CollectorHelpers.guardRadius(tag)));

                rows.add(ability("follow_guard","follow_guard_desc",7,7,HelperSkills.has(tag,2,60)));

            }

            default->{

                rows.add(ability("fly_now","fly_desc",8,0,true));

                rows.add(ability("cargo_key","cargo_desc",0,0,false));

                rows.add(ability("interact_key","interact_desc",0,0,false));

                rows.add(ability("teleport_key","phantom_tp_desc",0,0,false));

                rows.add(ability("spectral_flight","spectral_flight_desc",8,4,HelperSkills.has(tag,3,60)));

                rows.add(ability("creature_view","creature_view_desc",0,0,false));

            }

        }

        return rows;

    }

    private void renderBuild(GuiGraphicsExtractor g){

        var mc=Minecraft.getInstance();

        var status=CollectorHelpersClient.job;

        if(configuredJob!=status.id()){

            configuredJob=status.id();

            if(!newDraft){clear=status.clear();ignore=status.ignore();}

        }

        text(g,tr("build_menu"),26,51,0xFFE6C7FB);

        button(g,358,44,115,19,"job_history",history);

        g.fill(24,67,376,91,0xFF100D1A);

        g.outline(24,67,352,24,pathFocus?theme.accent():0xFF544160);

        String display=path.isEmpty()?tr("path_hint").getString():path+(pathFocus?"_":"");

        while(mc.font.width(display)>340&&!display.isEmpty()) display=display.substring(1);

        text(g,Component.literal(display),30,75,0xFFE8D9F0);

        button(g,383,67,90,24,"load",true);

        button(g,24,102,106,21,"anchor",anchor!=null);

        button(g,136,102,104,21,"rotate",rotation!=0,rotation*90);

        button(g,246,102,109,21,"clear_obstacles",clear);

        button(g,361,102,112,21,"projection",projection);

        button(g,24,128,155,20,ignore?"ignore_unknown":"pause_unknown",ignore);

        var progress=CollectorHelpersClient.uploading()?tr("upload_progress",CollectorHelpersClient.uploadPercent()):

                tr("build_progress",status.total()==0?0:status.done()*100L/status.total(),status.done(),status.total());

        text(g,progress,193,134,0xFFD4B2F2);

        if(!newDraft&&!status.missing().isEmpty()){

            String[] reason=status.missing().split("\\n",-1);

            Component message=reason.length==3?CollectorBuildJobs.eventText(reason[0],reason[1],reason[2]):Component.literal(status.missing());

            clipped(g,message,25,154,425,0xFFFFB2B7);

        }

        else if(!note.isEmpty()) text(g,Component.literal(mc.font.plainSubstrByWidth(note,429)),25,154,0xFFD6C1E8);

        int shown=0;

        for(var entry:materials.entrySet().stream().skip(materialOffset).limit(12).toList()){

            int x=27+(shown/6)*221,y=170+(shown%6)*13;

            var id=net.minecraft.resources.Identifier.tryParse(entry.getKey());

            var item=id==null?net.minecraft.world.item.Items.AIR:net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);

            String line=mc.font.plainSubstrByWidth(item.getDefaultInstance().getHoverName().getString()+" × "+entry.getValue(),205);

            text(g,Component.literal(line),x,y,0xFFD0C2E0);shown++;

        }

        if(materials.size()>12)text(g,Component.literal((materialOffset+1)+"–"+(materialOffset+shown)+" / "+materials.size()),251,246,0xFFB8A9CA);

        button(g,24,261,109,22,!newDraft&&status.total()>status.done()?"resume":"start",!newDraft&&status.total()>status.done()||!draft.isEmpty());

        button(g,138,261,102,22,"pause",status.running());

        button(g,245,261,104,22,"cancel",status.total()>0||CollectorHelpersClient.uploading());

        button(g,354,261,119,22,"back",false);

    }

    private void applyRestored(){

        var restored=CollectorHelpersClient.restoredBuild;

        if(restored.isEmpty())return;

        CollectorHelpersClient.restoredBuild=new net.minecraft.nbt.CompoundTag();

        history=false;historyId=0;

        newDraft=false;draft=List.of();

        configuredJob=-1;

        path="";

        note=tr("job_restored",jobName(restored)).getString();

        anchor=BlockPos.of(restored.getLongOr("Origin",0L));

        dimension=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,

                net.minecraft.resources.Identifier.parse(restored.getStringOr("Dimension","")));

        rotation=restored.getIntOr("Rotation",0);angle=0;

        var preview=new java.util.ArrayList<CollectorBuildJobs.Cell>();

        for(long value:restored.getLongArray("Preview").orElse(new long[0]))preview.add(new CollectorBuildJobs.Cell(BlockPos.of(value).subtract(anchor),""));

        schematic=List.copyOf(preview);projection=true;

        materials=java.util.Map.of();materialOffset=0;

    }



    private static String jobName(net.minecraft.nbt.CompoundTag row){

        return row.getStringOr("Name","").isEmpty()?tr("job_number",row.getIntOr("Id",0)).getString():row.getStringOr("Name","");

    }

    private static void clipped(GuiGraphicsExtractor g,Component value,int x,int y,int width,int color){

        var font=Minecraft.getInstance().font;

        text(g,Component.literal(font.plainSubstrByWidth(value.getString(),width)),x,y,color);

    }

    private void renderHistory(GuiGraphicsExtractor g,int mx,int my){

        var data=CollectorHelpersClient.buildHistory;

        var rows=data.getListOrEmpty("Rows");

        boolean listing=historyId==0;

        clipped(g,listing?tr("job_history"):Component.literal(jobName(data)),24,52,320,0xFFE6C7FB);

        if(!listing){

            button(g,24,71,103,19,"job_log",showLog);

            button(g,132,71,104,19,"job_placed",!showLog);

            clipped(g,tr("job_status",data.getIntOr("Done",0),data.getIntOr("Total",0),data.getIntOr("Skipped",0)),244,77,227,0xFFC9B6DC);

        }

        var lines=data.getListOrEmpty("Lines");

        if(listing){

            for(int i=0;i<rows.size();i++){

                var row=rows.getCompoundOrEmpty(i);

                int y=72+i*21;

                g.fill(24,y,473,y+19,0xFF241A32);

                clipped(g,Component.literal(jobName(row)),30,y+6,199,0xFFEDE1F8);

                var state=tr(row.getBooleanOr("Running",false)?"job_running":row.getIntOr("Done",0)==row.getIntOr("Total",0)?"job_finished":"job_stopped");

                clipped(g,tr("job_row",state,row.getIntOr("Done",0),row.getIntOr("Total",0)),240,y+6,225,0xFFD4B2F2);

            }

            if(rows.isEmpty())text(g,tr("job_empty"),25,78,0xFFBCA8CA);

        }else{

            Component hovered=null;

            for(int i=0;i<lines.size();i++){

                var line=lines.getCompoundOrEmpty(i);

                int y=95+i*13;

                if(showLog){

                    String time=java.time.Instant.ofEpochMilli(line.getLongOr("Time",0L)).atZone(java.time.ZoneId.systemDefault())

                            .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm"));

                    text(g,Component.literal(time),27,y,0xFFBCA8CA);

                    var event=CollectorBuildJobs.eventText(line.getStringOr("Action",""),line.getStringOr("Detail",""),line.getStringOr("Position",""));

                    clipped(g,event,97,y,373,0xFFEDE1F8);

                    if(hit(mx,my,97,y-1,373,13)&&Minecraft.getInstance().font.width(event)>373)hovered=event;

                }else{

                    var id=net.minecraft.resources.Identifier.tryParse(line.getStringOr("Item",""));

                    var block=id==null?net.minecraft.world.level.block.Blocks.AIR:net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(id);

                    var label=block==net.minecraft.world.level.block.Blocks.AIR?line.getStringOr("Item",""):block.getName().getString();

                    clipped(g,Component.literal(label+" × "+line.getIntOr("Count",0)),27,y,443,0xFFEDE1F8);

                }

            }

            if(lines.isEmpty())text(g,tr("job_no_details"),27,98,0xFFBCA8CA);

            if(hovered!=null){

                var font=Minecraft.getInstance().font;

                var wrapped=font.split(hovered,422);

                int y=Math.min(my+12,255-wrapped.size()*12);

                g.pose().pushMatrix();g.nextStratum(); g.pose().translate(0, 0);

                g.fill(24,y-5,473,y+wrapped.size()*12+2,0xFF10091D);

                g.outline(24,y-5,449,wrapped.size()*12+7,theme.accent());

                for(var line:wrapped){g.text(font,line,30,y,0xFFF0E6FF,false);y+=12;}

                g.pose().popMatrix();

            }

        }

        int page=data.getIntOr("Page",0),pages=Math.max(1,data.getIntOr("Pages",0));

        if(pages>1){

            button(g,24,261,22,22,"job_previous",page>0);

            text(g,Component.literal((page+1)+" / "+pages),52,268,0xFFD4B2F2);

            button(g,96,261,22,22,"job_next",page+1<pages);

        }

        if(!listing){

            button(g,122,261,110,22,"job_restore",canRestore(data));

            button(g,237,261,107,22,confirmDelete==historyId?"job_delete_confirm":"job_delete",!data.getBooleanOr("Running",false));

        }

        button(g,354,261,119,22,"back",false);

    }



    private boolean canRestore(net.minecraft.nbt.CompoundTag row){

        return row.getIntOr("Done",0)<row.getIntOr("Total",0)&&!CollectorHelpersClient.job.running();

    }

    private void requestHistory(int page){

        CollectorBuildJobs.control(historyId==0?5:showLog?5:8,historyId,page,true,true);

    }

    private boolean clickHistory(double x,double y){

        var data=CollectorHelpersClient.buildHistory;

        int page=data.getIntOr("Page",0),pages=data.getIntOr("Pages",0);

        if(hit(x,y,354,261,119,22)){

            if(historyId!=0){historyId=0;confirmDelete=0;requestHistory(0);}else history=false;

        }else if(pages>1&&hit(x,y,24,261,22,22))requestHistory(page-1);

        else if(pages>1&&hit(x,y,96,261,22,22))requestHistory(page+1);

        else if(historyId==0){

            var rows=data.getListOrEmpty("Rows");

            for(int i=0;i<rows.size();i++)if(hit(x,y,24,72+i*21,449,19)){

                historyId=rows.getCompoundOrEmpty(i).getIntOr("Id",0);showLog=true;requestHistory(0);break;

            }

        }else if(hit(x,y,24,71,103,19)){showLog=true;requestHistory(0);}

        else if(hit(x,y,132,71,104,19)){showLog=false;requestHistory(0);}

        else if(hit(x,y,122,261,110,22)&&canRestore(data))CollectorBuildJobs.control(6,historyId,0,true,true);

        else if(hit(x,y,237,261,107,22)&&!data.getBooleanOr("Running",false)){

            if(confirmDelete==historyId){CollectorBuildJobs.control(7,historyId,0,true,true);historyId=0;confirmDelete=0;}

            else confirmDelete=historyId;

        }

        return true;

    }



    boolean click(double x,double y,int mouse){

        if(mouse!=0)return true;

        if(choosing){

            if(hit(x,y,PICK_X+PICK_W-31,PICK_Y+7,22,20)){choosing=false;open=false;}

            else if(hit(x,y,PICK_X+12,CARD_Y,CARD_W,CARD_H))show(false);

            else if(hit(x,y,PICK_X+169,CARD_Y,CARD_W,CARD_H))show(true);

            return true;

        }

        if(hit(x,y,451,15,26,20)){open=false;worker.close();tree.release();return true;}

        if(worker.isOpen())return worker.click(x,y);

        if(building){

            if(history)return clickHistory(x,y);

            if(hit(x,y,358,44,115,19)){

                history=true;historyId=0;confirmDelete=0;pathFocus=false;requestHistory(0);return true;

            }

            pathFocus=hit(x,y,24,67,352,24);

            if(hit(x,y,383,67,90,24)){

                if(!path.isBlank())load();

                else chooseFile();

            }

            else if(hit(x,y,24,102,106,21)&&newDraft){

                var p=Minecraft.getInstance().player;

                var hit=p.pick(16,1,false);

                anchor=hit instanceof net.minecraft.world.phys.BlockHitResult block && hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK

                        ?block.getBlockPos().relative(block.getDirection()):p.blockPosition();

                dimension=p.level().dimension();

                projection=true;

            } else if(hit(x,y,136,102,104,21)&&newDraft){rotation=(rotation+1)%4;angle=rotation;}

            else if(hit(x,y,246,102,109,21))clear=!clear;

            else if(hit(x,y,24,128,155,20))ignore=!ignore;

            else if(hit(x,y,361,102,112,21))projection=!projection;

            else if(hit(x,y,24,261,109,22)){

                var job=CollectorHelpersClient.job;

                if(CollectorHelpersClient.uploading() || job.running())return true;

                if(!newDraft&&job.total()>job.done())CollectorBuildJobs.control(2,job.id(),0,clear,ignore);

                else if(anchor!=null&&!draft.isEmpty()){

                    var name=Path.of(path.strip().replaceAll("^\"|\"$","")).getFileName().toString();

                    CollectorBuildJobs.sendSchematic(anchor,rotation,clear,ignore,name.substring(0,Math.min(120,name.length())),draft);

                    newDraft=false;configuredJob=-1;

                    projection=false;

                }

                else note=tr("anchor_required").getString();

            } else if(hit(x,y,138,261,102,22))CollectorBuildJobs.control(3);

            else if(hit(x,y,245,261,104,22)){CollectorHelpersClient.cancelUpload();CollectorBuildJobs.control(4);projection=false;}

            else if(hit(x,y,354,261,119,22))building=false;

            return true;

        }

        var data=CollectorHelpersClient.local();

        for(int i=0;i<4;i++)if(hit(x,y,22+i*114,42,108,24)){branch=i;tree.reset(i);abilityRow=0;return true;}

        if(abilities){

            if(HelperSkills.count(data,branch)==0)return true;

            if(hit(x,y,326,270,151,19))CollectorHelpersClient.send(4,branch);

            var rows=abilityRows(data);

            for(int i=abilityRow;i<Math.min(rows.size(),abilityRow+9);i++)if(hit(x,y,29,86+(i-abilityRow)*18,275,17)){

                var row=rows.get(i);

                if(!row.active)break;

                if(row.action==-1)building=true;

                else if(row.action==-2)worker.open(row.arg);

                else {

                    CollectorHelpersClient.send(row.action,row.arg);

                    if(row.action==8)Minecraft.getInstance().player.closeContainer();

                }

                break;

            }

        } else if(hit(x,y,22,270,188,19))CollectorHelpersClient.send(data.getBooleanOr("Key",false)?2:1,0);

        else if(hit(x,y,411,270,67,19))tree.center();

        else if(hit(x,y,334,214,135,21)&&tree.selected>=0)CollectorHelpersClient.send(3,branch*HelperSkills.NODE_STRIDE+tree.selected);

        else tree.click(x,y);

        return true;

    }

    boolean drag(int mouse,double dx,double dy){return mouse==0 && !choosing && !worker.isOpen() && !building && !abilities && tree.drag(dx,dy);}

    boolean release(){tree.release();return true;}

    private void chooseFile(){

        var minecraft = Minecraft.getInstance();
        String title = tr("build_menu").getString();
        javax.swing.SwingUtilities.invokeLater(() -> {
            var chooser = new javax.swing.JFileChooser();
            chooser.setDialogTitle(title);
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                    ".schem / .litematic", "schem", "litematic"));
            if (chooser.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) {
                var selected = chooser.getSelectedFile();
                minecraft.execute(() -> { path = selected.getPath(); load(); });
            }
        });

    }

    boolean scroll(double x,double y,double delta) {

        if(choosing)return true;

        if(worker.isOpen())return true;

        if(!building && abilities && hit(x,y,22,79,290,185))abilityRow=Math.clamp(abilityRow-(int)Math.signum(delta),0,Math.max(0,abilityRows(CollectorHelpersClient.local()).size()-9));

        if(!building && !abilities)return tree.zoom(x,y,delta);

        if(building&&history&&delta!=0){requestHistory(CollectorHelpersClient.buildHistory.getIntOr("Page",0)+(delta<0?1:-1));return true;}

        if(building && hit(x,y,24,166,449,90) && delta!=0)

            materialOffset=Math.clamp(materialOffset+(delta<0?6:-6),0,Math.max(0,materials.size()-12));

        return true;

    }

    private void load(){

        try{

            if(path.isBlank())throw new IllegalArgumentException();

            var cells=HelperSchematics.load(Path.of(path.strip().replaceAll("^\"|\"$","")));

            var plan=HelperSchematics.plan(cells,Minecraft.getInstance().level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK));

            draft=plan.cells();

            schematic=plan.preview();

            if(!newDraft){

                clearDraft();clear=true;ignore=true;rotation=0;

                schematic=plan.preview();

            }

            newDraft=true;angle=rotation;

            materials=plan.materials();

            materialOffset=0;

            note=(plan.substitutions()>0?tr("loaded_converted",draft.size(),plan.substitutions()):tr("loaded",draft.size())).getString();

        } catch (Exception failure) {

            schematic=List.of();draft=List.of();newDraft=false;

            materials=java.util.Map.of();

            materialOffset=0;

            note=tr("import_detail",java.util.Objects.toString(failure.getMessage(),failure.getClass().getSimpleName())).getString();

        }

    }

    boolean key(int key,int mods){

        if(choosing){if(key==256){choosing=false;open=false;}return true;}

        if(worker.isOpen()){if(key==256)worker.close();return true;}

        if(key==256){if(building){if(history){history=false;historyId=0;}else building=false;pathFocus=false;}else {open=false;tree.release();}return true;}

        if(!pathFocus)return true;

        if(key==259&&!path.isEmpty())path=path.substring(0,path.length()-1);

        else if(key==257){load();pathFocus=false;}

        else if((mods&2)!=0&&key==86)path=Minecraft.getInstance().keyboardHandler.getClipboard().strip();

        else if((mods&2)!=0&&key==65)path="";

        return true;

    }

    boolean type(char c){if(!choosing&&pathFocus&&!Character.isISOControl(c)&&path.length()<1024)path+=c;return true;}

    private static boolean hit(double x,double y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}

}

