package ru.custommusic;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import ru.custommusic.compat.MovingAudio;

/** One schedule, one local device. Nothing in this class starts playback or selects a source. */
public final class ScheduleControllerEntity extends BlockEntity implements MenuProvider {
    private UUID owner;
    private PocketRemoteLink target;
    private DailyEquipmentSchedule schedule=new DailyEquipmentSchedule();
    private boolean capMode;
    private int cap=40, result;
    private static final int KNOB_EVENT=55;
    // Never persisted or included in chunk data; only accumulates visual detents seen by this client.
    private final SchedulePanelGeometry.Detent knob=new SchedulePanelGeometry.Detent();
    public double visualKnobAngle(double time){return knob.angle(time);}
    @Override public boolean triggerEvent(int id,int value){
        if(id!=KNOB_EVENT)return super.triggerEvent(id,value);
        if(value!=0&&value!=1)return false;
        if(level!=null&&level.isClientSide)knob.move(level.getGameTime(),value==0?-1:1);
        return true;
    }
    public ScheduleControllerEntity(BlockPos pos,BlockState state){super(CustomMusic.SCHEDULE_ENTITY.get(),pos,state);}
    void placed(UUID uuid){
        owner=uuid;target=null;schedule=new DailyEquipmentSchedule();capMode=false;cap=40;result=0;update();
    }
    boolean allow(ServerPlayer p){
        return owner!=null&&(owner.equals(p.getUUID())||p.hasPermissions(2)) && p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected()
            &&level==p.level()&&!isRemoved()&&level.hasChunkAt(worldPosition)&&level.getBlockEntity(worldPosition)==this
            &&level.mayInteract(p,worldPosition)&&level.getWorldBorder().isWithinBounds(worldPosition);
    }
    boolean near(ServerPlayer p){
        return allow(p)&&MovingAudio.worldPosition(level,p.position()).distanceToSqr(MovingAudio.worldPosition(level,worldPosition))<=64;
    }
    private BlockEntity resolve(ServerPlayer p,PocketRemoteLink link){
        if(link==null||!allow(p)||!level.dimension().location().equals(link.dimension())||!level.hasChunkAt(link.pos()))return null;
        if(MovingAudio.worldPosition(level,worldPosition).distanceToSqr(MovingAudio.worldPosition(level,link.pos()))>256)return null;
        return PocketRemoteControl.target(p,link); // rechecks kind, identity, actor, border, permissions and loading
    }
    private void update(){
        setChanged();
        if(level!=null&&!level.isClientSide && getBlockState().getValue(ScheduleControllerBlock.ARMED)!=schedule.armed()){
            level.setBlock(worldPosition,getBlockState().setValue(ScheduleControllerBlock.ARMED,schedule.armed()),3);
        }
    }
    int value(int index){return switch(index){
        case 0->schedule.tick();case 1->schedule.armed()?1:0;case 2->capMode?1:0;case 3->cap;case 4->target==null?0:1;
        case 5->result; default->0;};}
    boolean configure(ServerPlayer p,int button){
        if(!near(p))return false;
        switch(button){
            case 0->{var link=PocketRemoteItem.link(p.getMainHandItem());
                if(link==null)link=PocketRemoteItem.link(p.getOffhandItem());
                if(resolve(p,link)==null)return false;
                target=link;schedule.disarm();}
            case 1->{if(target==null)return false;target=null;schedule.disarm();}
            case 2->{var e=resolve(p,target);if(e==null||capMode&&PocketRemoteControl.volume(e)<0)return false;schedule.arm();}
            case 3->schedule.disarm();
            case 4,5,6,7,8,9->{int step=switch(button){case 4->-1000;case 5->1000;case 6->-100;case 7->100;case 8->-1;default->1;};
                schedule.setTick(Math.floorMod(schedule.tick()+step,24000));
                // No time, target, identity or saved setting sent to nearby bystanders.
                level.blockEvent(worldPosition,getBlockState().getBlock(),KNOB_EVENT,step<0?0:1);}
            case 10->{capMode=!capMode;schedule.disarm();}
            case 11,12->{cap=Math.clamp(cap+(button==11?-10:10),0,100);schedule.disarm();}
            default->{return false;}
        }
        result=0;update();return true;
    }
    public void tick(long dayTime){
        if(!(level instanceof ServerLevel l)||!schedule.take(dayTime))return;
        setChanged();result=2; // attempt is recorded before every check, including failures
        if(target==null)return;
        var actor=l.getServer().getPlayerList().getPlayer(target.holder());
        if(actor==null)return;
        var e=resolve(actor,target);if(e==null)return;
        if(capMode){
            int volume=PocketRemoteControl.volume(e);if(volume<0)return;
            if(volume>cap){
                if(e instanceof SpeakerEntity speaker){speaker.volumePercent=cap;speaker.sync();}
                else if(e instanceof MusicEntity m&&!m.writer())m.action(5,cap);else return;
            }
        }else if(e instanceof SpeakerEntity speaker){if(speaker.enabled){speaker.enabled=false;speaker.sync();}}
        else if(e instanceof MusicEntity music&&!music.writer()){if(music.playing)music.action(9,0);}
        else if(e instanceof ComputerEntity computer){if(computer.powered)computer.command(0);}
        else return;
        result=1;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}
    @Override public void removeComponentsFromTag(CompoundTag t){
        super.removeComponentsFromTag(t);for(String key:java.util.List.of("Owner","Link","DayTick","Armed","LastAttempt","CapMode","Cap","Result"))t.remove(key);
    }
    @Override public Component getDisplayName(){return Component.translatable("block.custommusic.schedule_controller");}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player player){
        return player instanceof ServerPlayer p&&near(p)?new ScheduleControllerMenu(id,inv,worldPosition):null;
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);if(owner!=null)t.putUUID("Owner",owner);if(target!=null)t.put("Link",target.save());
        t.putInt("DayTick",schedule.tick());t.putBoolean("Armed",schedule.armed());t.putLong("LastAttempt",schedule.lastAttempt());
        t.putBoolean("CapMode",capMode);t.putInt("Cap",cap);t.putInt("Result",result);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;target=PocketRemoteLink.read(t.getCompound("Link"));
        capMode=t.getBoolean("CapMode");cap=Math.clamp(t.getInt("Cap"),0,100);result=Math.clamp(t.getInt("Result"),0,2);
        schedule=DailyEquipmentSchedule.restore(t.contains("DayTick",Tag.TAG_INT)?t.getInt("DayTick"):18000,
            t.getBoolean("Armed")&&owner!=null&&target!=null&&t.contains("LastAttempt",Tag.TAG_LONG),t.contains("LastAttempt",Tag.TAG_LONG)?t.getLong("LastAttempt"):-1L);
    }
}
