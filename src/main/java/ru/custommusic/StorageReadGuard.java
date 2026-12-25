package ru.custommusic;

import java.util.function.BooleanSupplier;

/** Captured on the server thread, checked again there before delivering IO. */
final class StorageReadGuard {
    private final Object lifecycle,player,connection,level,endpoint;
    StorageReadGuard(Object lifecycle,Object player,Object connection,Object level,Object endpoint){
        this.lifecycle=lifecycle;this.player=player;this.connection=connection;this.level=level;this.endpoint=endpoint;
    }
    boolean sameSession(Object currentLifecycle,Object currentPlayer,Object currentConnection,Object currentLevel){
        return lifecycle==currentLifecycle&&player==currentPlayer&&connection==currentConnection&&level==currentLevel;
    }
    boolean routeAllowed(Object currentEndpoint,BooleanSupplier currentAcl){
        return endpoint!=null&&endpoint==currentEndpoint&&currentAcl.getAsBoolean();
    }
}
