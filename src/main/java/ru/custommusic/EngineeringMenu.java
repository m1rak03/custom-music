package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeHolder;
import java.util.*;

public class EngineeringMenu extends AbstractContainerMenu {
    public final SimpleContainer parts = new SimpleContainer(6);
    public final BlockPos pos;
    private final Inventory inv;
    public final List<RecipeHolder<EngineeringRecipe>> recipes;
    private final DataSlot selection=DataSlot.standalone();
    // Legacy radio costs retained for compatibility with existing integrations/tests.
    public static final int[] COUNTS={4,2,2,1,1,2};
    public static Item[] ingredients(){return new Item[]{CustomMusic.COIL.get(),CustomMusic.CIRCUIT.get(),CustomMusic.MEMBRANE.get(),CustomMusic.ANTENNA.get(),CustomMusic.CHASSIS.get(),CustomMusic.RECEIVER.get()};}
    public EngineeringMenu(int id,Inventory inv,BlockPos pos){
        super(CustomMusic.ENGINEERING_MENU.get(),id);this.inv=inv;this.pos=pos;
        recipes=inv.player.level().getRecipeManager().getAllRecipesFor(CustomMusic.ENGINEERING_TYPE.get()).stream()
            .sorted(Comparator.comparing((RecipeHolder<EngineeringRecipe> h)->!h.id().equals(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"radio"))).thenComparing(h->h.id().toString())).toList();
        addDataSlot(selection);
        for(int i=0;i<6;i++)addSlot(new Slot(parts,i,90+i*22,137));
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,74+col*18,159+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,74+col*18,217));
    }
    public int selectedIndex(){return selection.get();}
    public EngineeringRecipe selected(){
        int i=selection.get();if(i<0||i>=recipes.size())return null;
        // Resolve again on the server, so /reload cannot craft a removed or stale recipe.
        var current=inv.player.level().getRecipeManager().byKey(recipes.get(i).id());
        return current.isPresent()&&current.get().value() instanceof EngineeringRecipe r?r:null;
    }
    public List<ItemStack> resources(){List<ItemStack> stacks=new ArrayList<>();for(int i=0;i<6;i++)stacks.add(parts.getItem(i));for(int i=0;i<36;i++)stacks.add(inv.getItem(i));return stacks;}
    public int owned(EngineeringRecipe.Part part){return resources().stream().filter(part.ingredient()::test).mapToInt(ItemStack::getCount).sum();}
    public boolean ready(){EngineeringRecipe r=selected();return r!=null&&r.consumption(resources())!=null;}
    @Override public boolean clickMenuButton(Player player,int button){
        if(player!=inv.player||player.level().isClientSide||!stillValid(player))return false;
        if(button>0){int index=button-1;if(index>=recipes.size())return false;selection.set(index);broadcastChanges();return true;}
        if(button!=0)return false;
        EngineeringRecipe recipe=selected();if(recipe==null)return false;
        List<ItemStack> stacks=resources();int[] used=recipe.consumption(stacks);if(used==null)return false;
        ItemStack result=recipe.result().copy();if(result.isEmpty())return false;
        // Validate first, then consume and grant on the server thread as a single operation.
        List<ItemStack> remains=new ArrayList<>();
        for(int i=0;i<used.length;i++)if(used[i]>0){ItemStack stack=stacks.get(i);if(stack.hasCraftingRemainingItem()){ItemStack remainder=stack.getCraftingRemainingItem();for(int k=0;k<used[i];k++)remains.add(remainder.copy());}stack.shrink(used[i]);}
        parts.setChanged();inv.setChanged();
        for(ItemStack remainder:remains)if(!inv.add(remainder))player.drop(remainder,false);
        if(!inv.add(result))player.drop(result,false);
        broadcastChanges();return true;
    }
    @Override public boolean stillValid(Player player){return player.isAlive()&&player.level().getBlockState(pos).is(CustomMusic.ENGINEERING.get())&&ru.custommusic.compat.MovingAudio.worldPosition(player.level(),player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(player.level(),pos))<=64;}
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide)clearContainer(player,parts);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        ItemStack stack=slot.getItem(),copy=stack.copy();
        if(index<6){if(!moveItemStackTo(stack,6,slots.size(),true))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(stack,0,6,false))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return copy;
    }
}
