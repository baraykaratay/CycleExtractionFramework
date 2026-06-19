package CycleAssesment;

import org.jgrapht.graph.DefaultDirectedGraph;
import spoon.reflect.code.CtConstructorCall;
import spoon.reflect.code.CtFieldRead;
import spoon.reflect.code.CtFieldWrite;
import spoon.reflect.code.CtInvocation;
import spoon.reflect.declaration.CtClass;
import spoon.reflect.declaration.CtEnum;
import spoon.reflect.declaration.CtInterface;
import spoon.reflect.declaration.CtType;
import spoon.reflect.reference.CtExecutableReference;
import spoon.reflect.reference.CtTypeReference;
import spoon.reflect.visitor.CtScanner;

import java.util.Set;

// Spoon visitor that turns type-level references into dependency graph edges.
public class DependencyScanner extends CtScanner {

    private final DefaultDirectedGraph<String, DepEdge> graph;
    private final Set<String> projectTypes;

    public DependencyScanner(DefaultDirectedGraph<String, DepEdge> graph, Set<String> projectTypes) {
        this.graph = graph;
        this.projectTypes = projectTypes;
    }

    // Adds one internal type to type edge, dropping self references and external types.
    private void registerDependency(CtType<?> sourceType, CtTypeReference<?> targetRef) {
        if (sourceType == null || targetRef == null) {
            return;
        }
        String sourceName = sourceType.getQualifiedName();
        String targetName = targetRef.getQualifiedName();
        if (sourceName == null || targetName == null || sourceName.equals(targetName)) {
            return;
        }
        // keep only edges where both ends belong to the project that is being analyzed
        if (!projectTypes.contains(sourceName) || !projectTypes.contains(targetName)) {
            return;
        }
        graph.addVertex(sourceName);
        graph.addVertex(targetName);
        if (!graph.containsEdge(sourceName, targetName)) {
            graph.addEdge(sourceName, targetName);
        }
    }

    // Each visit method below catches one kind of reference (a used type, a method call,
    // a constructor call, a field access, or inheritance) and records it as an edge. The
    // class/interface/enum visitors also add the declared type as a vertex, so types with
    // no dependencies still appear in the graph.
    @Override
    public <T> void visitCtTypeReference(CtTypeReference<T> reference) {
        registerDependency(reference.getParent(CtType.class), reference);
        super.visitCtTypeReference(reference);
    }

    @Override
    public <T> void visitCtInvocation(CtInvocation<T> invocation) {
        CtType<?> sourceType = invocation.getParent(CtType.class);
        CtExecutableReference<T> executable = invocation.getExecutable();
        registerDependency(sourceType, executable.getDeclaringType());
        super.visitCtInvocation(invocation);
    }

    @Override
    public <T> void visitCtConstructorCall(CtConstructorCall<T> constructorCall) {
        registerDependency(constructorCall.getParent(CtType.class), constructorCall.getType());
        super.visitCtConstructorCall(constructorCall);
    }

    @Override
    public <T> void visitCtFieldRead(CtFieldRead<T> fieldRead) {
        CtType<?> sourceType = fieldRead.getParent(CtType.class);
        CtTypeReference<?> declaringType = fieldRead.getVariable() != null
                ? fieldRead.getVariable().getDeclaringType()
                : null;
        registerDependency(sourceType, declaringType);
        super.visitCtFieldRead(fieldRead);
    }

    @Override
    public <T> void visitCtFieldWrite(CtFieldWrite<T> fieldWrite) {
        CtType<?> sourceType = fieldWrite.getParent(CtType.class);
        CtTypeReference<?> declaringType = fieldWrite.getVariable() != null
                ? fieldWrite.getVariable().getDeclaringType()
                : null;
        registerDependency(sourceType, declaringType);
        super.visitCtFieldWrite(fieldWrite);
    }

    @Override
    public <T> void visitCtInterface(CtInterface<T> iface) {
        graph.addVertex(iface.getQualifiedName());
        for (CtTypeReference<?> superInterface : iface.getSuperInterfaces()) {
            registerDependency(iface, superInterface);
        }
        super.visitCtInterface(iface);
    }

    @Override
    public <T> void visitCtClass(CtClass<T> clazz) {
        graph.addVertex(clazz.getQualifiedName());
        if (clazz.getSuperclass() != null) {
            registerDependency(clazz, clazz.getSuperclass());
        }
        for (CtTypeReference<?> superInterface : clazz.getSuperInterfaces()) {
            registerDependency(clazz, superInterface);
        }
        super.visitCtClass(clazz);
    }

    @Override
    public <T extends Enum<?>> void visitCtEnum(CtEnum<T> ctEnum) {
        graph.addVertex(ctEnum.getQualifiedName());
        for (CtTypeReference<?> superInterface : ctEnum.getSuperInterfaces()) {
            registerDependency(ctEnum, superInterface);
        }
        super.visitCtEnum(ctEnum);
    }
}
