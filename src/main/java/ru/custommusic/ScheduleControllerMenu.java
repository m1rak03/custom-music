package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class ScheduleControllerMenu extends AbstractContainerMenu {
    private final Player owner;
    private final ScheduleControllerEntity opened;
    private final SimpleContainerData data=new SimpleContainerData(6);
    public ScheduleControllerMenu(int id,Inventory inventory,BlockPos pos){
        super(CustomMusic.SCHEDULE_MENU.get(),id);owner=inventory.player;
        opened=owner.level().hasChunkAt(pos)&&owner.level().getBlockEntity(pos) instanceof ScheduleControllerEntity c?c:null;
        addDataSlots(data);refresh();
    }
    @Override public boolean stillValid(Player p){
        return p==owner&&p.isAlive()&&!p.isSpectator()&&(p.level().isClientSide||p instanceof ServerPlayer s&&opened!=null&&opened.near(s));
    }
    public int value(int index){return data.get(index);}
    private void refresh(){
        if(owner instanceof ServerPlayer p)for(int i=0;i<6;i++)data.set(i,stillValid(p)?opened.value(i):0);
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public boolean clickMenuButton(Player p,int button){
        if(!(p instanceof ServerPlayer s)||p.containerMenu!=this||!stillValid(p))return false;
        boolean success=opened.configure(s,button);refresh();return success;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
