package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

// Writes one ClassViz JSON file per exported cycle.
public final class ClassVizExporter {

    private ClassVizExporter() {
    }

    // Writes each entry to outputDirectory as cycle-rank-NN.json, creating the folder if needed.
    static void exportEntries(
            List<ClassVizExportEntry> entries,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            Path outputDirectory
    ) throws IOException {
        if (entries.isEmpty()) {
            return;
        }
        Files.createDirectories(outputDirectory);

        for (int i = 0; i < entries.size(); i++) {
            ClassVizExportEntry entry = entries.get(i);
            // file number is the position in this set (1-based), not the cycle's global rank
            String fileName = String.format("cycle-rank-%02d.json", i + 1);
            Path outputFile = outputDirectory.resolve(fileName);
            String json = toClassVizJson(entry.profile(), dependencyGraph, entry.metadata());
            Files.writeString(outputFile, json);
            System.out.println("ClassViz JSON exported: " + outputFile.toAbsolutePath());
        }
    }

    static String toClassVizJson(
            CycleProfileExport profile,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            ClassVizExportMetadata metadata
    ) {
        // build the cycle's subgraph, add the suggested break edges, then turn it into JSON
        ClassVizSubgraph subgraph = ClassVizSubgraphBuilder.build(profile, dependencyGraph);
        subgraph = ClassVizBreakCandidateRanker.enrichWithBreakCandidates(subgraph, dependencyGraph);
        return ClassVizJsonWriter.toJson(subgraph, metadata);
    }
}
