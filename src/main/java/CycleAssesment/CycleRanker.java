package CycleAssesment;

import java.util.Comparator;
import java.util.List;

// Ranks cycles by severity and prints the ranked list.
final class CycleRanker {

    private CycleRanker() {
    }

    // Sorts profiles in place, most severe first, by D, then C, then M.
    static void rankProfiles(List<CycleProfile> profiles) {
        // macro impact is checked first: cross-domain (D), then fan-in (C), then magnitude (M).
        profiles.sort(
                Comparator.comparingInt(CycleProfile::crossDomain).reversed()
                        .thenComparing(Comparator.comparingInt(CycleProfile::fanIn).reversed())
                        .thenComparing(Comparator.comparingInt(CycleProfile::magnitude).reversed())
        );
    }

    // Prints each cycle in rank order with its nodes and D/C/M values.
    static void printRankedProfiles(List<CycleProfile> profiles) {
        System.out.println("\nRanked cycles (D -> C -> M):");
        int rank = 1;
        for (CycleProfile profile : profiles) {
            System.out.println("Rank #" + rank++);
            System.out.println("  Nodes: " + profile.nodes());
            System.out.println("  D (Cross-Domain): " + profile.crossDomain());
            System.out.println("  C (Fan-In): " + profile.fanIn());
            System.out.println("  M (Cyclomatic Magnitude): " + profile.magnitude());
            System.out.println("--------------------------------------------------");
        }
    }
}
