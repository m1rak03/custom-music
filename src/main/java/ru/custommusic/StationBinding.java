package ru.custommusic;

import java.util.Objects;
import java.util.UUID;

/** Opaque saved peer identity from retired modular workstations. */
public record StationBinding(UUID id,long position){
    public StationBinding{Objects.requireNonNull(id);}
}
