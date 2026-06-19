package CycleAssesment;

// Turning fully qualified names into the parts ClassViz needs.
final class ClassVizNaming {

    private ClassVizNaming() {
    }

    // Last segment of a qualified name, like "a.b.Cc" -> "Cc".
    static String simpleName(String qualifiedName) {
        int lastDot = qualifiedName.lastIndexOf('.');
        return lastDot >= 0 ? qualifiedName.substring(lastDot + 1) : qualifiedName;
    }

    // Everything before the last segment, like"a.b.Cc" -> "a.b".
    static String packageName(String qualifiedName) {
        int lastDot = qualifiedName.lastIndexOf('.');
        return lastDot > 0 ? qualifiedName.substring(0, lastDot) : null; // null when the type has no package
    }

    // Replaces dots with dashes so a name can be used inside an edge id, e.g. "a.b.Foo" -> "a-b-Foo".
    static String slug(String value) {
        return value.replace('.', '-');
    }
}
