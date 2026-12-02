package com.mdk.cosmetic.client.eyes;

import com.google.gson.*;
import com.mdk.cosmetic.eyes.*;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.*;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.IEventBus;




/** Local skin analysis once per texture; only tiny selected front-face patches animate. */

public final class EyeClient {

    public record Source(Identifier texture,String hash,EyeTexturePainter pixels,EyeDetector.Result detection){}

    private record Draft(EyeProfile profile,EyeAnimation clip,long started){}

    private static final Map<UUID,EyeProfile> PROFILES=new HashMap<>();

    private static final Map<UUID,Boolean> BUSY=new HashMap<>();

    private static final Map<UUID,EyeAnimationController> CLOCKS=new HashMap<>();

    private static final Map<UUID,Draft> DRAFTS=new HashMap<>();

    private static final LinkedHashMap<Identifier,Source> SOURCES=new LinkedHashMap<>(32,.75f,true);

    private static final LinkedHashMap<UUID,Rendered> RENDERED=new LinkedHashMap<>(32,.75f,true);

    private static final Map<Identifier,Long> FAILED=new HashMap<>();

    private static final Map<String,EyeProfile> SAVED=new LinkedHashMap<>();

    private static boolean loaded;private static Object connection;

    private static final class Rendered {

        Source source;EyeProfile profile;DynamicTexture texture;Identifier location;String poseKey="";

        EyeAnimation selection;long blendStart;EyeAnimationLibrary.Pose currentLeft=EyeAnimationLibrary.Pose.OPEN,currentRight=EyeAnimationLibrary.Pose.OPEN,oldLeft=currentLeft,oldRight=currentRight;

        Rendered(UUID owner,Source s){source=s;texture=new DynamicTexture(() -> "MDK player eyes", s.pixels.image());location=Identifier.fromNamespaceAndPath("mdkcosmetic","eyes/player/"+owner);Minecraft.getInstance().getTextureManager().register(location,texture);}

        void close(){Minecraft.getInstance().getTextureManager().release(location);}

    }

    private static Path file(){return Minecraft.getInstance().gameDirectory.toPath().resolve("config/mdkcosmetic/eyes-v1.json");}

    private static void load(){if(loaded)return;loaded=true;try{if(Files.isRegularFile(file())){var j=JsonParser.parseString(Files.readString(file())).getAsJsonObject();for(var e:j.entrySet())if(SAVED.size()<128)SAVED.put(e.getKey(),EyeProfile.parse(e.getValue().toString()));}}catch(Exception error){org.slf4j.LoggerFactory.getLogger("mdkcosmetic").warn("Unable to read local eye profiles; original file retained",error);}}

    public static void register(IEventBus bus){

        bus.addListener((AddClientReloadListenersEvent e)->{e.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic","eye_animation"), EyeAnimationLibrary.RELOAD);e.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic","eye_graphics"), (net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager->clearGraphics());});

        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e)->tick());

    }

    public static void receive(EyeNetwork.Sync p){PROFILES.put(p.owner(),p.profile());BUSY.put(p.owner(),p.busy());}

    private static void clearGraphics(){for(var r:RENDERED.values())r.close();RENDERED.clear();SOURCES.clear();FAILED.clear();SkinOverlays.clear();}

    private static void tick(){

        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null){if(connection!=null){clearGraphics();PROFILES.clear();BUSY.clear();CLOCKS.clear();DRAFTS.clear();connection=null;}return;}

        load();if(connection!=mc.getConnection()){connection=mc.getConnection();var saved=SAVED.get(mc.player.getUUID()+"/last");if(saved!=null){PROFILES.put(mc.player.getUUID(),saved);net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new EyeNetwork.Update(saved));}}

        for(var p:mc.level.players())if(p instanceof AbstractClientPlayer player){boolean busy=BUSY.getOrDefault(p.getUUID(),false);if(p==mc.player)busy=mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> && !(mc.gui.screen() instanceof com.mdk.cosmetic.client.CollectorEquipmentScreen);

            CLOCKS.computeIfAbsent(p.getUUID(),EyeAnimationController::new).tick(player,PROFILES.getOrDefault(p.getUUID(),EyeProfile.defaults()),busy);}

    }

    public static EyeProfile stored(UUID owner){return PROFILES.getOrDefault(owner,EyeProfile.defaults());}

    public static EyeProfile preferred(UUID owner,Source source){load();return SAVED.getOrDefault(owner+"/"+source.hash(),stored(owner));}

    public static Source source(Identifier texture) {
        RenderSystem.assertOnRenderThread();
        Source cached = SOURCES.get(texture);
        if (cached != null) return cached;
        long now = net.minecraft.util.Util.getMillis();
        if (now - FAILED.getOrDefault(texture, -10000L) < 3000) return null;
        var client = Minecraft.getInstance();
        try {
            var manager = client.getTextureManager();
            var nativeTexture = manager.getTexture(texture);
            Source result;
            if (nativeTexture instanceof DynamicTexture dynamic && validSkin(dynamic.getPixels())) {
                // Downloaded player skins retain their decoded CPU image. The texture owns it.
                result = analyze(texture, dynamic.getPixels());
            } else {
                // Default skins and resource-pack overrides have an original PNG resource.
                try (var input = client.getResourceManager().open(texture); var image = NativeImage.read(input)) {
                    if (!validSkin(image)) {
                        FAILED.put(texture, now);
                        return null;
                    }
                    result = analyze(texture, image);
                }
            }
            SOURCES.put(texture, result);
            if (SOURCES.size() > 64) {
                var entries = SOURCES.entrySet().iterator();
                entries.next();
                entries.remove();
            }
            return result;
        } catch (Exception error) {
            FAILED.put(texture, now);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic").debug("Eye analysis deferred for {}", texture, error);
            return null;
        }
    }

    private static boolean validSkin(NativeImage image) {
        if (image == null) return false;
        int size = image.getWidth();
        return size == image.getHeight() && size >= 64 && size <= 512 && size % 64 == 0;
    }

    private static Source analyze(Identifier texture, NativeImage image) throws java.security.NoSuchAlgorithmException {
        var sha = MessageDigest.getInstance("SHA-256");
        for (int pixel : image.getPixelsABGR()) {
            sha.update((byte)pixel);
            sha.update((byte)(pixel >> 8));
            sha.update((byte)(pixel >> 16));
            sha.update((byte)(pixel >> 24));
        }
        var pixels = new EyeTexturePainter(image);
        return new Source(texture, HexFormat.of().formatHex(sha.digest()), pixels, EyeDetector.detect(pixels.base(), pixels.outer()));
    }

    public static EyeProfile resolve(Source s,EyeProfile p,boolean confirmed){

        if(!p.automatic()&&p.skinHash().equals(s.hash))return p;

        if(s.detection.candidates().isEmpty())return p.resolved(s.hash,0,0,0,0).enabled(false);

        var best=s.detection.candidates().getFirst();return p.resolved(s.hash,best.left(),best.right(),0,0).enabled(p.enabled()&&(confirmed||s.detection.confident()));

    }

    public static void preview(UUID owner,EyeProfile p,EyeAnimation clip){DRAFTS.put(owner,new Draft(p,clip,net.minecraft.util.Util.getMillis()));}

    public static void clearPreview(UUID owner){DRAFTS.remove(owner);}

    public static boolean save(UUID owner,EyeProfile p){

        load();

        var updated=new LinkedHashMap<>(SAVED);

        updated.put(owner+"/"+p.skinHash(),p);

        updated.put(owner+"/last",p);

        while(updated.size()>128)updated.remove(updated.keySet().iterator().next());

        var json=new JsonObject();

        updated.forEach((key,value)->json.add(key,JsonParser.parseString(value.json())));

        Path destination=file();

        Path temporary=destination.resolveSibling("eyes-v1.json.tmp");

        try {

            Files.createDirectories(destination.getParent());

            Files.writeString(temporary,new GsonBuilder().setPrettyPrinting().create().toJson(json));

            try {

                Files.move(temporary,destination,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);

            } catch(AtomicMoveNotSupportedException error) {

                Files.move(temporary,destination,StandardCopyOption.REPLACE_EXISTING);

            }

        } catch(java.io.IOException error) {

            org.slf4j.LoggerFactory.getLogger("mdkcosmetic").error("Unable to save eye profile",error);

            return false;

        }

        SAVED.clear();

        SAVED.putAll(updated);

        PROFILES.put(owner,p);

        if(Minecraft.getInstance().getConnection()!=null)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new EyeNetwork.Update(p));

        return true;

    }

    public static Identifier texture(AbstractClientPlayer player,Identifier vanilla){

        var mc=Minecraft.getInstance();if(mc.level==null||vanilla.getNamespace().equals("mdkcosmetic")&&vanilla.getPath().startsWith("eyes/player/"))return vanilla;

        EyeProfile p=stored(player.getUUID());Draft draft=DRAFTS.get(player.getUUID());if(draft!=null)p=draft.profile;boolean self=mc.player!=null&&player.getUUID().equals(mc.player.getUUID());if(!p.enabled()&&(draft!=null||!self))return vanilla;Source s=source(vanilla);if(s==null)return vanilla;

        if(draft==null&&mc.player!=null&&player.getUUID().equals(mc.player.getUUID())){var remembered=preferred(player.getUUID(),s);if(!remembered.equals(p)){p=remembered;PROFILES.put(player.getUUID(),p);net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new EyeNetwork.Update(p));}}

        if(!p.enabled())return vanilla;p=resolve(s,p,false);if(!p.enabled()||!p.hasEyes())return vanilla;

        var rendered=RENDERED.get(player.getUUID());if(rendered==null||rendered.source!=s){if(rendered!=null)rendered.close();rendered=new Rendered(player.getUUID(),s);RENDERED.put(player.getUUID(),rendered);}

        while(RENDERED.size()>48){var it=RENDERED.entrySet().iterator();var old=it.next();old.getValue().close();it.remove();}

        float age=player.tickCount+mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);EyeAnimationController.Selection selection=CLOCKS.computeIfAbsent(player.getUUID(),EyeAnimationController::new).select(age);

        if(selection!=null&&!p.allows(selection.animation()))selection=null;

        if(draft!=null&&draft.clip!=null){float elapsed=(net.minecraft.util.Util.getMillis()-draft.started)/1000f;boolean loop=switch(draft.clip){case BUSY_FOCUS,EAT_CONTENT,SWIM_FOCUS,RUN_FOCUS,SLEEP_CLOSED,SNEAK_PEEK,WALK_SCAN->true;default->false;};var b=EyeProfile.bounds(p.left()|p.outerLeft());var c=EyeAnimationLibrary.clip(draft.clip,b[2],b[3]);selection=c!=null&&(loop||elapsed<c.seconds())?new EyeAnimationController.Selection(draft.clip,elapsed,loop):null;}

        var left=pose(selection,p.left()|p.outerLeft(),p.strength());var right=pose(selection,p.right()|p.outerRight(),p.strength());

        EyeAnimation selected=selection==null?null:selection.animation();long now=net.minecraft.util.Util.getMillis();

        if(selected!=rendered.selection){rendered.oldLeft=rendered.currentLeft;rendered.oldRight=rendered.currentRight;rendered.blendStart=now;rendered.selection=selected;}

        float blend=Math.clamp((now-rendered.blendStart)/(selected==EyeAnimation.HURT_STARTLE?65f:120f),0,1);if(blend<1){blend=blend*blend*(3-2*blend);left=left.blend(rendered.oldLeft,blend);right=right.blend(rendered.oldRight,blend);}rendered.currentLeft=left;rendered.currentRight=right;

        String key=poseKey(left)+"/"+poseKey(right);if(!p.equals(rendered.profile)||!key.equals(rendered.poseKey)){s.pixels.paint(rendered.texture.getPixels(),p,left,right);rendered.texture.upload();rendered.profile=p;rendered.poseKey=key;}

        return rendered.location;

    }

    private static EyeAnimationLibrary.Pose pose(EyeAnimationController.Selection s,long mask,int strength){if(s==null||mask==0)return EyeAnimationLibrary.Pose.OPEN;var b=EyeProfile.bounds(mask);return EyeAnimationLibrary.sample(s.animation(),b[2],b[3],s.elapsed(),s.loop()).strength(strength);}

    private static String poseKey(EyeAnimationLibrary.Pose p){return Math.round(p.open()*24)+","+Math.round(p.x()*24)+","+Math.round(p.y()*24)+","+Math.round(p.pupil()*24)+","+Math.round(p.tilt()*24);}

}

