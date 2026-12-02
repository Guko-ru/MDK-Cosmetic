package com.mdk.cosmetic.platform.client;

import net.minecraft.world.entity.player.PlayerModelType;

import com.mdk.cosmetic.platform.Events;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import com.mdk.cosmetic.platform.ArmorDefinition;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.joml.Matrix4f;

public final class ClientEvents {
    private ClientEvents() {}

    public static final class FMLClientSetupEvent {
        public CompletableFuture<Void> enqueueWork(Runnable action) {
            action.run();
            return CompletableFuture.completedFuture(null);
        }
    }

    public static final class ClientTickEvent { public record Post() {} }
    public static final class ClientPlayerNetworkEvent { public record LoggingOut() {} }
    public static final class RenderGuiEvent { public record Post(GuiGraphicsExtractor getGuiGraphicsExtractor) {} }
    public static final class RenderFrameEvent { public record Pre(DeltaTracker getPartialTick) {} }
    public record MovementInputUpdateEvent(LocalPlayer getEntity, ClientInput getInput) {}

    public static final class RegisterKeyMappingsEvent {
        public void register(KeyMapping key) { KeyMappingHelper.registerKeyMapping(key); }
    }

    public static final class RegisterColorHandlersEvent {
        public static final class Item {
            public void register(CollectorItemModels.Tint provider, net.minecraft.world.level.ItemLike... items) {
                CollectorItemModels.tint(provider, java.util.Arrays.stream(items).map(net.minecraft.world.level.ItemLike::asItem).toArray(net.minecraft.world.item.Item[]::new));
            }
        }

        public static final class Block {
            @FunctionalInterface public interface BlockTint {
                int color(net.minecraft.world.level.block.state.BlockState state, net.minecraft.client.renderer.block.BlockAndTintGetter world,
                        net.minecraft.core.BlockPos pos, int tint);
            }
            public void register(BlockTint provider, net.minecraft.world.level.block.Block... blocks) {
                BlockColorRegistry.register(java.util.List.of(new BlockTintSource() {
                    @Override public int color(net.minecraft.world.level.block.state.BlockState state) {
                        return provider.color(state, null, null, 0);
                    }
                    @Override public int colorInWorld(net.minecraft.world.level.block.state.BlockState state,
                            net.minecraft.client.renderer.block.BlockAndTintGetter world, net.minecraft.core.BlockPos pos) {
                        return provider.color(state, world, pos, 0);
                    }
                }), blocks);
            }
        }
    }

    public static final class RegisterMenuScreensEvent {
        public <M extends AbstractContainerMenu,S extends Screen & MenuAccess<M>> void register(
                MenuType<M> menu, MenuScreens.ScreenConstructor<M,S> factory) {
            MenuScreens.register(menu, factory);
        }
    }

    public static final class EntityRenderersEvent {
        public static final class RegisterLayerDefinitions {
            public void registerLayerDefinition(ModelLayerLocation layer, Supplier<LayerDefinition> definition) {
                ModelLayerRegistry.registerModelLayer(layer, definition::get);
            }
        }

        public static final class RegisterRenderers {
            public <E extends Entity> void registerEntityRenderer(EntityType<? extends E> type, EntityRendererProvider<E> factory) {
                EntityRendererRegistry.register(type, factory);
            }

            public <T extends BlockEntity,S extends net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState> void registerBlockEntityRenderer(BlockEntityType<T> type,
                    BlockEntityRendererProvider<T,S> provider) {
                BlockEntityRenderers.register(type, provider);
            }
        }

        public record AddLayers(AvatarRenderer<?> renderer, PlayerModelType skin) {
            public List<PlayerModelType> getSkins() { return List.of(skin); }
            public AvatarRenderer<?> getSkin(PlayerModelType key) { return key == skin ? renderer : null; }
        }
    }

    public interface IClientItemExtensions {
        static IClientItemExtensions of(ItemStack stack) {
            return RegisterClientExtensionsEvent.EXTENSIONS.get(stack.getItem());
        }

        default Model getGenericArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot,
                HumanoidModel<?> original) { return original; }
        default void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model model,
                float stride, float amount, float partial, float age, float yaw, float pitch) {}
        default int getDefaultDyeColor(ItemStack stack) { return 0xFFA06540; }
        default int getArmorLayerTintColor(ItemStack stack, LivingEntity entity, ArmorDefinition.Layer layer, int i, int fallback) {
            return fallback;
        }
        default CollectorItemModels.EquipmentRenderer getCustomRenderer() { return null; }
    }

    public static final class RegisterClientExtensionsEvent {
        private static final Map<Item, IClientItemExtensions> EXTENSIONS = new java.util.IdentityHashMap<>();

        public void registerItem(IClientItemExtensions appearance, Item... items) {
            ArmorRenderer.register(new FabricArmorRenderer(appearance), items);
            for (var item : items) EXTENSIONS.put(item, appearance);
            var renderer = appearance.getCustomRenderer();
            if (renderer != null) {
                for (Item item : items) CollectorItemModels.equipment(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item), renderer);
            }
        }
    }

    public record RenderLevelStageEvent(Stage getStage, Camera getCamera, DeltaTracker getPartialTick,
            PoseStack getPoseStack, Frustum getFrustum, Matrix4f getProjectionMatrix,
            Matrix4f getModelViewMatrix, net.minecraft.client.renderer.SubmitNodeCollector submissions,
            net.minecraft.client.renderer.state.level.CameraRenderState cameraState) {
        public enum Stage { AFTER_ENTITIES, AFTER_BLOCK_ENTITIES, AFTER_TRANSLUCENT_BLOCKS, AFTER_LEVEL }
    }

    public record RegisterClientReloadListenersEvent(String namespace) {
        public void registerReloadListener(String name, net.minecraft.server.packs.resources.PreparableReloadListener listener) {
            var id = Identifier.fromNamespaceAndPath(namespace, name);
            ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new IdentifiableResourceReloadListener() {
                @Override public Identifier getFabricId() { return id; }

                @Override public CompletableFuture<Void> reload(SharedState resources, java.util.concurrent.Executor preparationExecutor,
                        PreparationBarrier barrier, java.util.concurrent.Executor reloadExecutor) {
                    return listener.reload(resources, preparationExecutor, barrier, reloadExecutor);
                }
            });
        }
    }

    public static final class InputEvent {
        public static final class InteractionKeyMappingTriggered extends Events.Event {
            private final InteractionHand hand;
            private final boolean attack;
            private final boolean useItem;
            private boolean swingHand = true;

            public InteractionKeyMappingTriggered(InteractionHand hand, boolean attack, boolean useItem) {
                this.hand = hand;
                this.attack = attack;
                this.useItem = useItem;
            }

            public InteractionHand getHand() { return hand; }
            public boolean isAttack() { return attack; }
            public boolean isUseItem() { return useItem; }
            public boolean shouldSwingHand() { return swingHand; }
            public void setSwingHand(boolean value) { swingHand = value; }
        }

        public static final class MouseScrollingEvent extends Events.Event {
            private final double delta;

            public MouseScrollingEvent(double delta) { this.delta = delta; }
            public double getScrollDeltaY() { return delta; }
        }
    }

    public static final class ScreenEvent {
        public static final class Opening extends Events.Event {
            private final Screen next;

            public Opening(Screen next) { this.next = next; }
            public Screen getNewScreen() { return next; }
        }

        public static final class Init {
            public record Post(Screen getScreen) {
                public List<net.minecraft.client.gui.components.AbstractWidget> getListenersList() {
                    return net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(getScreen);
                }

                public void addListener(net.minecraft.client.gui.components.AbstractWidget widget) {
                    getListenersList().add(widget);
                }
            }
        }
    }

    public static final class RenderHandEvent extends Events.Event {
        private final InteractionHand hand;

        public RenderHandEvent(InteractionHand hand) { this.hand = hand; }
        public InteractionHand getHand() { return hand; }
    }

    public static final class RenderBlockScreenEffectEvent extends Events.Event {
        public enum OverlayType { FIRE, WATER, BLOCK }
        private final OverlayType type;

        public RenderBlockScreenEffectEvent(OverlayType type) { this.type = type; }
        public OverlayType getOverlayType() { return type; }
    }

    public static final class RenderGuiLayerEvent {
        public static final class Pre extends Events.Event {
            private final Identifier name;
            private final GuiGraphicsExtractor graphics;

            public Pre(Identifier name, GuiGraphicsExtractor graphics) {
                this.name = name;
                this.graphics = graphics;
            }

            public Identifier getName() { return name; }
            public GuiGraphicsExtractor getGuiGraphicsExtractor() { return graphics; }
        }
    }

    public static final class RenderNameTagEvent {
        private final Entity entity;
        private com.mdk.cosmetic.platform.TriState decision = com.mdk.cosmetic.platform.TriState.DEFAULT;

        public RenderNameTagEvent(Entity entity) { this.entity = entity; }
        public Entity getEntity() { return entity; }
        public com.mdk.cosmetic.platform.TriState decision() { return decision; }
        public void setCanRender(com.mdk.cosmetic.platform.TriState value) { decision = value; }
    }

    public static final class RenderPlayerEvent {
        public record Pre(net.minecraft.client.player.AbstractClientPlayer getEntity, AvatarRenderer<?> getRenderer) {}
        public record Post(net.minecraft.client.player.AbstractClientPlayer getEntity, AvatarRenderer<?> getRenderer) {}
    }

    public static final class RenderLivingEvent {
        public record Pre<E extends LivingEntity, M extends net.minecraft.client.model.EntityModel<?>>(
                E getEntity, net.minecraft.client.renderer.entity.LivingEntityRenderer<?,?,?> getRenderer) {}
        public record Post<E extends LivingEntity, M extends net.minecraft.client.model.EntityModel<?>>(
                E getEntity, net.minecraft.client.renderer.entity.LivingEntityRenderer<?,?,?> getRenderer) {}
    }

    public static final class ModelEvent {
        public record RegisterAdditional(Consumer<ContextualModel.Key> models) {
            public void register(ContextualModel.Key model) { models.accept(model); }
        }

        public static final class ModifyBakingResult {
            private final net.minecraft.world.level.block.state.BlockState state;
            private final net.minecraft.client.resources.model.ModelBaker baker;
            private net.minecraft.client.renderer.block.dispatch.BlockStateModel model;

            public ModifyBakingResult(net.minecraft.world.level.block.state.BlockState state,
                    net.minecraft.client.resources.model.ModelBaker baker,
                    net.minecraft.client.renderer.block.dispatch.BlockStateModel model) {
                this.state = state;
                this.baker = baker;
                this.model = model;
            }

            public net.minecraft.world.level.block.state.BlockState state() { return state; }
            public net.minecraft.client.resources.model.ModelBaker baker() { return baker; }
            public net.minecraft.client.renderer.block.dispatch.BlockStateModel model() { return model; }
            public void replace(net.minecraft.client.renderer.block.dispatch.BlockStateModel value) { model = value; }
        }
    }

    public static final class ViewportEvent {
        public static final class ComputeCameraAngles {
            private float pitch, yaw, roll;

            public ComputeCameraAngles(float pitch, float yaw, float roll) {
                this.pitch = pitch;
                this.yaw = yaw;
                this.roll = roll;
            }

            public float getPitch() { return pitch; }
            public void setPitch(float value) { pitch = value; }
            public float getYaw() { return yaw; }
            public void setYaw(float value) { yaw = value; }
            public float getRoll() { return roll; }
            public void setRoll(float value) { roll = value; }
        }

        public static final class ComputeFogColor {
            private final Camera camera;
            private final double partialTick;
            private float red, green, blue;

            public ComputeFogColor(Camera camera, double partialTick, float red, float green, float blue) {
                this.camera = camera;
                this.partialTick = partialTick;
                this.red = red;
                this.green = green;
                this.blue = blue;
            }

            public Camera getCamera() { return camera; }
            public double getPartialTick() { return partialTick; }
            public float getRed() { return red; }
            public void setRed(float value) { red = value; }
            public float getGreen() { return green; }
            public void setGreen(float value) { green = value; }
            public float getBlue() { return blue; }
            public void setBlue(float value) { blue = value; }
        }

        public static final class RenderFog extends Events.Event {
            private final Camera camera;
            private final boolean sky;
            private final double partialTick;
            private float near, far;

            public RenderFog(Camera camera, boolean sky, double partialTick, float near, float far) {
                this.camera = camera;
                this.sky = sky;
                this.partialTick = partialTick;
                this.near = near;
                this.far = far;
            }

            public Camera getCamera() { return camera; }
            public boolean isSky() { return sky; }
            public net.minecraft.world.level.material.FogType getType() { return camera.getFluidInCamera(); }
            public double getPartialTick() { return partialTick; }
            public float getNearPlaneDistance() { return near; }
            public void setNearPlaneDistance(float value) { near = value; }
            public float getFarPlaneDistance() { return far; }
            public void setFarPlaneDistance(float value) { far = value; }
        }
    }

}

