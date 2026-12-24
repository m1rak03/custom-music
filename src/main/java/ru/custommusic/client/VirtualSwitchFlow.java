package ru.custommusic.client;

import ru.custommusic.VirtualSwitchNetwork.Operation;
import ru.custommusic.VirtualSwitchNetwork.Stage;

/** Independent of layout and network transport: a stale or out-of-order response cannot arm confirm. */
final class VirtualSwitchFlow {
    static final long FRESH_MS=40_000;
    private Stage stage;
    private Operation pending;
    private long token,received;
    Stage stage(){return stage;}
    long token(){return token;}
    boolean waiting(){return pending!=null;}
    boolean expired(long now){return token!=0&&(now<received||now-received>=FRESH_MS);}
    boolean can(Operation op,long now){
        if(pending!=null)return false;
        if(op==Operation.QUERY)return true;
        if(token==0||expired(now))return false;
        return switch(op){case RECEIVER->stage==Stage.RECEIVER;case PREVIEW->stage==Stage.SOURCE;case CONFIRM->stage==Stage.PREVIEW;default->false;};
    }
    boolean begin(Operation op,long now){if(!can(op,now))return false;pending=op;return true;}
    boolean accept(Stage reply,long token,long now){
        if(pending==null)return false;
        var expected=switch(pending){case QUERY->Stage.RECEIVER;case RECEIVER->Stage.SOURCE;case PREVIEW->Stage.PREVIEW;case CONFIRM->Stage.APPLIED;};
        boolean terminal=reply==Stage.APPLIED||reply==Stage.REJECTED;
        if(reply!=expected&&reply!=Stage.REJECTED||terminal!=(token==0)){clear();return false;}
        stage=reply;pending=null;this.token=token;received=now;return true;
    }
    void clear(){stage=null;pending=null;token=0;received=0;}
}
