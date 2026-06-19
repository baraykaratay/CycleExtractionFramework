package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// Chooses which cycles go to ClassViz. Those are the top-ranked cycles, and size varied cycles.
final class ClassVizExportCoordinator {

    private ClassVizExportCoordinator() {
    }

    // Writes the ClassViz JSON: the top-N ranked cycles in the main folder, plus a
    // size-varied sample in a "diverse" subfolder. Does nothing if export is off or there is no data.
    static void exportClassVizArtifacts(
            List<CycleProfile> rankedProfiles,
            DefaultDirectedGraph<String, DepEdge> dependencyGraph,
            Path classVizExportDir,
            int classVizTopN
    ) {
        if (classVizExportDir == null || classVizTopN <= 0 || rankedProfiles.isEmpty()) {
            return;
        }

        // size bands are computed once and shared by both sets, so the size labels stay consistent
        SizeBuckets buckets = CycleDiversitySampler.sizeBuckets(rankedProfiles);
        int totalExtracted = rankedProfiles.size();

        List<ClassVizExportEntry> rankedEntries = toRankedEntries(rankedProfiles, buckets, totalExtracted, classVizTopN); // highest D/C/M cycles
        List<ClassVizExportEntry> diverseEntries = toDiverseEntries(rankedProfiles, buckets, totalExtracted); // a mix of small/medium/large cycles

        try {
            ClassVizExporter.exportEntries(rankedEntries, dependencyGraph, classVizExportDir);
            if (!diverseEntries.isEmpty()) {
                ClassVizExporter.exportEntries(diverseEntries, dependencyGraph, classVizExportDir.resolve("diverse"));
            }
        } catch (IOException exception) {
            throw new RuntimeException("Failed to export ClassViz JSON to: " + classVizExportDir, exception);
        }
    }

    // Builds entries for the top-N cycles; globalRank is the cycle's place in the D/C/M ranking.
    private static List<ClassVizExportEntry> toRankedEntries(
            List<CycleProfile> rankedProfiles,
            SizeBuckets buckets,
            int totalExtracted,
            int topN
    ) {
        int exportCount = Math.min(topN, rankedProfiles.size());
        List<ClassVizExportEntry> entries = new ArrayList<>(exportCount);
        for (int i = 0; i < exportCount; i++) {
            CycleProfile profile = rankedProfiles.get(i);
            int globalRank = i + 1;
            ClassVizExportMetadata metadata = metadataFor(
                    "ranked",
                    globalRank,
                    globalRank,
                    exportCount,
                    null,
                    totalExtracted,
                    profile,
                    buckets
            );
            entries.add(new ClassVizExportEntry(toProfileExport(globalRank, profile), metadata));
        }
        return entries;
    }

    // Builds entries for the diverse sample; keeps each cycle's original global rank plus a
    // separate 1..n diversified rank (its position within this sample).
    private static List<ClassVizExportEntry> toDiverseEntries(
            List<CycleProfile> rankedProfiles,
            SizeBuckets buckets,
            int totalExtracted
    ) {
        List<Integer> selectedIndexes = CycleDiversitySampler.selectClassVizDiverseIndexes(rankedProfiles);
        List<ClassVizExportEntry> entries = new ArrayList<>(selectedIndexes.size());
        int diversifiedRank = 1;
        for (int globalIndex : selectedIndexes) {
            CycleProfile profile = rankedProfiles.get(globalIndex);
            int globalRank = globalIndex + 1;
            ClassVizExportMetadata metadata = metadataFor(
                    "diverse",
                    globalRank,
                    diversifiedRank,
                    selectedIndexes.size(),
                    diversifiedRank,
                    totalExtracted,
                    profile,
                    buckets
            );
            entries.add(new ClassVizExportEntry(toProfileExport(globalRank, profile), metadata));
            diversifiedRank++;
        }
        return entries;
    }

    // Bundles the ranking position and size-band info attached to one exported cycle.
    private static ClassVizExportMetadata metadataFor(
            String exportKind,
            int globalRank,
            int exportSetRank,
            int exportSetSize,
            Integer diversifiedRank,
            int totalExtracted,
            CycleProfile profile,
            SizeBuckets buckets
    ) {
        String sizeClass = CycleDiversitySampler.classifySize(
                profile.nodes().size(),
                buckets.lowerThreshold(),
                buckets.upperThreshold()
        );
        return new ClassVizExportMetadata(
                exportKind,
                globalRank,
                exportSetRank,
                exportSetSize,
                diversifiedRank,
                totalExtracted,
                sizeClass,
                buckets.lowerThreshold(),
                buckets.upperThreshold(),
                buckets.minNodeCount(),
                buckets.maxNodeCount()
        );
    }

    // Trims a CycleProfile down to the fields the export needs, tagged with its rank.
    private static CycleProfileExport toProfileExport(int rank, CycleProfile profile) {
        return new CycleProfileExport(
                rank,
                profile.nodes(),
                profile.magnitude(),
                profile.fanIn(),
                profile.crossDomain()
        );
    }
}
