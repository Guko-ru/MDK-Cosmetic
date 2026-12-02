package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.Networking.RegisterPayloadHandlersEvent;
import com.mdk.cosmetic.platform.Networking;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;




/** Persistent autocrafting queue associated with a single phase-II memory. */

public final class CollectorAutocraft {

    public static final int MAX_STEPS = 32, MAX_AMOUNT = 1_000_000, NAME_LENGTH = 48, TASK_PAGE = 16;

    public static final int STANDARD_PURCHASES = 32, TASK_PRICE = 32;

    private static final int CATALOG_PAGE = 256, MAX_MISSING = 12;

    private static final long NORMAL_INTERVAL = 8;

    private static final Map<RecipeManager,Catalog> CATALOGS = new WeakHashMap<>();

    private record Catalog(Object revision, List<RecipeEntry> rows, List<RecipeEntry> smelting) {}



    public record StepInput(ResourceLocation recipe, int amount, ResourceLocation ingredient) {

        public StepInput(ResourceLocation recipe,int amount) { this(recipe,amount,null); }

    }

    public record RecipeEntry(ResourceLocation id, boolean meteor, ItemStack output, ItemStack input) {

        public RecipeEntry(ResourceLocation id, boolean meteor, ItemStack output) { this(id,meteor,output,ItemStack.EMPTY); }

    }

    public record FluidShortage(int liquidIndex, int millibuckets) {}

    public record StepView(ResourceLocation recipe, int amount, int completed, String status, List<ItemStack> missing, int furnace,

            ResourceLocation ingredient, List<FluidShortage> missingFluids) {}

    public record TaskView(int id, String name, boolean meteor, boolean mixing, boolean running, String status, List<StepView> steps) {}



    public record Request(int menu, int action, int task, String name, boolean meteor, List<StepInput> steps, int page,

            boolean smelt, int taskPage, int detail, boolean mixing)

            implements CustomPacketPayload {

        public Request(int menu,int action,int task,String name,boolean meteor,List<StepInput> steps,int page) {

            this(menu,action,task,name,meteor,steps,page,false,0,-1);

        }

        public Request(int menu,int action,int task,String name,boolean meteor,List<StepInput> steps,int page,

                boolean smelt,int taskPage,int detail) {

            this(menu,action,task,name,meteor,steps,page,smelt,taskPage,detail,false);

        }

        static final Type<Request> TYPE = new Type<>(CollectorHelpers.id("autocraft_request"));

        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC = StreamCodec.of((b,p) -> {

            b.writeVarInt(p.menu); b.writeByte(p.action); b.writeVarInt(p.task); b.writeUtf(p.name,NAME_LENGTH);

            b.writeBoolean(p.meteor); b.writeVarInt(p.steps.size());

            for (var step : p.steps) {

                b.writeResourceLocation(step.recipe); b.writeVarInt(step.amount); writeIngredient(b,step.ingredient);

            }

            b.writeVarInt(p.page); b.writeBoolean(p.smelt); b.writeVarInt(p.taskPage); b.writeVarInt(p.detail);

            b.writeBoolean(p.mixing);

        }, b -> {

            int menu = b.readVarInt(), action = b.readUnsignedByte(), task = b.readVarInt();

            String name = b.readUtf(NAME_LENGTH);

            boolean meteor = b.readBoolean();

            var steps = new ArrayList<StepInput>();

            for (int count = size(b,MAX_STEPS); count > 0; count--)

                steps.add(new StepInput(b.readResourceLocation(),b.readVarInt(),readIngredient(b)));

            return new Request(menu, action, task, name, meteor, steps, b.readVarInt(), b.readBoolean(), b.readVarInt(), b.readVarInt(),

                    b.readBoolean());

        });

        @Override public Type<Request> type() { return TYPE; }

    }



    public record Snapshot(int menu, boolean ready, boolean meteor, List<RecipeEntry> recipes, List<TaskView> tasks,

            String result, int page, int pages, boolean smelt, int taskPage, int taskTotal, int smeltUsed,

            int furnaceCount, int boughtTasks, TaskView detail, boolean mixingReady) implements CustomPacketPayload {

        static final Type<Snapshot> TYPE = new Type<>(CollectorHelpers.id("autocraft_state"));

        static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC = StreamCodec.of((b,p) -> {

            b.writeVarInt(p.menu); b.writeBoolean(p.ready); b.writeBoolean(p.meteor); b.writeUtf(p.result,32);

            b.writeVarInt(p.page); b.writeVarInt(p.pages); b.writeVarInt(p.recipes.size());

            for (var entry : p.recipes) {

                b.writeResourceLocation(entry.id); b.writeBoolean(entry.meteor); ItemStack.STREAM_CODEC.encode(b,entry.output);

                ItemStack.OPTIONAL_STREAM_CODEC.encode(b,entry.input);

            }

            b.writeVarInt(p.tasks.size());

            for (var task : p.tasks) writeTask(b,task);

            b.writeBoolean(p.smelt); b.writeVarInt(p.taskPage); b.writeVarInt(p.taskTotal);

            b.writeVarInt(p.smeltUsed); b.writeVarInt(p.furnaceCount); b.writeVarInt(p.boughtTasks);

            b.writeBoolean(p.detail != null);

            if (p.detail != null) writeTask(b,p.detail);

            b.writeBoolean(p.mixingReady);

        }, b -> {

            int menu = b.readVarInt();

            boolean ready = b.readBoolean(), meteor = b.readBoolean();

            String result = b.readUtf(32);

            int page = b.readVarInt(), pages = b.readVarInt();

            var recipes = new ArrayList<RecipeEntry>();

            for (int count = size(b,CATALOG_PAGE); count > 0; count--)

                recipes.add(new RecipeEntry(b.readResourceLocation(),b.readBoolean(),ItemStack.STREAM_CODEC.decode(b),

                        ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));

            var tasks = new ArrayList<TaskView>();

            for (int count = size(b,TASK_PAGE); count > 0; count--) tasks.add(readTask(b));

            return new Snapshot(menu,ready,meteor,recipes,tasks,result,page,pages,b.readBoolean(),b.readVarInt(),

                    b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean() ? readTask(b) : null,b.readBoolean());

        });

        private static void writeTask(RegistryFriendlyByteBuf b,TaskView task) {

                b.writeVarInt(task.id); b.writeUtf(task.name,NAME_LENGTH); b.writeBoolean(task.meteor); b.writeBoolean(task.mixing);

                b.writeBoolean(task.running);

                b.writeUtf(task.status,32); b.writeVarInt(task.steps.size());

                for (var step : task.steps) {

                    b.writeResourceLocation(step.recipe); b.writeVarInt(step.amount); b.writeVarInt(step.completed);

                    b.writeUtf(step.status,32); b.writeVarInt(step.missing.size());

                    for (var stack : step.missing) ItemStack.STREAM_CODEC.encode(b,stack);

                    b.writeVarInt(step.furnace);

                    writeIngredient(b,step.ingredient);

                    b.writeVarInt(step.missingFluids.size());

                    for (var fluid : step.missingFluids) {

                        b.writeVarInt(fluid.liquidIndex);

                        b.writeVarInt(fluid.millibuckets);

                    }

                }

        }

        private static TaskView readTask(RegistryFriendlyByteBuf b) {

                int id = b.readVarInt();

                String name = b.readUtf(NAME_LENGTH);

                boolean meteor = b.readBoolean(), mixing = b.readBoolean(), running = b.readBoolean();

                String status = b.readUtf(32);

                var steps = new ArrayList<StepView>();

                for (int n = size(b,MAX_STEPS); n > 0; n--) {

                    var recipe = b.readResourceLocation();

                    int amount = b.readVarInt(), completed = b.readVarInt();

                    String stepStatus = b.readUtf(32);

                    var missing = new ArrayList<ItemStack>();

                    for (int m = size(b,MAX_MISSING); m > 0; m--) missing.add(ItemStack.STREAM_CODEC.decode(b));

                    int furnace = b.readVarInt();

                    var ingredient = readIngredient(b);

                    var fluids = new ArrayList<FluidShortage>();

                    for (int f = size(b,2); f > 0; f--) fluids.add(new FluidShortage(b.readVarInt(),b.readVarInt()));

                    steps.add(new StepView(recipe,amount,completed,stepStatus,missing,furnace,ingredient,fluids));

                }

                return new TaskView(id,name,meteor,mixing,running,status,steps);

        }

        @Override public Type<Snapshot> type() { return TYPE; }

    }



    private static void writeIngredient(RegistryFriendlyByteBuf b,ResourceLocation ingredient) {

        b.writeBoolean(ingredient != null);

        if (ingredient != null) b.writeResourceLocation(ingredient);

    }



    private static ResourceLocation readIngredient(RegistryFriendlyByteBuf b) {

        return b.readBoolean() ? b.readResourceLocation() : null;

    }



    private static int size(RegistryFriendlyByteBuf b,int limit) {

        int size = b.readVarInt();

        if (size < 0 || size > limit) throw new IllegalArgumentException("Invalid autocrafting list size");

        return size;

    }



    private static final class Step {

        final StepInput spec;

        int completed;

        int furnace = -1;

        String status = "idle";

        List<ItemStack> missing = List.of();

        List<FluidShortage> missingFluids = List.of();

        Step(StepInput spec) { this.spec = spec; }

        boolean finished() { return spec.amount > 0 && completed >= spec.amount; }

        void status(String status) { this.status = status; missing = List.of(); missingFluids = List.of(); }

        StepView view(boolean running, String paused) {

            return new StepView(spec.recipe,spec.amount,completed,finished() ? "done" : !running ? paused : status,

                    running ? missing : List.of(),furnace,spec.ingredient,running ? missingFluids : List.of());

        }

    }



    private static final class Task {

        final int id;

        final String name;

        final boolean meteor;

        final boolean smelt;

        final boolean mixing;

        final List<Step> steps;

        boolean running;

        String stopped = "idle";

        int repeatCursor;

        boolean repeatNext;

        Task(int id,String name,boolean meteor,boolean smelt,boolean mixing,List<Step> steps) {

            this.id = id; this.name = name; this.meteor = meteor; this.smelt = smelt; this.mixing = mixing; this.steps = steps;

        }

        boolean done() { return !steps.isEmpty() && steps.stream().allMatch(Step::finished); }

        Step next() {

            Step finite = null, repeated = null;

            for (var step : steps) {

                if (step.spec.amount > 0 && !step.finished()) { finite = step; break; }

            }

            if (finite == null || repeatNext) {

                for (int n = 0; n < steps.size(); n++) {

                    int i = (n + repeatCursor) % steps.size();

                    if (steps.get(i).spec.amount != 0) continue;

                    repeated = steps.get(i);

                    repeatCursor = (i + 1) % steps.size();

                    break;

                }

            }

            repeatNext = repeated == null;

            return repeated != null ? repeated : finite;

        }

        TaskView view(boolean ready, boolean meteorReady,boolean mixingReady,boolean detail) {

            String blocked = !ready ? "no_connection" : meteor && !meteorReady || mixing && !mixingReady ? "unavailable" : "";

            String status;

            if (done()) status = "done";

            else if (!running) status = stopped;

            else if (!blocked.isEmpty()) status = blocked;

            else if (steps.stream().anyMatch(step -> !step.finished() && step.status.equals("working"))) status = "working";

            else status = steps.stream().filter(step -> !step.finished() && !step.status.equals("idle")).findFirst()

                        .map(step -> step.status).orElse("working");

            var views = !detail ? List.<StepView>of() : steps.stream().map(step -> step.view(running && blocked.isEmpty(),

                    running ? blocked : stopped)).toList();

            return new TaskView(id,name,meteor,mixing,running,status,views);

        }

    }



    private final CollectorMemoryCoreBlockEntity core;

    private final List<Task> crafts = new ArrayList<>(), smelts = new ArrayList<>();

    private final Map<Integer,Task> byId = new java.util.HashMap<>();

    private final List<Task> activeCrafts = new ArrayList<>(), activeSmelts = new ArrayList<>();

    private int nextId = 1, cursor, boughtTasks, smeltUsed;

    private long nextWork;

    private record MeteorCast(Task task, Step step, long finishesAt) {}

    private MeteorCast meteorCast;

    CollectorAutocraft(CollectorMemoryCoreBlockEntity core) { this.core = core; }

    boolean isEmpty() { return byId.isEmpty() && boughtTasks == 0; }



    private List<Task> tasks(boolean smelt) { return smelt ? smelts : crafts; }

    private Task task(int id,boolean smelt) {

        var task = byId.get(id);

        return task != null && task.smelt == smelt ? task : null;

    }

    public static net.minecraft.world.item.Item taskCurrency(int bought) {

        return bought < CollectorGameSettings.integer("economy.autocraft_standard_purchases") ? MDKCosmetic.CHARGED_POWER_ESSENCE.get() : MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();

    }

    public static int taskPrice(){return CollectorGameSettings.integer("economy.autocraft_task_price");}



    public static void register(RegisterPayloadHandlersEvent event) {

        var reg = event.registrar("4");

        reg.playToServer(Request.TYPE,Request.CODEC,(packet,context) -> {

            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()

                    || !(player.containerMenu instanceof CollectorLinkMenu menu)

                    || packet.menu != menu.containerId || !menu.stillValid(player)) return;

            var core = menu.craftingMemory();

            if (core == null || !(core.getLevel() instanceof ServerLevel level)) {

                Networking.sendToPlayer(player,new Snapshot(packet.menu,false,false,List.of(),List.of(),"unavailable",

                        -1,0,packet.smelt,0,0,0,0,0,null,false));

                return;

            }

            Networking.sendToPlayer(player,core.autocraft().handle(level,player,menu,packet));

        });

        reg.playToClient(Snapshot.TYPE,Snapshot.CODEC,(packet,context) ->

                com.mdk.cosmetic.client.CollectorAutocraftPanel.receive(packet));

    }



    private Snapshot handle(ServerLevel level,ServerPlayer player,CollectorLinkMenu menu,Request request) {

        boolean ready = core.automationReady();

        boolean meteor = ready && !request.smelt && CollectorAutocraftSpire.ready(core);

        boolean mixing = ready && !request.smelt && !CollectorExtractor.linkedMixers(core).isEmpty();

        var task = task(request.task,request.smelt);

        String result = switch (request.action) {

            case 0 -> "";

            case 1 -> ready ? saveTask(level,player,menu,request,task,meteor,mixing) : "unavailable";

            case 2 -> {

                if (task == null) yield "stale";

                if (!ready || task.meteor && !meteor || task.mixing && !mixing || task.steps.isEmpty()) yield "unavailable";

                if (task.smelt && task.steps.stream().anyMatch(step -> (task.done() || !step.finished())

                        && !core.smelter().canStartAutomatic(step.furnace))) yield "furnace_busy";

                if (task.done()) for (var step : task.steps) { step.completed = 0; step.status("idle"); }

                running(task,true);

                if (task.smelt) for (var step : task.steps) if (!step.finished()) {

                    core.smelter().lockAutomatic(step.furnace);

                    step.status("working");

                }

                core.setChanged();

                yield "started";

            }

            case 3 -> {

                if (task == null) yield "stale";

                interrupt(task);

                running(task,false); task.stopped = "stopped"; core.setChanged();

                yield "stopped";

            }

            case 4 -> {

                if (task == null) yield "stale";

                interrupt(task);

                running(task,false);

                tasks(task.smelt).remove(task); byId.remove(task.id);

                if (task.smelt) smeltUsed -= task.steps.size();

                core.setChanged();

                yield "removed";

            }

            default -> "invalid";

        };

        List<RecipeEntry> recipes = List.of();

        int page = -1, pages = 0;

        if (request.action == 0 && request.page >= 0) {

            var entries = catalog(level,request.smelt);

            pages = (entries.size() + CATALOG_PAGE - 1) / CATALOG_PAGE;

            if (request.page < pages) {

                page = request.page;

                recipes = entries.subList(page * CATALOG_PAGE,Math.min(entries.size(),(page + 1) * CATALOG_PAGE));

            }

        }

        var tasks = tasks(request.smelt);

        int taskPage = Math.clamp(request.taskPage,0,Math.max(0,(tasks.size()-1)/TASK_PAGE));

        int from = taskPage * TASK_PAGE;

        var views = tasks.subList(from,Math.min(tasks.size(),from+TASK_PAGE)).stream().map(t -> t.view(ready,meteor,mixing,false)).toList();

        var detail = task(request.detail,request.smelt);

        return new Snapshot(request.menu,ready,meteor,recipes,views,result,page,pages,request.smelt,taskPage,tasks.size(),

                smeltUsed,core.smelter().count(),boughtTasks,detail == null ? null : detail.view(ready,meteor,mixing,true),mixing);

    }



    private static List<RecipeEntry> catalog(ServerLevel level,boolean smelt) {

        RecipeManager manager = level.getServer().getRecipeManager();

        var revision = manager.getRecipes();

        var cached = CATALOGS.get(manager);

        if (cached == null || cached.revision != revision) {

            var rows = new ArrayList<>(CollectorAutocraftRecipe.catalog(level));

            for (var blend : CollectorExtractCatalog.BLENDS) {

                rows.add(new RecipeEntry(CollectorHelpers.id("mix/" + blend.liquid().id()),false,

                        new ItemStack(CollectorEssenceIndustry.element(blend.solid()))));

                var refined = CollectorExtractCatalog.refinedItem(blend.solid());

                if (refined != Items.AIR)

                    rows.add(new RecipeEntry(CollectorHelpers.id("mix/refine/" + blend.liquid().id()),false,new ItemStack(refined)));

            }

            var cooking = CollectorMemorySmelter.smeltingCatalog(level).stream()

                    .flatMap(holder -> smeltingEntries(level,holder.id().location(),holder.value(),null).stream())

                    .sorted(java.util.Comparator.comparing(RecipeEntry::id)

                            .thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.input.getItem()))).toList();

            cached = new Catalog(revision,List.copyOf(rows),cooking);

            CATALOGS.put(manager,cached);

        }

        return smelt ? cached.smelting : cached.rows;

    }



    private static List<RecipeEntry> smeltingEntries(ServerLevel level,ResourceLocation id,Recipe<SingleRecipeInput> recipe,

            ResourceLocation selected) {

        var variants = new LinkedHashMap<ResourceLocation,RecipeEntry>();

        var ingredients = recipe.placementInfo().ingredients();

        for (var ingredient : ingredients) for (var example : NativeRecipes.examples(ingredient))

            addSmeltingEntry(level,id,recipe,selected,variants,example);



        // Some mod recipes only describe their inputs in the match predicate.

        if ((variants.isEmpty() || ingredients.stream().anyMatch(i -> ((net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient) (Object) i).getCustomIngredient() != null)) && selected == null) {

            for (var item : BuiltInRegistries.ITEM)

                addSmeltingEntry(level,id,recipe,null,variants,new ItemStack(item));

        } else if (variants.isEmpty() && selected != null && BuiltInRegistries.ITEM.containsKey(selected)) {

            addSmeltingEntry(level,id,recipe,selected,variants,new ItemStack(BuiltInRegistries.ITEM.getValue(selected)));

        }

        return List.copyOf(variants.values());

    }



    private static void addSmeltingEntry(ServerLevel level,ResourceLocation id,Recipe<SingleRecipeInput> recipe,

            ResourceLocation selected,Map<ResourceLocation,RecipeEntry> variants,ItemStack example) {

        if (example.isEmpty() || !example.isItemEnabled(level.enabledFeatures())) return;

        var itemId = BuiltInRegistries.ITEM.getKey(example.getItem());

        if (variants.containsKey(itemId) || selected != null && !selected.equals(itemId)) return;

        var stack = example.copyWithCount(1);

        var input = new SingleRecipeInput(stack);

        if (!recipe.matches(input,level)) return;

        var output = recipe.assemble(input,level.registryAccess());

        if (!output.isEmpty() && output.isItemEnabled(level.enabledFeatures()))

            variants.put(itemId,new RecipeEntry(id,false,output,stack));

    }



    public static CollectorExtractCatalog.Blend mixingRecipe(ResourceLocation id) {

        if (!id.getNamespace().equals(MDKCosmetic.MOD_ID) || !id.getPath().startsWith("mix/")) return null;

        boolean refined = isRefined(id);

        int index = CollectorExtractCatalog.blendIndex(id.getPath().substring(refined ? "mix/refine/".length() : "mix/".length()));

        if (index < 0) return null;

        var recipe = CollectorExtractCatalog.BLENDS.get(index);

        return refined && CollectorExtractCatalog.refinedItem(recipe.solid()) == Items.AIR ? null : recipe;

    }



    private static boolean isRefined(ResourceLocation id) { return id.getPath().startsWith("mix/refine/"); }



    private static int batchSize(ServerLevel level,StepInput input,boolean meteor,boolean smelt,boolean mixing) {

        if (!smelt) {

            if (input.ingredient != null) return 0;

            if (mixing) return mixingRecipe(input.recipe) == null ? 0 : 1;

            var recipe = CollectorAutocraftRecipe.resolve(level,input.recipe,meteor);

            return recipe == null ? 0 : recipe.batchSize();

        }

        var smelting = CollectorMemorySmelter.smeltingRecipe(level,input.recipe);

        if (smelting == null) return 0;

        var entries = smeltingEntries(level,input.recipe,smelting,input.ingredient);

        if (input.ingredient != null) return entries.isEmpty() ? 0 : entries.getFirst().output.getCount();

        var original = NativeRecipes.output(smelting, level);

        return !original.isEmpty() ? original.getCount() : entries.isEmpty() ? 0 : entries.getFirst().output.getCount();

    }



    private String saveTask(ServerLevel level,ServerPlayer player,CollectorLinkMenu menu,Request request,Task previous,

            boolean meteorReady,boolean mixingReady) {

        if (request.task >= 0 && previous == null) return "stale";

        if (request.steps.size() > MAX_STEPS || previous == null && nextId == Integer.MAX_VALUE) return "limit";

        if (request.steps.isEmpty()) return "invalid";

        if (request.smelt && (request.meteor || request.mixing) || request.meteor && request.mixing) return "invalid";

        if (request.smelt && (long)smeltUsed - (previous == null ? 0 : previous.steps.size()) + request.steps.size()

                > core.smelter().count()) return "furnace_limit";

        if (request.meteor && !meteorReady || request.mixing && !mixingReady) return "unavailable";

        String name = request.name.strip();

        if (name.isEmpty()) return "blank";

        if (name.length() > NAME_LENGTH || name.codePoints().anyMatch(Character::isISOControl)) return "invalid";

        var steps = new ArrayList<Step>();

        for (var input : request.steps) {

            int batch = batchSize(level,input,request.meteor,request.smelt,request.mixing);

            if (batch == 0 || input.amount < 0 || input.amount > MAX_AMOUNT || input.amount % batch != 0)

                return "invalid";

            steps.add(new Step(input));

        }

        if (previous == null && !request.smelt) {

            var currency = taskCurrency(boughtTasks);

            if (!menu.marketCanPay(player,currency,taskPrice())) return "no_money";

            menu.marketPay(player,currency,taskPrice());

            boughtTasks++;

        }

        if (request.smelt) assignFurnaces(previous,steps);

        var tasks = tasks(request.smelt);

        var newTask = new Task(previous == null ? nextId++ : previous.id,name,request.meteor,request.smelt,request.mixing,steps);

        if (previous == null) tasks.add(newTask);

        else {

            if (previous.meteor == request.meteor && previous.mixing == request.mixing) restoreProgress(previous.steps,steps);

            newTask.stopped = previous.running ? "stopped" : previous.stopped;

            interrupt(previous);

            running(previous,false);

            tasks.set(tasks.indexOf(previous),newTask);

        }

        byId.put(newTask.id,newTask);

        core.setChanged();

        return "saved";

    }



    private void assignFurnaces(Task previous,List<Step> steps) {

        var occupied = new java.util.HashSet<Integer>();

        for (var task : smelts) if (task != previous) for (var step : task.steps) occupied.add(step.furnace);

        int reserved = previous == null ? 0 : previous.steps.size();

        for (int i = 0; i < Math.min(reserved,steps.size()); i++) {

            int furnace = previous.steps.get(i).furnace;

            steps.get(i).furnace = furnace;

            occupied.add(furnace);

        }

        int index = 0;

        for (var step : steps) if (step.furnace < 0) {

            while (occupied.contains(index)) index++;

            step.furnace = index++;

        }

        smeltUsed += steps.size() - reserved;

    }



    private void running(Task task,boolean value) {

        if (task.running == value) return;

        task.running = value;

        var active = task.smelt ? activeSmelts : activeCrafts;

        if (value) active.add(task);

        else {

            active.remove(task);

            if (task.smelt) for (var step : task.steps) core.smelter().releaseAutomatic(step.furnace);

        }

    }



    private static void restoreProgress(List<Step> previous,List<Step> current) {

        var remaining = new ArrayList<>(previous);

        var moved = new ArrayList<Step>();

        for (int i = 0; i < current.size(); i++) {

            var step = current.get(i);

            if (i < previous.size() && step.spec.equals(previous.get(i).spec)) {

                step.completed = previous.get(i).completed;

                remaining.remove(previous.get(i));

            } else moved.add(step);

        }

        for (var step : moved) {

            var prior = remaining.stream().filter(entry -> entry.spec.equals(step.spec)).findFirst();

            prior.ifPresent(entry -> {

                step.completed = entry.completed;

                remaining.remove(entry);

            });

        }

    }



    void tick() {

        if (!(core.getLevel() instanceof ServerLevel level)) return;

        long now = level.getGameTime();

        if (meteorCast != null) finishMeteor(level,now);

        if (activeCrafts.isEmpty() && activeSmelts.isEmpty() || !core.automationReady()) return;

        for (int i = activeSmelts.size() - 1; i >= 0; i--) {

            var task = activeSmelts.get(i);

            for (var step : task.steps) if (!step.finished()) smelt(level,step);

            if (task.done()) { running(task,false); core.setChanged(); }

        }

        if (now < nextWork) return;

        nextWork = now + NORMAL_INTERVAL;

        for (int i = 0; i < activeCrafts.size(); i++) {

            int index = (int)(((long)i + cursor) % activeCrafts.size());

            var task = activeCrafts.get(index);

            if (task.meteor && (meteorCast != null || !core.assembly().isEmpty() || !CollectorAutocraftSpire.ready(core))) continue;

            var step = task.next();

            if (step != null) {

                if (task.mixing) mix(task,step);

                else craft(level,task,step,false);

            }

            cursor = activeCrafts.isEmpty() ? 0 : (index + (task.running ? 1 : 0)) % activeCrafts.size();

            return;

        }

    }



    private void smelt(ServerLevel level,Step step) {

        int remaining = step.spec.amount == 0 ? 0 : step.spec.amount - step.completed;

        var result = core.smelter().autoSmelt(level,step.furnace,step.spec.recipe,remaining,step.spec.ingredient);

        step.status = result.status();

        step.missing = result.missing();

        if (result.produced() <= 0) return;

        advance(step,result.produced());

        if (step.finished()) core.smelter().releaseAutomatic(step.furnace);

        core.setChanged();

    }



    private static void advance(Step step,int count) {

        step.completed = Math.min(Integer.MAX_VALUE - count,step.completed) + count;

        step.status(step.finished() ? "done" : "working");

    }



    private void mix(Task task,Step step) {

        var recipe = mixingRecipe(step.spec.recipe);

        if (recipe == null) { step.status("invalid"); return; }

        var mixers = CollectorExtractor.linkedMixers(core);

        if (mixers.isEmpty()) { step.status("unavailable"); return; }

        CollectorExtractor.AutoSolidResult shortage = null;

        boolean busy = false;

        for (var mixer : mixers) {

            var result = mixer.craftSolidForMemoryResult(core,recipe.liquid().id(),isRefined(step.spec.recipe));

            switch (result.status()) {

                case CRAFTED -> {

                    advance(step,1);

                    if (task.done()) running(task,false);

                    core.setChanged();

                    return;

                }

                case OUTPUT_FULL -> { step.status("no_space"); return; }

                case BUSY -> busy = true;

                case LIQUIDS -> {

                    if (shortage == null || result.firstMissing() + result.secondMissing()

                            < shortage.firstMissing() + shortage.secondMissing()) shortage = result;

                }

                case UNAVAILABLE -> { }

            }

        }

        if (shortage == null) { step.status(busy ? "mixer_busy" : "unavailable"); return; }

        step.status("waiting");

        var missing = new ArrayList<FluidShortage>(2);

        if (shortage.firstMissing() > 0)

            missing.add(new FluidShortage(CollectorExtractCatalog.index(recipe.first()),(int)shortage.firstMissing()));

        if (shortage.secondMissing() > 0)

            missing.add(new FluidShortage(CollectorExtractCatalog.index(recipe.second()),(int)shortage.secondMissing()));

        step.missingFluids = List.copyOf(missing);

    }



    private void finishMeteor(ServerLevel level,long now) {

        var cast = meteorCast;

        if (!cast.task.running || !core.assembly().isEmpty() || !CollectorAutocraftSpire.ready(core)) {

            interrupt(cast.task);

        } else if (now >= cast.finishesAt) {

            meteorCast = null;

            craft(level,cast.task,cast.step,true);

            nextWork = Math.max(nextWork,now + NORMAL_INTERVAL);

        }

    }



    private void interrupt(Task task) {

        if (meteorCast == null || meteorCast.task != task) return;

        meteorCast.step.status("idle");

        meteorCast = null;

        CollectorAutocraftSpire.cancel(core);

    }



    private void craft(ServerLevel level,Task task,Step step,boolean finishingCast) {

        var recipe = CollectorAutocraftRecipe.resolve(level,step.spec.recipe,task.meteor);

        if (recipe == null || step.spec.amount > 0 && (step.spec.amount - step.completed) % recipe.batchSize() != 0) {

            step.status("invalid");

            return;

        }

        var plan = recipe.plan(level,core);

        if (plan == null) { step.status("invalid"); return; }

        if (plan.inputs().isEmpty()) {

            step.status = "waiting";

            step.missing = plan.missing();

            return;

        }

        if (task.meteor && !finishingCast) {

            step.status("working");

            meteorCast = new MeteorCast(task,step,level.getGameTime() + CollectorMeteorAssembly.DURATION);

            CollectorAutocraftSpire.craft(core,plan.grid());

            return;

        }

        if (!core.craftStored(plan.inputs(),plan.products())) {

            step.status("no_space");

            return;

        }

        if (task.meteor) CollectorIndustryAchievements.minted(core, step.spec.recipe.getPath(), null);

        advance(step,recipe.batchSize());

        if (task.done()) running(task,false);

        core.setChanged();

    }



    CompoundTag save() {

        var data = new CompoundTag();

        var rows = new ListTag();

        data.putInt("NextId",nextId);

        data.putInt("BoughtTasks",boughtTasks);

        for (var task : java.util.stream.Stream.concat(crafts.stream(),smelts.stream()).toList()) {

            var row = new CompoundTag();

            row.putInt("Id",task.id); row.putString("Name",task.name); row.putBoolean("Meteor",task.meteor);

            row.putBoolean("Running",task.running); row.putString("Stopped",task.stopped);

            row.putBoolean("Smelt",task.smelt);

            row.putBoolean("Mixing",task.mixing);

            var list = new ListTag();

            for (var step : task.steps) {

                var item = new CompoundTag();

                item.putString("Recipe",step.spec.recipe.toString()); item.putInt("Amount",step.spec.amount);

                item.putInt("Completed",step.completed); list.add(item);

                if (task.smelt) item.putInt("Furnace",step.furnace);

                if (step.spec.ingredient != null) item.putString("Ingredient",step.spec.ingredient.toString());

            }

            row.put("Steps",list);

            rows.add(row);

        }

        data.put("Tasks",rows);

        return data;

    }



    void load(CompoundTag data) {

        for (var task : List.copyOf(activeSmelts)) running(task,false);

        crafts.clear(); smelts.clear(); byId.clear(); activeCrafts.clear();

        smeltUsed = 0;

        if (meteorCast != null) interrupt(meteorCast.task);

        cursor = 0; nextWork = 0;

        nextId = Math.max(1,data.getIntOr("NextId",0));

        boughtTasks = Math.max(0,data.getIntOr("BoughtTasks",0));

        var rows = data.getListOrEmpty("Tasks");

        var assigned = new java.util.HashSet<Integer>();

        for (int i = 0; i < rows.size(); i++) {

            var row = rows.getCompoundOrEmpty(i);

            String name = row.getStringOr("Name","");

            int id = row.getIntOr("Id",0);

            if (id < 1 || byId.containsKey(id) || name.isBlank() || name.length() > NAME_LENGTH) continue;

            boolean smelt = row.getBooleanOr("Smelt",false);

            var steps = new ArrayList<Step>();

            var list = row.getListOrEmpty("Steps");

            for (int j = 0; j < Math.min(list.size(),MAX_STEPS); j++) {

                var value = list.getCompoundOrEmpty(j);

                var recipe = ResourceLocation.tryParse(value.getStringOr("Recipe",""));

                int amount = value.getIntOr("Amount",0);

                if (recipe == null || amount < 0 || amount > MAX_AMOUNT) continue;

                var ingredient = smelt && value.getString("Ingredient").isPresent()

                        ? ResourceLocation.tryParse(value.getStringOr("Ingredient","")) : null;

                var step = new Step(new StepInput(recipe,amount,ingredient));

                step.completed = Math.clamp(value.getIntOr("Completed",0),0,amount == 0 ? Integer.MAX_VALUE : amount);

                if (smelt) {

                    step.furnace = value.getIntOr("Furnace",0);

                    if (step.furnace < 0 || step.furnace >= core.smelter().count() || !assigned.add(step.furnace)) continue;

                    smeltUsed++;

                }

                steps.add(step);

            }

            boolean mixing = !smelt && row.getBooleanOr("Mixing",false);

            var task = new Task(id,name,!smelt && !mixing && row.getBooleanOr("Meteor",false),smelt,mixing,steps);

            running(task,row.getBooleanOr("Running",false) && !steps.isEmpty() && !task.done());

            if (smelt && task.running) for (var step : steps) if (!step.finished()) core.smelter().lockAutomatic(step.furnace);

            task.stopped = row.getStringOr("Stopped","").equals("stopped") ? "stopped" : "idle";

            tasks(smelt).add(task);

            byId.put(id,task);

            nextId = Math.max(nextId,id == Integer.MAX_VALUE ? id : id + 1);

        }

    }

}

