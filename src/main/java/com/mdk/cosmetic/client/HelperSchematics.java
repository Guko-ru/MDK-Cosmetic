package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorBuildJobs.Cell;
import java.nio.file.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

final class HelperSchematics {
    private HelperSchematics() {}
    record Plan(List<Cell> cells,List<Cell> preview,int substitutions, java.util.Map<String,Integer> materials) {}

    static Plan plan(List<Cell> raw,net.minecraft.core.HolderLookup<net.minecraft.world.level.block.Block> registry) throws IOException {
        var cells=new ArrayList<Cell>(raw.size());
        var preview=new ArrayList<Cell>();
        var materialCounts=new java.util.TreeMap<String,Integer>();
        var parsed=new java.util.HashMap<String,net.minecraft.world.level.block.state.BlockState>();
        var equivalents=new java.util.HashMap<String,String>();
        int replacements=0;
        for(var cell:raw) {
            String equivalent=equivalents.computeIfAbsent(cell.state(),id->com.mdk.cosmetic.BuilderBlocks.olderEquivalent(id,registry));
            if(!equivalent.equals(cell.state()))replacements++;
            var state=parsed.get(equivalent);
            if(state==null) {
                try { state=com.mdk.cosmetic.BuilderBlocks.parse(registry,equivalent); }
                catch(com.mojang.brigadier.exceptions.CommandSyntaxException invalid){state=null;}
                if(state==null||!com.mdk.cosmetic.BuilderBlocks.allowed(state)){
                    if(cell.state().length()>256)throw new IOException(cell.state().substring(0,256)+" @ "+cell.pos().toShortString());
                    cells.add(cell);
                    continue;
                }
                parsed.put(equivalent,state);
            }
            var canonical=new Cell(cell.pos(),net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state));
            cells.add(canonical);
            preview.add(canonical);
            if(!com.mdk.cosmetic.BuilderBlocks.isSecondary(state))
                for(var stack:com.mdk.cosmetic.BuilderBlocks.materials(state))
                    materialCounts.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        return new Plan(List.copyOf(cells),List.copyOf(preview),replacements,materialCounts);
    }
    static List<Cell> load(Path path) throws IOException {
        var root=NbtIo.readCompressed(path,NbtAccounter.create(128L*1024*1024));
        var name=path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        var cells=new ArrayList<Cell>();
        if(name.endsWith(".schem")) sponge(root,cells);
        else if(name.endsWith(".litematic")) litematica(root,cells);
        else throw new IOException("Unsupported extension");
        if(cells.isEmpty() || cells.size()>2_000_000) throw new IOException("Empty or oversized schematic");
        cells.sort(java.util.Comparator.comparingInt(c->c.pos().getY()));
        return List.copyOf(cells);
    }

    private static int volume(int x,int y,int z) throws IOException {
        if(x<1 || y<1 || z<1 || x>4096 || y>4096 || z>4096 || (long)x*y*z>4_000_000) throw new IOException("Invalid region dimensions");
        return x*y*z;
    }
    private static void add(List<Cell> cells,String state,BlockPos pos) throws IOException {
        if(state==null) throw new IOException("Invalid palette index");
        if(state.equals("minecraft:air")||state.equals("minecraft:cave_air")||state.equals("minecraft:void_air")) return;
        if(cells.size()>=2_000_000) throw new IOException("Schematic exceeds upload capacity");
        cells.add(new Cell(pos,state));
    }
    private static void sponge(CompoundTag root,List<Cell> cells) throws IOException {
        if((root.get("Schematic") instanceof net.minecraft.nbt.CompoundTag)) root=root.getCompoundOrEmpty("Schematic");
        int version=root.getIntOr("Version", 0);
        if(version!=2 && version!=3) throw new IOException("Sponge v2/v3 required");
        int x=root.getShortOr("Width", (short)0)&65535,y=root.getShortOr("Height", (short)0)&65535,z=root.getShortOr("Length", (short)0)&65535;
        int count=volume(x,y,z);
        var blocks=version==3?root.getCompoundOrEmpty("Blocks"):root;
        var palette=blocks.getCompoundOrEmpty("Palette");
        var ids=new java.util.HashMap<Integer,String>();
        for(var key:palette.keySet()) if(ids.putIfAbsent(palette.getIntOr(key, 0),key)!=null) throw new IOException("Duplicate palette index");
        byte[] bytes=blocks.getByteArray(version==3?"Data":"BlockData").orElse(new byte[0]);
        int cursor=0;
        for(int i=0;i<count;i++) {
            int index=0, shift=0, b;
            do {
                if(cursor>=bytes.length || shift>=28) throw new IOException("Corrupt block stream");
                b=bytes[cursor++]&255; index|=(b&127)<<shift; shift+=7;
            } while((b&128)!=0);
            add(cells,ids.get(index),new BlockPos(i%x,i/(x*z),i/x%z));
        }
        if(cursor!=bytes.length) throw new IOException("Trailing block data");
    }
    private static void litematica(CompoundTag root,List<Cell> cells) throws IOException {
        int version=root.getIntOr("Version", 0);
        if(version<4 || version>7) throw new IOException("Unsupported Litematica version");
        var regions=root.getCompoundOrEmpty("Regions");
        var used=new java.util.HashSet<BlockPos>();
        for(var key:regions.keySet().stream().sorted().toList()) {
            var region=regions.getCompoundOrEmpty(key);
            var size=region.getCompoundOrEmpty("Size");
            var start=region.getCompoundOrEmpty("Position");
            int dx=size.getIntOr("x", 0),dy=size.getIntOr("y", 0),dz=size.getIntOr("z", 0), x=Math.abs(dx),y=Math.abs(dy),z=Math.abs(dz);
            int count=volume(x,y,z);
            var origin=new BlockPos(start.getIntOr("x", 0)+Math.min(0,dx+1),start.getIntOr("y", 0)+Math.min(0,dy+1),start.getIntOr("z", 0)+Math.min(0,dz+1));
            var nbt=region.getListOrEmpty("BlockStatePalette");
            if(nbt.isEmpty()) throw new IOException("Empty palette");
            var palette=new ArrayList<String>();
            for(int i=0;i<nbt.size();i++) {
                var entry=nbt.getCompoundOrEmpty(i); var properties=entry.getCompoundOrEmpty("Properties");
                String state=entry.getStringOr("Name", "");
                if(!properties.isEmpty()) state+=properties.keySet().stream().sorted()
                        .map(p->p+"="+properties.getString(p)).collect(java.util.stream.Collectors.joining(",","[","]"));
                palette.add(state);
            }
            int bits=Math.max(2,32-Integer.numberOfLeadingZeros(palette.size()-1));
            long[] keys=region.getLongArray("BlockStates").orElse(new long[0]);
            if(keys.length!=((long)count*bits+63)/64) throw new IOException("Unexpected Litematica packing");
            for(int i=0;i<count;i++) {
                long bit=(long)i*bits; int word=(int)(bit>>>6), shift=(int)(bit&63);
                long value=keys[word]>>>shift;
                if(shift+bits>64) value|=keys[word+1]<<(64-shift);
                int id=(int)(value&((1L<<bits)-1));
                if(id>=palette.size()) throw new IOException("Invalid palette index");
                var pos=origin.offset(i%x,i/(x*z),i/x%z);
                int previous=cells.size();
                add(cells,palette.get(id),pos);
                if(cells.size()>previous && !used.add(pos)) throw new IOException("Overlapping non-air regions");
            }
        }
    }
}
