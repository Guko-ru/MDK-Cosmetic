package com.mdk.cosmetic.client;



import com.mdk.cosmetic.CollectorLinkMenu;

import com.mdk.cosmetic.CollectorMarket;

import com.mdk.cosmetic.CollectorOffers;

import java.util.List;

import java.util.Locale;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.components.EditBox;

import net.minecraft.network.chat.Component;

import net.minecraft.world.item.ItemStack;

import com.mdk.cosmetic.platform.Networking;



final class CollectorStorePanel {

    private static final int X=14, WIDTH=267, GRID_Y=79, CELL=24, COLS=10, SHOP_ROWS=2, MARKET_ROWS=3;

    private final CollectorLinkMenu menu;

    private final EquipmentResonanceTheme theme;

    private final EditBox query, quantity, price;

    private final CollectorCreativeCategories categories=new CollectorCreativeCategories();

    private int mask,row,source=-1,currency,editId=-1,opened=-1;

    private int ticks;

    private boolean market,mine,filter,editing,unit,drag;

    private ItemStack sourceStack=ItemStack.EMPTY;

    private List<Integer> offers=List.of();

    private List<CollectorMarket.Lot> lots=List.of();

    private CollectorMarket.Snapshot state;

    private final int left,top;

    CollectorStorePanel(CollectorLinkMenu menu,EquipmentResonanceTheme theme,int left,int top){

        this.menu=menu;this.theme=theme;this.left=left;this.top=top;

        query=field(21,59,166,"search");query.setResponder(s->{row=0;refresh();});

        quantity=field(121,144,48,"quantity");price=field(209,144,62,"price");

        com.mdk.cosmetic.platform.client.EditBoxFilter.set(quantity, s->s.matches("[0-9]{0,2}"));com.mdk.cosmetic.platform.client.EditBoxFilter.set(price, s->s.matches("[0-9]{0,6}"));

        refresh();send(0,0,0,0,0,false,ItemStack.EMPTY);

    }

    private EditBox field(int x,int y,int w,String name){

        var box=new EditBox(Minecraft.getInstance().font,left+x,top+y,w,14,tr(name));

        box.setBordered(false);box.setMaxLength(64);box.setHint(tr(name));box.setTextColor(0xFFF3E4FC);return box;

    }

    static Component tr(String k,Object... args){return Component.translatable("market.mdkcosmetic."+k,args);}

    CollectorCreativeCategories categories(){return categories;}

    private void refresh(){

        String term=query.getValue().strip().toLowerCase(Locale.ROOT);

        if(market){

            var p=Minecraft.getInstance().player;

            lots=state==null?List.of():state.lots().stream().filter(l->!mine||p!=null&&l.owner().equals(p.getUUID())).filter(l->categories.matches(l.stock(),term,mask)).toList();

        }else offers=java.util.stream.IntStream.range(0,CollectorOffers.COUNT).filter(CollectorOffers::purchasable)

                .filter(i->categories.matches(CollectorOffers.preview(i),term,mask)).boxed().toList();

        row=Math.clamp(row,0,maxRow());

    }

    void tick(){if(++ticks%30==0)send(0,0,0,0,0,false,ItemStack.EMPTY);}

    void receive(CollectorMarket.Snapshot incoming){

        String result=incoming.status();

        if(state!=null && result.isEmpty())incoming=new CollectorMarket.Snapshot(incoming.menu(),incoming.enabled(),state.status(),incoming.lots(),incoming.balance());

        state=incoming;

        if(!enabled()){market=false;editing=false;}

        if(List.of("listed","edited","removed","bought").contains(result)){editing=false;opened=-1;}

        refresh();

    }

    public boolean enabled(){return state!=null && state.enabled();}

    boolean market(){return market;}

    boolean modal(){return filter||editing||opened>=0;}

    private int rows(){return market?MARKET_ROWS:SHOP_ROWS;}

    private int total(){return market?lots.size():offers.size();}

    private int maxRow(){return Math.max(0,(total()+COLS-1)/COLS-rows());}

    private int thumb(){return Math.max(9,rows()*CELL*rows()/(rows()+maxRow()));}

    private void seek(double y){row=(int)Math.round(maxRow()*Math.clamp((y-GRID_Y-thumb()/2D)/Math.max(1,rows()*CELL-thumb()),0,1));}

    private boolean hit(double x,double y,int a,int b,int w,int h){return x>=a&&y>=b&&x<a+w&&y<b+h;}

    private int cell(double x,double y){if(!hit(x,y,18,GRID_Y,CELL*COLS,rows()*CELL))return -1;int index=(row+(int)(y-GRID_Y)/CELL)*COLS+(int)(x-18)/CELL;return index<total()?index:-1;}

    private void fill(GuiGraphicsExtractor g,int x,int y,int w,int h,int c){g.fill(left+x,top+y,left+x+w,top+y+h,c);}

    private void text(GuiGraphicsExtractor g,Component text,int x,int y,int c){g.text(Minecraft.getInstance().font,text,left+x,top+y,c,false);}

    private void btn(GuiGraphicsExtractor g,int x,int y,int w,int h,Component text,boolean on){CollectorStyleOverlay.button(g,left+x,top+y,w,h,text,theme.accent(),on);}

    void render(GuiGraphicsExtractor g,int mx,int my,float partial){

        int x=mx-left,y=my-top;

        int z=market||modal()?440:390;

        g.pose().pushMatrix();g.nextStratum(); g.pose().translate(0, 0);

        if(market)fill(g,10,24,275,163,0xFF1A1328);

        btn(g,14,29,128,20,tr("shop"),!market);

        if(enabled())btn(g,147,29,134,20,tr("title"),market);

        else {

            fill(g,147,29,134,20,0xFF2C2B33);g.outline(left+147,top+29,134,20,0xFF57525E);

            g.centeredText(Minecraft.getInstance().font,tr("title"),left+214,top+35,0xFF99939F);

        }

        fill(g,16,53,177,20,0xFF17101E);g.outline(left+16,top+53,177,20,theme.accent());

        query.extractRenderState(g,mx,my,partial);

        btn(g,198,53,81,20,tr("filter"),filter||mask!=0);

        for(int i=0;i<rows()*COLS;i++){

            int item=row*COLS+i;

            if(item>=total())break;

            int xx=18+i%COLS*CELL,yy=GRID_Y+i/COLS*CELL;

            fill(g,xx,yy,22,22,cell(x,y)==item?0xFF66487D:0xFF261A34);

            g.outline(left+xx,top+yy,22,22,theme.accent());

            var stack=market?lots.get(item).stock():CollectorOffers.preview(offers.get(item));

            g.item(stack,left+xx+3,top+yy+3);

            String count=!market&&CollectorOffers.bundled(offers.get(item))?Integer.toString(CollectorOffers.quantity(offers.get(item))):null;

            g.itemDecorations(Minecraft.getInstance().font,stack,left+xx+3,top+yy+3,count);

        }

        int offset=maxRow()==0?0:(rows()*CELL-thumb())*row/maxRow();

        fill(g,264,GRID_Y,11,rows()*CELL,0xFF100A1A);

        fill(g,266,GRID_Y+offset,7,thumb(),theme.accent());

        if(market){

            if(total()==0)g.centeredText(Minecraft.getInstance().font,tr(mine?"empty_mine":"empty"),left+141,top+108,0xFFC1A8D0);

            btn(g,16,155,120,17,tr("add"),!mine);

            btn(g,141,155,135,17,tr("mine"),mine);

            if(mine && state!=null){

                for(int i=0;i<3;i++){int xx=18+86*i;int n=state.balance()[i];

                    if(n>0){

                        g.item(new ItemStack(CollectorMarket.currency(i)),left+xx,top+172);text(g,Component.literal(Integer.toString(n)),xx+18,177,0xFFE5CBFB);

                        if(!modal() && hit(x,y,xx,172,82,16))g.setTooltipForNextFrame(Minecraft.getInstance().font,tr("collect",CollectorMarket.currency(i).getDefaultInstance().getHoverName()),mx,my);

                    }}

            }else if(state!=null && !state.status().isEmpty())text(g,tr(state.status()),18,177,0xFFE1C5EE);

        }

        if(filter||editing||opened>=0){

            // Item icons and stack-count decorations use their own positive Z offsets.

            // Lift opaque popups above both before submitting their text and controls.

            g.nextStratum();

            g.pose().pushMatrix();

            g.nextStratum(); g.pose().translate(0, 0);

            if(filter){

                fill(g,100,74,179,108,0xFF25182F);

                for(int i=0;i<CollectorCreativeCategories.COUNT;i++)

                    btn(g,103,76+i*13,173,13,tr("cat"+i),i==0?mask==0:(mask&(1<<(i-1)))!=0);

            }else renderEdit(g,mx,my,partial);

            g.nextStratum();

            g.pose().popMatrix();

        }

        else if(hit(x,y,147,29,134,20)&&!enabled())g.setTooltipForNextFrame(Minecraft.getInstance().font,tr("lan_required"),mx,my);

        else if(cell(x,y)>=0){

            int cell=cell(x,y);

            if(market){var lot=lots.get(cell);g.setComponentTooltipForNextFrame(Minecraft.getInstance().font,List.of(lot.stock().getHoverName(),tr(lot.unit()?"unit_price":"stack_price",lot.price(),CollectorMarket.currency(lot.currency()).getDefaultInstance().getHoverName()),tr("seller",lot.seller()),tr("quantity_count",lot.stock().getCount())),mx,my);}

            else{

                int offer=offers.get(cell);

                var stack=CollectorOffers.preview(offer);

                var label=tr("shop_price",stack.getHoverName(),CollectorOffers.quantity(offer),CollectorOffers.cost(offer),CollectorOffers.currency(offer).getDefaultInstance().getHoverName());

                var lines=CollectorOffers.bundled(offer)?List.of(label,tr("shop_bundle_delivery")):List.of(label);

                g.setComponentTooltipForNextFrame(Minecraft.getInstance().font,lines,mx,my);

            }

        }

        g.pose().popMatrix();

    }

    private CollectorMarket.Lot selected(){return state==null?null:state.lots().stream().filter(l->l.id()==opened).findFirst().orElse(null);}

    private void renderEdit(GuiGraphicsExtractor g,int mx,int my,float partial){

        fill(g,12,75,273,113,0xFF251930);g.outline(left+12,top+75,273,113,theme.accent());

        btn(g,250,79,28,15,Component.literal("×"),false);

        if(editing){

            text(g,tr(editId>=0?"edit":"add"),21,83,0xFFFCE8FE);

            var message=state!=null && List.of("invalid","limit","data_limit","source_changed","no_money","no_room").contains(state.status())?tr(state.status()):sourceStack.isEmpty()?tr("pick_source"):sourceStack.getHoverName();

            text(g,message,21,104,0xFFE5CBFB);

            btn(g,19,119,95,17,CollectorMarket.currency(currency).getDefaultInstance().getHoverName(),true);

            btn(g,118,119,156,17,tr(unit?"per_unit":"per_stack"),true);

            if(editId<0){text(g,tr("quantity"),20,148,0xFFC8ADD6);fill(g,118,140,47,18,0xFF140E1C);quantity.extractRenderState(g,mx,my,partial);}

            text(g,tr("price"),170,148,0xFFC8ADD6);fill(g,206,140,69,18,0xFF140E1C);price.extractRenderState(g,mx,my,partial);

            btn(g,20,165,253,18,tr("save"),!sourceStack.isEmpty());

        }else{

            var lot=selected();if(lot==null){opened=-1;return;}

            text(g,lot.stock().getHoverName(),22,86,0xFFFCE8FE);

            text(g,tr(lot.unit()?"unit_price":"stack_price",lot.price(),CollectorMarket.currency(lot.currency()).getDefaultInstance().getHoverName()),22,105,0xFFEBD3FA);

            text(g,tr("quantity_count",lot.stock().getCount()),22,122,0xFFEBD3FA);

            if(state!=null && List.of("invalid","source_changed","no_money","no_room").contains(state.status()))text(g,tr(state.status()),22,135,0xFFF29DC4);

            boolean own=lot.owner().equals(Minecraft.getInstance().player.getUUID());

            btn(g,20,149,120,21,tr(own?"edit":lot.unit()?"buy_one":"buy_bundle"),true);

            if(own||lot.unit())btn(g,145,149,129,21,tr(own?"remove":"buy_bundle"),true);

        }

    }

    void clearFocus(){query.setFocused(false);quantity.setFocused(false);price.setFocused(false);}

    void dismissFilter(){filter=false;clearFocus();release();}

    int click(double vx,double vy,int mouse){

        double x=vx-left,y=vy-top;

        if(filter){

            if(mouse==0){

                if(hit(x,y,100,76,179,104)){

                    int bit=(int)(y-76)/13;

                    mask=bit==0?0:mask^(1<<(bit-1));

                    row=0;

                    refresh();

                }

                dismissFilter();

            }

            return 0;

        }

        if(mouse!=0)return editing&&x<288&&y<190?0:-1;

        clearFocus();

        if(editing){

            if(y<75 && x<285)return 0;

            if(hit(x,y,250,79,28,15)){editing=false;opened=-1;return 0;}

            if(hit(x,y,19,119,95,17))currency=(currency+1)%3;

            if(hit(x,y,118,119,156,17))unit=!unit;

            if(editId<0 && hit(x,y,118,140,47,18))quantity.setFocused(true);

            if(hit(x,y,206,140,69,18))price.setFocused(true);

            if(hit(x,y,20,165,253,18)&&!sourceStack.isEmpty())send(editId>=0?2:1,editId>=0?editId:source,number(quantity),currency,number(price),unit,sourceStack);

            if(y>=75&&y<190&&x<285)return 0;

            if(editId<0){

                for(int i=0;i<36;i++){

                    var slot=menu.getSlot(CollectorLinkMenu.PLAYER_START+i);

                    if(hit(x,y,slot.x,slot.y,18,18)){source(CollectorLinkMenu.PLAYER_START+i,slot.getItem(),slot.getItem().getCount());return 0;}

                }

                if(menu.isMemoryReady())for(int i=0;i<CollectorLinkMenu.MEMORY_SIZE;i++){

                    var slot=menu.getSlot(CollectorLinkMenu.MEMORY_START+i);

                    if(hit(x,y,slot.x,slot.y,18,18)){source(i,slot.getItem(),menu.getMemoryQuantity(i));return 0;}

                }

            }

            return 0;

        }

        if(opened>=0){

            var lot=selected();if(lot==null||hit(x,y,250,79,28,15)){opened=-1;return 0;}

            boolean own=lot.owner().equals(Minecraft.getInstance().player.getUUID());

            if(hit(x,y,20,149,120,21)){

                if(own){editing=true;editId=lot.id();sourceStack=lot.stock();currency=lot.currency();unit=lot.unit();price.setValue(Integer.toString(lot.price()));}

                else send(4,lot.id(),1,lot.currency(),lot.price(),lot.unit(),ItemStack.EMPTY);

            }else if(hit(x,y,145,149,129,21)&&(own||lot.unit()))send(own?3:4,lot.id(),lot.stock().getCount(),lot.currency(),lot.price(),lot.unit(),ItemStack.EMPTY);

            return 0;

        }

        if(hit(x,y,14,29,267,20)){if(x<145||enabled()){market=x>=145;row=0;mask=0;filter=false;refresh();}return 0;}

        if(hit(x,y,16,53,177,20)){query.setFocused(true);return 0;}

        if(hit(x,y,198,53,81,20)){filter=!filter;return 0;}

        if(hit(x,y,262,GRID_Y,16,rows()*CELL)){drag=true;seek(y);return 0;}

        int cell=cell(x,y);

        if(cell>=0){if(market){opened=lots.get(cell).id();return 0;}return offers.get(cell)+1;}

        if(!market)return -1;

        if(hit(x,y,16,155,120,17)){editing=true;editId=-1;source=-1;sourceStack=ItemStack.EMPTY;price.setValue("");quantity.setValue("");}

        if(hit(x,y,141,155,135,17)){mine=!mine;row=0;refresh();}

        if(mine && hit(x,y,18,172,258,16))send(5,0,0,Math.min(2,(int)(x-18)/86),0,false,ItemStack.EMPTY);

        return x<286&&y>=24&&y<190?0:-1;

    }

    private void source(int slot,ItemStack stack,long amount){if(stack.isEmpty())return;source=slot;sourceStack=stack.copyWithCount(1);quantity.setValue(Integer.toString((int)Math.min(amount,stack.getMaxStackSize())));}

    private int number(EditBox field){try{return Integer.parseInt(field.getValue());}catch(NumberFormatException error){return 0;}}

    boolean drag(double y,int button){if(!drag||button!=0)return false;seek(y-top);return true;}

    void release(){drag=false;}

    boolean scroll(double x,double y,double amount){if(filter)return true;if(!hit(x-left,y-top,12,52,273,136))return false;row=Math.clamp(row-(int)Math.signum(amount),0,maxRow());return true;}

    boolean key(int key,int scan,int mods){

        if(key==256 && modal()){filter=editing=false;opened=-1;clearFocus();return true;}

        for(var field:List.of(query,quantity,price))if(field.isFocused()){if(key==256)clearFocus();else field.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,mods));return true;}

        return false;

    }

    boolean type(char code,int mods){for(var field:List.of(query,quantity,price))if(field.isFocused()){field.charTyped(new net.minecraft.client.input.CharacterEvent(code));return true;}return false;}

    private void send(int action,int target,int count,int currency,int price,boolean unit,ItemStack stack){Networking.sendToServer(new CollectorMarket.Request(menu.containerId,action,target,count,currency,price,unit,stack));}

}

