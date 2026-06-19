package CycleAssesment;

final class ClassVizConstants {

    // edge type labels written into the JSON
    static final String EDGE_CONTAINS = "contains";
    static final String EDGE_CALLS_INNER_PACKAGE = "calls_inner_package";
    static final String EDGE_CALLS_CROSS_PACKAGE = "calls_cross_package";
    static final String EDGE_CYCLE_PATH = "cycle_path";
    static final String EDGE_BREAK_RANK_1 = "break_rank_1";
    static final String EDGE_BREAK_RANK_2 = "break_rank_2";
    static final String EDGE_BREAK_RANK_3 = "break_rank_3";

    // render weights; higher shows more prominently in ClassViz (break edges stand out most)
    static final int CYCLE_PATH_EDGE_WEIGHT = 8;
    static final int BREAK_RANK_1_EDGE_WEIGHT = 20;
    static final int BREAK_RANK_2_EDGE_WEIGHT = 18;
    static final int BREAK_RANK_3_EDGE_WEIGHT = 16;
    static final int CHORD_EDGE_WEIGHT = 1;

    static final int EXPLANATION_TOP_LIMIT = 5;
    static final int BREAK_CANDIDATE_LIMIT = 3;

    // arrow shapes and colors for directed cycle-path and break edges
    static final String ARROW_SHAPE_TRIANGLE = "triangle";
    static final String ARROW_FILL_FILLED = "filled";
    static final double BREAK_RANK_ARROW_SCALE = 2.0;
    static final String CYCLE_PATH_ARROW_COLOR = "#c0392b";
    static final String BREAK_RANK_1_COLOR = "#27ae60";
    static final String BREAK_RANK_2_COLOR = "#2980b9";
    static final String BREAK_RANK_3_COLOR = "#8e44ad";

    private ClassVizConstants() {
    }
}
