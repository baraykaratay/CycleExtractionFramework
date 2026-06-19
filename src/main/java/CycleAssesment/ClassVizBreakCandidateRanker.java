package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// For one cycle, simulates removing each cycle path edge and ranks the edges whose
// removal leaves the least remaining severity.
final class ClassVizBreakCandidateRanker {

    private ClassVizBreakCandidateRanker() {
    }

    // Returns a copy of the subgraph with the ranked break candidates and their highlight edges added.
    static ClassVizSubgraph enrichWithBreakCandidates(
            ClassVizSubgraph subgraph,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        List<ClassVizBreakCandidate> breakCandidates = rankCyclePathBreakCandidates(
                subgraph.orderedCyclePath(),
                subgraph.cyclePathIndexByEdge(),
                dependencyGraph,
                subgraph.baselineSeverity()
        );

        List<ClassVizEdgeRecord> allEdges = new ArrayList<>(subgraph.edges());
        appendBreakHighlightEdges(allEdges, breakCandidates, subgraph.profile().rank());

        return subgraph.withBreakCandidates(breakCandidates, allEdges);
    }

    private static List<ClassVizBreakCandidate> rankCyclePathBreakCandidates(
            List<String> orderedCyclePath,
            Map<String, Integer> cyclePathIndexByEdge,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            CycleMetrics baselineSeverity
    ) {
        List<ClassVizEdgeImpact> impacts = new ArrayList<>(cyclePathIndexByEdge.size());

        // for each edge on the cycle path, measure how severe the cycle still is once that edge is removed
        for (Map.Entry<String, Integer> entry : cyclePathIndexByEdge.entrySet()) {
            String[] parts = entry.getKey().split("->", 2); // edge keys look like "source->target"
            String source = parts[0];
            String target = parts[1];

            CycleMetrics afterSeverity = CycleMetrics.forCycleNodesWithoutEdge(
                    orderedCyclePath,
                    dependencyGraph,
                    source,
                    target
            );
            boolean crossPackage = isCrossPackage(source, target);
            impacts.add(new ClassVizEdgeImpact(
                    source,
                    target,
                    entry.getValue(),
                    crossPackage,
                    afterSeverity
            ));
        }

        // Sort so the best edge to break comes first. Compare by, in order:
        // 1. the severity left after removing the edge (less is better),
        // 2. whether it crosses packages (cross-package preferred),
        // 3. its position on the cycle path (earlier first, so the order is the same every run).
        impacts.sort(Comparator.comparing(ClassVizEdgeImpact::afterSeverity, CycleMetrics.leastSevereFirst())
                .thenComparing(ClassVizEdgeImpact::crossPackage, Comparator.reverseOrder())
                .thenComparingInt(ClassVizEdgeImpact::cyclePathIndex));

        // take the top distinct edges in that order, up to the limit (3)
        List<ClassVizBreakCandidate> candidates = new ArrayList<>(ClassVizConstants.BREAK_CANDIDATE_LIMIT);
        Set<String> chosen = new HashSet<>();
        for (ClassVizEdgeImpact impact : impacts) {
            String edgeKey = impact.source() + "->" + impact.target();
            if (!chosen.add(edgeKey)) {
                continue;
            }
            int rank = candidates.size() + 1;
            candidates.add(new ClassVizBreakCandidate(
                    rank,
                    impact.source(),
                    impact.target(),
                    impact.cyclePathIndex(),
                    impact.crossPackage(),
                    baselineSeverity,
                    impact.afterSeverity(),
                    breakRankEdgeLabel(rank),
                    buildBreakDescription(impact, rank, baselineSeverity)
            ));
            if (candidates.size() >= ClassVizConstants.BREAK_CANDIDATE_LIMIT) {
                break;
            }
        }
        return candidates;
    }

    // Adds one highlight edge per break candidate so ClassViz can show the suggested cuts.
    private static void appendBreakHighlightEdges(
            List<ClassVizEdgeRecord> edges,
            List<ClassVizBreakCandidate> breakCandidates,
            int profileRank
    ) {
        for (ClassVizBreakCandidate candidate : breakCandidates) {
            edges.add(new ClassVizEdgeRecord(
                    "break-" + profileRank + "-rank-" + candidate.rank(),
                    candidate.source(),
                    candidate.target(),
                    candidate.breakEdgeLabel(),
                    candidate.crossPackage(),
                    true,
                    candidate.cyclePathIndex(),
                    breakRankEdgeWeight(candidate.rank())
            ));
        }
    }

    private static String breakRankEdgeLabel(int rank) {
        return switch (rank) {
            case 1 -> ClassVizConstants.EDGE_BREAK_RANK_1;
            case 2 -> ClassVizConstants.EDGE_BREAK_RANK_2;
            case 3 -> ClassVizConstants.EDGE_BREAK_RANK_3;
            default -> "break_rank_" + rank;
        };
    }

    private static int breakRankEdgeWeight(int rank) {
        return switch (rank) {
            case 1 -> ClassVizConstants.BREAK_RANK_1_EDGE_WEIGHT;
            case 2 -> ClassVizConstants.BREAK_RANK_2_EDGE_WEIGHT;
            case 3 -> ClassVizConstants.BREAK_RANK_3_EDGE_WEIGHT;
            default -> ClassVizConstants.CHORD_EDGE_WEIGHT;
        };
    }

    // Human-readable summary shown for each break candidate in the exported JSON.
    private static String buildBreakDescription(
            ClassVizEdgeImpact impact,
            int rank,
            CycleMetrics baseline
    ) {
        CycleMetrics after = impact.afterSeverity();
        return "Break rank " + rank + ": delete cycle_path edge "
                + ClassVizNaming.simpleName(impact.source()) + " -> " + ClassVizNaming.simpleName(impact.target())
                + ". Remaining severity D=" + after.crossDomain()
                + " C=" + after.fanIn()
                + " M=" + after.magnitude()
                + " (baseline D=" + baseline.crossDomain()
                + " C=" + baseline.fanIn()
                + " M=" + baseline.magnitude() + ").";
    }

    private static boolean isCrossPackage(String source, String target) {
        String sourcePkg = ClassVizNaming.packageName(source);
        String targetPkg = ClassVizNaming.packageName(target);
        return sourcePkg != null && targetPkg != null && !sourcePkg.equals(targetPkg);
    }
}
