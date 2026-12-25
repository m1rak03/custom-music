package ru.custommusic;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import ru.custommusic.compat.CuriosBeltAccess;

/** Exactly one server-authoritative, transient 10% movement multiplier for a real functional belt slot. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class PortablePlayerBelt {
    static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"portable_player_belt_speed");
    private static final AttributeModifier BONUS=new AttributeModifier(ID,0.10,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private PortablePlayerBelt(){}
    private static boolean valid(ServerPlayer player){
        return player.isAlive()&&!player.isSpectator()&&!player.isFakePlayer()&&!player.hasDisconnected();
    }
    public static void refresh(ServerPlayer player){
        // Keep the optional class (with Curios API signatures in its dependencies) off non-Curios runtime paths.
        reconcile(player,valid(player)&&ModList.get().isLoaded("curios")&&CuriosBeltAccess.worn(player));
    }
    static void reconcile(ServerPlayer player,boolean worn){
        var speed=player.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed==null)return;
        var previous=speed.getModifier(ID);
        if(!worn||!valid(player)){
            if(previous!=null)speed.removeModifier(ID);
        }else if(previous!=BONUS){
            // A restored or externally added permanent modifier can have equal record values.
            // Only our own installed instance is known to be transient; scrub an equal foreign copy too.
            if(previous!=null)speed.removeModifier(ID);
            speed.addTransientModifier(BONUS); // same ID for every copy; other mods' speed modifiers remain untouched
        }
    }
    private static void remove(ServerPlayer player){
        var speed=player.getAttribute(Attributes.MOVEMENT_SPEED);if(speed!=null&&speed.getModifier(ID)!=null)speed.removeModifier(ID);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(event.getEntity() instanceof ServerPlayer player)refresh(player);
    }
    @SubscribeEvent public static void death(LivingDeathEvent event){
        if(event.getEntity() instanceof ServerPlayer player)remove(player);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer player)remove(player);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer player)remove(player);
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone event){
        if(event.getOriginal() instanceof ServerPlayer previous)remove(previous);
        if(event.getEntity() instanceof ServerPlayer player)remove(player);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer player)remove(player);
    }
}
