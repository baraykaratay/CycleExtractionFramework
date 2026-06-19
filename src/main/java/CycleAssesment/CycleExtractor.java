package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;
import spoon.Launcher;
import spoon.reflect.CtModel;
import spoon.reflect.declaration.CtType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// Command-line entry point. Builds the Spoon model, extracts the dependency graph,
// runs cycle analysis, and writes the run summary.
public class CycleExtractor {

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsageAndExit();
        }

        // positional args: source root is required, the rest is with defaults
        String sourceRoot = args[0];
        String outputCsvPath = args.length >= 2 ? args[1] : "cycle-profiles.csv";
        int maxCycles = parseIntArg(args, 2, 5000, "max-cycles");
        int csvTopN = parseIntArg(args, 3, 100, "csv-top-n");
        Integer maxCycleLength = parseOptionalPositiveIntArg(args, 4, "max-cycle-length");
        Long timeoutMs = parseOptionalPositiveLongArg(args, 5, "timeout-ms");
        String classVizExportDir = args.length >= 7 ? args[6] : "classviz-export";
        int classVizTopN = parseIntArg(args, 7, 5, "classviz-top-n");

        if (maxCycles <= 0) {
            failArg("max-cycles must be > 0, but was " + maxCycles);
        }
        if (csvTopN < 0) {
            failArg("csv-top-n must be >= 0, but was " + csvTopN);
        }
        if (classVizTopN < 0) {
            failArg("classviz-top-n must be >= 0, but was " + classVizTopN);
        }

        System.out.println("Starting cycle analysis.");
        System.out.println("Target source root: " + sourceRoot);
        System.out.println("CSV output path: " + outputCsvPath);
        System.out.println("Maximum cycles to extract: " + maxCycles);
        System.out.println("Top cycles exported to CSV: " + csvTopN);
        System.out.println("Maximum cycle length: " + (maxCycleLength == null ? "unbounded" : maxCycleLength));
        System.out.println("Extraction timeout (ms): " + (timeoutMs == null ? "unbounded" : timeoutMs));
        System.out.println("ClassViz export directory: " + classVizExportDir);
        System.out.println("Top cycles exported to ClassViz JSON: " + classVizTopN);

        long overallStartNanos = System.nanoTime();

        Launcher launcher = new Launcher();
        launcher.addInputResource(sourceRoot);
        launcher.getEnvironment().setNoClasspath(true); // parse from source only

        long phase1StartNanos = System.nanoTime();
        System.out.println("Phase 1/3: Building AST with Spoon");
        launcher.buildModel();
        CtModel model = launcher.getModel();
        // names of every class/interface in the project, used later to keep only internal edges
        Set<String> projectTypes = model.getAllTypes().stream()
                .map(CtType::getQualifiedName)
                .filter(name -> name != null && !name.isBlank())
                .collect(Collectors.toSet());
        double phase1Seconds = printPhaseElapsed("Phase 1/3", phase1StartNanos);

        long phase2StartNanos = System.nanoTime();
        System.out.println("Phase 2/3: Extracting dependency graph...");
        DefaultDirectedGraph<String, DepEdge> dependencyGraph = new DefaultDirectedGraph<>(DepEdge.class);
        // one vertex per type, then walk the AST to add an edge for every dependency
        for (String typeName : projectTypes) {
            dependencyGraph.addVertex(typeName);
        }
        DependencyScanner scanner = new DependencyScanner(dependencyGraph, projectTypes);
        scanner.scan(model.getRootPackage());

        System.out.println("Vertices (classes/interfaces): " + dependencyGraph.vertexSet().size());
        System.out.println("Edges (dependencies): " + dependencyGraph.edgeSet().size());
        double phase2Seconds = printPhaseElapsed("Phase 2/3", phase2StartNanos);

        long phase3StartNanos = System.nanoTime();
        System.out.println("Phase 3/3: Extracting cycles, computing D/C/M, ranking...");
        RunStats runStats = MetricComputation.run(
                dependencyGraph,
                outputCsvPath,
                maxCycles,
                csvTopN,
                maxCycleLength,
                timeoutMs,
                Path.of(classVizExportDir),
                classVizTopN
        );
        double phase3Seconds = printPhaseElapsed("Phase 3/3", phase3StartNanos);

        double totalSeconds = nanosToSeconds(System.nanoTime() - overallStartNanos);
        System.out.printf("Total elapsed time: %.3f s%n", totalSeconds);
        String runSummaryCsvPath = deriveRunSummaryCsvPath(outputCsvPath);
        writeRunSummaryCsv(
                runSummaryCsvPath,
                sourceRoot,
                outputCsvPath,
                maxCycles,
                csvTopN,
                maxCycleLength,
                timeoutMs,
                dependencyGraph.vertexSet().size(),
                dependencyGraph.edgeSet().size(),
                phase1Seconds,
                phase2Seconds,
                phase3Seconds,
                totalSeconds,
                runStats
        );
        System.out.println("Run summary CSV exported: " + runSummaryCsvPath);
        System.out.println("Analysis complete.");
    }

    // Reads an int argument at the given position, or returns the default when it is missing.
    private static int parseIntArg(String[] args, int index, int defaultValue, String argName) {
        if (args.length <= index) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException exception) {
            failArg("Invalid " + argName + ": '" + args[index] + "'. Expected an integer.");
            return defaultValue;
        }
    }

    // Reads an optional positive int: null when missing, error when present but not > 0.
    private static Integer parseOptionalPositiveIntArg(String[] args, int index, String argName) {
        if (args.length <= index) {
            return null;
        }
        int value = parseIntArg(args, index, 0, argName);
        if (value <= 0) {
            failArg(argName + " must be > 0 when provided, but was " + value);
        }
        return value;
    }

    // Reads an optional positive long: null when missing, error when present but not > 0.
    private static Long parseOptionalPositiveLongArg(String[] args, int index, String argName) {
        if (args.length <= index) {
            return null;
        }
        try {
            long value = Long.parseLong(args[index]);
            if (value <= 0L) {
                failArg(argName + " must be > 0 when provided, but was " + value);
            }
            return value;
        } catch (NumberFormatException exception) {
            failArg("Invalid " + argName + ": '" + args[index] + "'. Expected an integer.");
            return null;
        }
    }

    // Prints how long a phase took and returns that time in seconds.
    private static double printPhaseElapsed(String phaseName, long phaseStartNanos) {
        double seconds = nanosToSeconds(System.nanoTime() - phaseStartNanos);
        System.out.printf("%s elapsed: %.3f s%n", phaseName, seconds);
        return seconds;
    }

    private static double nanosToSeconds(long nanos) {
        return nanos / 1_000_000_000.0;
    }

    // Reports a bad argument and exits via the usage message.
    private static void failArg(String message) {
        System.err.println("Argument error: " + message);
        printUsageAndExit();
    }

    private static void printUsageAndExit() {
        System.err.println("Usage: java CycleAssesment.CycleExtractor <path-to-java-source-root> "
                + "[output-csv-path] [max-cycles] [csv-top-n] [max-cycle-length] [timeout-ms] "
                + "[classviz-export-dir] [classviz-top-n]");
        System.err.println("  max-cycles: > 0 (default 5000)");
        System.err.println("  csv-top-n: >= 0 (default 100)");
        System.err.println("  max-cycle-length: optional > 0 (default unbounded)");
        System.err.println("  timeout-ms: optional > 0 (default unbounded)");
        System.err.println("  classviz-export-dir: output folder for ClassViz JSON (default classviz-export)");
        System.err.println("  classviz-top-n: top ranked cycles to export (default 5, use 0 to skip)");
        System.exit(1);
    }

    // Turns the detailed CSV path into the matching run-summary path (foo.csv -> foo-run-summary.csv).
    private static String deriveRunSummaryCsvPath(String outputCsvPath) {
        int dotIndex = outputCsvPath.lastIndexOf('.');
        if (dotIndex > 0) {
            return outputCsvPath.substring(0, dotIndex) + "-run-summary.csv";
        }
        return outputCsvPath + "-run-summary.csv";
    }

    // Writes the one-row-per-metric run summary: settings, graph size, phase timings, and result counts.
    private static void writeRunSummaryCsv(
            String runSummaryCsvPath,
            String sourceRoot,
            String outputCsvPath,
            int maxCycles,
            int csvTopN,
            Integer maxCycleLength,
            Long timeoutMs,
            int vertices,
            int edges,
            double phase1Seconds,
            double phase2Seconds,
            double phase3Seconds,
            double totalSeconds,
            RunStats runStats
    ) {
        List<String> lines = new ArrayList<>();
        lines.add("INTRODUCTION");
        lines.add("Summary of one analysis run: settings, graph size, and timings.");
        lines.add("");
        lines.add("RESULTS");
        lines.add("metric,value,details");
        lines.add("source_root," + sourceRoot + ",Input directory that was analyzed.");
        lines.add("detailed_csv_path," + outputCsvPath + ",Detailed ranked cycle output.");
        lines.add("configured_max_cycles," + maxCycles + ",Upper bound for extraction.");
        lines.add("configured_csv_top_n," + csvTopN + ",Maximum cycles exported to detailed CSV.");
        lines.add("configured_max_cycle_length," + (maxCycleLength == null ? "unbounded" : maxCycleLength) + ",Optional cycle length cap.");
        lines.add("configured_timeout_ms," + (timeoutMs == null ? "unbounded" : timeoutMs) + ",Optional extraction timeout.");
        lines.add("graph_vertices," + vertices + ",Number of classes and interfaces in graph.");
        lines.add("graph_edges," + edges + ",Number of dependencies in graph.");
        lines.add("phase1_ast_build_seconds," + String.format("%.3f", phase1Seconds) + ",Time for Spoon model build.");
        lines.add("phase2_graph_extraction_seconds," + String.format("%.3f", phase2Seconds) + ",Time for dependency graph extraction.");
        lines.add("phase3_cycle_analysis_seconds," + String.format("%.3f", phase3Seconds) + ",Time for cycle extraction and ranking.");
        lines.add("total_elapsed_seconds," + String.format("%.3f", totalSeconds) + ",Total runtime.");
        lines.add("total_cycles_found," + runStats.totalCyclesFound() + ",Cycles detected before top N export filter.");
        lines.add("exported_cycles," + runStats.exportedCycles() + ",Cycles written to detailed CSV.");
        lines.add("hit_max_cycles_limit," + runStats.hitMaxCycles() + ",True means extraction stopped at max cycles limit.");
        lines.add("hit_timeout_limit," + runStats.hitTimeout() + ",True means extraction stopped at timeout.");
        lines.add("extraction_seconds," + String.format("%.3f", runStats.extractionSeconds()) + ",Runtime of cycle extraction step only.");
        lines.add("extraction_throughput_cycles_per_second," + String.format("%.2f", runStats.extractionThroughput()) + ",Cycle extraction throughput.");

        try {
            Files.write(Path.of(runSummaryCsvPath), lines);
        } catch (IOException exception) {
            throw new RuntimeException("Failed to export run summary CSV to: " + runSummaryCsvPath, exception);
        }
    }
}
