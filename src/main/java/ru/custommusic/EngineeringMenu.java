package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.RecipeHolder;
import java.util.*;

public class EngineeringMenu extends AbstractContainerMenu {
    // A one-shot presentation hint on a newly opened *client* menu, never a recipe or research permission.
    private boolean openResearchPage;
    public static EngineeringMenu readOpening(int id,Inventory inv,net.minecraft.network.RegistryFriendlyByteBuf data){
        var m=new EngineeringMenu(id,inv,data.readBlockPos());m.openResearchPage=data.readableBytes()==1&&data.readUnsignedByte()==1;return m;
    }
    public boolean takeResearchEntry(){boolean open=openResearchPage;openResearchPage=false;return open;}
    // Reserved signed IDs cannot collide with any non-negative recipe index.
    public static final int APPLY_SHOWER_SKIN=-11,RESTORE_STANDARD_SKIN=-12;
    public final SimpleContainer parts = new SimpleContainer(6);
    public final BlockPos pos;
    private final Inventory inv;
    private final Level menuLevel;
    public final List<RecipeHolder<EngineeringRecipe>> recipes;
    private final DataSlot selection=DataSlot.standalone();
    /**
     * @deprecated Fixed counts for the built-in radio, in {@link #ingredients()} order.
     * This compatibility field does not track data packs; read the selected recipe's
     * {@link EngineeringRecipe#materials()} for actual crafting costs.
     */
    @Deprecated
    public static final int[] COUNTS={2,2,1,1,1,1};
    public static Item[] ingredients(){return new Item[]{CustomMusic.COIL.get(),CustomMusic.CIRCUIT.get(),CustomMusic.MEMBRANE.get(),CustomMusic.ANTENNA.get(),CustomMusic.CHASSIS.get(),CustomMusic.RECEIVER.get()};}
    /** Old saves and the legacy recipe data remain readable, but no new all-in-one PC is manufactured by this table. */
    private static boolean activeRecipe(EngineeringRecipe recipe){return !recipe.result().is(CustomMusic.COMPUTER_ITEM.get());}
    public EngineeringMenu(int id,Inventory inv,BlockPos pos){
        super(CustomMusic.ENGINEERING_MENU.get(),id);this.inv=inv;this.pos=pos.immutable();this.menuLevel=inv.player.level();
        recipes=inv.player.level().getRecipeManager().getAllRecipesFor(CustomMusic.ENGINEERING_TYPE.get()).stream()
            .filter(h->activeRecipe(h.value()))
            .sorted(Comparator.comparing((RecipeHolder<EngineeringRecipe> h)->!h.id().equals(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"radio"))).thenComparing(h->h.id().toString())).toList();
        addDataSlot(selection);
        for(int i=0;i<6;i++)addSlot(new Slot(parts,i,90+i*22,137));
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,74+col*18,159+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,74+col*18,217));
    }
    public int selectedIndex(){return selection.get();}
    public EngineeringRecipe selected(){return resolve(selection.get());}
    private EngineeringRecipe resolve(int i){
        if(i<0||i>=recipes.size())return null;
        // A replaced same-ID recipe after /reload may have different costs or
        // result. Do not craft through stale menu indexes; reopen the menu.
        var original=recipes.get(i);var current=menuLevel.getRecipeManager().byKey(original.id());
        if(current.isEmpty()||!(current.get().value() instanceof EngineeringRecipe r))return null;
        return r==original.value()&&activeRecipe(r)?r:null;
    }
    public List<ItemStack> resources(){List<ItemStack> stacks=new ArrayList<>();for(int i=0;i<6;i++)stacks.add(parts.getItem(i));for(int i=0;i<36;i++)stacks.add(inv.getItem(i));return stacks;}
    public int owned(EngineeringRecipe.Part part){return resources().stream().filter(part.ingredient()::test).mapToInt(ItemStack::getCount).sum();}
    public boolean ready(){EngineeringRecipe r=selected();return r!=null&&r.consumption(resources())!=null;}
    public boolean finishReady(HeadphoneFinish.Style target){
        var headphones=parts.getItem(0);var kit=parts.getItem(1);
        return headphones.is(CustomMusic.HEADPHONES.get())&&kit.is(CustomMusic.HEADPHONE_FINISH.get())
            &&HeadphoneFinish.canChange(headphones.getCount(),kit.getCount(),HeadphonesItem.skin(headphones),target);
    }
    private boolean refinish(ServerPlayer player,HeadphoneFinish.Style target){
        // No automation or stale menu, and no search/debit from the player's unrelated inventory.
        if(player.isFakePlayer()||player.containerMenu!=this||!menuLevel.mayInteract(player,pos)||!finishReady(target))return false;
        if(!HeadphonesItem.refinish(parts.getItem(0),parts.getItem(1),target))return false;
        parts.setChanged();inv.setChanged();broadcastChanges();return true;
    }
    @Override public boolean clickMenuButton(Player player,int button){
        if(player!=inv.player||!(player instanceof ServerPlayer server)||player.level().isClientSide||!stillValid(player)
                ||!(player instanceof FakePlayer)&&player.containerMenu!=this)return false;
        if(button==APPLY_SHOWER_SKIN||button==RESTORE_STANDARD_SKIN)return refinish(server,button==APPLY_SHOWER_SKIN?HeadphoneFinish.Style.SHOWER_HEAD:HeadphoneFinish.Style.STANDARD);
        if(button>0){int index=button-1;if(resolve(index)==null)return false;selection.set(index);broadcastChanges();return true;}
        if(button!=0)return false;
        EngineeringRecipe recipe=selected();if(recipe==null)return false;
        ItemStack result=recipe.result().copy();if(result.isEmpty()||result.is(CustomMusic.COMPUTER_ITEM.get()))return false;
        String output=ProgressionService.itemId(result);
        // Cooperative discovery observes actual held items and this valid menu;
        // this is not forged craft credit and does not consume any material.
        ProgressionService.observeTable(server,this);
        var decision=ProgressionService.gate(server,output);
        if(decision.status()==TechnologyProgression.GateStatus.LOCKED){
            if(!server.isFakePlayer()&&server.connection!=null)server.displayClientMessage(Component.translatable("progression.custommusic.craft_locked"),true);
            return false;
        }
        if(decision.status()==TechnologyProgression.GateStatus.PROGRESS_UNAVAILABLE&&!server.isFakePlayer()&&server.connection!=null)
            server.displayClientMessage(Component.translatable("progression.custommusic.craft_fallback"),true);
        List<ItemStack> stacks=resources();int[] used=recipe.consumption(stacks);if(used==null)return false;
        // Validate the actual current output and gate before any shrink. Capture
        // IDs before insertion mutates the ItemStack and use only actual consumed ingredients.
        List<ItemStack> remains=new ArrayList<>();Set<String> consumed=new HashSet<>();
        for(int i=0;i<used.length;i++)if(used[i]>0){ItemStack stack=stacks.get(i);consumed.add(ProgressionService.itemId(stack));if(stack.hasCraftingRemainingItem()){ItemStack remainder=stack.getCraftingRemainingItem();for(int k=0;k<used[i];k++)remains.add(remainder.copy());}stack.shrink(used[i]);}
        parts.setChanged();inv.setChanged();
        for(ItemStack remainder:remains)if(!inv.add(remainder))player.drop(remainder,false);
        int amount=result.getCount();boolean added=inv.add(result);
        boolean granted=result.getCount()<amount;
        if(!added&&!result.isEmpty())granted|=player.drop(result,false)!=null;
        if(granted)ProgressionService.crafted(server,output,consumed);
        broadcastChanges();return true;
    }
    @Override public boolean stillValid(Player player){return player==inv.player&&player.isAlive()&&!player.isSpectator()&&player.level()==menuLevel&&menuLevel.hasChunkAt(pos)&&menuLevel.getBlockState(pos).is(CustomMusic.ENGINEERING.get())&&ru.custommusic.compat.MovingAudio.worldPosition(menuLevel,player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(menuLevel,pos))<=64;}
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
