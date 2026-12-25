package ru.custommusic;

import java.util.Objects;
import java.util.UUID;

/** Persistent item state independent of any world-device endpoint or computer position. */
public record PortableLaptopState(UUID id,UUID owner,boolean powered,int theme) {
    public PortableLaptopState{
        Objects.requireNonNull(id);Objects.requireNonNull(owner);
        if(theme<0||theme>2)throw new IllegalArgumentException("theme");
    }
    public static PortableLaptopState create(UUID owner){return new PortableLaptopState(UUID.randomUUID(),owner,false,0);}
    public boolean mayUse(UUID player){return owner.equals(player);}
    public PortableLaptopState togglePower(){return new PortableLaptopState(id,owner,!powered,theme);}
    public PortableLaptopState cycleTheme(){return new PortableLaptopState(id,owner,powered,(theme+1)%3);}
}
