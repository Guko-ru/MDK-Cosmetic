package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;

final class CollectorIndustryRendering {
    private static final ResourceLocation METAL = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,
            "textures/block/collector_industry_frame.png");
    private static final ResourceLocation GLASS_RIM = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,
            "textures/block/tank_glass_rim.png");
    static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CollectorEssenceIndustry.TANK_BE.get(), Tank::new);
        event.registerBlockEntityRenderer(CollectorEssenceIndustry.PIPE_BE.get(), Pipe::new);
        event.registerBlockEntityRenderer(CollectorEssenceIndustry.EXTRACTOR_BE.get(), Extractor::new);
    }
    private static final class Tank implements BlockEntityRenderer<CollectorEssenceTank> {
        Tank(BlockEntityRendererProvider.Context ctx) {}
        @Override public void render(CollectorEssenceTank tank, float partial, PoseStack pose,
                                     MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
            if (!tank.formed() || tank.getLevel() == null) return;
            double width = tank.width(), depth = tank.depth();
            pose.pushPose();
            pose.translate(.5, 0, .5);
            pose.mulPose(Axis.YN.rotationDegrees(tank.rotationDegrees()));
            pose.translate(-.5, 0, -.5);

            final double post = .03;
            var solid = buffers.getBuffer(RenderType.entitySolid(GLASS_RIM));
            for (int ix = 0; ix < 2; ix++) for (int iz = 0; iz < 2; iz++) {
                double x = ix == 0 ? .0925 : width - .0925;
                double z = iz == 0 ? .0925 : depth - .0925;
                CollectorMachineMesh.box(pose, solid, x-post, .81875, z-post, x+post, 1.93625, z+post, 0xFFFFFF, light);
            }
            for (int pass = 0; pass < 2; pass++) {
                double y = pass == 0 ? .82 : 1.9125;
                for (int edge = 0; edge < 2; edge++) {
                    double x = edge == 0 ? .0925 : width - .0925;
                    double z = edge == 0 ? .0925 : depth - .0925;
                    CollectorMachineMesh.box(pose, solid, .123125,y,z-.025,width-.123125,y+.02375,z+.025,0xFFFFFF,light);
                    CollectorMachineMesh.box(pose, solid, x-.025,y,.123125,x+.025,y+.02375,depth-.123125,0xFFFFFF,light);
                }
            }
            double time = tank.getLevel().getGameTime() + partial;
            var liquid = CollectorExtractCatalog.get(tank.liquid());
            if (liquid != null && tank.amount() > 0) {
                double fill = Math.clamp(tank.amount() / 10000D, .01, 1);
                water(pose, buffers, .145, .8325, .145, width - .145, .842 + fill * .955, depth - .145,
                        liquid.color(), time, tank.width() * 4, tank.depth() * 4, Math.min(.028, fill * .27));
            }
            var glass = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
            double pane = .128, end = .128;
            for (double z : new double[]{pane, depth - pane})
                surface(pose, glass, 0xC3CBE2, .135F, end,.844,z, end,1.9125,z, width-end,1.9125,z, width-end,.844,z);
            for (double x : new double[]{pane, width - pane})
                surface(pose, glass, 0xC3CBE2, .135F, x,.844,end, x,1.9125,end, x,1.9125,depth-end, x,.844,depth-end);
            surface(pose, glass, 0xB9A5DD, .14F, end,1.9125,end, width-end,1.9125,end, width-end,1.9125,depth-end, end,1.9125,depth-end);
            pose.popPose();
        }
        public AABB getRenderBoundingBox(CollectorEssenceTank tank) {
            return AABB.encapsulatingFullBlocks(tank.getBlockPos(), tank.farCorner()).expandTowards(0, 1, 0);
        }
    }
    private static final class Pipe implements BlockEntityRenderer<CollectorEssencePipe> {
        private static final Direction[] DIRECTIONS = Direction.values();
        private static final int BODY = 1, GLASS = 2, PIPE = 3, RECESSED = 4, MACHINE = 5, CHAMBER = 6;
        Pipe(BlockEntityRendererProvider.Context ctx) {}
        @Override public void render(CollectorEssencePipe pipe, float partial, PoseStack pose,
                                     MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
            var level = pipe.getLevel();
            if (level == null) return;
            int connections = 0;
            for (var direction : DIRECTIONS) {
                var neighbor = level.getBlockState(pipe.getBlockPos().relative(direction));
                int port = port(neighbor, direction);
                connections |= port << (direction.ordinal() * 3);
            }
            if (connections == 0) return;
            var metal = buffers.getBuffer(RenderType.entitySolid(METAL));
            for (var direction : DIRECTIONS) {
                int port = port(connections, direction);
                if (port == 0) continue;
                orient(pose, direction);
                for (double side : new double[]{-.14, .104}) for (double other : new double[]{-.14, .104})
                    CollectorMachineMesh.box(pose, metal, side, .14, other, side+.036, port == PIPE ? .5 : .443,
                            other+.036, 0xB3A0C3, light);
                if (port != PIPE) {
                    // The coupling is split between a pipe collar and a flange seated against the receiver itself.
                    squareRing(pose, metal, .174, .106, .405, .449, 0xA98DA8, light);
                    if (port == MACHINE) {
                        var flange = machinePort(level.getBlockState(pipe.getBlockPos().relative(direction)), direction);
                        machineCoupling(pose, metal, flange, light);
                    } else {
                        double seat = seat(port, level, pipe.getBlockPos(), direction);
                        squareRing(pose, metal, .133, .105, .449, seat - .034, 0x776280, light);
                        squareRing(pose, metal, .219, .106, seat - .034, seat, 0xB6A0BE, light);
                    }
                } else {
                    CollectorMachineMesh.box(pose, metal, -.153,.415,-.153,.153,.451,.153,0x756881,light);
                }
                pose.popPose();
            }
            // Changing the render type can close the previous buffer.
            var plasma = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
            int color = pipe.color();
            double wave = pipe.wave(partial);
            for (var direction : DIRECTIONS) {
                int port = port(connections, direction);
                if (port == 0) continue;
                orient(pose, direction);
                boolean intake = direction == pipe.input(), outlet = direction == pipe.output();
                boolean transferring = color >= 0 && (intake || outlet);
                int fluid = transferring ? color : 0x756C91;
                float alpha = transferring ? .65F : .17F;
                double tip = port == PIPE ? .5 : port == MACHINE ? .49 : seat(port, level, pipe.getBlockPos(), direction) - .007;
                double lead = tip, trail = tip;
                if (transferring) {
                    double period = 2.2;
                    double head = wave - period * Math.floor(wave / period);
                    double low = intake ? 0 : .646, high = intake ? .354 : 1;
                    double from = Math.max(low, head - .17), to = Math.min(high, head);
                    if (from < to) {
                        lead = Math.clamp(intake ? .5 - to : from - .5, .146, tip);
                        trail = Math.clamp(intake ? .5 - from : to - .5, .146, tip);
                    }
                }
                pipeSegment(pose, plasma, fluid, alpha, .146, lead);
                pipeSegment(pose, plasma, mix(fluid, 0xFFFFFF, .55), .87F, lead, trail);
                pipeSegment(pose, plasma, fluid, alpha, trail, tip);
                pose.popPose();
            }
        }
        private static void pipeSegment(PoseStack pose, VertexConsumer sink, int color, float alpha, double low, double high) {
            if (high <= low) return;
            surface(pose, sink, color, alpha, -.105,low,0, -.105,high,0, .105,high,0, .105,low,0);
            surface(pose, sink, color, alpha, 0,low,-.105, 0,high,-.105, 0,high,.105, 0,low,.105);
        }
        private static int port(BlockState neighbor, Direction direction) {
            if (!CollectorEssenceIndustry.connects(neighbor)) return 0;
            if (neighbor.is(CollectorEssenceIndustry.PIPE.get())) return PIPE;
            if (com.mdk.cosmetic.CollectorMachineAssembly.assembled(neighbor)) return MACHINE;
            if (direction.getAxis().isHorizontal() && neighbor.is(CollectorEssenceIndustry.CASING.get())
                    && neighbor.getValue(CollectorEssenceIndustry.CHAMBER_CELL) > 0) return CHAMBER;
            if ((neighbor.is(CollectorEssenceIndustry.PLANT_PRESS.get()) || neighbor.is(CollectorEssenceIndustry.WOOD_PRESS.get())
                    || neighbor.is(CollectorGeology.COMPRESSOR.get()) || neighbor.is(CollectorGeology.CRUSHER.get()))
                    && neighbor.getValue(BlockStateProperties.HORIZONTAL_FACING) == direction.getOpposite()) return RECESSED;
            return CollectorEssenceIndustry.insetTankWall(neighbor, direction) ? GLASS : BODY;
        }
        private static int port(int connections, Direction direction) { return connections >> (3 * direction.ordinal()) & 7; }
        private static com.mdk.cosmetic.CollectorMachineAssembly.Port machinePort(BlockState state, Direction direction) {
            return com.mdk.cosmetic.CollectorMachineAssembly.pipePort(state, direction);
        }
        private static void machineCoupling(PoseStack pose, VertexConsumer metal,
                com.mdk.cosmetic.CollectorMachineAssembly.Port port, int light) {
            double x = port.x(), z = port.z(), seat = port.seat();
            double radius = .074;
            double elbow = Math.min(.54, seat - .022);
            CollectorMachineMesh.box(pose, metal, -radius, .45, -radius, radius, elbow + .033, radius, 0x655075, light);
            if (Math.abs(x) > .011) {
                CollectorMachineMesh.box(pose, metal, Math.min(0, x)-.081, elbow-.052, -.081,
                        Math.max(0,x)+.081, elbow+.048, .081, 0x786282, light);
            }
            if (Math.abs(z) > .011) {
                CollectorMachineMesh.box(pose, metal, x-.091, elbow-.050, Math.min(0,z)-.091,
                        x+.091, elbow+.050, Math.max(0,z)+.091, 0x705881, light);
            }
            pose.translate(x, 0, z);
            if (seat - .036 > elbow) {
                squareRing(pose, metal, .125, .083, elbow, seat - .036, 0x776280, light);
            }
            squareRing(pose, metal, .166, .081, seat-.034, seat, 0xB6A0BE, light);
        }
        private static double seat(int port, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pipe, Direction direction) {
            return switch (port) {
                case GLASS -> .64;
                case RECESSED -> .824;
                case CHAMBER -> chamberSeat(level.getBlockState(pipe.relative(direction)).getValue(CollectorEssenceIndustry.CHAMBER_CELL));
                default -> .512;
            };
        }
        private static double chamberSeat(int role) {
            int cell = role - 1;
            int layer = cell / 25;
            if (layer == 0 || layer == 4) return .55;
            int x = cell % 5 - 2, z = cell / 5 % 5 - 2;
            return Math.abs(x) == 2 && Math.abs(z) == 2 ? .81 : .723;
        }
        private static void squareRing(PoseStack pose, VertexConsumer metal, double outer, double inner,
                                       double start, double end, int color, int light) {
            CollectorMachineMesh.box(pose, metal, -outer,start,-outer, -inner,end,outer,color,light);
            CollectorMachineMesh.box(pose, metal, inner,start,-outer, outer,end,outer,color,light);
            CollectorMachineMesh.box(pose, metal, -inner,start,-outer, inner,end,-inner,color,light);
            CollectorMachineMesh.box(pose, metal, -inner,start,inner, inner,end,outer,color,light);
        }
        private static void orient(PoseStack pose, Direction direction) {
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(direction.getRotation());
        }
        public AABB getRenderBoundingBox(CollectorEssencePipe pipe) {
            return new AABB(pipe.getBlockPos()).inflate(1.0);
        }
    }
    private static final class Extractor implements BlockEntityRenderer<CollectorExtractor> {
        private static final double[][] ORBIT = {
                {-1.35, -2.25}, {1.35, -2.25}, {2.25, -1.35}, {2.25, 1.35},
                {1.35, 2.25}, {-1.35, 2.25}, {-2.25, 1.35}, {-2.25, -1.35}
        };
        private static final double FLOOR = .575, CEILING = 4.40;
        Extractor(BlockEntityRendererProvider.Context ctx) {}
        @Override public void render(CollectorExtractor extractor, float partial, PoseStack pose,
                                     MultiBufferSource buffers, int light, int overlay, net.minecraft.world.phys.Vec3 camera) {
            var chamber = extractor.chamber();
            if (!chamber.assembled() || extractor.getLevel() == null) return;
            double time = extractor.getLevel().getGameTime() + partial;
            pose.pushPose();
            pose.translate(.5, extractor.base().getY() - extractor.getBlockPos().getY(), .5);
            drawChamber(pose, buffers, chamber, time);
            var glass = buffers.getBuffer(CollectorMachineRenderTypes.ENERGY);
            if (chamber.phase() != 0 && chamber.working()) {
                float alpha = (float)(.26 + .13 * Math.sin(time * .11));
                double y = 1.02 + 2.78 * ((time % 61) / 61);
                double half = .193;
                for (int ix=0; ix<2; ix++) for (int iz=0; iz<2; iz++) {
                    double x = ix == 0 ? -2 : 2, z = iz == 0 ? -2 : 2;
                    double faceZ = z + (iz == 0 ? -half : half);
                    double faceX = x + (ix == 0 ? -half : half);
                    surface(pose,glass,0xDFAFFF,alpha,x-half,y,faceZ,x-half,y+.16,faceZ,x+half,y+.16,faceZ,x+half,y,faceZ);
                    surface(pose,glass,0xDFAFFF,alpha,faceX,y,z-half,faceX,y+.16,z-half,faceX,y+.16,z+half,faceX,y,z+half);
                }
            }
            band(pose, glass, 1.012, FLOOR, 1.012, CEILING, 0xBEA7E1, .18F);
            band(pose, glass, 1.017, 1.01, 1.017, 1.034, 0xDBB2F9, .37F);
            band(pose, glass, 1.017, 4.07, 1.017, 4.09, 0xDBB2F9, .25F);
            surface(pose, glass, 0xDDCDF5, .25F, -1.24,2.68,-2.289, -1.15,2.68,-2.289,
                    -.13,3.79,-2.289, -.22,3.79,-2.289);
            surface(pose, glass, 0xC0ACF0, .16F, -1.10,2.57,-2.291, -1.04,2.57,-2.291,
                    -.20,3.48,-2.291, -.26,3.48,-2.291);
            pose.popPose();
        }
        private static void band(PoseStack pose, VertexConsumer render, double lower, double y,
                                 double upper, double Y, int color, float alpha) {
            for (int i = 0; i < ORBIT.length; i++) {
                var a = ORBIT[i];
                var b = ORBIT[(i + 1) % ORBIT.length];
                int shaded = tint(color, .79 + .21 * (.5 + .5 * Math.cos(i * Math.PI / 4 - 1)));
                surface(pose, render, shaded, alpha, a[0]*lower,y,a[1]*lower, a[0]*upper,Y,a[1]*upper,
                        b[0]*upper,Y,b[1]*upper, b[0]*lower,y,b[1]*lower);
            }
        }
        private static final double[][] FLUID_EDGE = fluidEdge();
        private static double[][] fluidEdge() {
            var edge = new double[ORBIT.length * 3][2];
            for (int i = 0; i < edge.length; i++) {
                var a = ORBIT[i / 3];
                var b = ORBIT[(i / 3 + 1) % ORBIT.length];
                double t = i % 3 / 3D;
                edge[i][0] = lerp(t, a[0], b[0]) * .986;
                edge[i][1] = lerp(t, a[1], b[1]) * .986;
            }
            return edge;
        }

        private static void chamberLiquid(PoseStack pose, MultiBufferSource buffers, double bottom, double top,
                                          int color, double time, double amplitude, double radius) {
            if (top <= bottom) return;
            var render = buffers.getBuffer(CollectorMachineRenderTypes.SURFACE);
            double center = level(bottom,top,0,0,time,amplitude);
            var previous = FLUID_EDGE[FLUID_EDGE.length-1];
            double px = previous[0]*radius, pz = previous[1]*radius;
            double py = level(bottom,top,px,pz,time,amplitude), inner = level(bottom,top,px*.5,pz*.5,time,amplitude);
            for (int i=0; i<FLUID_EDGE.length; i++) {
                double x = FLUID_EDGE[i][0]*radius, z = FLUID_EDGE[i][1]*radius;
                double y = level(bottom,top,x,z,time,amplitude), innerY = level(bottom,top,x*.5,z*.5,time,amplitude);
                int side = tint(color,.66 + .11*Math.cos(i * Math.PI/12));
                int topColor = tint(color,.91 + .075*Math.sin(i*.62 + time*.08));
                surface(pose,render,side,.68F,px,bottom,pz,px,py,pz,x,y,z,x,bottom,z);
                surface(pose,render,topColor,.81F,px,py,pz,px*.5,inner,pz*.5,x*.5,innerY,z*.5,x,y,z);
                surface(pose,render,topColor,.81F,px*.5,inner,pz*.5,0,center,0,0,center,0,x*.5,innerY,z*.5);
                px=x; pz=z; py=y; inner=innerY;
            }
        }

        private static void drawChamber(PoseStack pose, MultiBufferSource buffers, CollectorExtractor.Chamber c, double time) {
            if (c.phase() == 0) return;
            double pulse = c.interval() == 0 ? 1 : Math.clamp((time - c.changed()) / c.interval(), 0, 1);
            double first = lerp(pulse, c.beforeFirst(), c.first());
            double second = lerp(pulse, c.beforeSecond(), c.second());
            double amount = lerp(pulse, c.beforeOutput(), c.output());
            double process = (c.worked() + (c.working() ? Math.clamp(time - c.changed(), 0, CollectorExtractor.STEP_TICKS) : 0))
                    / Math.max(1, c.processTicks());
            process = Math.clamp(process, 0, 1);
            double span = 3.35 / Math.max(500, c.targetVolume());
            double y = FLOOR + .015;
            boolean mixing = c.phase() == CollectorExtractor.PROCESSING && c.mode() == CollectorExtractor.MIX;
            if (c.phase() == CollectorExtractor.PROCESSING && c.mode() == CollectorExtractor.EXTRACT) {
                amount = c.targetVolume() * process;
            }
            if (mixing) {
                int intermediate = mix(c.firstColor(), c.secondColor(), .32 + .16 * Math.sin(time * .17));
                int mixed = mix(intermediate, c.resultColor(), process);
                double h = y + (first + second) * span;
                chamberLiquid(pose, buffers, y, h, mixed, time*2, c.working() ? .11*Math.sin(process*Math.PI)+.033 : .015, 1);
                if (c.working()) whirlpool(pose, buffers.getBuffer(CollectorMachineRenderTypes.ENERGY), c, time, h, process);
            } else if (amount > 0 && (c.phase() == CollectorExtractor.OUTGOING || c.mode() == CollectorExtractor.EXTRACT)) {
                chamberLiquid(pose, buffers, y, y+amount*span, c.resultColor(), time, .034, 1);
            } else {
                if (first > 0) {
                    double h = y + first * span;
                    chamberLiquid(pose, buffers, y, h, c.firstColor(), time, second > 0 ? 0 : .034, 1);
                    y = h;
                }
                if (second > 0)
                    chamberLiquid(pose, buffers, y, y+second*span, c.secondColor(), time+16, .034, .999);
            }
        }
        private static void whirlpool(PoseStack pose, VertexConsumer render, CollectorExtractor.Chamber c, double time,
                                      double h, double progress) {
            for (int arm = 0; arm < 3; arm++) {
                int color = mix(arm % 2 == 0 ? c.firstColor() : c.secondColor(), c.resultColor(), progress);
                double rotation = time * .26 + arm * Math.PI * 2 / 3;
                for (int i = 0; i < 17; i++) {
                    double a = rotation + i * .19, b = a + .19, r = .23 + i * .072, R = r + .072;
                    surface(pose, render, color, .77F, Math.cos(a)*r,h+.07,Math.sin(a)*r,
                            Math.cos(b)*R,h+.07,Math.sin(b)*R, Math.cos(b)*(R+.09),h+.07,Math.sin(b)*(R+.09),
                            Math.cos(a)*(r+.09),h+.07,Math.sin(a)*(r+.09));
                }
            }
            for (int i = 0; i < 14; i++) {
                double cycle = time * .08 + i * .138;
                double fraction = cycle - Math.floor(cycle);
                double angle = time * .2 + i * 1.95;
                double radius = .75 + .65 * fraction;
                double arc = Math.sin(fraction * Math.PI);
                CollectorMachineMesh.spark(pose, render, radius * Math.cos(angle), h + .09 + arc * .7,
                        radius * Math.sin(angle), .065 + arc * .025, mix(c.resultColor(), 0xFFFFFF, .47), (float) arc * .72F);
            }
        }
        public AABB getRenderBoundingBox(CollectorExtractor extractor) {
            return new AABB(extractor.base()).inflate(2, 0, 2).expandTowards(0, 4, 0);
        }
    }
    private static void water(PoseStack pose, MultiBufferSource buffers, double x, double y, double z, double X,
                              double h, double Z, int color, double time, int columns, int rows) {
        water(pose, buffers, x, y, z, X, h, Z, color, time, columns, rows, .034);
    }
    private static void water(PoseStack pose, MultiBufferSource buffers, double x, double y, double z, double X,
                              double h, double Z, int color, double time, int columns, int rows, double amplitude) {
        var fluid = buffers.getBuffer(CollectorMachineRenderTypes.SURFACE);
        double dx = (X - x) / columns, dz = (Z - z) / rows;
        int stride = rows + 1;
        double[] heights = new double[(columns + 1) * stride];
        for (int i = 0; i <= columns; i++) {
            for (int j = 0; j <= rows; j++) {
                heights[i * stride + j] = level(y, h, x + i * dx, z + j * dz, time, amplitude);
            }
        }
        int side = tint(color, .62);
        for (int i = 0; i < columns; i++) {
            double a = x + i * dx, b = x + (i + 1) * dx;
            int left = i * stride, right = left + stride;
            surface(pose, fluid, side, .67F, a,y,z, a,heights[left],z, b,heights[right],z, b,y,z);
            surface(pose, fluid, side, .67F, a,y,Z, a,heights[left + rows],Z, b,heights[right + rows],Z, b,y,Z);
            for (int j = 0; j < rows; j++) {
                double c = z + j * dz, d = z + (j + 1) * dz;
                int shade = tint(color, .83 + .15 * Math.sin(time * .11 + i * .74 + j * .65));
                surface(pose, fluid, shade, .82F, a,heights[left + j],c, b,heights[right + j],c,
                        b,heights[right + j + 1],d, a,heights[left + j + 1],d);
            }
        }
        for (int j = 0; j < rows; j++) {
            double a = z + j * dz, b = z + (j + 1) * dz;
            int far = columns * stride;
            surface(pose, fluid, side, .67F, x,y,a, x,heights[j],a, x,heights[j + 1],b, x,y,b);
            surface(pose, fluid, side, .67F, X,y,a, X,heights[far + j],a, X,heights[far + j + 1],b, X,y,b);
        }
    }
    private static int tint(int color, double factor) {
        return ((int)((color >> 16 & 255) * factor) << 16) | ((int)((color >> 8 & 255) * factor) << 8)
                | (int)((color & 255) * factor);
    }
    private static int mix(int a, int b, double blend) {
        int color = 0;
        for (int shift = 0; shift < 24; shift += 8)
            color |= (int) Math.round(lerp(blend, a >> shift & 255, b >> shift & 255)) << shift;
        return color;
    }
    private static double lerp(double t, double a, double b) { return a + t * (b - a); }
    private static double level(double min, double h, double x, double z, double time, double amplitude) {
        return Math.max(min + .001, h + amplitude * (.66 * Math.sin(x * 2.9 + z * 2.6 + time * .13)
                + .34 * Math.cos(z * 5 - time * .21)));
    }
    private static void surface(PoseStack p, VertexConsumer v, int c, float alpha,
                                double ax,double ay,double az,double bx,double by,double bz,
                                double cx,double cy,double cz,double dx,double dy,double dz) {
        CollectorMachineMesh.quad(p, v, c, alpha, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz);
    }
    private CollectorIndustryRendering() {}
}
