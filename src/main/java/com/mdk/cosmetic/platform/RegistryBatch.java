package com.mdk.cosmetic.platform;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
public final class RegistryBatch<R> {
 private final DeferredRegister<R> delegate;
 private final String namespace;
 private final ResourceKey<? extends Registry<R>> key;
 private RegistryBatch(ResourceKey<? extends Registry<R>> key,String namespace){this.key=key;this.namespace=namespace;delegate=DeferredRegister.create(key,namespace);}
 public static <R> RegistryBatch<R> create(ResourceKey<? extends Registry<R>> key,String namespace){return new RegistryBatch<>(key,namespace);}
 public <T extends R> RegistryEntry<R,T> register(String id,Supplier<T> factory){return new RegistryEntry<>(key,delegate.register(id, () -> {
  var registry = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.getValue(key.identifier());
  try (var ignored = RegistryContext.enter(registry, net.minecraft.resources.Identifier.fromNamespaceAndPath(namespace, id))) {
   return factory.get();
  }
 }));}
 public void register(IEventBus bus){delegate.register(bus);}
 public void addAlias(net.minecraft.resources.Identifier from, net.minecraft.resources.Identifier to) {
  delegate.addAlias(from, to);
 }
}
