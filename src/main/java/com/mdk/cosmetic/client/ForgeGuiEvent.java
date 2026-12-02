package com.mdk.cosmetic.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;

public final class ForgeGuiEvent {
    private ForgeGuiEvent() {}

    public static final class Post extends MutableEvent {
        public static final EventBus<Post> BUS = EventBus.create(Post.class);
        private final GuiGraphicsExtractor graphics;
        private final DeltaTracker time;

        public Post(GuiGraphicsExtractor graphics, DeltaTracker time) {
            this.graphics = graphics;
            this.time = time;
        }

        public GuiGraphicsExtractor getGuiGraphics() { return graphics; }
        public DeltaTracker getPartialTick() { return time; }
    }
    public static final class Layer extends MutableEvent implements net.minecraftforge.eventbus.api.event.characteristic.Cancellable {
        public static final net.minecraftforge.eventbus.api.bus.CancellableEventBus<Layer> BUS = net.minecraftforge.eventbus.api.bus.CancellableEventBus.create(Layer.class);
        private final Identifier name;
        private final GuiGraphicsExtractor graphics;

        public Layer(Identifier name, GuiGraphicsExtractor graphics) {
            this.name = name;
            this.graphics = graphics;
        }

        public Identifier getName() { return name; }
        public GuiGraphicsExtractor getGuiGraphics() { return graphics; }
    }
}
