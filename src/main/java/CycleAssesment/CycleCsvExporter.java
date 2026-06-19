package CycleAssesment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// Writes the three CSV reports: the ranked cycle list, an overall summary, and a diverse sample.
final class CycleCsvExporter {

    private CycleCsvExporter() {
    }

    // detailed list of the top ranked cycles, one row each
    static void writeCsv(List<CycleProfile> profiles, String outputCsvPath) {
        List<String> lines = new ArrayList<>();
        lines.add("INTRODUCTION");
        lines.add("Ranked cyclic dependencies found in the analyzed code. D = packages spanned, C = external fan-in, M = internal magnitude. Sorted by D, then C, then M.");
        lines.add("");
        lines.add("RESULTS");
        lines.add("rank,cross_domain_D,fan_in_C,magnitude_M,node_count,nodes");
        int rank = 1;
        for (CycleProfile profile : profiles) {
            String nodesJoined = String.join(" | ", profile.nodes());
            lines.add(rank++ + ","
                    + profile.crossDomain() + ","
                    + profile.fanIn() + ","
                    + profile.magnitude() + ","
                    + profile.nodes().size() + ","
                    + nodesJoined);
        }

        try {
            Files.write(Path.of(outputCsvPath), lines);
            System.out.println("CSV exported: " + outputCsvPath);
        } catch (IOException exception) {
            throw new RuntimeException("Failed to export CSV to: " + outputCsvPath, exception);
        }
    }

    // overview of all cycles: totals and the largest D/C/M values that exist.
    static void writeSummaryCsv(List<CycleProfile> allProfiles, int exportedCount, String outputCsvPath) {
        int totalCyclesFound = allProfiles.size();
        double avgNodeCount = 0.0;
        int maxD = 0;
        int maxC = 0;
        int maxM = 0;

        // single pass over all cycles for the average size and the largest D, C, and M
        if (!allProfiles.isEmpty()) {
            long nodeSum = 0L;
            for (CycleProfile profile : allProfiles) {
                nodeSum += profile.nodes().size();
                if (profile.crossDomain() > maxD) {
                    maxD = profile.crossDomain();
                }
                if (profile.fanIn() > maxC) {
                    maxC = profile.fanIn();
                }
                if (profile.magnitude() > maxM) {
                    maxM = profile.magnitude();
                }
            }
            avgNodeCount = nodeSum / (double) totalCyclesFound;
        }

        String summaryPath = deriveSummaryCsvPath(outputCsvPath);
        List<String> lines = new ArrayList<>();
        lines.add("INTRODUCTION");
        lines.add("Overall cycle statistics for the analyzed code.");
        lines.add("");
        lines.add("METHOD_NOTE");
        lines.add("Cycles are ranked by D, then C, then M.");
        lines.add("");
        lines.add("RESULTS");
        lines.add("metric,value,definition,interpretation");
        lines.add("total_cycles_found," + totalCyclesFound
                + ",Number of cyclic dependencies found during extraction."
                + ",Indicates how common cyclic dependencies are in the source code.");
        lines.add("exported_cycles," + exportedCount
                + ",Number of highest priority cycles written to the CSV."
                + ",Indicates how many cycles were included in the CSV report.");
        lines.add("avg_node_count," + String.format("%.3f", avgNodeCount)
                + ",Mean number of participating types per detected cycle."
                + ",Higher values mean cycles tend to involve more classes and them being usually harder to refactor.");
        lines.add("max_cross_domain_D," + maxD
                + ",Maximum number of distinct packages represented within any single cycle."
                + ",Highlights the widest package spanning cycle found in the codebase.");
        lines.add("max_fan_in_C," + maxC
                + ",Maximum count of incoming dependencies from the outside cycle nodes."
                + ",Highlights the most dependent cycle on external dependencies.");
        lines.add("max_magnitude_M," + maxM
                + ",Maximum internal cycle magnitude computed."
                + ",Highlights the most internally dense cycle.");

        try {
            Files.write(Path.of(summaryPath), lines);
            System.out.println("Summary CSV exported: " + summaryPath);
        } catch (IOException exception) {
            throw new RuntimeException("Failed to export summary CSV to: " + summaryPath, exception);
        }
    }

    // sample spread across small, medium and large cycles
    static void writeDiversityCsv(List<CycleProfile> allProfiles, int exportedCount, String outputCsvPath) {
        if (allProfiles.isEmpty() || exportedCount <= 0) {
            return;
        }

        DiversitySelection diversitySelection = CycleDiversitySampler.selectDiverseIndexes(allProfiles, exportedCount);

        String diversityPath = deriveDiversityCsvPath(outputCsvPath);
        List<String> lines = new ArrayList<>();
        lines.add("INTRODUCTION");
        lines.add("Sample of cycles across small, medium and large sizes.");
        lines.add("");
        lines.add("METHOD_NOTE");
        lines.add("Picks about one third from each size band. In each band the first pick is the highest-ranked cycle, then each next pick shares as few classes as possible with the cycles already picked. original_rank = position in the global D/C/M ranking; diversified_rank = row order in this file.");
        lines.add("");
        lines.add("RESULTS");
        lines.add("diversified_rank,original_rank,size_class,cross_domain_D,fan_in_C,magnitude_M,node_count,nodes");

        int diversifiedRank = 1;
        for (int index : diversitySelection.selectedIndexes()) {
            CycleProfile profile = allProfiles.get(index);
            int nodeCount = profile.nodes().size();
            String sizeClass = CycleDiversitySampler.classifySize(
                    nodeCount,
                    diversitySelection.lowerThreshold(),
                    diversitySelection.upperThreshold()
            );
            String nodesJoined = String.join(" | ", profile.nodes());
            lines.add(diversifiedRank++ + ","
                    + (index + 1) + ","
                    + sizeClass + ","
                    + profile.crossDomain() + ","
                    + profile.fanIn() + ","
                    + profile.magnitude() + ","
                    + nodeCount + ","
                    + nodesJoined);
        }

        try {
            Files.write(Path.of(diversityPath), lines);
            System.out.println("Diversity CSV exported: " + diversityPath
                    + " (node counts " + diversitySelection.minNodeCount()
                    + "-" + diversitySelection.maxNodeCount()
                    + "; range thirds: small<=" + diversitySelection.lowerThreshold()
                    + ", medium<=" + diversitySelection.upperThreshold()
                    + ", large>" + diversitySelection.upperThreshold()
                    + "; pool sizes: small=" + diversitySelection.smallPoolSize()
                    + ", medium=" + diversitySelection.mediumPoolSize()
                    + ", large=" + diversitySelection.largePoolSize() + ")");
        } catch (IOException exception) {
            throw new RuntimeException("Failed to export diversity CSV to: " + diversityPath, exception);
        }
    }

    // Sibling path for the diversity file, e.g. cycle-profiles.csv -> cycle-profiles-diversity.csv.
    private static String deriveDiversityCsvPath(String outputCsvPath) {
        int dotIndex = outputCsvPath.lastIndexOf('.');
        if (dotIndex > 0) {
            return outputCsvPath.substring(0, dotIndex) + "-diversity.csv";
        }
        return outputCsvPath + "-diversity.csv";
    }

    // Sibling path for the summary file, e.g. cycle-profiles.csv -> cycle-profiles-summary.csv.
    private static String deriveSummaryCsvPath(String outputCsvPath) {
        int dotIndex = outputCsvPath.lastIndexOf('.');
        if (dotIndex > 0) {
            return outputCsvPath.substring(0, dotIndex) + "-summary.csv";
        }
        return outputCsvPath + "-summary.csv";
    }
}
