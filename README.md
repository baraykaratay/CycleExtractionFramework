# CycleExtractionFramework

This is the Java implementation of the BEP thesis project *Ranking and Visualizing Cyclic Dependencies in Java Systems*.

The program reads `.java` source files from a target repository, finds cyclic dependencies between classes, scores each cycle with three metrics (**D**, **C**, **M**), ranks them, and writes CSV reports plus JSON files for visualization in ClassViz.

---

## What the program does: short pipeline

1. **Parse** Java source into an AST using Spoon.
2. **Build** a type-level dependency graph using JGraphT.
3. **Find** cycles with bounded Depth-First Search.
4. **Score** each cycle for Cross-Domain (D), Fan-In (C), Magnitude (M).
5. **Rank** cycles by D → C → M, highest severity first.
6. **Export** CSV summaries and ClassViz JSON files.

---

## Requirements

- **Java 21**: It is the Java version this project is written for. The code uses Java 21 language features. Set this as the Project SDK in IntelliJ.
- **Maven 3.x**: A build tool that manages libraries and compilation. Please see the Maven section below.
- **IntelliJ IDEA** (recommended): The IDE used during development. Most convenient way to run the program with a Run Configuration. Not strictly required if you use the command line.

---

## External libraries

These are **not** part of the source code. They are third party JARs that Maven downloads automatically.

- **Spoon** 10.3.0: Parses Java source files into an Abstract Syntax Tree (AST) and lets the code inspect type-level relationships.
- **JGraphT** 1.5.2: Stores the dependency graph as a directed graph and supports graph operations used during cycle search.

Both are declared in `pom.xml`.

---

## Maven and `pom.xml`

**Maven** is the build system for this project. The file `pom.xml` (the Project Object Model) tells Maven:

- **Project name and version** Identifies the artifact as `CycleExtractionFramework`.
- **Java version** Compile with Java 21.
- **Dependencies** Download Spoon and JGraphT from Maven Central.

When this folder is imported as a **Maven project in IntelliJ**, IntelliJ reads the same `pom.xml`, downloads the libraries, and sets up the classpath.

---

Generated outputs (`cycle-profiles*.csv`, `classviz-export/`) are created when the program is **run**, not when compiled.

---

## Build

```bash
mvn compile
```

- **`mvn`** runs the Maven program.
- **`compile`** compiles all Java source files, output goes to `target/classes/`.

**In IntelliJ:** open the project, set SDK to Java 21, wait for Maven to finish importing dependencies, then run `CycleExtractor`. IntelliJ compiles automatically, you only need the command above for a command-line build.

---

## Run

Main class: `CycleAssesment.CycleExtractor`

Argument order, only the first is required:

```
<source-root> [output-csv] [max-cycles] [csv-top-n] [max-cycle-length] [timeout-ms] [classviz-dir] [classviz-top-n]
```

| Argument | Default | Meaning |
|----------|---------|---------|
| `source-root` | | Folder of `.java` files to analyze (required). |
| `output-csv` | `cycle-profiles.csv` | Main CSV file name. |
| `max-cycles` | `5000` | Stop after this many cycles. |
| `csv-top-n` | `100` | Cycles written to the detailed CSV. |
| `max-cycle-length` | unbounded | Cap on cycle length. |
| `timeout-ms` | unbounded | Time limit for extraction. |
| `classviz-dir` | `classviz-export` | Folder for JSON output. |
| `classviz-top-n` | `5` | Cycles exported as JSON (`0` = skip). |

Example on Apache Ant:

```
C:\path\to\apache-ant\src\main\java cycle-profiles.csv 5000 100
```

---

## Output files

| File / folder | Contents |
|---------------|----------|
| `cycle-profiles.csv` | Top-ranked cycles. |
| `cycle-profiles-summary.csv` | Overall stats of totals, averages, max D/C/M values. |
| `cycle-profiles-diversity.csv` | Balanced sample across small/medium/large cycles. |
| `cycle-profiles-run-summary.csv` | Run settings, graph size, timings. |
| `classviz-export/*.json` | Top N cycles for visualization. |
| `classviz-export/diverse/*.json` | Nine mixed size cycles. |

They are generated at runtime.

---

## Visualization (ClassViz)

The program only writes JSON files. To view a cycle: open [ClassViz](https://github.com/satrioadi/ClassViz) in a browser via a local HTTP server, upload a file such as `cycle-rank-01.json`.

---

For the full workflow, please see: **thesis Section 8.1**.
