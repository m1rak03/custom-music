package ru.custommusic;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.MediaNetworkDiagnostics.*;
import static ru.custommusic.MediaNetworkDiagnostics.Kind.*;
import static ru.custommusic.MediaNetworkDiagnostics.Status.*;

class MediaNetworkDiagnosticsTest {
    private static Node node(int x, int y, int z, Kind kind, Status status) {
        return new Node(x, y, z, kind, status);
    }

    private static Node anchor(Status status) {
        return node(0, 0, 0, COMPUTER, status);
    }

    private static Node cable() {
        return node(1, 0, 0, CABLE, READY);
    }

    private static Input star(Status origin, boolean truncated, Node... endpoints) {
        var nodes = new ArrayList<Node>();
        var edges = new ArrayList<Edge>();
        nodes.add(anchor(origin));
        nodes.add(cable());
        edges.add(new Edge(0, 1));
        for (Node endpoint : endpoints) {
            edges.add(new Edge(1, nodes.size()));
            nodes.add(endpoint);
        }
        return new Input(truncated, nodes, edges);
    }

    private static List<Issue> issues(Report report) {
        return report.findings().stream().map(Finding::issue).toList();
    }

    private static Finding finding(Report report, Issue issue) {
        return report.findings().stream().filter(f -> f.issue() == issue).findFirst().orElseThrow();
    }

    @Test void allThreeGoalsReportOnlyVisibleHealthyMetadataNotPlayback() {
        var input = star(READY, false,
                node(1, 1, 0, SPEAKER, CONNECTED), node(2, 0, 0, DISPLAY, CONNECTED),
                node(1, -1, 0, STORAGE, READY), node(1, 0, 1, WEB_DISPLAY, READY));
        for (Goal goal : Goal.values()) {
            var report = analyze(goal, input);
            assertTrue(report.noVisibleIssues());
            assertEquals(6, report.visibleNodes());
            assertEquals(5, report.visibleEdges());
            assertEquals(0, report.omitted());
            assertEquals(List.of(new Finding(-1, Severity.INFO, Issue.NO_VISIBLE_ISSUES,
                    Action.VERIFY_PLAYBACK_SEPARATELY)), report.findings());
        }
        assertEquals(analyze(Goal.NETWORK, input), analyze(input.nodes(), input.edges(), false));
    }

    @Test void pendingOriginDoesNotProduceIsolatedOrMissingSourceDiagnosis() {
        for (Goal goal : Goal.values()) {
            var notIndexed = new Input(false, List.of(anchor(PENDING)), List.of());
            var report = analyze(goal, notIndexed);
            assertFalse(report.noVisibleIssues());
            assertEquals(List.of(new Finding(0, Severity.INFO, Issue.ANCHOR_PENDING,
                    Action.WAIT_AND_REFRESH)), report.findings());
            // Even unusual structurally valid synthetic data with pending anchor
            // cannot be treated as a confirmed device diagnosis.
            var inconsistent = star(PENDING, true, node(2, 0, 0, SPEAKER, NO_SOURCE));
            assertEquals(List.of(Issue.TRUNCATED, Issue.ANCHOR_PENDING), issues(analyze(goal, inconsistent)));
        }
    }

    @Test void isolatedOriginOnlyStatesNoVisibleLinksAndOffIsConditional() {
        for (Goal goal : Goal.values()) {
            var ready = analyze(goal, new Input(false, List.of(anchor(READY)), List.of()));
            assertFalse(ready.noVisibleIssues());
            assertEquals(List.of(new Finding(0, Severity.WARNING, Issue.ISOLATED_ANCHOR,
                    Action.CHECK_VISIBLE_LINKS)), ready.findings());
            var off = analyze(goal, new Input(false, List.of(anchor(OFF)), List.of()));
            assertEquals(List.of(Issue.ANCHOR_OFF, Issue.ISOLATED_ANCHOR), issues(off));
            assertEquals(Action.CHECK_POWER, finding(off, Issue.ANCHOR_OFF).action());
            // A truncated singleton can only establish that the view is partial.
            var partial = analyze(goal, new Input(true, List.of(anchor(READY)), List.of()));
            assertEquals(List.of(Issue.TRUNCATED), issues(partial));
            assertFalse(partial.noVisibleIssues());
        }
    }

    @Test void goalFiltersRetainOriginAndGlobalLimitationsButNotUnrelatedRoutes() {
        var input = star(OFF, true,
                node(1, 1, 0, SPEAKER, SELECT_SOURCE),
                node(1, -1, 0, PROJECTOR, OFF),
                node(2, 0, 0, WEB_DISPLAY, PENDING),
                node(1, 0, 1, CINEMA, NO_SOURCE),
                node(1, 0, -1, COMPUTER, OFF));
        var sound = analyze(Goal.SOUND, input);
        assertEquals(List.of(Issue.TRUNCATED, Issue.ANCHOR_OFF, Issue.SELECT_SOURCE), issues(sound));
        assertEquals(2, finding(sound, Issue.SELECT_SOURCE).nodeIndex());
        var image = analyze(Goal.IMAGE, input);
        assertEquals(List.of(Issue.TRUNCATED, Issue.ANCHOR_OFF, Issue.OFF, Issue.NO_SOURCE, Issue.PENDING), issues(image));
        assertEquals(3, finding(image, Issue.OFF).nodeIndex());
        assertEquals(5, finding(image, Issue.NO_SOURCE).nodeIndex());
        assertEquals(Action.CHECK_DEVICE_OR_SOURCE_POWER, finding(image, Issue.OFF).action());
        var network = analyze(Goal.NETWORK, input);
        assertEquals(List.of(Issue.TRUNCATED, Issue.ANCHOR_OFF, Issue.OFF, Issue.OFF,
                Issue.SELECT_SOURCE, Issue.NO_SOURCE, Issue.PENDING), issues(network));
        assertEquals(6, network.findings().get(3).nodeIndex());
    }

    @Test void noRelevantVisibleDeviceIsNotProofOfAnAbsentWorldDevice() {
        var onlyCableAndStorage = star(READY, false, node(2, 0, 0, STORAGE, READY));
        for (Goal goal : List.of(Goal.SOUND, Goal.IMAGE)) {
            var report = analyze(goal, onlyCableAndStorage);
            assertEquals(List.of(new Finding(-1, Severity.WARNING, Issue.NO_RELEVANT_VISIBLE_DEVICE,
                    Action.CHECK_VISIBLE_LINKS)), report.findings());
            assertFalse(report.noVisibleIssues());
            var limited = analyze(goal, new Input(true, onlyCableAndStorage.nodes(), onlyCableAndStorage.edges()));
            assertEquals(List.of(Issue.TRUNCATED), issues(limited));
        }
        assertTrue(analyze(Goal.NETWORK, onlyCableAndStorage).noVisibleIssues());
        // A cinema controller, even connected, is an auxiliary control, not a
        // visible image output. Its own reported status is still actionable.
        var cinema = star(READY, false, node(2, 0, 0, CINEMA, CONNECTED));
        assertEquals(List.of(Issue.NO_RELEVANT_VISIBLE_DEVICE), issues(analyze(Goal.IMAGE, cinema)));
        cinema = star(READY, false, node(2, 0, 0, CINEMA, NO_SOURCE));
        assertEquals(List.of(Issue.NO_SOURCE, Issue.NO_RELEVANT_VISIBLE_DEVICE), issues(analyze(Goal.IMAGE, cinema)));
    }

    @Test void cableOnlyVisibleNetworkHasNoConfirmedEndpointForAnyGoal() {
        var onlyCable = star(READY, false);
        for (Goal goal : Goal.values()) {
            var report = analyze(goal, onlyCable);
            assertEquals(List.of(Issue.NO_RELEVANT_VISIBLE_DEVICE), issues(report));
            assertFalse(report.noVisibleIssues());
            assertEquals(-1, report.findings().getFirst().nodeIndex());
            assertEquals(List.of(Issue.TRUNCATED), issues(analyze(goal, new Input(true,
                    onlyCable.nodes(), onlyCable.edges()))));
        }
        // Another visible device (including a computer or storage port) counts
        // for the whole-network goal; this still does not establish playback.
        var connectedComputer = star(READY, false, node(2, 0, 0, COMPUTER, READY));
        assertTrue(analyze(Goal.NETWORK, connectedComputer).noVisibleIssues());
        assertEquals(List.of(Issue.NO_RELEVANT_VISIBLE_DEVICE), issues(analyze(Goal.SOUND, connectedComputer)));
    }

    @Test void permissionReportedOverflowAmbiguityAndPendingRemainDistinct() {
        var input = star(READY, false,
                node(1, 1, 0, DISPLAY, PERMISSION),
                node(1, -1, 0, PROJECTOR, TOO_LARGE),
                node(2, 0, 0, SPEAKER, SELECT_SOURCE),
                node(1, 0, 1, CINEMA, NO_SOURCE),
                node(1, 0, -1, WEB_DISPLAY, PENDING));
        var r = analyze(Goal.NETWORK, input);
        assertEquals(List.of(new Finding(2, Severity.ERROR, Issue.PERMISSION, Action.REVIEW_ACCESS),
                new Finding(3, Severity.ERROR, Issue.TOO_LARGE, Action.REVIEW_NETWORK_LIMITS),
                new Finding(4, Severity.WARNING, Issue.SELECT_SOURCE, Action.REVIEW_SOURCE_SELECTION),
                new Finding(5, Severity.WARNING, Issue.NO_SOURCE, Action.CHECK_VISIBLE_SOURCE),
                new Finding(6, Severity.INFO, Issue.PENDING, Action.WAIT_AND_REFRESH)), r.findings());
        assertFalse(r.truncated()); // visible overflow != truncated map
        assertEquals(0, r.omitted());
    }

    @Test void changingReportedStatusProducesNewFindingsWithoutRetainingStaleAdvice() {
        var initial = star(READY, false, node(2, 0, 0, SPEAKER, NO_SOURCE));
        var pending = star(READY, false, node(2, 0, 0, SPEAKER, PENDING));
        var connected = star(READY, false, node(2, 0, 0, SPEAKER, CONNECTED));
        var unknown = new Input(true, connected.nodes(), connected.edges());
        var first = analyze(Goal.SOUND, initial);
        assertEquals(List.of(Issue.NO_SOURCE), issues(first));
        assertEquals(List.of(Issue.PENDING), issues(analyze(Goal.SOUND, pending)));
        assertTrue(analyze(Goal.SOUND, connected).noVisibleIssues());
        assertEquals(List.of(Issue.TRUNCATED), issues(analyze(Goal.SOUND, unknown)));
        assertEquals(List.of(Issue.NO_SOURCE), issues(first)); // prior independent immutable result
    }

    @Test void inputIsDefensivelyCopiedAndReturnedFindingsImmutable() {
        var nodes = new ArrayList<>(List.of(anchor(READY), cable(), node(2, 0, 0, DISPLAY, OFF)));
        var edges = new ArrayList<>(List.of(new Edge(0, 1), new Edge(1, 2)));
        var input = new Input(false, nodes, edges);
        nodes.clear();
        edges.clear();
        assertEquals(3, input.nodes().size());
        assertEquals(2, input.edges().size());
        var report = analyze(Goal.NETWORK, input);
        assertEquals(Issue.OFF, report.findings().getFirst().issue());
        assertThrows(UnsupportedOperationException.class, () -> input.nodes().clear());
        assertThrows(UnsupportedOperationException.class, () -> input.edges().clear());
        assertThrows(UnsupportedOperationException.class, () -> report.findings().clear());
    }

    @Test void malformedBoundsNullsAndDuplicateCoordinatesRejectBeforeAdvice() {
        assertThrows(IllegalArgumentException.class, () -> new Input(false, List.of(), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false, List.of(anchor(READY)), null));
        assertThrows(IllegalArgumentException.class, () -> new Node(65, 0, 0, CABLE, READY));
        assertThrows(IllegalArgumentException.class, () -> new Node(0, -65, 0, CABLE, READY));
        assertThrows(IllegalArgumentException.class, () -> new Node(0, 0, Integer.MAX_VALUE, CABLE, READY));
        assertThrows(IllegalArgumentException.class, () -> new Node(0, 0, 0, null, READY));
        assertThrows(IllegalArgumentException.class, () -> new Node(0, 0, 0, CABLE, null));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                Collections.nCopies(MAX_NODES + 1, anchor(READY)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(anchor(READY), cable()), Collections.nCopies(MAX_EDGES + 1, new Edge(0, 1))));
        var nulls = new ArrayList<Node>();
        nulls.add(null);
        assertThrows(IllegalArgumentException.class, () -> new Input(false, nulls, List.of()));
        var nullEdges = new ArrayList<Edge>();
        nullEdges.add(null);
        assertThrows(IllegalArgumentException.class, () -> new Input(false, List.of(anchor(READY)), nullEdges));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(anchor(READY), node(0, 0, 0, DISPLAY, OFF)), List.of(new Edge(0, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(anchor(NO_SOURCE)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(node(1, 0, 0, COMPUTER, READY)), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(node(0, 0, 0, DISPLAY, READY)), List.of()));
    }

    @Test void malformedTopologyDoesNotInventRoutesThroughDisconnectedOrNonWiredNodes() {
        var pair = List.of(anchor(READY), cable());
        for (var edge : List.of(new Edge(-1, 1), new Edge(0, 2), new Edge(1, 0),
                new Edge(0, 0), new Edge(0, -1), new Edge(Integer.MIN_VALUE, Integer.MAX_VALUE)))
            assertThrows(IllegalArgumentException.class, () -> new Input(false, pair, List.of(edge)));
        assertThrows(IllegalArgumentException.class, () -> new Input(false, pair,
                List.of(new Edge(0, 1), new Edge(0, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Input(false, pair, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(anchor(READY), node(1, 1, 0, CABLE, READY)), List.of(new Edge(0, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Input(false,
                List.of(anchor(READY), node(1, 0, 0, SPEAKER, CONNECTED)), List.of(new Edge(0, 1))));
        assertThrows(IllegalArgumentException.class, () -> new Input(true,
                List.of(anchor(READY), cable(), node(3, 0, 0, SPEAKER, OFF)), List.of(new Edge(0, 1))));
    }

    private static Input cappedGraph() {
        var nodes = new ArrayList<Node>();
        var edges = new ArrayList<Edge>();
        nodes.add(anchor(OFF));
        // A 64-cable spine and 191 adjacent endpoints, all within radius.
        // Highest priority permission issues near the far end of the input.
        for (int x = 1; x <= 64; x++) {
            edges.add(new Edge(x - 1, x));
            nodes.add(node(x, 0, 0, CABLE, READY));
        }
        for (int x = 1; x <= 64; x++) {
            for (int slot = 0; slot < 3 && nodes.size() < MAX_NODES; slot++) {
                Status status = x >= 60 ? PERMISSION : x >= 50 ? TOO_LARGE : PENDING;
                edges.add(new Edge(x, nodes.size()));
                nodes.add(node(x, slot == 0 ? 1 : slot == 1 ? -1 : 0, slot == 2 ? 1 : 0,
                        SPEAKER, status));
            }
        }
        return new Input(true, nodes, edges);
    }

    private record Row(Issue issue, Action action, Severity severity, Node target) {}

    private static List<Row> rows(Report report, Input input) {
        return report.findings().stream().map(f -> new Row(f.issue(), f.action(), f.severity(),
                f.nodeIndex() < 0 ? null : input.nodes().get(f.nodeIndex()))).toList();
    }

    private static Input shuffle(Input input, Random random) {
        var indexes = new ArrayList<Integer>();
        for (int i = 1; i < input.nodes().size(); i++) indexes.add(i);
        Collections.shuffle(indexes, random);
        indexes.addFirst(0);
        int[] remap = new int[indexes.size()];
        var nodes = new ArrayList<Node>();
        for (int i = 0; i < indexes.size(); i++) {
            remap[indexes.get(i)] = i;
            nodes.add(input.nodes().get(indexes.get(i)));
        }
        var edges = new ArrayList<Edge>();
        for (Edge e : input.edges())
            edges.add(new Edge(Math.min(remap[e.from()], remap[e.to()]), Math.max(remap[e.from()], remap[e.to()])));
        Collections.shuffle(edges, random);
        return new Input(input.truncated(), nodes, edges);
    }

    @Test void capPrioritizesKnownLimitationsAndErrorsAndCountsOnlyVisibleOmittedFindings() {
        var input = cappedGraph();
        assertEquals(MAX_NODES, input.nodes().size());
        assertEquals(MAX_NODES - 1, input.edges().size());
        var report = analyze(Goal.SOUND, input);
        assertTrue(report.truncated());
        assertEquals(MAX_FINDINGS, report.findings().size());
        assertEquals(191 + 2 - MAX_FINDINGS, report.omitted()); // visible endpoints + origin + cap
        assertEquals(Issue.TRUNCATED, report.findings().getFirst().issue());
        assertEquals(-1, report.findings().getFirst().nodeIndex());
        assertEquals(Issue.ANCHOR_OFF, report.findings().get(1).issue());
        assertEquals(0, report.findings().get(1).nodeIndex());
        assertEquals(14, report.findings().stream().filter(f -> f.issue() == Issue.PERMISSION).count());
        for (Finding f : report.findings()) {
            assertTrue(f.nodeIndex() >= -1 && f.nodeIndex() < input.nodes().size());
            if (f.issue() == Issue.PERMISSION) assertEquals(PERMISSION, input.nodes().get(f.nodeIndex()).status());
        }
        // Goal filtering must not count excluded speaker statuses as hidden or omitted image findings.
        var image = analyze(Goal.IMAGE, input);
        assertEquals(List.of(Issue.TRUNCATED, Issue.ANCHOR_OFF), issues(image));
        assertEquals(0, image.omitted());
    }

    @Test void deterministicPriorityAndCoordinateOrderUnderReindexedSnapshotAndEdgeShuffle() {
        var input = cappedGraph();
        var expected = analyze(Goal.SOUND, input);
        var order = rows(expected, input);
        for (int i = 0; i < 80; i++) {
            var shuffled = shuffle(input, new Random(i));
            var actual = analyze(Goal.SOUND, shuffled);
            assertEquals(order, rows(actual, shuffled));
            assertEquals(expected.omitted(), actual.omitted());
        }
        List<Node> priority = order.stream().filter(r -> r.issue() == Issue.PERMISSION).map(Row::target).toList();
        var sorted = priority.stream().sorted(java.util.Comparator.comparingInt(Node::x)
                .thenComparingInt(Node::y).thenComparingInt(Node::z)).toList();
        assertEquals(sorted, priority);
        for (int i = 0; i < 500; i++) assertEquals(expected, analyze(Goal.SOUND, input));
    }

    @Test void denseCardinalGraphCyclesAreBoundedAndDoNotDuplicateFindings() {
        // 8 x 8 x 4 = 256 unique visible points, all cable apart from anchor
        // and one off speaker. Include all cardinal physical edges to create
        // loops; device adjacent to cables only.
        int width = 8, height = 8, depth = 4;
        var nodes = new ArrayList<Node>();
        var edges = new ArrayList<Edge>();
        for (int z = 0; z < depth; z++) for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int i = z * width * height + y * width + x;
            nodes.add(node(x, y, z, i == 0 ? COMPUTER : i == MAX_NODES - 1 ? SPEAKER : CABLE,
                    i == MAX_NODES - 1 ? OFF : READY));
            if (x != 0) edges.add(new Edge(i - 1, i));
            if (y != 0) edges.add(new Edge(i - width, i));
            if (z != 0) edges.add(new Edge(i - width * height, i));
        }
        assertEquals(640, edges.size());
        var input = new Input(false, nodes, edges);
        var report = analyze(Goal.NETWORK, input);
        assertEquals(List.of(new Finding(MAX_NODES - 1, Severity.WARNING, Issue.OFF,
                Action.CHECK_DEVICE_OR_SOURCE_POWER)), report.findings());
        assertEquals(0, report.omitted());
        assertEquals(640, report.visibleEdges());
    }
}
