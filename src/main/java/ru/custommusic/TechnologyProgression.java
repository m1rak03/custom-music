package ru.custommusic;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * An immutable, bounded research graph for existing engineering result IDs.
 * This model knows no player, world, network, inventory or recipe transaction;
 * the server supplies only observations it has independently verified.
 */
public final class TechnologyProgression {
    public static final int SCHEMA = 1, MAX_MANIFEST_BYTES = 64 * 1024;
    public static final int MAX_MILESTONES = 64, MAX_GATES = 128, MAX_ID_LENGTH = 96;
    public static final int MAX_PREREQUISITES = 8, MAX_GROUPS = 6, MAX_ALTERNATIVES = 12;
    public static final int MAX_ACTIVE_FACTS = 256, MAX_OBSERVATIONS = 128;
    public static final int MAX_FACTS = 512, MAX_COMPLETED = 128, MAX_UNLOCKED = 128;
    public static final String MANIFEST = "/data/custommusic/progression/stages.json";
    public static final String TABLE = "custommusic:engineering_table";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public enum FactKind { TABLE_USED, ITEM_DISCOVERED, ITEM_CRAFTED, STATION_ASSEMBLED }
    public enum Actor { SURVIVAL, CREATIVE, SPECTATOR, AUTOMATION }
    public enum Mode { LEGACY, GATED }
    public enum GateStatus { AVAILABLE, LOCKED, PROGRESS_UNAVAILABLE }

    public record Fact(FactKind kind, String subjectId) {
        public Fact {
            if (kind == null) throw invalid("fact kind");
            validateId(subjectId);
            if (kind == FactKind.TABLE_USED && !TABLE.equals(subjectId)) throw invalid("table fact");
            if (kind == FactKind.STATION_ASSEMBLED && !"custommusic:computer_tower".equals(subjectId)) throw invalid("station fact");
        }
    }

    private static final Comparator<Fact> FACT_ORDER = Comparator.comparing(Fact::kind).thenComparing(Fact::subjectId);
    private static final Comparator<Requirement> GROUP_ORDER = Comparator.comparing(r ->
            r.anyOf().stream().map(f -> f.kind().name() + ":" + f.subjectId()).reduce("", (a,b) -> a + "|" + b));

    /** At least one fact in this group; all groups in a milestone are required. */
    public record Requirement(List<Fact> anyOf) {
        public Requirement {
            anyOf = uniqueSorted(anyOf, MAX_ALTERNATIVES, false, FACT_ORDER, "evidence alternatives");
        }
    }

    public record Milestone(String id, int tier, List<String> prerequisites, List<Requirement> allOf) {
        public Milestone {
            validateId(id);
            validateTier(tier);
            prerequisites = ids(prerequisites, MAX_PREREQUISITES, true, "prerequisites");
            if (prerequisites.contains(id)) throw invalid("self prerequisite");
            allOf = uniqueSorted(allOf, MAX_GROUPS, false, GROUP_ORDER, "evidence groups");
        }
    }

    /** Gates are keyed by the authoritative current recipe result, not a menu index. */
    public record RecipeGate(String resultId, int tier, List<String> requires) {
        public RecipeGate {
            validateId(resultId);
            validateTier(tier);
            requires = ids(requires, MAX_PREREQUISITES, false, "gate requirements");
        }
    }

    /**
     * Persistent positive observations and stable earned IDs. Unknown historical
     * IDs survive a graph revision within explicit caps. An unsupported schema
     * or overflowing ledger is rejected, never silently reset or truncated.
     */
    public record Ledger(int schema, Set<Fact> facts, Set<String> completed, Set<String> unlocked) {
        public Ledger {
            if (schema != SCHEMA) throw invalid("ledger schema");
            if (facts == null || facts.size() > MAX_FACTS) throw invalid("ledger facts");
            var checked = new TreeSet<>(FACT_ORDER);
            for (Fact fact : facts) {
                if (fact == null) throw invalid("ledger fact");
                checked.add(fact);
                if (fact.kind() == FactKind.ITEM_CRAFTED)
                    checked.add(new Fact(FactKind.ITEM_DISCOVERED, fact.subjectId()));
                if (checked.size() > MAX_FACTS) throw invalid("ledger fact cap");
            }
            facts = immutableSet(checked);
            completed = idSet(completed, MAX_COMPLETED, "completed stages");
            unlocked = idSet(unlocked, MAX_UNLOCKED, "unlocked results");
        }

        public static Ledger empty() {
            return new Ledger(SCHEMA, Set.of(), Set.of(), Set.of());
        }
    }

    public record StageView(String id, boolean completed, boolean evidenceReady,
                            List<String> missingPrerequisites, List<Requirement> missingEvidence) {
        public StageView {
            missingPrerequisites = List.copyOf(missingPrerequisites);
            missingEvidence = List.copyOf(missingEvidence);
        }
    }

    public record Evaluation(Ledger next, List<String> newlyCompleted, List<StageView> stages) {
        public Evaluation {
            newlyCompleted = List.copyOf(newlyCompleted);
            stages = List.copyOf(stages);
        }
    }

    public record GateDecision(GateStatus status, List<String> missingMilestones) {
        public GateDecision {
            missingMilestones = List.copyOf(missingMilestones);
        }
    }

    private static final GateDecision AVAILABLE = new GateDecision(GateStatus.AVAILABLE, List.of());
    private static final GateDecision UNAVAILABLE = new GateDecision(GateStatus.PROGRESS_UNAVAILABLE, List.of());
    private static final GateDecision INELIGIBLE = new GateDecision(GateStatus.LOCKED, List.of());

    private final List<Milestone> milestones;
    private final List<RecipeGate> recipeGates;
    private final Map<String, RecipeGate> gates;
    private final Set<Fact> tracked;

    public TechnologyProgression(List<Milestone> milestones, List<RecipeGate> recipeGates) {
        var definitions = uniqueSorted(milestones, MAX_MILESTONES, false,
                Comparator.comparingInt(Milestone::tier).thenComparing(Milestone::id), "milestones");
        var gateList = uniqueSorted(recipeGates, MAX_GATES, true,
                Comparator.comparingInt(RecipeGate::tier).thenComparing(RecipeGate::resultId), "recipe gates");
        Map<String, Milestone> byId = new HashMap<>();
        for (Milestone m : definitions) if (byId.putIfAbsent(m.id(), m) != null) throw invalid("duplicate milestone ID");
        for (Milestone m : definitions) checkPrerequisites(byId, m.prerequisites(), m.tier());
        var gateMap = new HashMap<String, RecipeGate>();
        for (RecipeGate g : gateList) {
            if (gateMap.putIfAbsent(g.resultId(), g) != null) throw invalid("duplicate result gate");
            checkPrerequisites(byId, g.requires(), g.tier());
        }
        // At this small cap, repeatedly select the first topologically ready
        // definition. Stable tier/id sorting makes every valid order canonical.
        var ordered = new ArrayList<Milestone>(definitions.size());
        var ready = new HashSet<String>();
        while (ordered.size() < definitions.size()) {
            Milestone next = null;
            for (Milestone m : definitions) {
                if (!ready.contains(m.id()) && ready.containsAll(m.prerequisites())) {
                    next = m;
                    break;
                }
            }
            if (next == null) throw invalid("cyclic prerequisites");
            ordered.add(next);
            ready.add(next.id());
        }
        var active = new TreeSet<>(FACT_ORDER);
        for (Milestone m : ordered) for (Requirement group : m.allOf())
            for (Fact fact : group.anyOf()) addTracked(active, fact);
        // Keep real craft/discovery badges for gated results even if they are
        // not an individual milestone's evidence (e.g. cinema light).
        for (RecipeGate g : gateList) addTracked(active, new Fact(FactKind.ITEM_DISCOVERED, g.resultId()));
        this.milestones = List.copyOf(ordered);
        this.recipeGates = gateList;
        this.gates = Map.copyOf(gateMap);
        this.tracked = immutableSet(active);
    }

    public List<Milestone> milestones() { return milestones; }
    public List<RecipeGate> recipeGates() { return recipeGates; }
    public boolean tracks(Fact fact) { return tracked.contains(fact); }

    /** Record only known evidence from a trusted real noncreative/nonspectator player. */
    public Ledger observe(Ledger current, Actor actor, Fact fact) {
        if (fact == null) throw invalid("observation");
        return observeAll(current, actor, List.of(fact));
    }

    /** Bound every observation batch; no scans, writes or client authority here. */
    public Ledger observeAll(Ledger current, Actor actor, Collection<Fact> observed) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(actor, "actor");
        if (actor != Actor.SURVIVAL) return current;
        if (observed == null || observed.size() > MAX_OBSERVATIONS) throw invalid("observation batch");
        var facts = new HashSet<>(current.facts());
        int count = 0;
        for (Fact fact : observed) {
            if (++count > MAX_OBSERVATIONS) throw invalid("observation batch");
            if (fact == null) throw invalid("observation");
            if (tracked.contains(fact)) {
                facts.add(fact);
                if (fact.kind() == FactKind.ITEM_CRAFTED)
                    facts.add(new Fact(FactKind.ITEM_DISCOVERED, fact.subjectId()));
                if (facts.size() > MAX_FACTS) throw invalid("ledger fact cap");
            }
        }
        if (facts.equals(current.facts())) return current;
        return evaluate(new Ledger(SCHEMA, facts, current.completed(), current.unlocked())).next();
    }

    /** Re-evaluate the current graph without dropping any previously earned IDs. */
    public Evaluation evaluate(Ledger current) {
        Objects.requireNonNull(current, "current");
        var completed = new LinkedHashSet<>(current.completed());
        var unlocked = new LinkedHashSet<>(current.unlocked());
        var newly = new ArrayList<String>();
        var views = new ArrayList<StageView>();
        for (Milestone m : milestones) {
            var missingPre = m.prerequisites().stream().filter(p -> !completed.contains(p)).toList();
            var missingEvidence = m.allOf().stream().filter(r -> r.anyOf().stream()
                    .noneMatch(current.facts()::contains)).toList();
            boolean evidenceReady = missingEvidence.isEmpty();
            if (missingPre.isEmpty() && evidenceReady && completed.add(m.id())) {
                if (completed.size() > MAX_COMPLETED) throw invalid("completed stage cap");
                newly.add(m.id());
            }
            boolean earned = completed.contains(m.id());
            views.add(new StageView(m.id(), earned, evidenceReady,
                    earned ? List.of() : missingPre, earned ? List.of() : missingEvidence));
        }
        for (RecipeGate g : recipeGates) {
            if (completed.containsAll(g.requires())) {
                unlocked.add(g.resultId());
                if (unlocked.size() > MAX_UNLOCKED) throw invalid("unlocked result cap");
            }
        }
        return new Evaluation(new Ledger(SCHEMA, current.facts(), completed, unlocked), newly, views);
    }

    /**
     * A pure authorization decision using the latest evaluated ledger. Legacy
     * worlds, creative players and unknown datapack results preserve old craft
     * behavior; these bypasses never create earned state. In gated worlds a
     * known result cannot use a fake or spectator player to evade research.
     * The server controls the unavailable-state compatibility policy.
     */
    public GateDecision gate(String resultId, Mode mode, Actor actor, Ledger ledger) {
        validateId(resultId);
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(actor, "actor");
        RecipeGate g = gates.get(resultId);
        if (mode == Mode.LEGACY || actor == Actor.CREATIVE || g == null) return AVAILABLE;
        if (actor != Actor.SURVIVAL) return INELIGIBLE;
        if (ledger == null) return UNAVAILABLE;
        if (ledger.unlocked().contains(resultId)) return AVAILABLE;
        var missing = g.requires().stream().filter(p -> !ledger.completed().contains(p)).toList();
        return missing.isEmpty() ? AVAILABLE : new GateDecision(GateStatus.LOCKED, missing);
    }

    private static void addTracked(Set<Fact> active, Fact fact) {
        active.add(fact);
        if (fact.kind() == FactKind.ITEM_DISCOVERED || fact.kind() == FactKind.ITEM_CRAFTED) {
            active.add(new Fact(FactKind.ITEM_DISCOVERED, fact.subjectId()));
            active.add(new Fact(FactKind.ITEM_CRAFTED, fact.subjectId()));
        }
        if (active.size() > MAX_ACTIVE_FACTS) throw invalid("active fact cap");
    }

    private static void checkPrerequisites(Map<String, Milestone> byId, List<String> pre, int tier) {
        for (String id : pre) {
            Milestone required = byId.get(id);
            if (required == null || required.tier() > tier) throw invalid("unknown or later prerequisite");
        }
    }

    private static void validateId(String id) {
        if (id == null || id.length() > MAX_ID_LENGTH || !ID.matcher(id).matches()) throw invalid("resource ID");
        String path = id.substring(id.indexOf(':') + 1);
        for (String part : path.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw invalid("resource ID path");
    }

    private static void validateTier(int tier) {
        if (tier < 0 || tier > 4) throw invalid("tier");
    }

    private static IllegalArgumentException invalid(String reason) {
        return new IllegalArgumentException("Invalid technology progression " + reason);
    }

    private static <T> List<T> uniqueSorted(List<T> input, int max, boolean allowEmpty,
                                             Comparator<T> order, String label) {
        if (input == null || input.size() > max || !allowEmpty && input.isEmpty()) throw invalid(label);
        var unique = new TreeSet<T>(order);
        for (T entry : input) if (entry == null || unique.size() >= max || !unique.add(entry)) throw invalid(label);
        return List.copyOf(unique);
    }

    private static List<String> ids(List<String> input, int max, boolean allowEmpty, String label) {
        var result = uniqueSorted(input, max, allowEmpty, Comparator.naturalOrder(), label);
        result.forEach(TechnologyProgression::validateId);
        return result;
    }

    private static Set<String> idSet(Set<String> input, int max, String label) {
        if (input == null || input.size() > max) throw invalid(label);
        var result = new TreeSet<String>();
        for (String id : input) {
            validateId(id);
            if (result.size() >= max || !result.add(id)) throw invalid(label);
        }
        return immutableSet(result);
    }

    private static <T> Set<T> immutableSet(Collection<T> sorted) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(sorted));
    }

    /** Load bundled source, or fail clearly without a permissive partial graph. */
    public static TechnologyProgression bundled() throws IOException {
        try (InputStream stream = TechnologyProgression.class.getResourceAsStream(MANIFEST)) {
            if (stream == null) throw new IOException("Missing technology progression manifest");
            return load(stream);
        }
    }

    /**
     * Bounded, strict JSON parser using the project's existing Gson dependency.
     * Reject duplicate/unknown fields, malformed UTF-8, wrong token types,
     * oversized arrays and unknown schema. The caller owns stream lifetime.
     */
    public static TechnologyProgression load(InputStream input) throws IOException {
        Objects.requireNonNull(input, "input");
        byte[] bytes = input.readNBytes(MAX_MANIFEST_BYTES + 1);
        if (bytes.length > MAX_MANIFEST_BYTES) throw new IOException("Technology manifest exceeds byte cap");
        String json = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        try (var reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            reader.beginObject();
            var fields = new HashSet<String>();
            int schema = -1;
            List<Milestone> stages = null;
            List<RecipeGate> gates = null;
            while (reader.hasNext()) switch (field(reader, fields)) {
                case "schema" -> schema = integer(reader);
                case "milestones" -> stages = array(reader, MAX_MILESTONES, TechnologyProgression::readMilestone);
                case "recipeGates" -> gates = array(reader, MAX_GATES, TechnologyProgression::readGate);
                default -> throw invalid("manifest field");
            }
            reader.endObject();
            if (schema != SCHEMA || reader.peek() != JsonToken.END_DOCUMENT || stages == null || gates == null)
                throw invalid("manifest schema");
            return new TechnologyProgression(stages, gates);
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw new IOException("Invalid technology progression manifest", error);
        }
    }

    private interface Element<T> {
        T read(JsonReader reader) throws IOException;
    }

    private static <T> List<T> array(JsonReader reader, int max, Element<T> element) throws IOException {
        var list = new ArrayList<T>();
        reader.beginArray();
        while (reader.hasNext()) {
            if (list.size() >= max) throw invalid("array cap");
            list.add(element.read(reader));
        }
        reader.endArray();
        return list;
    }

    private static String field(JsonReader reader, Set<String> fields) throws IOException {
        String name = reader.nextName();
        if (!fields.add(name)) throw invalid("duplicate JSON field");
        return name;
    }

    private static String string(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.STRING) throw invalid("string token");
        return reader.nextString();
    }

    private static int integer(JsonReader reader) throws IOException {
        if (reader.peek() != JsonToken.NUMBER) throw invalid("integer token");
        String text = reader.nextString();
        if (!text.matches("[0-9]{1,3}")) throw invalid("integer syntax");
        return Integer.parseInt(text);
    }

    private static Milestone readMilestone(JsonReader reader) throws IOException {
        var fields = new HashSet<String>();
        String id = null;
        int tier = -1;
        List<String> pre = null;
        List<Requirement> evidence = null;
        reader.beginObject();
        while (reader.hasNext()) switch (field(reader, fields)) {
            case "id" -> id = string(reader);
            case "tier" -> tier = integer(reader);
            case "prerequisites" -> pre = array(reader, MAX_PREREQUISITES, TechnologyProgression::string);
            case "allOf" -> evidence = array(reader, MAX_GROUPS, TechnologyProgression::readRequirement);
            default -> throw invalid("milestone field");
        }
        reader.endObject();
        return new Milestone(id, tier, pre, evidence);
    }

    private static RecipeGate readGate(JsonReader reader) throws IOException {
        var fields = new HashSet<String>();
        String id = null;
        int tier = -1;
        List<String> requires = null;
        reader.beginObject();
        while (reader.hasNext()) switch (field(reader, fields)) {
            case "resultId" -> id = string(reader);
            case "tier" -> tier = integer(reader);
            case "requires" -> requires = array(reader, MAX_PREREQUISITES, TechnologyProgression::string);
            default -> throw invalid("gate field");
        }
        reader.endObject();
        return new RecipeGate(id, tier, requires);
    }

    private static Requirement readRequirement(JsonReader reader) throws IOException {
        var fields = new HashSet<String>();
        List<Fact> any = null;
        reader.beginObject();
        while (reader.hasNext()) switch (field(reader, fields)) {
            case "anyOf" -> any = array(reader, MAX_ALTERNATIVES, TechnologyProgression::readFact);
            default -> throw invalid("requirement field");
        }
        reader.endObject();
        return new Requirement(any);
    }

    private static Fact readFact(JsonReader reader) throws IOException {
        var fields = new HashSet<String>();
        FactKind kind = null;
        String subject = null;
        reader.beginObject();
        while (reader.hasNext()) switch (field(reader, fields)) {
            case "kind" -> kind = FactKind.valueOf(string(reader));
            case "subjectId" -> subject = string(reader);
            default -> throw invalid("fact field");
        }
        reader.endObject();
        return new Fact(kind, subject);
    }
}
