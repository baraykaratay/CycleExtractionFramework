package CycleAssesment;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedSet;

// Serialises a subgraph to the ClassViz JSON format by hand to keep the exact field
// order ClassViz expects (no JSON library involved).
final class ClassVizJsonWriter {

    private ClassVizJsonWriter() {
    }

    // Builds the whole ClassViz document: a "properties" block (cycle metrics and metadata)
    // followed by "elements" (the package and class nodes, then the edges between them).
    static String toJson(ClassVizSubgraph subgraph, ClassVizExportMetadata metadata) {
        CycleProfileExport profile = subgraph.profile();
        List<String> orderedCyclePath = subgraph.orderedCyclePath();
        SortedSet<String> leafPackages = subgraph.leafPackages();
        SortedSet<String> allPackages = subgraph.allPackages();
        SortedSet<String> nodeIds = subgraph.nodeIds();
        List<ClassVizEdgeRecord> edges = subgraph.edges();
        List<ClassVizBreakCandidate> breakCandidates = subgraph.breakCandidates();

        StringBuilder json = new StringBuilder(8192);
        json.append("{\n");
        json.append("  \"properties\": {\n");
        json.append("    \"schemaVersion\": \"1.0.0\",\n");
        json.append("    \"title\": ").append(jsonString(panelTitle(metadata))).append(",\n");
        json.append("    \"source\": ").append(jsonString("CycleExtractionFramework")).append(",\n");
        appendExportMetadata(json, metadata, breakCandidates);
        json.append("    \"crossDomainD\": ").append(profile.crossDomain()).append(",\n");
        json.append("    \"fanInC\": ").append(profile.fanIn()).append(",\n");
        json.append("    \"magnitudeM\": ").append(profile.magnitude()).append(",\n");
        json.append("    \"nodeCount\": ").append(subgraph.classNodeCount()).append(",\n");
        json.append("    \"classNodeCount\": ").append(subgraph.classNodeCount()).append(",\n");
        json.append("    \"containerNodeCount\": ").append(subgraph.containerNodeCount()).append(",\n");
        json.append("    \"totalNodeCountRendered\": ").append(subgraph.totalNodeCountRendered()).append(",\n");
        json.append("    \"packageCount\": ").append(leafPackages.size()).append(",\n");
        json.append("    \"packagesInCycle\": ").append(jsonStringArray(leafPackages)).append(",\n");
        json.append("    \"cyclePath\": ").append(jsonStringArray(orderedCyclePath)).append(",\n");
        json.append("    \"cyclePathLength\": ").append(orderedCyclePath.size()).append(",\n");
        json.append("    \"cyclePathEdgeCount\": ").append(subgraph.cyclePathIndexByEdge().size()).append(",\n");
        json.append("    \"internalDependencyCount\": ").append(subgraph.internalDependencyCount()).append(",\n");
        json.append("    \"topCrossingPackages\": ").append(jsonStringArray(subgraph.topCrossingPackages())).append(",\n");
        json.append("    \"highestFanInNodes\": ").append(jsonStringArray(subgraph.highestFanInNodes())).append(",\n");
        json.append("    \"baselineSeverity\": ").append(severityJson(subgraph.baselineSeverity())).append(",\n");
        json.append("    \"breakCandidates\": ").append(appendBreakCandidatesJson(subgraph.breakCandidates())).append(",\n");
        json.append("    \"breakCandidateRankingNote\": ").append(jsonString(
                "Top 3 cycle_path edges whose deletion leaves the lowest remaining severity (D, then C, then M). "
                        + "Same types remain; one cycle_path dependency is removed from the internal subgraph."
        )).append(",\n");
        json.append("    \"visualizationHint\": ").append(jsonString(
                "Cycle loop: Edges tab -> enable cycle_path only (arrows show dependency direction along the loop). "
                        + "Break suggestions: enable break_rank_1, break_rank_2, or break_rank_3 one at a time."
        )).append(",\n");
        json.append("    \"cyclePathStepLabelLegend\": ").append(jsonString(
                cyclePathStepLabelLegend(orderedCyclePath.size())
        )).append("\n");
        json.append("  },\n");
        json.append("  \"elements\": {\n");
        json.append("    \"nodes\": [\n");

        // each id is either a package (container node) or a class (structure node)
        List<String> sortedNodeIds = new ArrayList<>(nodeIds);
        for (int i = 0; i < sortedNodeIds.size(); i++) {
            if (i > 0) {
                json.append(",\n");
            }
            String nodeId = sortedNodeIds.get(i);
            if (allPackages.contains(nodeId)) {
                appendPackageNode(json, nodeId);
            } else {
                appendClassNode(json, nodeId, subgraph.cyclePathOrderByNode().get(nodeId));
            }
        }

        json.append("\n    ],\n");
        json.append("    \"edges\": [\n");
        for (int i = 0; i < edges.size(); i++) {
            if (i > 0) {
                json.append(",\n");
            }
            appendEdge(json, edges.get(i));
        }
        json.append("\n    ]\n");
        json.append("  }\n");
        json.append("}\n");
        return json.toString();
    }

    // Writes a class node ("Structure"), including its position on the cycle path and its package when present.
    private static void appendClassNode(
            StringBuilder json,
            String qualifiedName,
            Integer cyclePathOrder
    ) {
        String simple = ClassVizNaming.simpleName(qualifiedName);
        String pkg = ClassVizNaming.packageName(qualifiedName);
        json.append("      {\n");
        json.append("        \"data\": {\n");
        json.append("          \"id\": ").append(jsonString(qualifiedName)).append(",\n");
        json.append("          \"labels\": [\"Structure\"],\n");
        json.append("          \"properties\": {\n");
        json.append("            \"qualifiedName\": ").append(jsonString(qualifiedName)).append(",\n");
        json.append("            \"simpleName\": ").append(jsonString(simple)).append(",\n");
        json.append("            \"name\": ").append(jsonString(simple)).append(",\n");
        json.append("            \"kind\": \"class\",\n");
        json.append("            \"metaSrc\": \"cycle-extraction\",\n");
        json.append("            \"inCycle\": true,\n");
        json.append("            \"onCyclePath\": true");
        if (cyclePathOrder != null) {
            json.append(",\n");
            json.append("            \"cyclePathOrder\": ").append(cyclePathOrder);
        }
        if (pkg != null) {
            json.append(",\n");
            json.append("            \"package\": ").append(jsonString(pkg));
        }
        json.append("\n          }\n");
        json.append("        }\n");
        json.append("      }");
    }

    // Writes a package node ("Container"), linking it to its parent package when present.
    private static void appendPackageNode(StringBuilder json, String packageQualifiedName) {
        String simple = ClassVizNaming.simpleName(packageQualifiedName);
        String parentPkg = ClassVizNaming.packageName(packageQualifiedName);
        json.append("      {\n");
        json.append("        \"data\": {\n");
        json.append("          \"id\": ").append(jsonString(packageQualifiedName)).append(",\n");
        json.append("          \"labels\": [\"Container\"],\n");
        json.append("          \"properties\": {\n");
        json.append("            \"qualifiedName\": ").append(jsonString(packageQualifiedName)).append(",\n");
        json.append("            \"simpleName\": ").append(jsonString(simple)).append(",\n");
        json.append("            \"name\": ").append(jsonString(simple)).append(",\n");
        json.append("            \"kind\": \"package\",\n");
        json.append("            \"metaSrc\": \"cycle-extraction\"");
        if (parentPkg != null) {
            json.append(",\n");
            json.append("            \"parentPackage\": ").append(jsonString(parentPkg));
        }
        json.append("\n          }\n");
        json.append("        }\n");
        json.append("      }");
    }

    // Writes one edge with its label, cross-package and cycle-path flags, weight, and any arrow styling.
    private static void appendEdge(StringBuilder json, ClassVizEdgeRecord edge) {
        json.append("      {\n");
        json.append("        \"data\": {\n");
        json.append("          \"id\": ").append(jsonString(edge.id())).append(",\n");
        json.append("          \"source\": ").append(jsonString(edge.source())).append(",\n");
        json.append("          \"target\": ").append(jsonString(edge.target())).append(",\n");
        json.append("          \"label\": ").append(jsonString(edge.label())).append(",\n");
        json.append("          \"properties\": {\n");
        json.append("            \"metaSrc\": \"cycle-extraction\",\n");
        json.append("            \"crossPackage\": ").append(edge.crossPackage()).append(",\n");
        json.append("            \"inCyclePath\": ").append(edge.inCyclePath()).append(",\n");
        if (edge.cyclePathIndex() != null) {
            json.append("            \"cyclePathIndex\": ").append(edge.cyclePathIndex()).append(",\n");
        }
        json.append("            \"weight\": ").append(edge.weight());
        appendDirectedEdgeStyle(json, edge);
        json.append("\n          }\n");
        json.append("        }\n");
        json.append("      }");
    }

    // Only cycle-path and break-suggestion edges get arrow styling; everything else stays plain.
    // cycle_path edges get the loop arrow; break_rank_1/2/3 edges get their own colour.
    private static void appendDirectedEdgeStyle(StringBuilder json, ClassVizEdgeRecord edge) {
        if (!edge.inCyclePath()) {
            return;
        }
        String label = edge.label();

        if (ClassVizConstants.EDGE_CYCLE_PATH.equals(label)) {
            json.append(",\n");
            json.append("            \"directed\": true,\n");
            json.append("            \"targetArrowShape\": ")
                    .append(jsonString(ClassVizConstants.ARROW_SHAPE_TRIANGLE)).append(",\n");
            json.append("            \"targetArrowFill\": ")
                    .append(jsonString(ClassVizConstants.ARROW_FILL_FILLED)).append(",\n");
            json.append("            \"targetArrowColor\": ")
                    .append(jsonString(ClassVizConstants.CYCLE_PATH_ARROW_COLOR));
            if (edge.cyclePathIndex() != null) {
                json.append(",\n");
                json.append("            \"stepLabel\": ")
                        .append(jsonString(String.valueOf(edge.cyclePathIndex() + 1)));
            }
            return;
        }

        String lineColor;
        String arrowColor;
        double arrowScale;

        if (ClassVizConstants.EDGE_BREAK_RANK_1.equals(label)) {
            lineColor = ClassVizConstants.BREAK_RANK_1_COLOR;
            arrowColor = ClassVizConstants.BREAK_RANK_1_COLOR;
            arrowScale = ClassVizConstants.BREAK_RANK_ARROW_SCALE;
        } else if (ClassVizConstants.EDGE_BREAK_RANK_2.equals(label)) {
            lineColor = ClassVizConstants.BREAK_RANK_2_COLOR;
            arrowColor = ClassVizConstants.BREAK_RANK_2_COLOR;
            arrowScale = ClassVizConstants.BREAK_RANK_ARROW_SCALE;
        } else if (ClassVizConstants.EDGE_BREAK_RANK_3.equals(label)) {
            lineColor = ClassVizConstants.BREAK_RANK_3_COLOR;
            arrowColor = ClassVizConstants.BREAK_RANK_3_COLOR;
            arrowScale = ClassVizConstants.BREAK_RANK_ARROW_SCALE;
        } else {
            return;
        }

        json.append(",\n");
        json.append("            \"directed\": true,\n");
        json.append("            \"targetArrowShape\": ")
                .append(jsonString(ClassVizConstants.ARROW_SHAPE_TRIANGLE)).append(",\n");
        json.append("            \"targetArrowFill\": ")
                .append(jsonString(ClassVizConstants.ARROW_FILL_FILLED)).append(",\n");
        json.append("            \"lineColor\": ").append(jsonString(lineColor)).append(",\n");
        json.append("            \"targetArrowColor\": ").append(jsonString(arrowColor)).append(",\n");
        json.append("            \"arrowScale\": ").append(arrowScale);
    }

    // Builds the breakCandidates array as a compact one-line JSON string.
    private static String appendBreakCandidatesJson(List<ClassVizBreakCandidate> breakCandidates) {
        StringBuilder json = new StringBuilder();
        json.append('[');
        for (int i = 0; i < breakCandidates.size(); i++) {
            if (i > 0) {
                json.append(", ");
            }
            ClassVizBreakCandidate candidate = breakCandidates.get(i);
            json.append('{');
            json.append("\"rank\": ").append(candidate.rank()).append(", ");
            json.append("\"source\": ").append(jsonString(candidate.source())).append(", ");
            json.append("\"target\": ").append(jsonString(candidate.target())).append(", ");
            json.append("\"sourceSimpleName\": ").append(jsonString(ClassVizNaming.simpleName(candidate.source()))).append(", ");
            json.append("\"targetSimpleName\": ").append(jsonString(ClassVizNaming.simpleName(candidate.target()))).append(", ");
            json.append("\"cyclePathIndex\": ").append(candidate.cyclePathIndex()).append(", ");
            json.append("\"crossPackage\": ").append(candidate.crossPackage()).append(", ");
            json.append("\"breakEdgeLabel\": ").append(jsonString(candidate.breakEdgeLabel())).append(", ");
            json.append("\"baselineSeverity\": ").append(severityJson(candidate.baselineSeverity())).append(", ");
            json.append("\"remainingSeverity\": ").append(severityJson(candidate.remainingSeverity())).append(", ");
            json.append("\"description\": ").append(jsonString(candidate.description()));
            json.append('}');
        }
        json.append(']');
        return json.toString();
    }

    // Formats a D/C/M severity triple as a small JSON object.
    private static String severityJson(CycleMetrics severity) {
        return "{\"crossDomainD\": " + severity.crossDomain()
                + ", \"fanInC\": " + severity.fanIn()
                + ", \"magnitudeM\": " + severity.magnitude() + "}";
    }

    // Formats a list of strings as a JSON array.
    private static String jsonStringArray(List<String> values) {
        StringBuilder json = new StringBuilder();
        json.append('[');
        int index = 0;
        for (String value : values) {
            if (index++ > 0) {
                json.append(", ");
            }
            json.append(jsonString(value));
        }
        json.append(']');
        return json.toString();
    }

    // Same as above for a sorted set, which keeps the values in their natural order.
    private static String jsonStringArray(SortedSet<String> values) {
        StringBuilder json = new StringBuilder();
        json.append('[');
        int index = 0;
        for (String value : values) {
            if (index++ > 0) {
                json.append(", ");
            }
            json.append(jsonString(value));
        }
        json.append(']');
        return json.toString();
    }

    // Writes the export metadata fields: ranking position, size bands, metric glossary, and short summaries.
    private static void appendExportMetadata(
            StringBuilder json,
            ClassVizExportMetadata metadata,
            List<ClassVizBreakCandidate> breakCandidates
    ) {
        json.append("    \"exportKind\": ").append(jsonString(metadata.exportKind())).append(",\n");
        json.append("    \"globalRank\": ").append(metadata.globalRank()).append(",\n");
        json.append("    \"exportSetRank\": ").append(metadata.exportSetRank()).append(",\n");
        json.append("    \"exportSetSize\": ").append(metadata.exportSetSize()).append(",\n");
        if (metadata.diversifiedRank() != null) {
            json.append("    \"diversifiedRank\": ").append(metadata.diversifiedRank()).append(",\n");
        }
        json.append("    \"totalCyclesExtracted\": ").append(metadata.totalCyclesExtracted()).append(",\n");
        json.append("    \"sizeClass\": ").append(jsonString(metadata.sizeClass())).append(",\n");
        json.append("    \"sizeBandLower\": ").append(metadata.sizeBandLower()).append(",\n");
        json.append("    \"sizeBandUpper\": ").append(metadata.sizeBandUpper()).append(",\n");
        json.append("    \"sizeBandMin\": ").append(metadata.sizeBandMin()).append(",\n");
        json.append("    \"sizeBandMax\": ").append(metadata.sizeBandMax()).append(",\n");
        json.append("    \"rankingRule\": ").append(jsonString("Sorted by D, then C, then M.")).append(",\n");
        json.append("    \"metricGlossaryD\": ").append(jsonString("Packages spanned by the cycle.")).append(",\n");
        json.append("    \"metricGlossaryC\": ").append(jsonString("External fan-in into cycle classes.")).append(",\n");
        json.append("    \"metricGlossaryM\": ").append(jsonString("Internal tangling (edges − nodes + 1).")).append(",\n");
        json.append("    \"sizeBandSummary\": ").append(jsonString(sizeBandSummary(metadata))).append(",\n");
        json.append("    \"severitySnapshot\": ").append(jsonString(severitySnapshot(metadata))).append(",\n");
        String breakImpact = breakImpactSummary(breakCandidates);
        if (breakImpact != null) {
            json.append("    \"breakImpactSummary\": ").append(jsonString(breakImpact)).append(",\n");
        }
        if ("diverse".equals(metadata.exportKind())) {
            json.append("    \"diverseSetLegend\": ").append(jsonString(
                    "These cycles compare different scales, not the top cycles by severity."
            )).append(",\n");
        }
    }

    // Title shown on the ClassViz panel for this cycle.
    private static String panelTitle(ClassVizExportMetadata metadata) {
        if ("diverse".equals(metadata.exportKind())) {
            return "Diverse sample #" + metadata.diversifiedRank();
        }
        return "Ranked cycle #" + metadata.exportSetRank();
    }

    // Plain-text description of the small / medium / large node-count bands.
    private static String sizeBandSummary(ClassVizExportMetadata metadata) {
        int lower = metadata.sizeBandLower();
        int upper = metadata.sizeBandUpper();
        if (upper <= lower && lower == 0) {
            return "Size bands unavailable.";
        }
        return "Small ≤ " + lower + " classes, Medium " + (lower + 1) + "–" + upper + ", Large > " + upper;
    }

    // One line describing where this cycle sits in the overall ranking.
    private static String severitySnapshot(ClassVizExportMetadata metadata) {
        if ("diverse".equals(metadata.exportKind())) {
            return "Originally #" + metadata.globalRank() + " in D/C/M ordering; "
                    + "diverse pick #" + metadata.diversifiedRank() + " of " + metadata.exportSetSize() + ".";
        }
        if (metadata.exportSetRank() == 1) {
            return "Highest severity in this export set.";
        }
        return "#" + metadata.exportSetRank() + " of top " + metadata.exportSetSize() + " exported cycles.";
    }

    // One-line headline for the top break candidate (null when there are none).
    private static String breakImpactSummary(List<ClassVizBreakCandidate> breakCandidates) {
        if (breakCandidates == null || breakCandidates.isEmpty()) {
            return null;
        }
        // report the best break by the first metric it actually reduces (D, then C, then M)
        ClassVizBreakCandidate candidate = breakCandidates.get(0);
        CycleMetrics baseline = candidate.baselineSeverity();
        CycleMetrics remaining = candidate.remainingSeverity();
        String edge = ClassVizNaming.simpleName(candidate.source())
                + " → " + ClassVizNaming.simpleName(candidate.target());

        if (baseline.crossDomain() != remaining.crossDomain()) {
            int delta = baseline.crossDomain() - remaining.crossDomain();
            return "Removing " + edge + " drops D by " + delta
                    + " (" + baseline.crossDomain() + " → " + remaining.crossDomain() + ").";
        }
        if (baseline.fanIn() != remaining.fanIn()) {
            int delta = baseline.fanIn() - remaining.fanIn();
            return "Removing " + edge + " drops C by " + delta
                    + " (" + baseline.fanIn() + " → " + remaining.fanIn() + ").";
        }
        if (baseline.magnitude() != remaining.magnitude()) {
            int delta = baseline.magnitude() - remaining.magnitude();
            return "Removing " + edge + " drops M by " + delta
                    + " (" + baseline.magnitude() + " → " + remaining.magnitude() + ").";
        }
        return "Removing " + edge + " leaves severity unchanged.";
    }

    // Explains what the per-edge step numbers shown on the cycle path mean.
    private static String cyclePathStepLabelLegend(int cyclePathLength) {
        return "Edge numbers = step order on the cycle (1…" + cyclePathLength + ").";
    }

    // Minimal JSON string escaping: quotes, backslash, and control characters.
    private static String jsonString(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        escaped.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\' -> escaped.append("\\\\");
                case '"' -> escaped.append("\\\"");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) ch));
                    } else {
                        escaped.append(ch);
                    }
                }
            }
        }
        escaped.append('"');
        return escaped.toString();
    }
}
