package ru.custommusic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Read-only advice for one already authorized, visible wired network snapshot.
 * This pure model knows no world, player, absolute position, source identity,
 * access list, stream, file or command. A reported route is not proof of actual
 * playback, reachability outside the snapshot, or a route to the origin computer.
 */
public final class MediaNetworkDiagnostics {
    public static final int MAX_NODES = 256, MAX_EDGES = 768, MAX_RADIUS = 64, MAX_FINDINGS = 16;

    public enum Goal { SOUND, IMAGE, NETWORK }
    public enum Kind { COMPUTER, CABLE, DISPLAY, PROJECTOR, SPEAKER, CINEMA, STORAGE, WEB_DISPLAY }
    public enum Status { READY, OFF, CONNECTED, NO_SOURCE, SELECT_SOURCE, PERMISSION, TOO_LARGE, PENDING }
    public enum Severity { INFO, WARNING, ERROR }

    /** Explicit priority order (lower ordinal first), independent of input traversal order. */
    public enum Issue {
        TRUNCATED, ANCHOR_PENDING, ANCHOR_OFF, PERMISSION, TOO_LARGE, ISOLATED_ANCHOR,
        OFF, SELECT_SOURCE, NO_SOURCE, PENDING, NO_RELEVANT_VISIBLE_DEVICE, NO_VISIBLE_ISSUES
    }

    /** Advisory local UI phrase IDs only; none performs a change or an operation. */
    public enum Action {
        REVIEW_MAP_SCOPE, WAIT_AND_REFRESH, CHECK_POWER, REVIEW_ACCESS, REVIEW_NETWORK_LIMITS,
        CHECK_VISIBLE_LINKS, CHECK_DEVICE_OR_SOURCE_POWER, REVIEW_SOURCE_SELECTION,
        CHECK_VISIBLE_SOURCE, VERIFY_PLAYBACK_SEPARATELY
    }

    public record Node(int x, int y, int z, Kind kind, Status status) {
        public Node {
            if (x < -MAX_RADIUS || x > MAX_RADIUS || y < -MAX_RADIUS || y > MAX_RADIUS
                    || z < -MAX_RADIUS || z > MAX_RADIUS || kind == null || status == null)
                throw invalid();
        }
    }

    /** Canonical undirected edge between two indexes local to the same snapshot. */
    public record Edge(int from, int to) {}

    /** Validate and copy only bounded data; the first node is the origin. */
    public record Input(boolean truncated, List<Node> nodes, List<Edge> edges) {
        public Input {
            if (nodes == null || edges == null || nodes.isEmpty() || nodes.size() > MAX_NODES
                    || edges.size() > MAX_EDGES) throw invalid();
            try {
                nodes = List.copyOf(nodes);
                edges = List.copyOf(edges);
            } catch (NullPointerException malformed) {
                throw invalid();
            }
            validate(nodes, edges);
        }
    }

    /** nodeIndex -1 denotes advice concerning only the visible snapshot as a whole. */
    public record Finding(int nodeIndex, Severity severity, Issue issue, Action action) {}

    /** Omitted counts only visible findings beyond MAX_FINDINGS, never unseen nodes. */
    public record Report(List<Finding> findings, int omitted, int visibleNodes, int visibleEdges, boolean truncated) {
        public Report {
            findings = List.copyOf(findings);
        }

        /** No issue reported for this goal in this visible snapshot, not an actual playback check. */
        public boolean noVisibleIssues() {
            return findings.size() == 1 && findings.getFirst().issue() == Issue.NO_VISIBLE_ISSUES;
        }
    }

    private record Position(int x, int y, int z) {}

    private MediaNetworkDiagnostics() {}

    public static Report analyze(List<Node> nodes, List<Edge> edges, boolean truncated) {
        return analyze(Goal.NETWORK, new Input(truncated, nodes, edges));
    }

    public static Report analyze(Goal goal, Input input) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(input, "input");
        var nodes = input.nodes();
        var findings = new ArrayList<Finding>();
        if (input.truncated()) findings.add(finding(-1, Issue.TRUNCATED));

        var anchor = nodes.getFirst();
        if (anchor.status() == Status.PENDING) {
            // The producer uses this status when the anchor's index is not ready.
            // Do not turn that absence of confirmed topology into wiring advice.
            findings.add(finding(0, Issue.ANCHOR_PENDING));
        } else {
            if (anchor.status() == Status.OFF) findings.add(finding(0, Issue.ANCHOR_OFF));
            if (nodes.size() == 1 && !input.truncated())
                findings.add(finding(0, Issue.ISOLATED_ANCHOR));

            boolean primary = false;
            for (int i = 1; i < nodes.size(); i++) {
                Node node = nodes.get(i);
                primary |= primary(goal, node.kind());
                if (included(goal, node.kind())) {
                    Issue issue = issue(node.status());
                    if (issue != null) findings.add(finding(i, issue));
                }
            }

            // Cinema controls are auxiliary to an image path: they aren't proof
            // of a visible display. No matching device is reported only for a
            // linked, non-truncated view, and refers solely to the visible set.
            if (!primary && !input.truncated() && nodes.size() > 1)
                findings.add(finding(-1, Issue.NO_RELEVANT_VISIBLE_DEVICE));
        }

        if (findings.isEmpty()) findings.add(finding(-1, Issue.NO_VISIBLE_ISSUES));
        findings.sort(Comparator.comparingInt((Finding f) -> f.issue().ordinal())
                .thenComparingInt(f -> f.nodeIndex() < 0 ? Integer.MIN_VALUE : nodes.get(f.nodeIndex()).x())
                .thenComparingInt(f -> f.nodeIndex() < 0 ? Integer.MIN_VALUE : nodes.get(f.nodeIndex()).y())
                .thenComparingInt(f -> f.nodeIndex() < 0 ? Integer.MIN_VALUE : nodes.get(f.nodeIndex()).z()));
        int count = Math.min(MAX_FINDINGS, findings.size());
        return new Report(findings.subList(0, count), findings.size() - count,
                nodes.size(), input.edges().size(), input.truncated());
    }

    private static boolean primary(Goal goal, Kind kind) {
        return switch (goal) {
            case SOUND -> kind == Kind.SPEAKER;
            case IMAGE -> kind == Kind.DISPLAY || kind == Kind.PROJECTOR || kind == Kind.WEB_DISPLAY;
            case NETWORK -> kind != Kind.CABLE;
        };
    }

    private static boolean included(Goal goal, Kind kind) {
        return goal == Goal.NETWORK || primary(goal, kind) || goal == Goal.IMAGE && kind == Kind.CINEMA;
    }

    private static Issue issue(Status status) {
        return switch (status) {
            case READY, CONNECTED -> null;
            case OFF -> Issue.OFF;
            case NO_SOURCE -> Issue.NO_SOURCE;
            case SELECT_SOURCE -> Issue.SELECT_SOURCE;
            case PERMISSION -> Issue.PERMISSION;
            case TOO_LARGE -> Issue.TOO_LARGE;
            case PENDING -> Issue.PENDING;
        };
    }

    private static Finding finding(int node, Issue issue) {
        return switch (issue) {
            case TRUNCATED -> new Finding(node, Severity.WARNING, issue, Action.REVIEW_MAP_SCOPE);
            case ANCHOR_PENDING, PENDING -> new Finding(node, Severity.INFO, issue, Action.WAIT_AND_REFRESH);
            case ANCHOR_OFF -> new Finding(node, Severity.WARNING, issue, Action.CHECK_POWER);
            case PERMISSION -> new Finding(node, Severity.ERROR, issue, Action.REVIEW_ACCESS);
            case TOO_LARGE -> new Finding(node, Severity.ERROR, issue, Action.REVIEW_NETWORK_LIMITS);
            case ISOLATED_ANCHOR, NO_RELEVANT_VISIBLE_DEVICE ->
                    new Finding(node, Severity.WARNING, issue, Action.CHECK_VISIBLE_LINKS);
            case OFF -> new Finding(node, Severity.WARNING, issue, Action.CHECK_DEVICE_OR_SOURCE_POWER);
            case SELECT_SOURCE -> new Finding(node, Severity.WARNING, issue, Action.REVIEW_SOURCE_SELECTION);
            case NO_SOURCE -> new Finding(node, Severity.WARNING, issue, Action.CHECK_VISIBLE_SOURCE);
            case NO_VISIBLE_ISSUES -> new Finding(node, Severity.INFO, issue, Action.VERIFY_PLAYBACK_SEPARATELY);
        };
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid visible wired snapshot");
    }

    /** The same structural/radius/edge/connectivity restrictions as the existing map DTO. */
    private static void validate(List<Node> nodes, List<Edge> edges) {
        if (nodes.isEmpty() || nodes.size() > MAX_NODES || edges.size() > MAX_EDGES) throw invalid();
        Node anchor = nodes.getFirst();
        if (anchor.kind() != Kind.COMPUTER || anchor.x() != 0 || anchor.y() != 0 || anchor.z() != 0
                || anchor.status() != Status.READY && anchor.status() != Status.OFF && anchor.status() != Status.PENDING)
            throw invalid();
        var positions = new HashSet<Position>();
        for (Node node : nodes) if (!positions.add(new Position(node.x(), node.y(), node.z()))) throw invalid();
        var pairs = new HashSet<Edge>();
        // Cardinal same-position links are invalid, unique positions and edges
        // imply at most six neighbours. Fixed rows bound graph storage.
        int[][] neighbours = new int[nodes.size()][6];
        int[] degree = new int[nodes.size()];
        for (Edge edge : edges) {
            int from = edge.from(), to = edge.to();
            if (from < 0 || to >= nodes.size() || from >= to || !pairs.add(edge)) throw invalid();
            var a = nodes.get(from);
            var b = nodes.get(to);
            if (Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z()) != 1
                    || a.kind() != Kind.CABLE && b.kind() != Kind.CABLE
                    || degree[from] >= 6 || degree[to] >= 6) throw invalid();
            neighbours[from][degree[from]++] = to;
            neighbours[to][degree[to]++] = from;
        }
        var seen = new BitSet(nodes.size());
        var queue = new ArrayDeque<Integer>();
        seen.set(0);
        queue.add(0);
        while (!queue.isEmpty()) {
            int at = queue.removeFirst();
            for (int i = 0; i < degree[at]; i++) {
                int next = neighbours[at][i];
                if (!seen.get(next)) {
                    seen.set(next);
                    queue.addLast(next);
                }
            }
        }
        if (seen.cardinality() != nodes.size()) throw invalid();
    }
}
