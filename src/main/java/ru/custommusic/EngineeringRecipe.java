package ru.custommusic;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.*;

/** Datapack recipes are synchronized by vanilla's recipe manager. */
public record EngineeringRecipe(String category, List<Part> materials, ItemStack result) implements Recipe<RecipeInput> {
    public static final List<String> CATEGORIES = List.of("audio", "computers", "video", "cables", "radio", "tools");
    public record Part(Ingredient ingredient, int count) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Part::ingredient),
            Codec.intRange(1,64).fieldOf("count").forGetter(Part::count)).apply(i,Part::new));
    }
    public static final MapCodec<EngineeringRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.STRING.validate(s -> CATEGORIES.contains(s) ? DataResult.success(s) : DataResult.error(() -> "Unknown engineering category: " + s)).fieldOf("category").forGetter(EngineeringRecipe::category),
        Part.CODEC.listOf().validate(l -> !l.isEmpty() && l.size() <= 6 ? DataResult.success(l) : DataResult.error(() -> "Expected 1..6 materials")).fieldOf("materials").forGetter(EngineeringRecipe::materials),
        ItemStack.STRICT_CODEC.fieldOf("result").forGetter(EngineeringRecipe::result)).apply(i,EngineeringRecipe::new));
    public static class Serializer implements RecipeSerializer<EngineeringRecipe> {
        public MapCodec<EngineeringRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf,EngineeringRecipe> streamCodec() {
            return new StreamCodec<>() {
                public EngineeringRecipe decode(RegistryFriendlyByteBuf b) {
                    String category=b.readUtf(32); int n=b.readVarInt();
                    if(!CATEGORIES.contains(category)||n<1||n>6) throw new IllegalArgumentException("Invalid engineering recipe");
                    List<Part> parts=new ArrayList<>();
                    for(int j=0;j<n;j++) { Ingredient ingredient=Ingredient.CONTENTS_STREAM_CODEC.decode(b); int count=b.readVarInt(); if(count<1||count>64)throw new IllegalArgumentException("Invalid material count"); parts.add(new Part(ingredient,count)); }
                    return new EngineeringRecipe(category,List.copyOf(parts),ItemStack.STREAM_CODEC.decode(b));
                }
                public void encode(RegistryFriendlyByteBuf b,EngineeringRecipe r) {
                    b.writeUtf(r.category,32);b.writeVarInt(r.materials.size());
                    for(Part p:r.materials){Ingredient.CONTENTS_STREAM_CODEC.encode(b,p.ingredient);b.writeVarInt(p.count);}
                    ItemStack.STREAM_CODEC.encode(b,r.result);
                }
            };
        }
    }
    /** Capacity-constrained matching also handles overlapping item tags without double spending. */
    public int[] consumption(List<ItemStack> stacks) {
        var allocation=allocation(stacks);return allocation.complete()?allocation.used():null;
    }
    /** A single max-flow result drives both the exact debit and the visible material counts.
     * Independent raw tag counts can otherwise show every part green while reusing the same stack. */
    public record Allocation(int[] used,int[] supplied,boolean complete){}
    public Allocation allocation(List<ItemStack> stacks) {
        int n=stacks.size(), m=materials.size(), end=n+m+1;
        int[][] capacity=new int[end+1][end+1];
        int total=0;
        for(int s=0;s<n;s++) {
            capacity[0][s+1]=stacks.get(s).getCount();
            for(int p=0;p<m;p++)if(materials.get(p).ingredient.test(stacks.get(s)))capacity[s+1][n+p+1]=stacks.get(s).getCount();
        }
        for(int p=0;p<m;p++){capacity[n+p+1][end]=materials.get(p).count; total+=materials.get(p).count;}
        int flow=0;
        while(true) {
            int[] prev=new int[end+1];Arrays.fill(prev,-1);prev[0]=0;
            ArrayDeque<Integer> queue=new ArrayDeque<>();queue.add(0);
            while(!queue.isEmpty()&&prev[end]<0){int v=queue.remove();for(int w=1;w<=end;w++)if(prev[w]<0&&capacity[v][w]>0){prev[w]=v;queue.add(w);}}
            if(prev[end]<0)break;
            int amount=Integer.MAX_VALUE;for(int w=end;w!=0;w=prev[w])amount=Math.min(amount,capacity[prev[w]][w]);
            for(int w=end;w!=0;w=prev[w]){capacity[prev[w]][w]-=amount;capacity[w][prev[w]]+=amount;}flow+=amount;
        }
        int[] used=new int[n],supplied=new int[m];
        for(int s=0;s<n;s++)used[s]=stacks.get(s).getCount()-capacity[0][s+1];
        for(int p=0;p<m;p++)supplied[p]=materials.get(p).count-capacity[n+p+1][end];
        return new Allocation(used,supplied,flow==total);
    }
    public boolean matches(RecipeInput input,Level level){List<ItemStack> stacks=new ArrayList<>();for(int i=0;i<input.size();i++)stacks.add(input.getItem(i));return consumption(stacks)!=null;}
    public ItemStack assemble(RecipeInput input,HolderLookup.Provider lookup){return result.copy();}
    public ItemStack getResultItem(HolderLookup.Provider lookup){return result.copy();}
    public boolean canCraftInDimensions(int w,int h){return true;}
    public boolean isSpecial(){return true;}
    public RecipeSerializer<?> getSerializer(){return CustomMusic.ENGINEERING_SERIALIZER.get();}
    public RecipeType<?> getType(){return CustomMusic.ENGINEERING_TYPE.get();}
}
