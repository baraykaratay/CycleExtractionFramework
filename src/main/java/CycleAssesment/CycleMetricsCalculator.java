package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Computes the D, C, and M metrics for cycles and wraps them into profiles.
final class CycleMetricsCalculator {

    private CycleMetricsCalculator() {
    }

    // Builds a profile with cycle plus its D/C/M metrics for every cycle.
    static List<CycleProfile> buildCycleProfiles(
            List<List<String>> cycles,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        List<CycleProfile> profiles = new ArrayList<>(cycles.size());
        for (List<String> cycle : cycles) {
            profiles.add(computeProfile(cycle, dependencyGraph));
        }
        return profiles;
    }

    // Computes D, C and M for one cycle. If an edge (excludedSource -> excludedTarget) is
    // given, it is treated as removed, which lets the break ranker test deleting that edge.
    static CycleMetrics computeMetrics(
            List<String> cycleNodes,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            String excludedSource,
            String excludedTarget
    ) {
        Set<String> nodeSet = new HashSet<>(cycleNodes);

        int internalEdges = 0;
        for (String source : nodeSet) {
            for (DepEdge edge : dependencyGraph.outgoingEdgesOf(source)) {
                String target = dependencyGraph.getEdgeTarget(edge);
                if (!nodeSet.contains(target)) {
                    continue;
                }
                if (excludedSource != null
                        && excludedTarget != null
                        && source.equals(excludedSource)
                        && target.equals(excludedTarget)) {
                    continue; // skip the edge being simulated as removed
                }
                internalEdges++;
            }
        }
        int magnitude = internalEdges - nodeSet.size() + 1; // cyclomatic number of the induced subgraph: E - V + 1

        // C counts only edges entering the cycle from classes outside it
        int fanIn = 0;
        for (String node : nodeSet) {
            for (DepEdge incomingEdge : dependencyGraph.incomingEdgesOf(node)) {
                String source = dependencyGraph.getEdgeSource(incomingEdge);
                if (!nodeSet.contains(source)) {
                    fanIn++;
                }
            }
        }

        // D = how many different packages the cycle spans
        Set<String> packages = new HashSet<>();
        for (String className : nodeSet) {
            String pkg = ClassVizNaming.packageName(className);
            if (pkg != null) {
                packages.add(pkg);
            }
        }

        return new CycleMetrics(packages.size(), fanIn, magnitude);
    }

    // Wraps one cycle and its metrics into a CycleProfile.
    private static CycleProfile computeProfile(
            List<String> cycle,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        CycleMetrics metrics = CycleMetrics.forCycleNodes(cycle, dependencyGraph);
        return new CycleProfile(
                List.copyOf(cycle),
                metrics.magnitude(),
                metrics.fanIn(),
                metrics.crossDomain()
        );
    }
}
