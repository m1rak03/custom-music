package ru.custommusic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** A decorative item awards the native advancement only from an actual equipped head slot. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class HeadphoneAdvancement {
    private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"meloman");
    private HeadphoneAdvancement(){}
    private static void awardIfWorn(ServerPlayer p){
        if(p.isFakePlayer()||p.isSpectator()||!p.isAlive()||p.hasDisconnected()
                ||!p.getItemBySlot(EquipmentSlot.HEAD).is(CustomMusic.HEADPHONES.get()))return;
        var advancement=p.server.getAdvancements().get(ID);
        if(advancement!=null&&!p.getAdvancements().getOrStartProgress(advancement).isDone())
            p.getAdvancements().award(advancement,"equipped");
    }
    @SubscribeEvent public static void equipment(LivingEquipmentChangeEvent e){
        if(e.getSlot()==EquipmentSlot.HEAD&&e.getTo().is(CustomMusic.HEADPHONES.get())
                &&e.getEntity() instanceof ServerPlayer p)awardIfWorn(p);
    }
    // A pre-update save can already have the item on the head. This is not an inventory scan.
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p)awardIfWorn(p);
    }
}
