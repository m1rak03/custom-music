package ru.custommusic;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class SpeakerMenu extends AbstractContainerMenu {
    public SpeakerEntity speaker;
    private final net.minecraft.core.BlockPos pos;
    private final Player owner;
    private final java.util.UUID openedOutputId;
    public SpeakerMenu(int id,Inventory inventory,SpeakerEntity speaker){this(id,inventory,speaker.getBlockPos());}
    public SpeakerMenu(int id,Inventory inventory,net.minecraft.core.BlockPos pos){super(CustomMusic.SPEAKER_MENU.get(),id);this.pos=pos.immutable();owner=inventory.player;speaker();openedOutputId=speaker==null?null:speaker.placedOutputId();}
    public SpeakerEntity speaker(){if(speaker==null||speaker.isRemoved()){if(owner.level().getBlockEntity(pos) instanceof SpeakerEntity value)speaker=value;}return speaker;}
    @Override public boolean stillValid(Player player){return player==owner&&player.level().hasChunkAt(pos)&&!player.isSpectator()&&player.level().mayInteract(player,pos)&&speaker()!=null&&!speaker.isRemoved()&&player.level().getBlockEntity(pos)==speaker&&(player.level().isClientSide||openedOutputId!=null&&openedOutputId.equals(speaker.placedOutputId()))&&player.isAlive()&&speaker.getLevel()==player.level()&&player.level().getBlockState(speaker.getBlockPos()).getBlock() instanceof SpeakerBlock&&ru.custommusic.compat.MovingAudio.worldPosition(player.level(),player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(player.level(),speaker.getBlockPos()))<=64;}
    @Override public boolean clickMenuButton(Player player,int button){
        if(player.level().isClientSide||!stillValid(player))return false;
        switch(button){case 0->speaker.enabled=!speaker.enabled;case 1->speaker.volumePercent=Math.max(0,speaker.volumePercent-10);case 2->speaker.volumePercent=Math.min(100,speaker.volumePercent+10);case 3->speaker.cycleSource();case 4->ru.custommusic.network.AudioNetworks.disconnect(speaker);case 5->speaker.soundRange=Math.max(1,speaker.soundRange-8);case 6->speaker.soundRange=Math.min(256,speaker.soundRange+8);
case 7->speaker.bassDb=Math.max(-12,speaker.bassDb-2);case 8->speaker.bassDb=Math.min(12,speaker.bassDb+2);
case 9->speaker.midDb=Math.max(-12,speaker.midDb-2);case 10->speaker.midDb=Math.min(12,speaker.midDb+2);
case 11->speaker.trebleDb=Math.max(-12,speaker.trebleDb-2);case 12->speaker.trebleDb=Math.min(12,speaker.trebleDb+2);
case 13->speaker.cutoff=Math.max(60,speaker.cutoff-10);case 14->speaker.cutoff=Math.min(200,speaker.cutoff+10);
case 15->{if(speaker.equipment().emits())return false;ru.custommusic.network.AudioNetworks.group(speaker,s->{s.volumePercent=speaker.volumePercent;s.enabled=speaker.enabled;s.bassDb=speaker.bassDb;s.midDb=speaker.midDb;s.trebleDb=speaker.trebleDb;s.cutoff=speaker.cutoff;});}
case 16,17,18->{if(!speaker.equipment().transport())return false;if(speaker.equipment()==AudioEquipment.DJ){var source=speaker.sourceEntity();if(source!=null)source.action(button-16,0);}else ru.custommusic.network.AudioNetworks.transport(speaker,button-16);}
case 19->{if(!speaker.equipment().emits())return false;speaker.mediaRole=AudioChannelRole.values()[(speaker.mediaRole.ordinal()+1)%3];}
case 20->{if(!speaker.equipment().emits())return false;ru.custommusic.network.MediaNetworks.cycleVideo(speaker,player);}
case 21->{
    if(player.containerMenu!=this||player.isSpectator()||openedOutputId==null||!openedOutputId.equals(speaker.placedOutputId())
        ||!(player.level() instanceof net.minecraft.server.level.ServerLevel level)||!level.mayInteract(player,pos))return false;
    return speaker.cycleRedstoneMode();
}
default->{return false;}}
        speaker.sync();return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
}
