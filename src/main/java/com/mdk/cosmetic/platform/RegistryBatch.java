package com.mdk.cosmetic.platform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public class RegistryBatch<R> {
    private final Registry<R> registry;
    private final String namespace;
    private final List<RegistryEntry<R,?>> entries=new ArrayList<>();
    private RegistryBatch(Registry<R> registry,String namespace){this.registry=registry;this.namespace=namespace;}
    @SuppressWarnings("unchecked") public static <R> RegistryBatch<R> create(ResourceKey<? extends Registry<R>> key,String namespace){return new RegistryBatch<>((Registry<R>)BuiltInRegistries.REGISTRY.getValue(key.location()),namespace);}
    public static <R> RegistryBatch<R> createValues(String namespace) {
        return new RegistryBatch<>(null, namespace);
    }
    public static Blocks createBlocks(String namespace) {
        return new Blocks(namespace);
    }
    public static Items createItems(String namespace) {
        return new Items(namespace);
    }
    public static final class Blocks extends RegistryBatch<Block> {
        private Blocks(String namespace) { super(BuiltInRegistries.BLOCK, namespace); }
    }
    public static final class Items extends RegistryBatch<Item> {
        private Items(String namespace) { super(BuiltInRegistries.ITEM, namespace); }
    }
    public ResourceKey<?> key() { return registry.key(); }
    public void addAlias(ResourceLocation former, ResourceLocation replacement) {
        RegistryAliases.register(key(), former, replacement);
    }
    public void register(FabricLifecycle lifecycle) { lifecycle.register(this); }
    public <T extends R> RegistryEntry<R,T> register(String name,Supplier<T> factory){var entry=new RegistryEntry<R,T>(registry,ResourceLocation.fromNamespaceAndPath(namespace,name),factory);entries.add(entry);return entry;}
    public void registerAll(){entries.forEach(RegistryEntry::register);}
}
