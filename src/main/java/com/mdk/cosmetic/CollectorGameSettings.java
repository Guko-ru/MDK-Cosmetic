package com.mdk.cosmetic;

import com.google.gson.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** World-owned tuning. Imported documents are validated completely before any live value changes. */
public final class CollectorGameSettings extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    static final int DEFAULT_LIGHT_BLOCKS=150, DEFAULT_MEDIUM_BLOCKS=400, DEFAULT_MAX_BLOCKS=600;
    public static final int MAX_JSON=24_000;
    public record Key(String path,double initial,double minimum,double maximum,boolean integer){}
    public static final List<Key> KEYS=List.of(
        new Key("ship.maximum_blocks",DEFAULT_MAX_BLOCKS,1,1_000_000,true),
        new Key("ship.light_blocks",DEFAULT_LIGHT_BLOCKS,1,1_000_000,true),
        new Key("ship.medium_blocks",DEFAULT_MEDIUM_BLOCKS,1,1_000_000,true),
        new Key("ship.light_gears",7,1,7,true),
        new Key("ship.medium_gears",5,1,7,true),
        new Key("ship.heavy_gears",3,1,7,true),
        new Key("ship.fuel_interval_seconds",600,1,86400,true),
        new Key("ship.cannon_cooldown_seconds",30,1,3600,true),
        new Key("ship.cannon_remote_cost",5,0,100,true),
        new Key("ship.cannon_manual_cost",2,0,100,true),
        new Key("ship.cannon_light_damage",20,0,100,true),
        new Key("ship.cannon_medium_damage",15,0,100,true),
        new Key("ship.cannon_heavy_damage",10,0,100,true),
        new Key("ship.collision_stress",1,0,100,true),
        new Key("economy.shop_multiplier",1,.01,100,false),
        new Key("economy.autocraft_task_price",32,1,64,true),
        new Key("economy.autocraft_standard_purchases",32,0,1_000_000,true),
        new Key("economy.smelter_standard_furnaces",5,0,1_000_000,true),
        new Key("economy.smelter_furnace_coin_price",32,1,64,true),
        new Key("economy.smelter_furnace_purified_price",1,1,64,true),
        new Key("economy.smelter_upgrade_multiplier",1,.01,100,false));
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final net.minecraft.world.level.saveddata.SavedDataType<CollectorGameSettings> FACTORY = com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_collector_game_settings", CollectorGameSettings::new, CollectorGameSettings::load);
    private static volatile Configuration client=defaults();
    private volatile Configuration values=defaults();
    private record ShopPrice(int amount,String currency){}
    private static final class Configuration {
        final JsonObject json;
        final Map<String,Double> numbers;
        final Map<String,ShopPrice> prices;
        final Map<Integer,Double> odds;
        final double[][] chances=new double[2][];
        Configuration(JsonObject json,Map<String,Double> numbers,Map<String,ShopPrice> prices,Map<Integer,Double> odds){
            this.json=json;this.numbers=Map.copyOf(numbers);this.prices=Map.copyOf(prices);this.odds=Map.copyOf(odds);
        }
        double get(String path){return numbers.get(path);}
        double[] chances(boolean boosted){
            int index=boosted?1:0;
            if(chances[index]!=null)return chances[index];
            var result=new double[CollectorOffers.COUNT];double fixed=0,base=0;
            for(int offer=0;offer<result.length;offer++)if(CollectorRoulette.eligible(offer)){
                if(odds.containsKey(offer))fixed+=odds.get(offer);else base+=CollectorRoulette.baseChance(offer,boosted);
            }
            for(int offer=0;offer<result.length;offer++)if(CollectorRoulette.eligible(offer))
                result[offer]=odds.containsKey(offer)?odds.get(offer):base<=0?0:Math.max(0,100-fixed)*CollectorRoulette.baseChance(offer,boosted)/base;
            return chances[index]=result;
        }
    }
    private static Configuration defaults(){
        var numbers=new LinkedHashMap<String,Double>();var json=new JsonObject();
        for(var key:KEYS){numbers.put(key.path,key.initial);json.addProperty(key.path,key.integer?(Number)(int)key.initial:key.initial);}
        json.add("shop_prices",new JsonObject());json.add("roulette_percent",new JsonObject());
        return new Configuration(json,numbers,Map.of(),Map.of());
    }
    public static String defaultJson(){return GSON.toJson(defaults().json);}
    private static Configuration parse(String text){
        if(text==null || text.length()>MAX_JSON)throw new IllegalArgumentException("size");
        var parsed=JsonParser.parseString(text);
        if(!parsed.isJsonObject())throw new IllegalArgumentException("document");
        var input=parsed.getAsJsonObject();var result=defaults();var numbers=new LinkedHashMap<>(result.numbers);
        for(var entry:input.entrySet()){
            String name=entry.getKey();if(name.equals("shop_prices")||name.equals("roulette_percent"))continue;
            var key=KEYS.stream().filter(k->k.path.equals(name)).findFirst().orElseThrow(()->new IllegalArgumentException(name));
            if(!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(name);
            double value=entry.getValue().getAsDouble();
            if(!Double.isFinite(value)||value<key.minimum||value>key.maximum||key.integer&&value!=Math.rint(value))throw new IllegalArgumentException(name);
            numbers.put(name,value);
        }
        if(numbers.get("ship.light_blocks")>numbers.get("ship.medium_blocks")
                || numbers.get("ship.medium_blocks")>numbers.get("ship.maximum_blocks"))throw new IllegalArgumentException("ship.thresholds");
        var prices=new LinkedHashMap<String,ShopPrice>();var priceJson=object(input,"shop_prices");
        if(priceJson.size()>CollectorOffers.COUNT)throw new IllegalArgumentException("shop_prices");
        for(var entry:priceJson.entrySet()){
            int id=CollectorOffers.indexOfId(entry.getKey());
            if(id<0 || CollectorOffers.baseCost(id)<=0 || !entry.getValue().isJsonObject())throw new IllegalArgumentException(entry.getKey());
            var price=entry.getValue().getAsJsonObject();double amount=price.get("amount").getAsDouble();String currency=price.get("currency").getAsString();
            if(!Double.isFinite(amount)||amount<1||amount>64||amount!=Math.rint(amount)||!Set.of("shard","coin","purified").contains(currency))throw new IllegalArgumentException(entry.getKey());
            prices.put(entry.getKey(),new ShopPrice((int)amount,currency));
        }
        var odds=new LinkedHashMap<Integer,Double>();var oddsJson=object(input,"roulette_percent");double total=0;
        for(var entry:oddsJson.entrySet()){
            int id=CollectorOffers.indexOfId(entry.getKey());
            if(id<0||!CollectorRoulette.eligible(id)||!entry.getValue().isJsonPrimitive()||!entry.getValue().getAsJsonPrimitive().isNumber())throw new IllegalArgumentException(entry.getKey());
            double percent=entry.getValue().getAsDouble();
            if(!Double.isFinite(percent)||percent<0||percent>100)throw new IllegalArgumentException(entry.getKey());
            odds.put(id,percent);total+=percent;
        }
        if(total>100+1E-8 || odds.size()==CollectorRoulette.prizeCount()&&Math.abs(total-100)>1E-8)throw new IllegalArgumentException("roulette.total");
        var canonical=new JsonObject();
        for(var key:KEYS)canonical.addProperty(key.path,key.integer?(Number)numbers.get(key.path).intValue():numbers.get(key.path));
        var canonicalPrices=new JsonObject();for(var entry:prices.entrySet()){var price=new JsonObject();price.addProperty("amount",entry.getValue().amount);price.addProperty("currency",entry.getValue().currency);canonicalPrices.add(entry.getKey(),price);}
        var canonicalOdds=new JsonObject();for(var entry:odds.entrySet())canonicalOdds.addProperty(CollectorOffers.id(entry.getKey()),entry.getValue());
        canonical.add("shop_prices",canonicalPrices);canonical.add("roulette_percent",canonicalOdds);
        if(GSON.toJson(canonical).length()>MAX_JSON)throw new IllegalArgumentException("size");
        return new Configuration(canonical,numbers,prices,odds);
    }
    private static JsonObject object(JsonObject root,String key){
        if(!root.has(key))return new JsonObject();
        if(!root.get(key).isJsonObject())throw new IllegalArgumentException(key);
        return root.getAsJsonObject(key);
    }
    private static CollectorGameSettings get(MinecraftServer server){return server.overworld().getDataStorage().computeIfAbsent(FACTORY);}
    private static Configuration active(){
        var server=net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server!=null && server.isSameThread()?get(server).values:client;
    }
    private static Configuration in(Level level){return level instanceof ServerLevel server?get(server.getServer()).values:client;}
    public static int shipMax(Level level){return (int)in(level).get("ship.maximum_blocks");}
    public static int shipLight(Level level){return (int)in(level).get("ship.light_blocks");}
    public static int shipMedium(Level level){return (int)in(level).get("ship.medium_blocks");}
    public static int shipGears(Level level,int weight){return (int)in(level).get(switch(weight){case 0->"ship.light_gears";case 1->"ship.medium_gears";default->"ship.heavy_gears";});}
    public static int shipFuelSeconds(Level level){return (int)in(level).get("ship.fuel_interval_seconds");}
    public static int cannonCooldown(Level level){return 20*(int)in(level).get("ship.cannon_cooldown_seconds");}
    public static int cannonCost(Level level,boolean manual){return (int)in(level).get(manual?"ship.cannon_manual_cost":"ship.cannon_remote_cost");}
    public static int cannonDamage(Level level,int weight){return (int)in(level).get(switch(weight){case 0->"ship.cannon_light_damage";case 1->"ship.cannon_medium_damage";default->"ship.cannon_heavy_damage";});}
    public static int collisionStress(Level level){return (int)in(level).get("ship.collision_stress");}
    public static int integer(String key){return (int)active().get(key);}
    public static int scaled(String key,int base){return Math.clamp((int)Math.ceil(base*active().get(key)),1,64);}
    public static int shopCost(int offer,int base,boolean purified){
        if(base<=0)return 0;
        var config=active();var price=config.prices.get(CollectorOffers.id(offer));if(price!=null)return price.amount;
        double multiplied=Math.ceil(base*config.get("economy.shop_multiplier"));
        if(!purified&&multiplied>64)multiplied=Math.ceil(multiplied/64);
        return (int)Math.clamp(multiplied,1,64);
    }
    public static Item shopCurrency(int offer,boolean purified,int base){
        var config=active();var price=config.prices.get(CollectorOffers.id(offer));
        if(price!=null)return switch(price.currency){case "shard"->MDKCosmetic.POWER_ESSENCE.get();case "purified"->MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();default->MDKCosmetic.CHARGED_POWER_ESSENCE.get();};
        return purified||Math.ceil(base*config.get("economy.shop_multiplier"))>64?MDKCosmetic.PURIFIED_COLLECTOR_COIN.get():MDKCosmetic.CHARGED_POWER_ESSENCE.get();
    }
    public static double rouletteChance(int offer,boolean boosted,double original){var config=active();return config.odds.isEmpty()?original:config.chances(boosted)[offer];}
    public static int rouletteOffer(RandomSource random,boolean boosted){
        var config=active();if(config.odds.isEmpty())return -1;double ticket=random.nextDouble()*100;int last=-1;
        var chances=config.chances(boosted);for(int i=0;i<chances.length;i++)if(chances[i]>0){last=i;if((ticket-=chances[i])<0)return i;}
        return last;
    }
    private static CollectorGameSettings load(CompoundTag tag,HolderLookup.Provider provider){
        var result=new CollectorGameSettings();
        try{if(tag.contains("Json"))result.values=parse(tag.getStringOr("Json", ""));}catch(RuntimeException invalid){org.slf4j.LoggerFactory.getLogger(CollectorGameSettings.class).warn("Ignoring invalid saved Collector settings",invalid);}
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){tag.putString("Json",GSON.toJson(values.json));return tag;}

    public record Request(int menu,boolean apply,String json) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(CollectorHelpers.id("game_settings_request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeBoolean(p.apply);b.writeUtf(p.json,MAX_JSON);},b->new Request(b.readVarInt(),b.readBoolean(),b.readUtf(MAX_JSON)));
        @Override public Type<Request> type(){return TYPE;}
    }
    public record Snapshot(int menu,String json,String status) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE=new Type<>(CollectorHelpers.id("game_settings_snapshot"));
        static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUtf(p.json,MAX_JSON);b.writeUtf(p.status,96);},b->new Snapshot(b.readVarInt(),b.readUtf(MAX_JSON),b.readUtf(96)));
        @Override public Type<Snapshot> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){
        var reg=event.registrar("1");
        reg.playToServer(Request.TYPE,Request.CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer actor)handle(actor,packet);
        });
        reg.playToClient(Snapshot.TYPE,Snapshot.CODEC,(packet,context)->{
            try{client=parse(packet.json);}catch(RuntimeException invalid){return;}
            com.mdk.cosmetic.client.CollectorAdminSettingsPanel.receive(packet);
        });
    }
    static void handle(ServerPlayer actor,Request packet){
        if(!CollectorAdmin.available(actor)||!(actor.containerMenu instanceof CollectorEquipmentMenu menu)
                ||packet.menu!=menu.containerId||!menu.stillValid(actor))return;
        var settings=get(actor.level().getServer());String status="loaded";
        if(packet.apply){
            if (settings.apply(actor.level().getServer(), packet.json)) status="saved";
            else status="invalid";
        }
        PacketDistributor.sendToPlayer(actor,new Snapshot(packet.menu,GSON.toJson(settings.values.json),status));
    }
    private boolean apply(MinecraftServer server, String json) {
        Configuration next;
        try { next = parse(json); }
        catch (RuntimeException invalid) { return false; }
        values = next;
        setDirty();
        var packet = new Snapshot(-1, GSON.toJson(next.json), "");
        for (var player : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(player, packet);
        return true;
    }
    static Double numeric(MinecraftServer server, String key) { return get(server).values.numbers.get(key); }
    static boolean setNumeric(MinecraftServer server, String key, double value) {
        if (numeric(server, key) == null || !Double.isFinite(value)) return false;
        var settings = get(server);
        var update = settings.values.json.deepCopy();
        update.addProperty(key, value);
        return settings.apply(server, GSON.toJson(update));
    }
    static boolean setPrice(MinecraftServer server, String id, String currency, int amount) {
        var settings = get(server);
        var update = settings.values.json.deepCopy();
        var price = new JsonObject();
        price.addProperty("amount", amount);
        price.addProperty("currency", currency);
        update.getAsJsonObject("shop_prices").add(id, price);
        return settings.apply(server, GSON.toJson(update));
    }
    static boolean setOdds(MinecraftServer server, String id, double percent) {
        if (!Double.isFinite(percent)) return false;
        var settings = get(server);
        var update = settings.values.json.deepCopy();
        update.getAsJsonObject("roulette_percent").addProperty(id, percent);
        return settings.apply(server, GSON.toJson(update));
    }
    static void login(ServerPlayer player){PacketDistributor.sendToPlayer(player,new Snapshot(-1,GSON.toJson(get(player.level().getServer()).values.json),""));}
    static {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event)->{
            if(event.getEntity() instanceof ServerPlayer player)login(player);
        });
    }
}
