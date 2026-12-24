package ru.custommusic;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NamedOutputGroupsTest {
    private static NamedOutputGroups.Member member(int n){
        return new NamedOutputGroups.Member("minecraft:overworld", n, new UUID(0,n),NamedOutputGroups.Kind.SPEAKER);
    }
    @Test void malformedAndDuplicateNamesAreRejected(){
        assertThrows(IllegalArgumentException.class,()->NamedOutputGroups.name(" "));
        assertThrows(IllegalArgumentException.class,()->NamedOutputGroups.name("name\nother"));
        assertThrows(IllegalArgumentException.class,()->NamedOutputGroups.name("a§c"));
        assertThrows(IllegalArgumentException.class,()->NamedOutputGroups.name("a".repeat(33)));
        assertEquals("Кино",NamedOutputGroups.name(" Кино "));
        var a=new NamedOutputGroups.Group(UUID.randomUUID(),"Cinema",List.of(member(1)));
        var b=new NamedOutputGroups.Group(UUID.randomUUID(),"cinema",List.of(member(2)));
        assertThrows(IllegalArgumentException.class,()->new NamedOutputGroups.Ledger(0,List.of(a,b)));
    }
    @Test void boundedImmutableDataAndDistinctPlacement(){
        var m=member(1);
        var replaced=new NamedOutputGroups.Member(m.dimension(),m.pos(),UUID.randomUUID(),m.kind());
        assertNotEquals(m,replaced);
        assertThrows(IllegalArgumentException.class,()->new NamedOutputGroups.Group(UUID.randomUUID(),"Group",List.of(m,m)));
        assertThrows(IllegalArgumentException.class,()->new NamedOutputGroups.Group(UUID.randomUUID(),"Group",java.util.stream.IntStream.rangeClosed(1,17).mapToObj(NamedOutputGroupsTest::member).toList()));
        var list=new ArrayList<>(List.of(m));
        var g=new NamedOutputGroups.Group(UUID.randomUUID(),"Group",list);list.clear();
        assertEquals(1,g.members().size());
        assertThrows(UnsupportedOperationException.class,()->g.members().clear());
        assertThrows(IllegalArgumentException.class,()->new NamedOutputGroups.Ledger(-1,List.of()));
        assertThrows(IllegalArgumentException.class,()->new NamedOutputGroups.Member("unknown",0,UUID.randomUUID(),m.kind()));
    }
}
