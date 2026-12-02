package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderTypes;

import com.mdk.cosmetic.mixin.NativeClientInputAccess;
import com.mdk.cosmetic.*;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;


public final class CollectorHelpersClient {

    static final KeyMapping PHANTOM=new KeyMapping("key.mdkcosmetic.phantom",com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),CollectorEquipmentKeys.CATEGORY);
    static final KeyMapping INTERACT=new KeyMapping("key.mdkcosmetic.phantom_use",com.mojang.blaze3d.platform.InputConstants.KEY_G,CollectorEquipmentKeys.CATEGORY);
    static final KeyMapping TELEPORT=new KeyMapping("key.mdkcosmetic.phantom_tp",com.mojang.blaze3d.platform.InputConstants.KEY_K,CollectorEquipmentKeys.CATEGORY);
    static final KeyMapping CARGO=new KeyMapping("key.mdkcosmetic.phantom_cargo",com.mojang.blaze3d.platform.InputConstants.KEY_I,CollectorEquipmentKeys.CATEGORY);

    static boolean quickBuilder;

    static int quickWorker=-1;

    private static CameraType previousCamera;

    private static CameraType phantomCamera;

    private static final Identifier METAL=Identifier.fromNamespaceAndPath("mdkcosmetic","textures/block/collector_machine_brushed.png");

    private static final Map<UUID,CompoundTag> STATES=new HashMap<>();

    static CollectorBuildJobs.Status job=CollectorBuildJobs.Status.EMPTY;

    static CompoundTag buildHistory=new CompoundTag();

    static CompoundTag restoredBuild=new CompoundTag();

    private static Object world;

    private static float yaw,pitch;

    private static boolean controlling;

    private static java.util.List<CollectorBuildJobs.Cell> upload;

    private static int uploaded;

    private static Vec3 builderPosition, builderPrevious;

    private static int builderReturn;

    private static java.util.List<CollectorBuildJobs.Cell> indexedSchematic;

    private static net.minecraft.core.BlockPos indexedAnchor;

    private static int indexedAngle;

    private static final Map<Long,java.util.List<net.minecraft.core.BlockPos>> PROJECTION_CHUNKS=new HashMap<>();

    private CollectorHelpersClient() {}

    static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e){e.register(PHANTOM);e.register(INTERACT);e.register(TELEPORT);e.register(CARGO);}

    static void renderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) {

        e.registerEntityRenderer(CollectorHelperEntities.PHANTOM.get(), PhantomRenderer::new);

        e.registerEntityRenderer(CollectorHelperEntities.GUARD.get(), HelperGuardRenderer::new);

    }

    public static boolean mimicClimbing(net.minecraft.world.entity.player.Player p){

        var state=STATES.get(p.getUUID());return state!=null&&CollectorHelpers.climbing(state);

    }

    public static void receive(CollectorHelpers.State state) {

        STATES.put(state.player(),state.data());

    }

    public static void buildStatus(CollectorBuildJobs.Status status) { job=status; }

    public static void buildHistory(CompoundTag data){

        if(data.getBooleanOr("Restored", false))restoredBuild=data;else buildHistory=data;

    }

    public static void queueSchematic(net.minecraft.core.BlockPos origin,int rotation,boolean clear,boolean ignore,String name,java.util.List<CollectorBuildJobs.Cell> cells) {

        if(upload!=null||cells.isEmpty())return;

        upload=cells;

        uploaded=0;

        CollectorBuildJobs.beginUpload(origin,rotation,clear,ignore,name,cells.size());

    }

    static boolean uploading(){ return upload!=null; }

    static void cancelUpload(){ upload=null; }

    static int uploadPercent(){ return upload==null?0:(int)(uploaded*100L/upload.size()); }

    static CompoundTag local() {

        var player=Minecraft.getInstance().player;

        return player==null?new CompoundTag():STATES.getOrDefault(player.getUUID(),new CompoundTag());

    }

    static void send(int action,int value) { net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorHelpers.Action(action,value)); }

    private static boolean phantomSession(Minecraft mc) {

        return mc.getCameraEntity() instanceof CollectorHelperEntities.Phantom

                || mc.getCameraEntity() != null && mc.getCameraEntity() != mc.player && local().getBooleanOr("PhantomViewing", false);

    }



    private static void updatePhantomCamera(Minecraft mc) {

        if (!phantomSession(mc)) {

            restoreCamera(mc);

            return;

        }

        if (previousCamera == null) previousCamera = mc.options.getCameraType();

        var state = local();

        var type = state.getBooleanOr("PhantomSpectral", false) || state.getBooleanOr("PhantomViewing", false)

                ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;

        if (phantomCamera != type) {

            phantomCamera = type;

            mc.options.setCameraType(type);

        }

    }



    private static void restoreCamera(Minecraft mc) {

        if (previousCamera != null) mc.options.setCameraType(previousCamera);

        previousCamera = null;

        phantomCamera = null;

        controlling = false;

    }



    static void tick() {

        var mc=Minecraft.getInstance();

        if(world!=mc.level) {

            world=mc.level;

            if(world==null) STATES.clear();

            builderPosition=null; builderPrevious=null; builderReturn=0; upload=null;

            job=CollectorBuildJobs.Status.EMPTY;buildHistory=new CompoundTag();restoredBuild=new CompoundTag();

            CollectorHelpersOverlay.clearDraft();

            HelperWorkerPanel.reset();

            restoreCamera(mc);

        }

        if(mc.player==null || mc.level==null)return;

        updatePhantomCamera(mc);

        tickBuilder(mc);

        if(upload!=null){

            if(!(mc.gui.screen() instanceof CollectorEquipmentScreen))upload=null;

            else for(int batch=0;batch<8&&upload!=null;batch++){

                uploaded=CollectorBuildJobs.uploadNext(upload,uploaded);

                if(uploaded>=upload.size())upload=null;

            }

        }

        if(mc.gui.screen()!=null)return;

        while(PHANTOM.consumeClick()) send(8,0);

        var state = local();

        if (!(mc.getCameraEntity() instanceof CollectorHelperEntities.Phantom phantom) || state.getBooleanOr("PhantomViewing", false)) {

            controlling = false;

            while (INTERACT.consumeClick()) { }

            while (TELEPORT.consumeClick()) { }

            while (CARGO.consumeClick()) { }

            return;

        }

        if(!controlling){yaw=phantom.getYRot();pitch=phantom.getXRot();controlling=true;}

        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorHelperEntities.Steering(movementKeys(),yaw,pitch));

        boolean material = !state.getBooleanOr("PhantomSpectral", false);

        while (INTERACT.consumeClick()) { if (material) send(8,1); }

        while (TELEPORT.consumeClick()) { if (material) send(8,2); }

        while (CARGO.consumeClick()) { if (material) send(8,3); }

    }

    private static int movementKeys(){

        var o=Minecraft.getInstance().options;

        return (o.keyUp.isDown()?1:0)|(o.keyDown.isDown()?2:0)|(o.keyLeft.isDown()?4:0)

                |(o.keyRight.isDown()?8:0)|(o.keyJump.isDown()?16:0)|(o.keyShift.isDown()?32:0);

    }

    private static void tickBuilder(Minecraft mc) {

        var workerTarget=HelperWorkerPanel.workTarget();

        var maintenance=local();

        var serviceTarget=maintenance.getBooleanOr("MaintenanceWorking", false)?new Vec3(maintenance.getDoubleOr("MaintenanceX", 0D),maintenance.getDoubleOr("MaintenanceY", 0D),maintenance.getDoubleOr("MaintenanceZ", 0D)):null;

        if(job.running()||workerTarget!=null||serviceTarget!=null) {

            if(builderPosition==null)builderPosition=atOrbit(mc,0);

            builderReturn=0;

            builderPrevious=builderPosition;

            builderPosition=builderPosition.lerp(serviceTarget!=null?serviceTarget.add(0,.55,0):Vec3.atCenterOf(job.running()?job.work():workerTarget).add(0,.5,0),.24);

        } else if(builderPosition!=null) {

            builderPrevious=builderPosition;

            if(++builderReturn<=20&&!job.missing().isEmpty())

                builderPosition=builderPosition.lerp(mc.player.getEyePosition().add(mc.player.getLookAngle().scale(1.1)),.28);

            else builderPosition=builderPosition.lerp(atOrbit(mc,0),.22);

            if(builderReturn>=45 || builderReturn>=22 && builderPosition.distanceToSqr(atOrbit(mc,0))<.05)

                builderPosition=null;

        }

    }

    private static Vec3 atOrbit(Minecraft mc,int branch) {

        double phase=mc.level.getGameTime()*-.042;

        return mc.player.getEyePosition().add(Math.cos(phase)*.64,.4+Math.sin(mc.level.getGameTime()*.107+branch*1.4)*.09,Math.sin(phase)*.64);

    }

    public static float cameraYaw(float fallback){return controlling?yaw:fallback;}

    public static float cameraPitch(float fallback){return controlling?pitch:fallback;}

    static boolean interaction(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event){
        boolean canceled = false;
        listener: {
            if(CollectorRadial.isOpen()){event.setSwingHand(false);canceled = true;break listener;}
    
            if (!phantomSession(Minecraft.getInstance())) break listener;
    
            var state = local();
    
            if (!state.getBooleanOr("PhantomSpectral", false) && !state.getBooleanOr("PhantomViewing", false)
    
                    && event.isUseItem() && event.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND) {
    
                if(controlling)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorHelperEntities.Steering(movementKeys(),yaw,pitch));
    
                send(8,1);
    
            }
    
            event.setSwingHand(false);
    
            canceled = true;
    
        
        }
        return canceled;
    }

    static void movement(net.neoforged.neoforge.client.event.MovementInputUpdateEvent e){

        if (!phantomSession(Minecraft.getInstance())) return;

        var input=e.getInput();

        ((NativeClientInputAccess) input).mdk$setMoveVector(net.minecraft.world.phys.Vec2.ZERO);

        input.keyPresses = net.minecraft.world.entity.player.Input.EMPTY;

    }

    public static boolean turn(double dx,double dy) {

        var mc=Minecraft.getInstance();

        if (local().getBooleanOr("PhantomViewing", false) && phantomSession(mc)) return true;

        if(!(mc.getCameraEntity() instanceof CollectorHelperEntities.Phantom phantom)) return false;

        if(!controlling){yaw=phantom.getYRot();pitch=phantom.getXRot();controlling=true;}

        yaw+=(float)dx*.15F; pitch=Math.clamp(pitch+(float)dy*.15F,-90,90);

        phantom.setYRot(yaw); phantom.setXRot(pitch);

        phantom.yRotO=yaw;phantom.xRotO=pitch;

        return true;

    }



    static void cube(PoseStack pose,DeferredGeometry buffers,int branch,double time,boolean working,int light) {

        int hue=CollectorHelpers.COLORS[branch];

        var out=buffers.getBuffer(RenderTypes.entityCutout(METAL));

        CollectorMachineMesh.box(pose,out,-.15,-.15,-.15,.15,.15,.15,EquipmentResonanceTheme.mix(hue,0x181522,.6),light);

        for(int x:new int[]{-1,1}) for(int y:new int[]{-1,1}) for(int z:new int[]{-1,1}) {

            double a=x*.143,b=y*.143,c=z*.143;

            CollectorMachineMesh.box(pose,out,a-.034,b-.034,c-.034,a+.034,b+.034,c+.034,hue,light);

        }

        CollectorMachineMesh.box(pose,out,-.121,-.105,-.158,.121,.109,-.149,0x080713,light);

        double blink=1-Math.pow(Math.max(0,Math.cos(time*.055+branch*1.45)),90)*.93;

        for(double x:new double[]{-.047,.047}) {

            double half=(working?.017:.039)*blink;

            CollectorMachineMesh.box(pose,out,x-.016,-half,-.163,x+.016,half,-.157,

                    EquipmentResonanceTheme.mix(hue,0xFFFFFF,.59),LightCoordsUtil.FULL_BRIGHT);

        }

    }



    static final class Orbit extends RenderLayer<net.minecraft.client.renderer.entity.state.AvatarRenderState,PlayerModel> {

        private final PoseStack wristPose = new PoseStack();

        private org.joml.Vector3f wrist(net.minecraft.client.model.geom.ModelPart arm) {

            wristPose.pushPose();

            arm.translateAndRotate(wristPose);

            var joint = com.mdk.cosmetic.client.eyes.BodyRig.JOINT;

            boolean articulated = arm.hasChild(joint);

            if (articulated) arm.getChild(joint).translateAndRotate(wristPose);

            var position = wristPose.last().pose().transformPosition(0, articulated ? .31f : .63f, 0, new org.joml.Vector3f());

            wristPose.popPose();

            return position;

        }

        Orbit(AvatarRenderer<?> renderer){super(renderer);}

        @Override public void submit(PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector queue, int light, net.minecraft.client.renderer.entity.state.AvatarRenderState state, float yaw, float pitch) {
            try (var buffers = new DeferredGeometry(queue)) {

            if (!(EquipmentRenderData.actor(state) instanceof AbstractClientPlayer p)) return;

            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

            var mc=Minecraft.getInstance();

            if(p.isInvisible() || p.isSpectator() || p==mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;

            var tag=STATES.get(p.getUUID()); if(tag==null) return;

            int count=0;

            for(int i=0;i<4;i++) if(visible(tag,i,p))count++;

            if(count==0)return;

            double time=p.level().getGameTime()+partial, base=time*-.042;

            float y=p.isSleeping()?.57F:p.isVisuallySwimming()||p.isFallFlying()?.2F:-.44F;

            float lotus = com.mdk.cosmetic.client.eyes.BodyClient.lotus(p, partial);

            var left = lotus > 0 ? wrist(getParentModel().leftArm) : null;

            var right = lotus > 0 ? wrist(getParentModel().rightArm) : null;

            int sector=0;

            for(int i=0;i<4;i++) if(visible(tag,i,p)) {

                double phase=base+2*Math.PI*sector++/count;

                pose.pushPose();

                double x = Math.cos(phase)*.64, height = y+Math.sin(time*.107+i*1.4)*.09, z = Math.sin(phase)*.64;

                if (lotus > 0) {

                    int index = sector - 1;

                    var hand = (index & 1) == 0 ? left : right;

                    double handPhase = base + Math.PI * (index / 2) + (index & 1) * .8;

                    x += lotus * (hand.x + Math.cos(handPhase) * .24 - x);

                    height += lotus * (hand.y - .27 + Math.sin(time * .095 + index) * .035 - height);

                    z += lotus * (hand.z + Math.sin(handPhase) * .24 - z);

                }

                pose.translate(x,height,z);

                pose.rotate(Axis.YP.rotationDegrees((float)Math.toDegrees(-phase)));

                double action=Math.clamp((tag.getLongOr("Working"+i, 0L)-time)/22D,0,1);

                pose.translate(.32*Math.sin(Math.PI*action),-.19*Math.sin(Math.PI*action),0);

                cube(pose,buffers,i,time,action>0,light);

                var dust=buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);

                for(int j=0;j<3;j++){

                    double a=time*.075+j*2.094;

                    CollectorMachineMesh.spark(pose,dust,Math.cos(a)*.23,-.15+Math.sin(a*1.8)*.10,Math.sin(a)*.23,.017,CollectorHelpers.COLORS[i],.52F);

                }

                pose.popPose();

            }

        
            }
        }

        private static boolean visible(CompoundTag tag,int i,AbstractClientPlayer player) {

            return tag.getIntOr(CollectorHelpers.BRANCHES[i], 0)>0 && !tag.getBooleanOr("Hidden"+i, false) && !tag.getBooleanOr("Away"+i, false)

                    && (i!=0 || player!=Minecraft.getInstance().player || builderPosition==null);

        }

    }



    private static final class PhantomRenderer extends net.minecraft.client.renderer.entity.EntityRenderer<CollectorHelperEntities.Phantom,EntityActorState<CollectorHelperEntities.Phantom>> {

        PhantomRenderer(net.minecraft.client.renderer.entity.EntityRendererProvider.Context context){super(context);}

        @Override public EntityActorState<CollectorHelperEntities.Phantom> createRenderState() { return new EntityActorState<>(); }



        @Override public void extractRenderState(CollectorHelperEntities.Phantom entity, EntityActorState<CollectorHelperEntities.Phantom> state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.entity = entity;

            state.yaw = entity.getYRot(partialTick);

        }



        @Override public void submit(EntityActorState<CollectorHelperEntities.Phantom> state, PoseStack pose,
                net.minecraft.client.renderer.SubmitNodeCollector queue, net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            int light = state.lightCoords;
            try (var buffers = new DeferredGeometry(queue)) {

            var entity = state.entity;

            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

            var p = entity;

            float yaw = state.yaw;

            pose.pushPose();pose.translate(0,.18,0);pose.rotate(Axis.YP.rotationDegrees(180-yaw));

            cube(pose,buffers,3,p.tickCount+partial,true,light);pose.popPose();
            }

        }

    }



    private static final class HelperGuardRenderer extends net.minecraft.client.renderer.entity.HumanoidMobRenderer<CollectorHelperEntities.Guard,

            HumanoidActorState<CollectorHelperEntities.Guard>, HelperGuardRenderer.GuardBody> {

        HelperGuardRenderer(net.minecraft.client.renderer.entity.EntityRendererProvider.Context c){

            super(c,new GuardBody(c.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER)),.7F);

            addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,

                    net.minecraft.client.renderer.entity.ArmorModelSet.bake(net.minecraft.client.model.geom.ModelLayers.PLAYER_ARMOR, c.getModelSet(), net.minecraft.client.model.HumanoidModel::new),c.getEquipmentRenderer()));

        }

        private static final class GuardBody extends HumanoidCombatModel<CollectorHelperEntities.Guard> {

            GuardBody(net.minecraft.client.model.geom.ModelPart root){super(root,false);}

            @Override public void setupAnim(HumanoidActorState<CollectorHelperEntities.Guard> state) {

                super.setupAnim(state);

                head.xScale=head.yScale=head.zScale=.86F;


                body.xScale=1.14F;

                leftArm.xScale=rightArm.xScale=1.2F;

                leftArm.zScale=rightArm.zScale=1.15F;

                leftArm.zRot=-.16F;rightArm.zRot=.16F;

                if(state.swingAnimation>0)applyHeavySlash(state.swingAnimation);

                syncOuterLayers();

            }

        }

        @Override public HumanoidActorState<CollectorHelperEntities.Guard> createRenderState() { return new HumanoidActorState<>(); }



        @Override public void extractRenderState(CollectorHelperEntities.Guard entity, HumanoidActorState<CollectorHelperEntities.Guard> state, float partialTick) {

            super.extractRenderState(entity, state, partialTick);

            state.capture(entity, partialTick);

        }



        @Override public Identifier getTextureLocation(HumanoidActorState<CollectorHelperEntities.Guard> state){return Identifier.fromNamespaceAndPath("mdkcosmetic","textures/entity/uno.png");}

    }



    static void worldRender(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures e){

        if((!(e instanceof net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterOpaqueFeatures)))return;

        var mc=Minecraft.getInstance();

        if(mc.level==null || mc.player==null)return;

        var origin=CollectorHelpersOverlay.anchor;

        var pose=com.mdk.cosmetic.client.RenderStagePoses.poses(e);var camera=net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();

        pose.pushPose();pose.translate(-camera.x,-camera.y,-camera.z);

        var buffers = new com.mdk.cosmetic.client.DeferredGeometry(com.mdk.cosmetic.client.DeferredGeometry.worldQueue());

        if (mc.getCameraEntity() instanceof CollectorHelperEntities.Phantom phantom && mc.gui.screen()==null

                && !local().getBooleanOr("PhantomSpectral", false) && !local().getBooleanOr("PhantomViewing", false)) {

            var eye=phantom.getEyePosition();

            var look=Vec3.directionFromRotation(cameraPitch(phantom.getXRot()),cameraYaw(phantom.getYRot()));

            var hit=mc.level.clip(new net.minecraft.world.level.ClipContext(eye,eye.add(look.scale(2.6+HelperSkills.rank(local(),3,2)*.13)),

                    net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,phantom));

            if(hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK){

                var type=RenderTypes.lines();

                com.mdk.cosmetic.client.SurveyLines.drawBox(pose.last(),buffers.getBuffer(type),

                        new net.minecraft.world.phys.AABB(hit.getBlockPos()).inflate(.003),.67F,1,.38F,.64F);

                buffers.flush(type);

            }

        }

        if(builderPosition!=null){

            var work=builderPrevious.lerp(builderPosition, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));

            pose.pushPose();

            pose.translate(work.x,work.y,work.z);

            pose.rotate(Axis.YP.rotationDegrees((float)(mc.level.getGameTime()*8%360)));

            cube(pose,buffers,0,mc.level.getGameTime(),true,LightCoordsUtil.FULL_BRIGHT);pose.popPose();

            buffers.flush(RenderTypes.entityCutout(METAL));

        }

        if(CollectorHelpersOverlay.projection && origin!=null && mc.level.dimension().equals(CollectorHelpersOverlay.dimension)){

            var type=RenderTypes.lines();var out=buffers.getBuffer(type);int drawn=0;

            indexProjection(origin);

            var chunk=net.minecraft.world.level.ChunkPos.containing(net.minecraft.core.BlockPos.containing(camera));

            projection:

            for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){

                var cells=PROJECTION_CHUNKS.get(net.minecraft.world.level.ChunkPos.pack(chunk.x()+dx,chunk.z()+dz));

                if(cells==null)continue;

                for(var pos:cells){

                    if(pos.distToCenterSqr(camera.x,camera.y,camera.z)>48*48)continue;

                    com.mdk.cosmetic.client.SurveyLines.drawBox(pose.last(),out,

                            new net.minecraft.world.phys.AABB(pos).deflate(.015),.7F,.38F,1,.31F);

                    if(++drawn>=6500)break projection;

                }

            }

            buffers.flush(type);

        }

        pose.popPose();

    }



    private static void indexProjection(net.minecraft.core.BlockPos origin) {

        if(indexedSchematic==CollectorHelpersOverlay.schematic && origin.equals(indexedAnchor) && indexedAngle==CollectorHelpersOverlay.angle)return;

        indexedSchematic=CollectorHelpersOverlay.schematic;

        indexedAnchor=origin;

        indexedAngle=CollectorHelpersOverlay.angle;

        PROJECTION_CHUNKS.clear();

        var rotation=net.minecraft.world.level.block.Rotation.values()[indexedAngle];

        for(var cell:indexedSchematic){

            var pos=cell.pos().rotate(rotation).offset(origin);

            long chunk=net.minecraft.world.level.ChunkPos.pack(pos.getX()>>4,pos.getZ()>>4);

            PROJECTION_CHUNKS.computeIfAbsent(chunk,k->new java.util.ArrayList<>()).add(pos);

        }

    }

}

