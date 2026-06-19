package CycleAssesment;

// Ranking and size band context attached to one exported cycle's JSON file.
record ClassVizExportMetadata(
        String exportKind,
        int globalRank,
        int exportSetRank,
        int exportSetSize,
        Integer diversifiedRank,
        int totalCyclesExtracted,
        String sizeClass,
        int sizeBandLower,
        int sizeBandUpper,
        int sizeBandMin,
        int sizeBandMax
) {
}

// Pairs one cycle's export data with its metadata, ready to be written as a JSON file.
record ClassVizExportEntry(
        CycleProfileExport profile,
        ClassVizExportMetadata metadata
) {
}
