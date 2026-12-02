package com.mdk.cosmetic.progression;



import net.minecraft.core.BlockPos;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.util.RandomSource;

import net.minecraft.world.level.ChunkPos;

import net.minecraft.world.level.StructureManager;

import net.minecraft.world.level.WorldGenLevel;

import net.minecraft.world.level.block.Block;

import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.chunk.ChunkGenerator;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.minecraft.world.level.levelgen.structure.StructurePiece;

import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;



/** The octagonal amphitheatre, cardinal gates and four guild houses share one walkable deck. */

public final class ArenaPiece extends StructurePiece {

    private static final int R = 53;

    private final BlockPos center;

    public ArenaPiece(BlockPos center) {

        super(VoidIslands.ARENA_PIECE.get(),0,new BoundingBox(center.getX()-R,center.getY()-26,center.getZ()-R,

                center.getX()+R,center.getY()+17,center.getZ()+R));

        this.center=center.immutable();

    }

    ArenaPiece(CompoundTag tag) {

        super(VoidIslands.ARENA_PIECE.get(),tag);

        center=BlockPos.of(tag.getLongOr("Origin",0L));

    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag) {

        tag.putLong("Origin",center.asLong());

    }

    private static double octagon(int x,int z) {

        return Math.max(Math.max(Math.abs(x),Math.abs(z)),.71*(Math.abs(x)+Math.abs(z)));

    }

    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,

            RandomSource random, BoundingBox chunk, ChunkPos cp, BlockPos pivot) {

        var pos=new BlockPos.MutableBlockPos();

        for (int x=Math.max(chunk.minX(),boundingBox.minX());x<=Math.min(chunk.maxX(),boundingBox.maxX());x++)

            for (int z=Math.max(chunk.minZ(),boundingBox.minZ());z<=Math.min(chunk.maxZ(),boundingBox.maxZ());z++) {

                int dx=x-center.getX(),dz=z-center.getZ();

                double r=octagon(dx,dz);

                int hash=(int)net.minecraft.util.Mth.getSeed(x,0,z);

                double shore=50+2*Math.sin(dx*.25+dz*.07)+Math.sin(dz*.38);

                if (r>shore) {

                    // Loose basalt teeth trail the island in four broken clusters.

                    int tooth=Math.abs(Math.abs(dx)-49)+Math.abs(Math.abs(dz)-24);

                    if(tooth<4) for(int y=-17+tooth;y<=-8-tooth;y++)

                        place(level,pos,x,y,z,y==-8-tooth?Blocks.BUDDING_AMETHYST:Blocks.POLISHED_BASALT);

                    continue;

                }

                int depth=Math.min(25,2+(int)((shore-r)*.46)+Math.floorMod(hash,3));

                for(int y=1-depth;y<0;y++) {

                    Block stone=y < -depth+3 ? Blocks.BASALT : y<-7 && ((dx+dz+y)&7)<2 ? Blocks.CRYING_OBSIDIAN :

                            (y&3)==0?Blocks.POLISHED_BASALT:Blocks.BLACKSTONE;

                    place(level,pos,x,y,z,stone);

                }

                int axis=Math.min(Math.abs(dx),Math.abs(dz));

                boolean path=axis<=2;

                Block floor=path && r>=16?Blocks.CHISELED_POLISHED_BLACKSTONE:

                        r<22 ? Blocks.SMOOTH_BASALT : Blocks.POLISHED_BLACKSTONE_BRICKS;

                if (r<21 && (Math.abs(r-18.5)<.55 || Math.abs(r-5)<.55 || Math.abs(r-1.5)<.55))

                    floor=Blocks.COPPER_BLOCK.waxed().exposed();

                if (r<17 && r>7 && (Math.abs(dx)==Math.abs(dz) || axis==0)) floor=Blocks.POLISHED_BLACKSTONE;

                if (r>=37 && !path && Math.floorMod(hash,9)==0) floor=Blocks.GILDED_BLACKSTONE;

                place(level,pos,x,0,z,floor);

                if (r>=22 && r<34 && !path) {

                    int height=2+(int)(r-22)/2;

                    for(int y=1;y<=height;y++) place(level,pos,x,y,z,y==height?

                            ((int)r%2==0?Blocks.PURPUR_BLOCK:Blocks.POLISHED_BLACKSTONE_BRICKS):Blocks.BLACKSTONE);

                }

                if (r>=33 && r<35) {

                    double angle=Math.atan2(dz,dx);

                    boolean pillar=Math.abs(Math.sin(8*angle))<.21 && axis>2;

                    double bay=Math.abs(Math.sin(8*angle));

                    int spring=bay<.40?8:bay<.60?9:10;

                    for(int y=pillar?1:spring;y<=11;y++) place(level,pos,x,y,z,

                            y==11?Blocks.CUT_COPPER.waxed().unaffected():y==8&&pillar?Blocks.OCHRE_FROGLIGHT:

                            pillar&&y>1&&y<7?Blocks.POLISHED_BASALT:Blocks.POLISHED_BLACKSTONE_BRICKS);

                }

                // Four gate pylons frame the cardinal approaches. Pairings face the central ring.

                int out=Math.max(Math.abs(dx),Math.abs(dz));

                if (out>=31 && out<=35 && axis>=3 && axis<=6) {

                    int top=axis==4 || axis==5 ? 15:13;

                    for(int y=1;y<=top;y++) place(level,pos,x,y,z,y==top?Blocks.CUT_COPPER.waxed().unaffected():

                            (y==10 || y==11) && out==31 ? Blocks.OCHRE_FROGLIGHT:Blocks.POLISHED_BLACKSTONE);

                }

                // Pitched lodges along the diagonals with hollow interiors and an open doorway toward the plaza.

                int lx=Math.abs(dx)-29,lz=Math.abs(dz)-29;

                if (Math.abs(lx)<=6 && Math.abs(lz)<=5) {

                    int roof=7-Math.abs(lz)/2;

                    place(level,pos,x,roof,z,Math.abs(lz)%2==0?Blocks.WARPED_PLANKS:Blocks.DARK_PRISMARINE);

                    boolean front=lz==-4, side=Math.abs(lx)==5, back=lz==4;

                    if (Math.abs(lx)<=5 && Math.abs(lz)<=4 && (side || back || front) && !(front && Math.abs(lx)<=1))

                        for (int y=1;y<roof;y++) place(level,pos,x,y,z,(side && Math.abs(lz)==4)||y==1?Blocks.POLISHED_BASALT:

                                y==3 && Math.abs(lx)<5 ? Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE):Blocks.WARPED_PLANKS);

                    if (lz==2 && lx==-3) place(level,pos,x,1,z,Blocks.SMITHING_TABLE);

                    if (lz==2 && lx==3) place(level,pos,x,1,z,Blocks.SOUL_LANTERN);

                }

                // Guild pennants lean toward the pit. Each quarter wears a distinct colour.

                if (Math.abs(lx-5)<=3 && lz==-4) {

                    int flagX=lx-5;

                    var dye=dx<0 ? (dz<0?Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.CYAN):Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PURPLE))

                                 : (dz<0?Blocks.CRIMSON_HYPHAE:Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.BLUE));

                    if(flagX==0) for(int y=5;y<=13;y++)place(level,pos,x,y,z,y==13?Blocks.CUT_COPPER.waxed().unaffected():Blocks.WARPED_FENCE);

                    if(flagX<0) for(int y=10+(flagX==-3?1:0);y<=12;y++)

                        place(level,pos,x,y,z,y==10?Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.BLACK):dye);

                }

                if ((dx==-1 || dx==1) && dz==38) {

                    place(level,pos,x,1,z,dx<0?Blocks.LECTERN:Blocks.CHISELED_BOOKSHELF);

                }

                if (out==41 && axis==3) {

                    for(int y=1;y<=4;y++) place(level,pos,x,y,z,y==4?Blocks.OCHRE_FROGLIGHT:Blocks.POLISHED_BLACKSTONE_WALL);

                }

                if (dx==0 && dz==39 || Math.abs(dx)==29 && Math.abs(dz)==29) {

                    var resident=VoidIslands.ARENA_RESIDENT.get().create(level.getLevel(), net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);

                    if (resident!=null) {

                        resident.station(center,dx==0);

                        resident.snapTo(x+.5,center.getY()+1,z+.5,dx==0?180:0,0);

                        level.addFreshEntityWithPassengers(resident);

                    }

                }

            }

    }

    private void place(WorldGenLevel w,BlockPos.MutableBlockPos pos,int x,int y,int z,Block block) {

        w.setBlock(pos.set(x,center.getY()+y,z),block.defaultBlockState(),2);

    }

}

