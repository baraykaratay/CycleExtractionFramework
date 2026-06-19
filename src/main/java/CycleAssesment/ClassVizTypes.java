package CycleAssesment;

import java.util.List;
import java.util.Map;
import java.util.SortedSet;

// One edge in the exported graph: its endpoints, label, flags, and render weight.
record ClassVizEdgeRecord(
        String id,
        String source,
        String target,
        String label,
        boolean crossPackage,
        boolean inCyclePath,
        Integer cyclePathIndex,
        int weight
) {
}

// All data for one cycle's ClassViz graph: nodes, edges, metrics, and summaries.
record ClassVizSubgraph(
        CycleProfileExport profile,
        List<String> orderedCyclePath,
        SortedSet<String> leafPackages,
        SortedSet<String> allPackages,
        SortedSet<String> nodeIds,
        Map<String, Integer> cyclePathOrderByNode,
        Map<String, Integer> cyclePathIndexByEdge,
        int classNodeCount,
        int containerNodeCount,
        int totalNodeCountRendered,
        int internalDependencyCount,
        List<ClassVizEdgeRecord> edges,
        List<String> topCrossingPackages,
        List<String> highestFanInNodes,
        CycleMetrics baselineSeverity,
        List<ClassVizBreakCandidate> breakCandidates
) {
    // Returns a copy with the break candidates and their highlight edges filled in.
    ClassVizSubgraph withBreakCandidates(List<ClassVizBreakCandidate> candidates, List<ClassVizEdgeRecord> allEdges) {
        return new ClassVizSubgraph(
                profile,
                orderedCyclePath,
                leafPackages,
                allPackages,
                nodeIds,
                cyclePathOrderByNode,
                cyclePathIndexByEdge,
                classNodeCount,
                containerNodeCount,
                totalNodeCountRendered,
                internalDependencyCount,
                allEdges,
                topCrossingPackages,
                highestFanInNodes,
                baselineSeverity,
                candidates
        );
    }
}

// A cycle-path edge together with the cycle's severity if that edge were removed (used when ranking breaks).
record ClassVizEdgeImpact(
        String source,
        String target,
        int cyclePathIndex,
        boolean crossPackage,
        CycleMetrics afterSeverity
) {
}

// A suggested edge to cut, with its before and after severity and a human-readable description.
record ClassVizBreakCandidate(
        int rank,
        String source,
        String target,
        int cyclePathIndex,
        boolean crossPackage,
        CycleMetrics baselineSeverity,
        CycleMetrics remainingSeverity,
        String breakEdgeLabel,
        String description
) {
}
