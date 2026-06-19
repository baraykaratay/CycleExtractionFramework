package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.util.Comparator;
import java.util.List;

// One detected cycle and its three metrics, which are D (cross-domain), C (fan-in), M (magnitude).
record CycleProfile(List<String> nodes, int magnitude, int fanIn, int crossDomain) {
}

// Output of cycle extraction: the cycles found, plus whether a limit stopped the search.
record ExtractionResult(List<List<String>> cycles, boolean hitMaxCycles, boolean hitTimeout) {
}

// A cycle paired with its final ranking position, ready to be written to CSV.
record CycleProfileExport(
        int rank,
        List<String> nodes,
        int magnitude,
        int fanIn,
        int crossDomain
) {
}

// The figures reported in the run-summary CSV files.
record RunStats(
        int totalCyclesFound,
        int exportedCycles,
        boolean hitMaxCycles,
        boolean hitTimeout,
        double extractionSeconds,
        double extractionThroughput
) {
}

// The D (cross-domain), C (fan-in), and M (magnitude) metric values for a cycle.
record CycleMetrics(int crossDomain, int fanIn, int magnitude) {

    // Metrics for the cycle as-is.
    static CycleMetrics forCycleNodes(
            List<String> cycleNodes,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        return CycleMetricsCalculator.computeMetrics(cycleNodes, dependencyGraph, null, null);
    }

    // Metrics for the cycle as if the given edge were removed (used to score break candidates).
    static CycleMetrics forCycleNodesWithoutEdge(
            List<String> cycleNodes,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            String excludedSource,
            String excludedTarget
    ) {
        return CycleMetricsCalculator.computeMetrics(cycleNodes, dependencyGraph, excludedSource, excludedTarget);
    }

    // Orders cycles least severe first: by D, then C, then M.
    static Comparator<CycleMetrics> leastSevereFirst() {
        return Comparator.comparingInt(CycleMetrics::crossDomain)
                .thenComparingInt(CycleMetrics::fanIn)
                .thenComparingInt(CycleMetrics::magnitude);
    }
}
