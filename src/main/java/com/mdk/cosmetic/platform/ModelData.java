package com.mdk.cosmetic.platform;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class ModelData {
    public interface Provider { ModelData getModelData(); }
    public static final ModelData EMPTY = new ModelData(Map.of());
    private final Map<ModelProperty<?>, Object> values;

    private ModelData(Map<ModelProperty<?>, Object> values) {
        this.values = values;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> key) { return (T) values.get(key); }

    public static ModelData of(BlockEntity entity) {
        return entity instanceof Provider provider ? provider.getModelData() : EMPTY;
    }

    @Override public boolean equals(Object other) {
        return this == other || other instanceof ModelData data && values.equals(data.values);
    }

    @Override public int hashCode() { return values.hashCode(); }

    public static Builder builder() { return new Builder(Map.of()); }
    public Builder derive() { return new Builder(values); }

    public static final class Builder {
        private final Map<ModelProperty<?>, Object> values;

        private Builder(Map<ModelProperty<?>, Object> initial) { values = new HashMap<>(initial); }
        public <T> Builder with(ModelProperty<T> key, T value) {
            values.put(key, value);
            return this;
        }
        public ModelData build() { return new ModelData(Map.copyOf(values)); }
    }
}

