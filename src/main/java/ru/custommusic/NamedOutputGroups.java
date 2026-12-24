package ru.custommusic;

import java.util.*;

/** Immutable, bounded personal output group data, independent of live topology. */
public final class NamedOutputGroups {
    public static final int SCHEMA=1, MAX_GROUPS=16, MAX_MEMBERS=16, MAX_NAME=32;
    public enum Kind { SPEAKER, DISPLAY, PROJECTOR }
    private NamedOutputGroups(){}
    public static String name(String raw){
        Objects.requireNonNull(raw);
        if(raw.length()>MAX_NAME||raw.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT||
                Character.getType(c)==Character.SURROGATE||Character.getType(c)==Character.LINE_SEPARATOR||
                Character.getType(c)==Character.PARAGRAPH_SEPARATOR||c==0x00a7))
            throw new IllegalArgumentException("Invalid group name");
        String trimmed=raw.strip();
        if(trimmed.isEmpty()||trimmed.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c)))throw new IllegalArgumentException("Empty group name");
        return trimmed;
    }
    public record Member(String dimension,long pos,UUID id,Kind kind){
        public Member{
            Objects.requireNonNull(dimension);Objects.requireNonNull(id);Objects.requireNonNull(kind);
            if(dimension.length()>128||!dimension.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"))
                throw new IllegalArgumentException("Invalid output dimension");
        }
    }
    public record Group(UUID id,String name,List<Member> members){
        public Group{
            Objects.requireNonNull(id);name=NamedOutputGroups.name(name);
            members=List.copyOf(members);
            if(members.size()>MAX_MEMBERS||new HashSet<>(members).size()!=members.size())throw new IllegalArgumentException("Invalid group membership");
        }
    }
    public record Ledger(long revision,List<Group> groups){
        public Ledger{
            groups=List.copyOf(groups);
            if(revision<0||groups.size()>MAX_GROUPS)throw new IllegalArgumentException("Invalid group ledger");
            Set<UUID> ids=new HashSet<>();Set<String> names=new HashSet<>();
            for(var group:groups)if(!ids.add(group.id)||!names.add(group.name.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Duplicate group");
        }
        public static Ledger empty(){return new Ledger(0,List.of());}
        public Group group(UUID id){return groups.stream().filter(g->g.id.equals(id)).findFirst().orElse(null);}
        public Ledger replace(Group old,Group replacement){
            var next=new ArrayList<>(groups);
            if(old!=null){int i=next.indexOf(old);if(i<0)throw new IllegalArgumentException("Missing group");if(replacement==null)next.remove(i);else next.set(i,replacement);}
            else next.add(Objects.requireNonNull(replacement));
            if(next.equals(groups))return this;
            if(revision==Long.MAX_VALUE)throw new IllegalArgumentException("Exhausted group revision");
            return new Ledger(revision+1,next);
        }
    }
}
