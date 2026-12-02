package com.mdk.cosmetic.platform;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
public final class RegistryBatch<R> {
 private final DeferredRegister<R> delegate;
 private final String namespace;
 private final ResourceKey<? extends Registry<R>> key;
 private RegistryBatch(ResourceKey<? extends Registry<R>> key,String namespace){this.key=key;this.namespace=namespace;delegate=DeferredRegister.create(key,namespace);}
 public static <R> RegistryBatch<R> create(ResourceKey<? extends Registry<R>> key,String namespace){return new RegistryBatch<>(key,namespace);}
 public <T extends R> RegistryEntry<R,T> register(String id,Supplier<T> factory){return new RegistryEntry<>(key,delegate.register(id, () -> {
  var registry = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.getValue(key.location());
  try (var ignored = RegistryContext.enter(registry, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(namespace, id))) {
   return factory.get();
  }
 }));}
 public void register(BusGroup bus){delegate.register(bus);}
 public void addAlias(net.minecraft.resources.ResourceLocation from, net.minecraft.resources.ResourceLocation to) {
  if (net.minecraftforge.registries.RegistryManager.ACTIVE.getRegistry(key.location())
          instanceof net.minecraftforge.registries.ForgeRegistry<?> registry) registry.addAlias(from, to);
 }
}
