package ru.custommusic.compat;

import net.minecraft.server.level.ServerPlayer;
import ru.custommusic.CustomMusic;
import top.theillusivec4.curios.api.CuriosApi;

/** Curios 9.5.1 public API for NeoForge 1.21.1; invoked only with the optional mod loaded. */
public final class CuriosBeltAccess {
    private CuriosBeltAccess(){}
    public static boolean worn(ServerPlayer player){
        var inventory=CuriosApi.getCuriosInventory(player).orElse(null);
        if(inventory==null)return false;
        var belt=inventory.getStacksHandler("belt").orElse(null);
        if(belt==null)return false;
        // getStacks is the real equipment inventory, not getCosmeticStacks.
        var stacks=belt.getStacks();
        for(int i=0;i<stacks.getSlots();i++){
            if(!inventory.isSlotActive("belt",i))continue;
            var stack=stacks.getStackInSlot(i);
            if(stack.is(CustomMusic.PORTABLE_MUSIC_PLAYER.get())&&stack.getCount()==1)return true;
        }
        return false;
    }
}
