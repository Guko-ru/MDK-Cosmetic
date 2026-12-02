package com.mdk.cosmetic.platform;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;


/** Native Forge loot modifier: retains the original chest conditions and probabilities. */
public final class CollectorChestLootModifier extends LootModifier {
 public static final MapCodec<CollectorChestLootModifier> CODEC=RecordCodecBuilder.mapCodec(instance->codecStart(instance).and(ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("table").forGetter(value->value.table)).apply(instance,CollectorChestLootModifier::new));
 private final ResourceKey<LootTable> table;
 public CollectorChestLootModifier(LootItemCondition[] conditions,ResourceKey<LootTable> table){super(conditions);this.table=table;}
 public static void register(IEventBus bus){
  var serializers=DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,"mdkcosmetic");
  serializers.register("add_chest_table",()->CODEC);serializers.register(bus);
 }
 @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generated,LootContext context){
  context.getResolver().get(table).ifPresent(holder->holder.value().getRandomItemsRaw(context,generated::add));return generated;
 }
 @Override public MapCodec<? extends IGlobalLootModifier> codec(){return CODEC;}
}
