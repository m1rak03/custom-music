package ru.custommusic.client;

import ru.custommusic.VirtualSwitchNetwork.Operation;
import ru.custommusic.VirtualSwitchNetwork.Mode;
import ru.custommusic.VirtualSwitchNetwork.Stage;

/** Independent of layout and network transport: a stale or out-of-order response cannot arm confirm. */
final class VirtualSwitchFlow {
    static final long FRESH_MS=40_000;
    private Stage stage;private Mode mode=Mode.PRIMARY;
    private Operation pending;
    private long token,received;
    Stage stage(){return stage;}
    long token(){return token;}
    boolean waiting(){return pending!=null;}
    boolean expired(long now){return token!=0&&(now<received||now-received>=FRESH_MS);}
    boolean can(Operation op,long now){
        if(pending!=null)return false;
        if(op.query())return true;
        if(token==0||expired(now))return false;
        return switch(op){case RECEIVER->stage==Stage.RECEIVER;case PREVIEW,PREVIEW_PRIORITIES->stage==Stage.SOURCE;case ANNOUNCE->stage==Stage.PREVIEW&&mode==Mode.PRIMARY;case CONFIRM->stage==Stage.PREVIEW;default->false;};
    }
    boolean begin(Operation op,long now){if(!can(op,now))return false;if(op.query())mode=op.mode();pending=op;return true;}
    boolean accept(Stage reply,long token,long now){return accept(mode,reply,token,now);}
    boolean accept(Mode responseMode,Stage reply,long token,long now){
        if(pending==null)return false;
        var expected=switch(pending){case QUERY,QUERY_BACKUP,QUERY_CLEAR_BACKUP,QUERY_PRIORITIES->Stage.RECEIVER;case RECEIVER->mode==Mode.CLEAR_BACKUP?Stage.PREVIEW:Stage.SOURCE;case PREVIEW,PREVIEW_PRIORITIES->Stage.PREVIEW;case ANNOUNCE,CONFIRM->Stage.APPLIED;};
        boolean terminal=reply==Stage.APPLIED||reply==Stage.REJECTED;
        if(reply!=Stage.REJECTED&&(reply!=expected||responseMode!=mode)||terminal!=(token==0)){clear();return false;}
        stage=reply;pending=null;this.token=token;received=now;return true;
    }
    void clear(){stage=null;pending=null;token=0;received=0;}
}
