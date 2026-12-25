package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import ru.custommusic.EngineeringMenu;
import ru.custommusic.ProgressionNetwork;
import ru.custommusic.SharedPlayback;

/** One screen's bounded, self-only server research view; never a source of craft permission. */
final class ResearchClient {
    enum Status { LOADING, READY, TIMEOUT, ERROR, CONTEXT_LOST }
    private static final ResearchRequestState.Throttle THROTTLE=new ResearchRequestState.Throttle();
    private static final long RETRY_MS=8000;
    private final Screen owner;
    private final AbstractContainerMenu menu;
    private final int menuId;
    private final ResearchRequestState state;
    private ProgressionNetwork.Snapshot snapshot;
    private Status status=Status.LOADING;
    private boolean queued=true,closed;
    private long retryAt;

    ResearchClient(Screen owner,AbstractContainerMenu menu,int menuId){
        this.owner=owner;this.menu=menu;this.menuId=menuId;state=new ResearchRequestState(scope());
    }
    private ResearchRequestState.Scope scope(){
        var mc=Minecraft.getInstance();var p=mc.player;
        return new ResearchRequestState.Scope(mc.level,mc.getConnection(),p,mc.screen,p==null?null:p.containerMenu,menuId);
    }
    boolean current(){
        var mc=Minecraft.getInstance();
        if(closed)return false;
        boolean valid=mc.screen==owner&&mc.player!=null&&mc.level!=null&&mc.player.containerMenu==menu&&state.current(scope())
                &&(menuId==-1||menu instanceof EngineeringMenu engineering&&engineering.containerId==menuId&&engineering.stillValid(mc.player));
        if(!valid)loseContext(); // terminal even if a stale menu/connection briefly reappears before tick
        return valid;
    }
    ProgressionNetwork.Snapshot snapshot(){return current()&&state.fresh(SharedPlayback.now())?snapshot:null;}
    Status status(){
        if(!current())return Status.CONTEXT_LOST;
        return status==Status.READY&&snapshot()==null?Status.LOADING:status;
    }
    void refresh(){
        if(!current()){loseContext();return;}
        state.invalidate();snapshot=null;queued=true;status=Status.LOADING;tick();
    }
    void tick(){
        if(!current()){loseContext();return;}
        long now=SharedPlayback.now();
        if(state.timedOut(now))fail(Status.TIMEOUT,now);
        if(snapshot!=null&&!state.fresh(now)){snapshot=null;state.invalidate();queued=true;status=Status.LOADING;}
        if(!queued&&!state.waiting()&&snapshot==null&&(status==Status.ERROR||status==Status.TIMEOUT)&&now>=retryAt){queued=true;status=Status.LOADING;}
        if(queued&&THROTTLE.acquire(now)){
            queued=false;var ticket=state.begin(now);
            try{ProgressionNetwork.send(new ProgressionNetwork.Request(menuId,ticket.nonce()));}
            catch(RuntimeException unavailable){fail(Status.ERROR,now);}
        }
    }
    void accept(ProgressionNetwork.Snapshot value){
        if(value==null||!current())return;
        long now=SharedPlayback.now();
        if(!state.accept(scope(),value.menuId(),value.nonce(),now)){
            if(state.timedOut(now))fail(Status.TIMEOUT,now);
            return;
        }
        snapshot=value;queued=false;status=Status.READY;
    }
    private void fail(Status reason,long now){state.invalidate();snapshot=null;queued=false;status=reason;retryAt=now+RETRY_MS;}
    private void loseContext(){state.invalidate();snapshot=null;queued=false;status=Status.CONTEXT_LOST;closed=true;}
    void close(){loseContext();}
    static void receive(ProgressionNetwork.Snapshot snapshot){
        var mc=Minecraft.getInstance();
        if(mc.screen instanceof ResearchTreeScreen tree)tree.researchReply(snapshot);
        else if(mc.screen instanceof EngineeringScreen engineering)engineering.researchReply(snapshot);
    }
}
