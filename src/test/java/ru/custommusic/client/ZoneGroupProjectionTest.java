package ru.custommusic.client;

import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class ZoneGroupProjectionTest {
    @Test void hiddenUnresolvedAndUngroupedOutputsNeverEnterZone(){
        Object a=new Object(),b=new Object(),ungrouped=new Object(),shared=new Object();
        var visible=Map.of(1,a,2,b,3,ungrouped,4,shared);
        var groups=List.of(List.of(1,99,4),List.of(2,100,4),List.of(101));
        var first=ZoneGroupProjection.resolve(visible,groups,0);
        assertEquals(Set.of(a,b,shared),first.available());assertEquals(Set.of(a,shared),first.focused());
        assertFalse(first.available().contains(ungrouped));
        var second=ZoneGroupProjection.resolve(visible,groups,1);
        assertEquals(Set.of(b,shared),second.focused());assertEquals(first.available(),second.available());
        assertNull(ZoneGroupProjection.resolve(visible,groups,2));
        assertNull(ZoneGroupProjection.resolve(visible,groups,-1));
        assertNull(ZoneGroupProjection.resolve(visible,List.of(java.util.stream.IntStream.range(0,17).boxed().toList()),0));
    }
}
