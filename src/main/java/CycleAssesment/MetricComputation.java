package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.nio.file.Path;
import java.util.List;

// Finds cycles, computes D/C/M, ranks them, and writes the CSV and ClassViz exports.
public class MetricComputation {

    private MetricComputation() {
    }

    // Runs the full analysis pipeline and returns the stats for the run summary.
    public static RunStats run(
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            String outputCsvPath,
            int maxCycles,
            int csvTopN,
            Integer maxCycleLength,
            Long timeoutMs,
            Path classVizExportDir,
            int classVizTopN
    ) {
        // extract cycles and time how long it takes
        long extractionStartNanos = System.nanoTime();

        ExtractionResult extractionResult = CycleFinder.findCyclesBounded(
                dependencyGraph,
                maxCycles,
                maxCycleLength,
                timeoutMs
        );
        long extractionElapsedNanos = System.nanoTime() - extractionStartNanos;

        List<List<String>> cycles = extractionResult.cycles();
        System.out.println("Total cycles isolated: " + cycles.size());
        if (extractionResult.hitMaxCycles()) {
            System.out.println("Cycle extraction stopped at configured limit (" + maxCycles + ").");
        }
        if (extractionResult.hitTimeout()) {
            System.out.println("Cycle extraction stopped due to timeout (" + timeoutMs + " ms).");
        }
        double extractionSeconds = extractionElapsedNanos / 1_000_000_000.0;
        double throughput = extractionSeconds <= 0.0 ? cycles.size() : (cycles.size() / extractionSeconds); // avoid dividing by zero when extraction takes less than a millisecond.
        System.out.printf("Cycle extraction elapsed: %.3f s%n", extractionSeconds);
        System.out.printf("Cycle extraction throughput: %.2f cycles/sec%n", throughput);

        // compute D/C/M for each cycle, then rank by severity
        List<CycleProfile> profiles = CycleMetricsCalculator.buildCycleProfiles(cycles, dependencyGraph);

        CycleRanker.rankProfiles(profiles);
        CycleRanker.printRankedProfiles(profiles);

        // write the CSV reports for the top ranked cycles, then the ClassViz JSON
        int exportCount = Math.min(Math.max(csvTopN, 0), profiles.size());
        CycleCsvExporter.writeCsv(profiles.subList(0, exportCount), outputCsvPath);
        CycleCsvExporter.writeSummaryCsv(profiles, exportCount, outputCsvPath);
        CycleCsvExporter.writeDiversityCsv(profiles, exportCount, outputCsvPath);
        System.out.println("CSV rows exported (top ranked cycles): " + exportCount);

        ClassVizExportCoordinator.exportClassVizArtifacts(profiles, dependencyGraph, classVizExportDir, classVizTopN);

        return new RunStats(
                cycles.size(),
                exportCount,
                extractionResult.hitMaxCycles(),
                extractionResult.hitTimeout(),
                extractionSeconds,
                throughput
        );
    }
}
