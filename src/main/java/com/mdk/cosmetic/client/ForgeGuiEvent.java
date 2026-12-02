package com.mdk.cosmetic.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

public final class ForgeGuiEvent {
    private ForgeGuiEvent() {}

    public static final class Post extends Event {
        private final GuiGraphics graphics;
        private final DeltaTracker time;

        public Post(GuiGraphics graphics, DeltaTracker time) {
            this.graphics = graphics;
            this.time = time;
        }

        public GuiGraphics getGuiGraphics() { return graphics; }
        public DeltaTracker getPartialTick() { return time; }
    }

    @Cancelable
    public static final class Layer extends Event {
        private final ResourceLocation name;
        private final GuiGraphics graphics;

        public Layer(ResourceLocation name, GuiGraphics graphics) {
            this.name = name;
            this.graphics = graphics;
        }

        public ResourceLocation getName() { return name; }
        public GuiGraphics getGuiGraphics() { return graphics; }
    }
}
