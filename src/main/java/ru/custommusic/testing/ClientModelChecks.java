package ru.custommusic.testing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import ru.custommusic.CustomMusic;

/** Parent-model failures can still bake a model; check every actual face sprite too. */
public final class ClientModelChecks {
    public static void verify(Minecraft mc) {
        var blocks=new java.util.ArrayList<net.minecraft.world.level.block.Block>(java.util.List.of(CustomMusic.WRITER.get(),CustomMusic.PLAYER.get(),CustomMusic.RADIO.get(),CustomMusic.ENGINEERING.get(),CustomMusic.SMALL_SPEAKER.get(),CustomMusic.COMPUTER.get(),CustomMusic.TRANSMITTER.get(),CustomMusic.RECEIVER_BLOCK.get(),CustomMusic.CINEMA.get(),CustomMusic.CINEMA_LIGHT.get()));for(var b:CustomMusic.EQUIPMENT.values())blocks.add(b.get());blocks.add(CustomMusic.PROJECTOR.get());blocks.add(CustomMusic.PROJECTION_SCREEN.get());blocks.add(CustomMusic.MEDIA_CABLE.get());for(var b:CustomMusic.DISPLAYS.values())blocks.add(b.get());
        for(var block:blocks) {
            var state=block.defaultBlockState();var model=mc.getBlockRenderer().getBlockModel(state);
            if(model==mc.getModelManager().getMissingModel()) throw new IllegalStateException("Missing model: "+block);
            if(model.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation())) throw new IllegalStateException("Missing particle texture: "+block);
            int count=0;
            for(Direction direction:Direction.values()) for(var quad:model.getQuads(state,direction,RandomSource.create(7))) {
                count++; if(quad.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation())) throw new IllegalStateException("Missing face texture: "+block+" "+direction);
            }
            for(var quad:model.getQuads(state,null,RandomSource.create(7))){count++;if(quad.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation()))throw new IllegalStateException("Missing unculled face: "+block);}
            if(count<6) throw new IllegalStateException("Incomplete block model: "+block);
        }
        var cable=CustomMusic.AUDIO_CABLE.get().defaultBlockState();for(var property:ru.custommusic.AudioCableBlock.CONNECTIONS.values())cable=cable.setValue(property,true);
        var cableModel=mc.getBlockRenderer().getBlockModel(cable);int cableFaces=0;
        for(var quad:cableModel.getQuads(cable,null,RandomSource.create(7))){cableFaces++;if(quad.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation()))throw new IllegalStateException("Missing cable texture");}
        if(cableFaces!=42)throw new IllegalStateException("Expected center and six cable arms, faces="+cableFaces);for(var item:CustomMusic.ITEMS.getEntries()){var stack=new net.minecraft.world.item.ItemStack(item.get());var model=mc.getItemRenderer().getModel(stack,mc.level,null,0);if(model==mc.getModelManager().getMissingModel()||model.getParticleIcon().contents().name().equals(MissingTextureAtlasSprite.getLocation()))throw new IllegalStateException("Missing item model or texture: "+item.getId());}    }
}
