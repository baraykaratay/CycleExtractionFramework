package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Bounded DFS enumeration of cycles, capped by count, length, and time.
final class CycleFinder {

    private CycleFinder() {
    }

    // Finds cycles by running a bounded DFS from each vertex, stopping at the cycle, length, or time limit.
    static ExtractionResult findCyclesBounded(
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            int maxCycles,
            Integer maxCycleLength,
            Long timeoutMs
    ) {
        // fixing a vertex order, so each cycle is reported only once, anchored at its lowest index member.
        List<String> orderedVertices = new ArrayList<>(dependencyGraph.vertexSet());
        Collections.sort(orderedVertices);

        Map<String, Integer> vertexIndex = new HashMap<>();
        for (int i = 0; i < orderedVertices.size(); i++) {
            vertexIndex.put(orderedVertices.get(i), i);
        }

        List<List<String>> cycles = new ArrayList<>();
        long extractionStartNanos = System.nanoTime();
        boolean hitTimeout = false;

        // search for cycles anchored at each vertex in turn, until a limit is reached
        for (int startIndex = 0; startIndex < orderedVertices.size() && cycles.size() < maxCycles; startIndex++) {
            if (isTimedOut(extractionStartNanos, timeoutMs)) {
                hitTimeout = true;
                break;
            }
            String start = orderedVertices.get(startIndex);
            Set<String> visited = new HashSet<>();
            List<String> path = new ArrayList<>();
            visited.add(start);
            path.add(start);

            boolean shouldStop = dfsCycles(
                    dependencyGraph,
                    vertexIndex,
                    start,
                    start,
                    startIndex,
                    visited,
                    path,
                    cycles,
                    maxCycles,
                    maxCycleLength,
                    timeoutMs,
                    extractionStartNanos
            );
            if (shouldStop && isTimedOut(extractionStartNanos, timeoutMs)) {
                hitTimeout = true;
                break;
            }
        }
        return new ExtractionResult(
                cycles,
                cycles.size() >= maxCycles,
                hitTimeout
        );
    }

    // Depth-first search from current and also records the path each time it returns to start.
    // Returns true once a global limit (max cycles or timeout) is hit, so callers stop searching.
    private static boolean dfsCycles(
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            Map<String, Integer> vertexIndex,
            String start,
            String current,
            int startIndex,
            Set<String> visited,
            List<String> path,
            List<List<String>> cycles,
            int maxCycles,
            Integer maxCycleLength,
            Long timeoutMs,
            long extractionStartNanos
    ) {
        if (cycles.size() >= maxCycles) {
            return true;
        }
        if (isTimedOut(extractionStartNanos, timeoutMs)) {
            return true;
        }

        for (DepEdge edge : dependencyGraph.outgoingEdgesOf(current)) {
            if (cycles.size() >= maxCycles || isTimedOut(extractionStartNanos, timeoutMs)) {
                return true;
            }

            String next = dependencyGraph.getEdgeTarget(edge);
            Integer nextIndex = vertexIndex.get(next);
            // to not step below the start index, so that a cycle is found only from its smallest member.
            if (nextIndex == null || nextIndex < startIndex) {
                continue;
            }
            if (next.equals(start) && path.size() > 1) { // edge back to start closes a cycle
                cycles.add(List.copyOf(path));
                continue;
            }
            if (visited.contains(next)) {
                continue;
            }
            if (maxCycleLength != null && path.size() >= maxCycleLength) {
                continue;
            }

            visited.add(next);
            path.add(next);
            boolean shouldStop = dfsCycles(
                    dependencyGraph,
                    vertexIndex,
                    start,
                    next,
                    startIndex,
                    visited,
                    path,
                    cycles,
                    maxCycles,
                    maxCycleLength,
                    timeoutMs,
                    extractionStartNanos
            );
            path.remove(path.size() - 1);
            visited.remove(next);
            if (shouldStop) {
                return true;
            }
        }
        return false;
    }

    // True once the optional time budget has run out (always false when no timeout is set).
    private static boolean isTimedOut(long extractionStartNanos, Long timeoutMs) {
        if (timeoutMs == null) {
            return false;
        }
        long elapsedMs = (System.nanoTime() - extractionStartNanos) / 1_000_000;
        return elapsedMs >= timeoutMs;
    }
}
