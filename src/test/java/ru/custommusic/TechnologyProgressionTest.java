package ru.custommusic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.TechnologyProgression.*;

class TechnologyProgressionTest {
    private static String id(String path) { return "custommusic:" + path; }
    private static Fact discovered(String path) { return new Fact(FactKind.ITEM_DISCOVERED, id(path)); }
    private static Fact crafted(String path) { return new Fact(FactKind.ITEM_CRAFTED, id(path)); }
    private static Fact table() { return new Fact(FactKind.TABLE_USED, TABLE); }
    private static Requirement any(Fact... facts) { return new Requirement(List.of(facts)); }

    private static Milestone m(String id, int tier, List<String> pre, Requirement... all) {
        return new Milestone(id(id), tier, pre.stream().map(TechnologyProgressionTest::id).toList(), List.of(all));
    }

    private static RecipeGate g(String output, int tier, String... requires) {
        return new RecipeGate(id(output), tier, List.of(requires).stream().map(TechnologyProgressionTest::id).toList());
    }

    private static GateDecision gate(TechnologyProgression graph, String output, Ledger ledger) {
        return graph.gate(id(output), Mode.GATED, Actor.SURVIVAL, ledger);
    }

    private static StageView view(TechnologyProgression graph, Ledger ledger, String stage) {
        return graph.evaluate(ledger).stages().stream().filter(v -> v.id().equals(id(stage))).findFirst().orElseThrow();
    }

    @Test void bundledManifestHasExactThirtyMilestonesEightySixKnownResultsAndFiveLevels() throws IOException {
        var graph = bundled();
        assertEquals(30, graph.milestones().size());
        assertEquals(86, graph.recipeGates().size());
        assertEquals(Set.of(0,1,2,3,4), graph.milestones().stream().map(Milestone::tier).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of(0,1,2,3,4), graph.recipeGates().stream().map(RecipeGate::tier).collect(java.util.stream.Collectors.toSet()));
        assertTrue(graph.tracks(table()));
        assertTrue(graph.tracks(crafted("coil")));
        assertEquals(GateStatus.LOCKED,graph.gate(id("pocket_remote"),Mode.GATED,Actor.SURVIVAL,Ledger.empty()).status());
        assertEquals(Set.of(id("radio_parts"),id("electronics")),Set.copyOf(graph.recipeGates().stream().filter(g->g.resultId().equals(id("pocket_remote"))).findFirst().orElseThrow().requires()));
        assertFalse(graph.tracks(new Fact(FactKind.ITEM_DISCOVERED, "minecraft:dirt")));
        assertEquals(List.of(id("workshop")), graph.milestones().stream().filter(m -> m.prerequisites().isEmpty()).map(Milestone::id).toList());
    }

    @Test void legacyCraftingAndCreativeBypassDoNotEarnKnowledgeAndUnknownResultsRemainCompatible() throws IOException {
        var graph = bundled();
        Ledger empty = Ledger.empty();
        assertEquals(GateStatus.AVAILABLE, graph.gate(id("radio"), Mode.LEGACY, Actor.SURVIVAL, empty).status());
        assertEquals(GateStatus.AVAILABLE, graph.gate(id("radio"), Mode.LEGACY, Actor.AUTOMATION, null).status());
        assertEquals(GateStatus.AVAILABLE, graph.gate(id("radio"), Mode.GATED, Actor.CREATIVE, null).status());
        assertEquals(GateStatus.AVAILABLE, graph.gate("otherpack:device", Mode.GATED, Actor.SURVIVAL, null).status());
        assertEquals(GateStatus.PROGRESS_UNAVAILABLE, graph.gate(id("radio"), Mode.GATED, Actor.SURVIVAL, null).status());
        for (Actor actor : List.of(Actor.CREATIVE,Actor.SPECTATOR,Actor.AUTOMATION)) {
            assertSame(empty, graph.observeAll(empty, actor, List.of(table(), crafted("radio"), discovered("coil"))));
            assertTrue(empty.unlocked().isEmpty());
        }
        assertEquals(GateStatus.LOCKED, graph.gate(id("radio"),Mode.GATED,Actor.SPECTATOR,empty).status());
        assertEquals(GateStatus.LOCKED, graph.gate(id("radio"),Mode.GATED,Actor.AUTOMATION,empty).status());
        assertEquals(GateStatus.LOCKED, gate(graph,"radio",empty).status());
        assertEquals(GateStatus.LOCKED, gate(graph,"coil",empty).status());
    }

    @Test void genuineWorkshopUnlocksInitialRecipesAndRealCraftImpliesDiscoveryNotViceVersa() throws IOException {
        var graph = bundled();
        Ledger empty = Ledger.empty();
        Ledger workshop = graph.observe(empty, Actor.SURVIVAL, table());
        assertTrue(workshop.completed().contains(id("workshop")));
        assertEquals(GateStatus.AVAILABLE, gate(graph,"coil",workshop).status());
        assertEquals(GateStatus.LOCKED, gate(graph,"radio",workshop).status());
        Ledger acquired = graph.observe(workshop,Actor.SURVIVAL,discovered("coil"));
        assertTrue(acquired.facts().contains(discovered("coil")));
        assertFalse(acquired.facts().contains(crafted("coil")));
        assertTrue(acquired.completed().contains(id("wirework")));
        Ledger assembled = graph.observe(acquired,Actor.SURVIVAL,crafted("circuit"));
        assertTrue(assembled.facts().contains(crafted("circuit")));
        assertTrue(assembled.facts().contains(discovered("circuit")));
        assertTrue(assembled.completed().contains(id("electronics")));
        assertSame(assembled, graph.observe(assembled,Actor.SURVIVAL,crafted("circuit")));
        assertSame(assembled, graph.observe(assembled,Actor.SURVIVAL,new Fact(FactKind.ITEM_DISCOVERED,"minecraft:dirt")));
        assertTrue(empty.facts().isEmpty()); // no mutation
        assertEquals(GateStatus.AVAILABLE, gate(graph,"media_cable",assembled).status());
    }

    @Test void fullAdvancedAudioMaterialKnowledgeStillNeedsPreviousDeviceResearch() throws IOException {
        var graph = bundled();
        // P2 amplifier kit: chassis, coils, circuits and advanced power supply; no diaphragm.
        Ledger kit = graph.observeAll(Ledger.empty(),Actor.SURVIVAL,
                List.of(table(),discovered("chassis"),discovered("coil"),discovered("circuit"),discovered("advanced_power_supply")));
        assertEquals(GateStatus.LOCKED, gate(graph,"audio_amplifier",kit).status());
        assertEquals(GateStatus.LOCKED, gate(graph,"small_speaker",kit).status());
        assertFalse(view(graph,kit,"acoustics").completed());
        // A separate membrane discovery makes the speaker buildable, not already discovered.
        Ledger ledger = graph.observe(kit,Actor.SURVIVAL,discovered("membrane"));
        GateDecision locked = gate(graph,"audio_amplifier",ledger);
        assertEquals(GateStatus.LOCKED,locked.status());
        assertEquals(List.of(id("personal_sound")),locked.missingMilestones());
        assertEquals(GateStatus.AVAILABLE, gate(graph,"small_speaker",ledger).status());
        assertFalse(view(graph,ledger,"personal_sound").completed());
        assertEquals(List.of(any(discovered("headphones"),discovered("small_speaker"))),
                view(graph,ledger,"personal_sound").missingEvidence());
        // A genuine previous small speaker can also be transferred by a friend.
        Ledger next = graph.observe(ledger,Actor.SURVIVAL,discovered("small_speaker"));
        assertTrue(view(graph,next,"personal_sound").completed());
        assertEquals(GateStatus.AVAILABLE,gate(graph,"audio_amplifier",next).status());
        assertFalse(next.facts().contains(crafted("small_speaker")));
        assertFalse(ledger.unlocked().contains(id("audio_amplifier")));
        assertEquals(GateStatus.AVAILABLE,graph.gate(id("audio_amplifier"),Mode.LEGACY,Actor.SURVIVAL,ledger).status());
    }

    @Test void outOfOrderEvidenceWaitsForDependenciesAndDoesNotInventEarlyCrafts() throws IOException {
        var graph = bundled();
        Ledger prior = graph.observe(Ledger.empty(),Actor.SURVIVAL,discovered("radio"));
        StageView radio = view(graph,prior,"analog_radio");
        assertTrue(radio.evidenceReady());
        assertFalse(radio.completed());
        assertFalse(radio.missingPrerequisites().isEmpty());
        assertTrue(prior.facts().contains(discovered("radio")));
        assertFalse(prior.facts().contains(crafted("radio")));
        Ledger complete = graph.observeAll(prior,Actor.SURVIVAL,List.of(table(),discovered("coil"),
                discovered("membrane"),discovered("circuit"),discovered("chassis"),
                discovered("antenna"),discovered("receiver")));
        assertTrue(complete.completed().contains(id("analog_radio")));
        assertEquals(GateStatus.AVAILABLE,gate(graph,"radio",complete).status());
        assertFalse(complete.facts().contains(crafted("radio")));
        assertEquals(List.of(),view(graph,complete,"analog_radio").missingPrerequisites());
    }

    @Test void andGroupsOrAlternativesAndSinglePassTopologicalCompletionAreDeterministic() {
        var a = m("first",0,List.of(),any(table()));
        var b = m("middle",1,List.of("first"),any(discovered("coil"),discovered("audio_cable")),any(discovered("circuit")));
        var c = m("end",2,List.of("middle"),any(crafted("radio")));
        var graph = new TechnologyProgression(List.of(c,b,a),List.of(g("speaker",2,"end")));
        var raw = new Ledger(SCHEMA, Set.of(table(),discovered("audio_cable"),discovered("circuit"),crafted("radio")),Set.of(),Set.of());
        Evaluation e = graph.evaluate(raw);
        assertEquals(List.of(id("first"),id("middle"),id("end")),e.newlyCompleted());
        assertEquals(e.newlyCompleted(),graph.milestones().stream().map(Milestone::id).toList());
        assertEquals(Set.of(id("speaker")),e.next().unlocked());
        assertTrue(e.next().facts().contains(discovered("radio")));
        assertFalse(e.next().facts().contains(discovered("coil")));
        assertEquals(List.of(),graph.evaluate(e.next()).newlyCompleted());
        var missingOr = graph.evaluate(new Ledger(SCHEMA,Set.of(table(),discovered("circuit"),crafted("radio")),Set.of(),Set.of()));
        var middle = missingOr.stages().stream().filter(v->v.id().equals(id("middle"))).findFirst().orElseThrow();
        assertFalse(middle.evidenceReady());
        assertFalse(middle.completed());
        assertEquals(1,middle.missingEvidence().size());
        assertEquals(2,middle.missingEvidence().getFirst().anyOf().size());
        assertEquals(GateStatus.LOCKED,gate(graph,"speaker",missingOr.next()).status());
    }

    @Test void savedEarnedIDsAndUnknownHistoryRemainMonotoneAcrossManifestRevisions() {
        var first = new TechnologyProgression(List.of(m("first",0,List.of(),any(table()))),
                List.of(g("device",1,"first")));
        Ledger earned = first.observe(Ledger.empty(),Actor.SURVIVAL,table());
        assertEquals(Set.of(id("first")),earned.completed());
        assertEquals(Set.of(id("device")),earned.unlocked());
        var historical = new Ledger(SCHEMA,Set.of(table(),new Fact(FactKind.ITEM_CRAFTED,"oldpack:removed_item")),
                Set.of(id("first"),"oldpack:retired_milestone"),Set.of(id("device"),"oldpack:retired_result"));
        // Later revision removes/changes definitions and adds a new requirement
        // for the previously unlocked result. Existing earned knowledge survives.
        var second = new TechnologyProgression(List.of(
                m("first",0,List.of(),any(discovered("new_component"))),
                m("new",1,List.of("first"),any(discovered("new_device")))),
                List.of(g("device",2,"new"),g("future",2,"new")));
        Ledger evaluated = second.evaluate(historical).next();
        assertEquals(historical.completed(), evaluated.completed());
        assertEquals(historical.unlocked(), evaluated.unlocked());
        assertEquals(historical.facts(),evaluated.facts());
        assertEquals(GateStatus.AVAILABLE,gate(second,"device",evaluated).status());
        assertEquals(GateStatus.LOCKED,gate(second,"future",evaluated).status());
        StageView stage = view(second,evaluated,"first");
        assertTrue(stage.completed());
        assertFalse(stage.evidenceReady()); // historical unlock, not fake evidence
        assertTrue(stage.missingEvidence().isEmpty());
        Ledger later = second.observe(evaluated,Actor.SURVIVAL,discovered("new_device"));
        assertTrue(later.completed().containsAll(historical.completed()));
        assertTrue(later.unlocked().containsAll(historical.unlocked()));
        assertEquals(GateStatus.AVAILABLE,gate(second,"future",later).status());
        assertThrows(IllegalArgumentException.class,()->new Ledger(2,Set.of(),Set.of(),Set.of()));
    }

    @Test void immutableCollectionsAndStableOrderSurviveShuffledManifestAndObservationOrder() throws IOException {
        var baseline = bundled();
        var staged = new ArrayList<>(baseline.milestones());
        var gates = new ArrayList<>(baseline.recipeGates());
        var observed = new ArrayList<>(List.of(table(),crafted("coil"),discovered("circuit"),discovered("membrane"),
                discovered("chassis"),discovered("small_speaker"),discovered("radio")));
        Ledger original = baseline.observeAll(Ledger.empty(),Actor.SURVIVAL,observed);
        for (int seed=0; seed<100; seed++) {
            var random = new Random(seed);
            Collections.shuffle(staged,random);
            Collections.shuffle(gates,random);
            Collections.shuffle(observed,random);
            var varied = new TechnologyProgression(staged,gates);
            assertEquals(baseline.milestones(),varied.milestones());
            assertEquals(baseline.recipeGates(),varied.recipeGates());
            assertEquals(original,varied.observeAll(Ledger.empty(),Actor.SURVIVAL,observed));
            assertEquals(baseline.evaluate(original),varied.evaluate(original));
            assertEquals(new ArrayList<>(original.completed()),new ArrayList<>(varied.evaluate(original).next().completed()));
        }
        assertThrows(UnsupportedOperationException.class,()->baseline.milestones().clear());
        assertThrows(UnsupportedOperationException.class,()->baseline.recipeGates().clear());
        assertThrows(UnsupportedOperationException.class,()->original.facts().clear());
        assertThrows(UnsupportedOperationException.class,()->original.completed().clear());
        assertThrows(UnsupportedOperationException.class,()->original.unlocked().clear());
        assertThrows(UnsupportedOperationException.class,()->baseline.evaluate(original).stages().clear());
        assertThrows(UnsupportedOperationException.class,()->baseline.milestones().getFirst().allOf().clear());
    }

    @Test void invalidGraphCyclesDuplicateIDsBadReferencesAndBoundsRejectAtomically() {
        var a=m("a",0,List.of(),any(table()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(),List.of()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(a,a),List.of()));
        assertThrows(IllegalArgumentException.class,()->m("a",0,List.of("a"),any(table())));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(m("a",0,List.of("b"),any(table()))),List.of()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(
                m("a",0,List.of("b"),any(table())),m("b",0,List.of("a"),any(table()))),List.of()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(
                a,m("b",2,List.of(),any(table())),m("c",1,List.of("b"),any(table()))),List.of()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(a),
                List.of(g("radio",1,"missing"))));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(a),
                List.of(g("radio",1,"a"),g("radio",2,"a"))));
        assertThrows(IllegalArgumentException.class,()->m("b",5,List.of(),any(table())));
        assertThrows(IllegalArgumentException.class,()->m("b",0,List.of()));
        assertThrows(IllegalArgumentException.class,()->any());
        assertThrows(IllegalArgumentException.class,()->any(table(),table()));
        assertThrows(IllegalArgumentException.class,()->m("b",0,List.of(),any(table()),any(table())));
        assertThrows(IllegalArgumentException.class,()->m("b",0,List.of("a","a"),any(table())));
        assertThrows(IllegalArgumentException.class,()->new Requirement(Collections.nCopies(MAX_ALTERNATIVES+1,table())));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(Collections.nCopies(MAX_MILESTONES+1,a),List.of()));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(a),Collections.nCopies(MAX_GATES+1,g("radio",1,"a"))));
        // At most 128 gates, but the union of genuinely tracked fact keys must
        // also fit the independent tighter active-fact cap.
        var tooManyFacts = new ArrayList<RecipeGate>();
        for (int i=0;i<MAX_GATES;i++) tooManyFacts.add(g("device_"+i,1,"a"));
        assertThrows(IllegalArgumentException.class,()->new TechnologyProgression(List.of(a),tooManyFacts));
    }

    @Test void invalidResourceIdsAndLedgerOverflowsNeverSilentlyDiscardOldEvidence() throws IOException {
        var graph = bundled();
        for (String invalid : List.of("", "no_namespace", "custommusic:../part", "custommusic:/part",
                "custommusic:part/", "custommusic:a//b", "CUSTOMMUSIC:part", "custommusic:a b",
                "custommusic:"+"a".repeat(100)))
            assertThrows(IllegalArgumentException.class,()->new Fact(FactKind.ITEM_DISCOVERED,invalid),invalid);
        assertThrows(IllegalArgumentException.class,()->new Fact(FactKind.TABLE_USED,id("radio")));
        assertThrows(IllegalArgumentException.class,()->new Fact(null,id("coil")));
        var old = new HashSet<Fact>();
        for (int i=0;i<MAX_FACTS;i++) old.add(new Fact(FactKind.ITEM_DISCOVERED,"oldpack:item_"+i));
        Ledger full = new Ledger(SCHEMA,old,Set.of(),Set.of());
        old.clear();
        assertEquals(MAX_FACTS,full.facts().size());
        assertThrows(IllegalArgumentException.class,()->graph.observe(full,Actor.SURVIVAL,table()));
        assertEquals(MAX_FACTS,full.facts().size()); assertTrue(full.completed().isEmpty());
        assertThrows(IllegalArgumentException.class,()->graph.observeAll(Ledger.empty(),Actor.SURVIVAL,
                Collections.nCopies(MAX_OBSERVATIONS+1,table())));
        var completed = new HashSet<String>();
        for (int i=0;i<MAX_COMPLETED;i++) completed.add("oldpack:stage_"+i);
        var fullStages = new Ledger(SCHEMA,Set.of(table()),completed,Set.of());
        assertThrows(IllegalArgumentException.class,()->graph.evaluate(fullStages));
        assertEquals(MAX_COMPLETED,fullStages.completed().size());
        var unlocked = new HashSet<String>();
        for (int i=0;i<MAX_UNLOCKED;i++) unlocked.add("oldpack:device_"+i);
        var fullGates = new Ledger(SCHEMA,Set.of(table()),Set.of(),unlocked);
        assertThrows(IllegalArgumentException.class,()->graph.evaluate(fullGates));
        assertEquals(MAX_UNLOCKED,fullGates.unlocked().size());
    }

    private static TechnologyProgression parse(String json) throws IOException {
        return load(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test void maximumValidGraphAndObservationBatchRemainBounded() {
        var stages = new ArrayList<Milestone>();
        var gates = new ArrayList<RecipeGate>();
        var observations = new ArrayList<Fact>();
        for (int i=0;i<MAX_MILESTONES;i++) {
            // Same display tier is valid for a chain of research; topological
            // order, rather than input order or ordinal, decides completion.
            stages.add(m("stage_"+i,0,i==0?List.of():List.of("stage_"+(i-1)),
                    any(crafted("device_"+i))));
        }
        for (int i=0;i<MAX_GATES;i++) {
            gates.add(g("device_"+i,0,"stage_"+(MAX_MILESTONES-1)));
            observations.add(crafted("device_"+i));
        }
        Collections.reverse(stages);
        var graph=new TechnologyProgression(stages,gates);
        // 128 distinct gated results -> 256 tracked fact keys exactly.
        assertEquals(128,graph.recipeGates().size());
        var onlyDiscovery=graph.observe(Ledger.empty(),Actor.SURVIVAL,discovered("device_0"));
        assertTrue(onlyDiscovery.completed().isEmpty()); // discovery is not a craft
        var full=graph.observeAll(Ledger.empty(),Actor.SURVIVAL,observations);
        assertEquals(MAX_ACTIVE_FACTS,full.facts().size());
        assertEquals(MAX_MILESTONES,full.completed().size());
        assertEquals(MAX_GATES,full.unlocked().size());
        assertEquals(GateStatus.AVAILABLE,gate(graph,"device_127",full).status());
        assertEquals(List.of(),graph.evaluate(full).newlyCompleted());
    }

    @Test void strictManifestParserRejectsDuplicateUnknownWrongTypesMissingAndOversize() throws IOException {
        String valid = """
                {"schema":1,"milestones":[{"id":"custommusic:workshop","tier":0,"prerequisites":[],
                "allOf":[{"anyOf":[{"kind":"TABLE_USED","subjectId":"custommusic:engineering_table"}]}]}],
                "recipeGates":[{"resultId":"custommusic:coil","tier":0,"requires":["custommusic:workshop"]}]}
                """;
        assertEquals(1,parse(valid).milestones().size());
        for (String invalid : List.of(
                valid.replace("\"schema\":1","\"schema\":2"),
                valid.replace("\"schema\":1","\"schema\":1,\"schema\":1"),
                valid.replace("\"schema\":1","\"schema\":\"1\""),
                valid.replace("\"schema\":1","\"schema\":1.0"),
                valid.replace("\"schema\":1","\"schema\":1,\"unknown\":true"),
                valid.replace("\"id\":\"custommusic:workshop\"","\"id\":\"custommusic:workshop\",\"id\":\"custommusic:workshop\""),
                valid.replace("\"tier\":0","\"tier\":\"0\""),
                valid.replace("\"tier\":0","\"tier\":5"),
                valid.replace("\"TABLE_USED\"","\"FAKE\""),
                valid.replace("\"subjectId\":\"custommusic:engineering_table\"","\"subjectId\":\"custommusic:radio\""),
                valid.replace("\"requires\":[\"custommusic:workshop\"]","\"requires\":[]"),
                valid.replace("\"prerequisites\":[]","\"prerequisites\":[\"custommusic:missing\"]"),
                valid.replace("\"anyOf\":[{","\"anyOf\":[{\"unknown\":0,"),
                valid+"{}","",valid.replace("\"recipeGates\":[","\"recipeGates\":null,\"x\":["),
                "{\"schema\":1,\"milestones\":[],\"recipeGates\":[]}"))
            assertThrows(IOException.class,()->parse(invalid),invalid);
        assertThrows(IOException.class,()->parse(" ".repeat(MAX_MANIFEST_BYTES+1)));
        assertThrows(IOException.class,()->load(new ByteArrayInputStream(new byte[]{(byte)0xc3,(byte)0x28})));
        String tooMany = "{\"schema\":1,\"milestones\":[" +
                String.join(",",Collections.nCopies(MAX_MILESTONES+1,"{\"id\":\"custommusic:x\",\"tier\":0,\"prerequisites\":[],\"allOf\":[{\"anyOf\":[{\"kind\":\"TABLE_USED\",\"subjectId\":\"custommusic:engineering_table\"}]}]}")) +
                "],\"recipeGates\":[]}";
        assertThrows(IOException.class,()->parse(tooMany));
    }

    private record ActualRecipe(String name,String result,List<JsonElement> materials,boolean createOnly) {}

    /** Actual repository recipe resources, not invented material lists. */
    private static List<ActualRecipe> actualRecipes() throws Exception {
        var url=TechnologyProgressionTest.class.getResource("/data/custommusic/recipe");
        assertNotNull(url);
        // Maven/Gradle test resources and standalone harness both expose a
        // directory; fail clearly instead of quietly skipping coverage.
        assertEquals("file",url.getProtocol(),"Recipe fixture must be the actual resource directory");
        List<ActualRecipe> result=new ArrayList<>();
        try(var files=Files.list(Path.of(url.toURI()))) {
            for(Path file:files.filter(p->p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if(!"custommusic:engineering".equals(json.get("type").getAsString())) continue;
                boolean conditional=json.has("neoforge:conditions");
                if(conditional) {
                    var condition=json.getAsJsonArray("neoforge:conditions");
                    assertEquals(1,condition.size());
                    assertEquals("create",condition.get(0).getAsJsonObject().get("modid").getAsString());
                    assertEquals("neoforge:mod_loaded",condition.get(0).getAsJsonObject().get("type").getAsString());
                }
                List<JsonElement> ingredients=new ArrayList<>();
                for(var material:json.getAsJsonArray("materials")) ingredients.add(material.getAsJsonObject().get("ingredient"));
                result.add(new ActualRecipe(file.getFileName().toString().replace(".json",""),
                        json.getAsJsonObject("result").get("id").getAsString(),ingredients,conditional));
            }
        }
        return result;
    }

    private static boolean materialReachable(JsonElement ingredient,Set<String> available) {
        if(ingredient.isJsonArray()) {
            for(var item:ingredient.getAsJsonArray()) if(materialReachable(item,available)) return true;
            return false;
        }
        var obj=ingredient.getAsJsonObject();
        if(obj.has("tag")) { assertEquals("minecraft:planks",obj.get("tag").getAsString()); return true; }
        String id=obj.get("item").getAsString();
        return !id.startsWith("custommusic:")||available.contains(id);
    }

    @Test void assembledStationEvidenceIsDistinctFromHoldingEitherPiece() throws Exception {
        var graph=bundled();
        var legacy=graph.milestones().stream().filter(m->m.id().equals(id("computing"))).findFirst().orElseThrow();
        var requirements=legacy.allOf().stream().flatMap(g->g.anyOf().stream()).toList();
        assertTrue(requirements.contains(discovered("multimedia_computer")));
        assertTrue(requirements.contains(new Fact(FactKind.valueOf("STATION_ASSEMBLED"),id("computer_tower"))));
        assertFalse(requirements.contains(discovered("computer_tower")));
        assertFalse(requirements.contains(discovered("computer_monitor")));
    }

    @Test void everyActualEngineeringRecipeReachableInFiveWavesWithAndWithoutCreate() throws Exception {
        var graph=bundled();
        var all=actualRecipes();
        assertEquals(96,all.size());
        assertEquals(2,all.stream().filter(ActualRecipe::createOnly).count());
        var byOutput=graph.recipeGates().stream().collect(java.util.stream.Collectors.toMap(RecipeGate::resultId,g->g));
        assertEquals(byOutput.keySet(),all.stream().map(ActualRecipe::result).collect(java.util.stream.Collectors.toSet()));
        // This is a conservative type-level reachability proof, not a balance
        // test: obtainable vanilla ingredients assumed, quantities not consumed.
        for(boolean create : List.of(false,true)) for(boolean modernOnly : List.of(false,true)) {
            var recipes=all.stream().filter(r->create||!r.createOnly()).filter(r->!modernOnly||!r.result().equals(id("multimedia_computer"))).toList();
            Ledger ledger=graph.observe(Ledger.empty(),Actor.SURVIVAL,table());
            Set<String> available=new HashSet<>(), crafted=new HashSet<>();
            int waves=0;
            while(true) {
                var ready=new ArrayList<ActualRecipe>();
                for(var r:recipes) {
                    if(!crafted.contains(r.name()) && graph.gate(r.result(),Mode.GATED,Actor.SURVIVAL,ledger).status()==GateStatus.AVAILABLE
                            && r.materials().stream().allMatch(m->materialReachable(m,available))) ready.add(r);
                }
                if(ready.isEmpty()) break;
                var observations=new ArrayList<Fact>();
                for(var recipe:ready) {
                    if(recipe.name().startsWith("component_"))assertTrue(waves>=byOutput.get(recipe.result()).tier(),recipe.name());
                    else assertEquals(waves,byOutput.get(recipe.result()).tier(),recipe.name());
                    available.add(recipe.result());
                    crafted.add(recipe.name());
                    observations.add(new Fact(FactKind.ITEM_CRAFTED,recipe.result()));
                }
                if(modernOnly&&available.contains(id("computer_tower"))&&available.contains(id("computer_monitor")))observations.add(new Fact(FactKind.STATION_ASSEMBLED,id("computer_tower")));
                ledger=graph.observeAll(ledger,Actor.SURVIVAL,observations);
                waves++;
                assertTrue(waves<=5,"No unintended locked/deadlocked branches");
            }
            assertEquals(5,waves);
            assertEquals((create?96:94)-(modernOnly?2:0),crafted.size());
            assertEquals(86-(modernOnly?1:0),available.size());
            assertEquals(30,ledger.completed().size());
            assertEquals(86,ledger.unlocked().size());
        }
    }
}
