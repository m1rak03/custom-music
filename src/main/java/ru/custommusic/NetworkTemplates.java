package ru.custommusic;

import java.util.*;
import ru.custommusic.NamedOutputGroups.Kind;
import ru.custommusic.NamedOutputGroups.Member;

/** Bounded, same-placement output settings only. No enabled/source/routing/media or account data. */
public final class NetworkTemplates {
    public static final int SCHEMA=1,MAX_TEMPLATES=12,MAX_MEMBERS=16,MAX_NAME=NamedOutputGroups.MAX_NAME;
    private NetworkTemplates(){}
    public record Anchor(String dimension,long pos,UUID id){
        public Anchor{
            Objects.requireNonNull(id);Objects.requireNonNull(dimension);
            if(dimension.length()>128||!dimension.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"))throw new IllegalArgumentException("Invalid anchor");
        }
    }
    /** Speaker: volume, bass, mid, treble, cutoff, stereo role. Display/projector: brightness, aspect. */
    public record Values(Kind kind,List<Integer> values){
        public Values{
            Objects.requireNonNull(kind);values=List.copyOf(values);
            boolean valid=kind==Kind.SPEAKER?values.size()==6&&range(values,0,0,100)&&range(values,1,-12,12)
                &&range(values,2,-12,12)&&range(values,3,-12,12)&&range(values,4,60,200)&&range(values,5,0,2)
                :values.size()==2&&range(values,0,0,100)&&range(values,1,0,4);
            if(!valid)throw new IllegalArgumentException("Unsafe output settings");
        }
        private static boolean range(List<Integer> v,int i,int min,int max){return v.get(i)>=min&&v.get(i)<=max;}
    }
    public record Entry(Member identity,Values values){
        public Entry{Objects.requireNonNull(identity);Objects.requireNonNull(values);if(identity.kind()!=values.kind())throw new IllegalArgumentException("Settings kind mismatch");}
    }
    public record Template(UUID id,Anchor anchor,String name,List<Entry> entries){
        public Template{
            Objects.requireNonNull(id);Objects.requireNonNull(anchor);name=NamedOutputGroups.name(name);entries=List.copyOf(entries);
            if(entries.isEmpty()||entries.size()>MAX_MEMBERS)throw new IllegalArgumentException("Invalid member count");
            var positions=new HashSet<Long>();var ids=new HashSet<UUID>();
            for(var e:entries)if(!e.identity().dimension().equals(anchor.dimension())||!positions.add(e.identity().pos())||!ids.add(e.identity().id()))
                throw new IllegalArgumentException("Duplicate or foreign member");
        }
    }
    public record Ledger(long revision,List<Template> templates,Template previous){
        public Ledger{
            templates=List.copyOf(templates);
            if(revision<0||templates.size()>MAX_TEMPLATES)throw new IllegalArgumentException("Invalid template ledger");
            var ids=new HashSet<UUID>();
            for(var t:templates){
                if(!ids.add(t.id())||templates.stream().anyMatch(o->o!=t&&o.anchor().equals(t.anchor())&&o.name().equalsIgnoreCase(t.name())))
                    throw new IllegalArgumentException("Duplicate template");
            }
        }
        public static Ledger empty(){return new Ledger(0,List.of(),null);}
        public List<Template> templates(Anchor anchor){return templates.stream().filter(t->t.anchor().equals(anchor)).toList();}
        public Template template(Anchor anchor,UUID id){return templates(anchor).stream().filter(t->t.id().equals(id)).findFirst().orElse(null);}
        /** For deletion of an owner's obsolete template only; never used to restore across anchors. */
        public Template ownedTemplate(UUID id){return templates.stream().filter(t->t.id().equals(id)).findFirst().orElse(null);}
        public Template previous(Anchor anchor){return previous!=null&&previous.anchor().equals(anchor)?previous:null;}
        public Ledger create(Template t){
            var next=new ArrayList<>(templates);next.add(t);return new Ledger(Math.incrementExact(revision),next,previous);
        }
        public Ledger delete(UUID id){
            var next=templates.stream().filter(t->!t.id().equals(id)).toList();
            if(next.size()==templates.size())throw new IllegalArgumentException("Missing template");
            return new Ledger(Math.incrementExact(revision),next,previous);
        }
        public Ledger withPrevious(Template snapshot){return new Ledger(Math.incrementExact(revision),templates,snapshot);}
    }
}
