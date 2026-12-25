package ru.custommusic.client;

import java.util.UUID;

/** Single-use local dialog tickets. A stale native callback may never select a file in another session. */
final class PortableFileChoice {
    private long generation;
    private UUID device;
    long begin(UUID id){if(id==null)throw new IllegalArgumentException();device=id;return ++generation;}
    void cancel(){generation++;device=null;}
    boolean take(long ticket,UUID carried){
        if(ticket!=generation||device==null)return false;
        boolean ok=device.equals(carried);cancel();return ok;
    }
}

/** Immutable local binding, including the original hand slot. Unidentified items never bind on a later tick. */
record PortableDeviceBinding(int slot,UUID id){
    boolean matches(int currentSlot,UUID currentId){
        return id!=null&&slot==currentSlot&&id.equals(currentId);
    }
}
