package CycleAssesment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Result of diversity sampling: the chosen cycle indexes plus the size thresholds and pool sizes (for reporting).
record DiversitySelection(
        List<Integer> selectedIndexes,
        int lowerThreshold,
        int upperThreshold,
        int minNodeCount,
        int maxNodeCount,
        int smallPoolSize,
        int mediumPoolSize,
        int largePoolSize
) {
}

// Cycle indexes grouped into small/medium/large, with the thresholds and min/max sizes used.
record SizeBuckets(
        List<Integer> smallIndexes,
        List<Integer> mediumIndexes,
        List<Integer> largeIndexes,
        int lowerThreshold,
        int upperThreshold,
        int minNodeCount,
        int maxNodeCount
) {
}

// Picks a varied in size, low overlap sample of cycles for the diversity exports.
final class CycleDiversitySampler {

    static final int DIVERSE_CLASSVIZ_COUNT = 9;
    static final int DIVERSE_CLASSVIZ_PER_SIZE_CLASS = 3;

    private CycleDiversitySampler() {
    }

    // Picks up to requestedCount cycles spread across the three size bands, favouring low overlap.
    static DiversitySelection selectDiverseIndexes(List<CycleProfile> profiles, int requestedCount) {
        int exportCount = Math.min(Math.max(requestedCount, 0), profiles.size());
        if (exportCount == 0) {
            return new DiversitySelection(List.<Integer>of(), 0, 0, 0, 0, 0, 0, 0);
        }

        SizeBuckets buckets = splitBySizeRangeThirds(profiles);

        // share the export count evenly across the three size bands. If it does not divide
        // by 3, the leftover 1 or 2 go to small first, and then medium. Large never gets extra
        int targetSmall = exportCount / 3 + (exportCount % 3 > 0 ? 1 : 0);
        int targetMedium = exportCount / 3 + (exportCount % 3 > 1 ? 1 : 0);
        int targetLarge = exportCount / 3;

        LinkedHashSet<Integer> selectedIndexes = new LinkedHashSet<>();
        selectedIndexes.addAll(selectDissimilarFromBucket(profiles, buckets.smallIndexes(), targetSmall));
        selectedIndexes.addAll(selectDissimilarFromBucket(profiles, buckets.mediumIndexes(), targetMedium));
        selectedIndexes.addAll(selectDissimilarFromBucket(profiles, buckets.largeIndexes(), targetLarge));

        if (selectedIndexes.size() < exportCount) {
            for (int i = 0; i < profiles.size() && selectedIndexes.size() < exportCount; i++) {
                selectedIndexes.add(i);
            }
        }

        return new DiversitySelection(
                List.copyOf(selectedIndexes),
                buckets.lowerThreshold(),
                buckets.upperThreshold(),
                buckets.minNodeCount(),
                buckets.maxNodeCount(),
                buckets.smallIndexes().size(),
                buckets.mediumIndexes().size(),
                buckets.largeIndexes().size()
        );
    }

    // Picks the fixed ClassViz sample: three cycles from each size band.
    static List<Integer> selectClassVizDiverseIndexes(List<CycleProfile> profiles) {
        SizeBuckets buckets = splitBySizeRangeThirds(profiles);
        List<Integer> selected = new ArrayList<>(DIVERSE_CLASSVIZ_COUNT);
        selected.addAll(selectDissimilarFromBucket(profiles, buckets.smallIndexes(), DIVERSE_CLASSVIZ_PER_SIZE_CLASS));
        selected.addAll(selectDissimilarFromBucket(profiles, buckets.mediumIndexes(), DIVERSE_CLASSVIZ_PER_SIZE_CLASS));
        selected.addAll(selectDissimilarFromBucket(profiles, buckets.largeIndexes(), DIVERSE_CLASSVIZ_PER_SIZE_CLASS));
        return selected;
    }

    // Exposes the size-band split so callers can reuse the same thresholds.
    static SizeBuckets sizeBuckets(List<CycleProfile> profiles) {
        return splitBySizeRangeThirds(profiles);
    }

    // Names a node count as small, medium, or large using the band thresholds.
    static String classifySize(int nodeCount, int lowerThreshold, int upperThreshold) {
        if (nodeCount <= lowerThreshold) {
            return "small";
        }
        if (nodeCount <= upperThreshold) {
            return "medium";
        }
        return "large";
    }

    // Number of classes that two cycles have in common.
    private static int countSharedNodes(CycleProfile left, CycleProfile right) {
        Set<String> leftNodes = new HashSet<>(left.nodes());
        int shared = 0;
        for (String node : right.nodes()) {
            if (leftNodes.contains(node)) {
                shared++;
            }
        }
        return shared;
    }

    // Largest overlap between a candidate cycle and any already-selected cycle.
    private static int maxSharedNodesWithSelected(CycleProfile candidate, List<CycleProfile> profiles, List<Integer> selectedIndexes) {
        int maxShared = 0;
        for (int selectedIndex : selectedIndexes) {
            maxShared = Math.max(maxShared, countSharedNodes(candidate, profiles.get(selectedIndex)));
        }
        return maxShared;
    }

    // Greedily picks up to count cycles from one band, each time taking the one that overlaps least
    // with those already chosen (ties broken by lowest index, so the result is deterministic).
    private static List<Integer> selectDissimilarFromBucket(
            List<CycleProfile> profiles,
            List<Integer> bucketIndexes,
            int count
    ) {
        if (count <= 0 || bucketIndexes.isEmpty()) {
            return List.of();
        }

        List<Integer> remaining = new ArrayList<>(bucketIndexes);
        Collections.sort(remaining);
        List<Integer> selected = new ArrayList<>(Math.min(count, remaining.size()));

        // Each pass adds the remaining cycle that shares the fewest nodes with the current selection.
        while (selected.size() < count && !remaining.isEmpty()) {
            int bestIndex = -1;
            int bestSharedCount = Integer.MAX_VALUE;

            for (int index : remaining) {
                int sharedCount = selected.isEmpty()
                        ? 0
                        : maxSharedNodesWithSelected(profiles.get(index), profiles, selected);
                if (bestIndex == -1
                        || sharedCount < bestSharedCount
                        || (sharedCount == bestSharedCount && index < bestIndex)) {
                    bestIndex = index;
                    bestSharedCount = sharedCount;
                }
            }

            selected.add(bestIndex);
            remaining.remove(Integer.valueOf(bestIndex));
        }

        return selected;
    }

    // Splits cycles into size bands by node-count range (equal-width thirds), falling back to
    // count-based thirds when the range is too narrow.
    private static SizeBuckets splitBySizeRangeThirds(List<CycleProfile> profiles) {
        if (profiles.isEmpty()) {
            return new SizeBuckets(List.<Integer>of(), List.<Integer>of(), List.<Integer>of(), 0, 0, 0, 0);
        }

        int minNodeCount = Integer.MAX_VALUE;
        int maxNodeCount = Integer.MIN_VALUE;
        for (CycleProfile profile : profiles) {
            int nodeCount = profile.nodes().size();
            minNodeCount = Math.min(minNodeCount, nodeCount);
            maxNodeCount = Math.max(maxNodeCount, nodeCount);
        }

        int span = maxNodeCount - minNodeCount;
        if (span < 2) {
            // The cycle sizes are too similar to split by range. Thus the approach is to group by count into three instead.
            return splitBySizeCountTerciles(profiles, minNodeCount, maxNodeCount);
        }

        int lowerThreshold = minNodeCount + span / 3;
        int upperThreshold = minNodeCount + (2 * span) / 3;
        if (upperThreshold <= lowerThreshold) {
            upperThreshold = lowerThreshold + 1;
        }

        return assignSizeBuckets(profiles, lowerThreshold, upperThreshold, minNodeCount, maxNodeCount);
    }

    // Fallback split: cut the size-sorted cycles into three roughly equal-count groups.
    private static SizeBuckets splitBySizeCountTerciles(
            List<CycleProfile> profiles,
            int minNodeCount,
            int maxNodeCount
    ) {
        List<Integer> sortedNodeCounts = profiles.stream()
                .map(profile -> profile.nodes().size())
                .sorted()
                .toList();
        int lowerThreshold = sortedNodeCounts.get((sortedNodeCounts.size() - 1) / 3);
        int upperThreshold = sortedNodeCounts.get((2 * (sortedNodeCounts.size() - 1)) / 3);
        return assignSizeBuckets(profiles, lowerThreshold, upperThreshold, minNodeCount, maxNodeCount);
    }

    // Puts each cycle index into the small/medium/large band using the two thresholds.
    private static SizeBuckets assignSizeBuckets(
            List<CycleProfile> profiles,
            int lowerThreshold,
            int upperThreshold,
            int minNodeCount,
            int maxNodeCount
    ) {
        List<Integer> smallIndexes = new ArrayList<>();
        List<Integer> mediumIndexes = new ArrayList<>();
        List<Integer> largeIndexes = new ArrayList<>();

        for (int i = 0; i < profiles.size(); i++) {
            int nodeCount = profiles.get(i).nodes().size();
            if (nodeCount <= lowerThreshold) {
                smallIndexes.add(i);
            } else if (nodeCount <= upperThreshold) {
                mediumIndexes.add(i);
            } else {
                largeIndexes.add(i);
            }
        }

        return new SizeBuckets(
                smallIndexes,
                mediumIndexes,
                largeIndexes,
                lowerThreshold,
                upperThreshold,
                minNodeCount,
                maxNodeCount
        );
    }
}
