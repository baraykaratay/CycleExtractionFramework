package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

// Builds the ClassViz subgraph for one cycle: type and package nodes with their edges.
final class ClassVizSubgraphBuilder {

    private ClassVizSubgraphBuilder() {
    }

    // Assembles the subgraph for one cycle: the class nodes plus their package ancestors, the
    // dependency edges between them, the package containment edges, and a few summary statistics.
    static ClassVizSubgraph build(
            CycleProfileExport profile,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        List<String> orderedCyclePath = List.copyOf(profile.nodes());
        Set<String> cycleNodes = new HashSet<>(orderedCyclePath);

        Map<String, Integer> cyclePathOrderByNode = buildCyclePathOrder(orderedCyclePath);
        Map<String, Integer> cyclePathIndexByEdge = buildCyclePathIndexByEdge(orderedCyclePath);

        SortedSet<String> leafPackages = new TreeSet<>();
        for (String qualifiedName : cycleNodes) {
            String pkg = ClassVizNaming.packageName(qualifiedName);
            if (pkg != null) {
                leafPackages.add(pkg);
            }
        }
        SortedSet<String> allPackages = collectPackageHierarchy(leafPackages);

        SortedSet<String> nodeIds = new TreeSet<>();
        nodeIds.addAll(allPackages);
        nodeIds.addAll(cycleNodes);
        int classNodeCount = cycleNodes.size();
        int containerNodeCount = allPackages.size();
        int totalNodeCountRendered = nodeIds.size();

        List<ClassVizEdgeRecord> edges = new ArrayList<>();
        int internalDependencyCount = 0;
        int edgeIndex = 0;
        Map<String, Integer> crossPackagePairCounts = new HashMap<>();
        Map<String, Integer> externalFanInCounts = computeExternalFanIn(cycleNodes, dependencyGraph);

        // record every dependency that stays inside the cycle as a type to type edge
        for (String source : cycleNodes) {
            for (DepEdge depEdge : dependencyGraph.outgoingEdgesOf(source)) {
                String target = dependencyGraph.getEdgeTarget(depEdge);
                if (!cycleNodes.contains(target)) {
                    continue;
                }
                internalDependencyCount++;
                String sourcePkg = ClassVizNaming.packageName(source);
                String targetPkg = ClassVizNaming.packageName(target);
                boolean crossPackage = sourcePkg != null && targetPkg != null && !sourcePkg.equals(targetPkg);
                String edgeKey = source + "->" + target;

                boolean inCyclePath = cyclePathIndexByEdge.containsKey(edgeKey);
                String label = inCyclePath
                        ? ClassVizConstants.EDGE_CYCLE_PATH
                        : determineCallEdgeLabel(crossPackage);
                edges.add(new ClassVizEdgeRecord(
                        "cycle-" + profile.rank() + "-calls-" + edgeIndex++,
                        source,
                        target,
                        label,
                        crossPackage,
                        inCyclePath,
                        cyclePathIndexByEdge.get(edgeKey),
                        inCyclePath ? ClassVizConstants.CYCLE_PATH_EDGE_WEIGHT : ClassVizConstants.CHORD_EDGE_WEIGHT
                ));

                if (crossPackage) {
                    String packagePair = sourcePkg + " -> " + targetPkg;
                    crossPackagePairCounts.merge(packagePair, 1, Integer::sum);
                }
            }
        }

        // package -> type links so ClassViz can nest each type under its package
        for (String qualifiedName : cycleNodes) {
            String pkg = ClassVizNaming.packageName(qualifiedName);
            if (pkg == null) {
                continue;
            }
            edges.add(new ClassVizEdgeRecord(
                    "contains-" + ClassVizNaming.slug(pkg) + "-" + ClassVizNaming.slug(qualifiedName),
                    pkg,
                    qualifiedName,
                    ClassVizConstants.EDGE_CONTAINS,
                    false,
                    false,
                    null,
                    ClassVizConstants.CHORD_EDGE_WEIGHT
            ));
        }

        // parent package -> child package links to build the package tree
        for (String pkg : allPackages) {
            String parentPkg = ClassVizNaming.packageName(pkg);
            if (parentPkg != null && allPackages.contains(parentPkg)) {
                edges.add(new ClassVizEdgeRecord(
                        "contains-" + ClassVizNaming.slug(parentPkg) + "-" + ClassVizNaming.slug(pkg),
                        parentPkg,
                        pkg,
                        ClassVizConstants.EDGE_CONTAINS,
                        false,
                        false,
                        null,
                        ClassVizConstants.CHORD_EDGE_WEIGHT
                ));
            }
        }

        // Summaries for the export: the busiest cross-package pairs and the most depended-on types.
        List<String> topCrossingPackages = topRankedEntries(
                crossPackagePairCounts,
                ClassVizConstants.EXPLANATION_TOP_LIMIT
        );
        List<String> highestFanInNodes = topRankedEntries(
                externalFanInCounts,
                ClassVizConstants.EXPLANATION_TOP_LIMIT
        );

        CycleMetrics baselineSeverity = CycleMetrics.forCycleNodes(orderedCyclePath, dependencyGraph);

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
                edges,
                topCrossingPackages,
                highestFanInNodes,
                baselineSeverity,
                List.of()
        );
    }

    // Expands the leaf packages to include every ancestor package (a.b.c also adds a.b and a).
    private static SortedSet<String> collectPackageHierarchy(Set<String> leafPackages) {
        SortedSet<String> allPackages = new TreeSet<>();
        for (String leafPackage : leafPackages) {
            String current = leafPackage;
            while (current != null && !current.isEmpty()) {
                allPackages.add(current);
                current = ClassVizNaming.packageName(current);
            }
        }
        return allPackages;
    }

    // Maps each node to its position (0-based) along the cycle path.
    private static Map<String, Integer> buildCyclePathOrder(List<String> orderedCyclePath) {
        Map<String, Integer> orderByNode = new HashMap<>();
        for (int i = 0; i < orderedCyclePath.size(); i++) {
            orderByNode.put(orderedCyclePath.get(i), i);
        }
        return orderByNode;
    }

    // Maps each consecutive cycle-path edge ("source->target") to its step index along the loop.
    private static Map<String, Integer> buildCyclePathIndexByEdge(List<String> orderedCyclePath) {
        Map<String, Integer> indexByEdge = new LinkedHashMap<>();
        if (orderedCyclePath.size() < 2) {
            return indexByEdge;
        }
        for (int i = 0; i < orderedCyclePath.size(); i++) {
            String source = orderedCyclePath.get(i);
            String target = orderedCyclePath.get((i + 1) % orderedCyclePath.size()); // last node links back to the first to close the loop
            indexByEdge.put(source + "->" + target, i);
        }
        return indexByEdge;
    }

    // Returns the highest-count entries, formatted as "key (count)", up to the limit.
    private static List<String> topRankedEntries(Map<String, Integer> counts, int limit) {
        return counts.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .limit(limit)
                .map(entry -> entry.getKey() + " (" + entry.getValue() + ")")
                .toList();
    }

    // For each cycle node, counts how many dependencies reach it from classes outside the cycle.
    private static Map<String, Integer> computeExternalFanIn(
            Set<String> cycleNodes,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph
    ) {
        Map<String, Integer> externalFanIn = new LinkedHashMap<>();
        for (String node : cycleNodes) {
            int count = 0;
            for (DepEdge incomingEdge : dependencyGraph.incomingEdgesOf(node)) {
                String source = dependencyGraph.getEdgeSource(incomingEdge);
                if (!cycleNodes.contains(source)) {
                    count++;
                }
            }
            externalFanIn.put(node, count);
        }
        return externalFanIn;
    }

    // Label for a non-cycle-path call edge: cross-package or same-package.
    private static String determineCallEdgeLabel(boolean crossPackage) {
        return crossPackage
                ? ClassVizConstants.EDGE_CALLS_CROSS_PACKAGE
                : ClassVizConstants.EDGE_CALLS_INNER_PACKAGE;
    }
}
