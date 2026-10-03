# 06: Graph Feature Contract

## 1. Responsibilities & Separation
The Graph workspace separates UI logic from algorithm execution.
- **`GraphController` (UI)**: Manages layout, captures JSON input, formats output, and coordinates between the user and the canvas.
- **`GraphCanvas` (UI)**: A custom JavaFX `Pane` responsible *only* for rendering the visual representation of nodes, edges, and the active path.
- **`AlgorithmClient` (Service)**: Interface for submitting `GraphRequest` and receiving `GraphResponse`.
- **`DemoAlgorithmAdapter` (Implementation)**: Currently simulates the server algorithm locally. Scheduled for replacement with `Socket` integration.

## 2. Input Contract
- **Algorithm Options**: Dijkstra, Bellman-Ford, A*, Floyd-Warshall.
- **Payload Format**: JSON containing `nodes` (String Array), `edges` (Array of `[source, dest, weight]`).
- **Validation Rules**:
  - Minimum 10 nodes required.
  - Source and Destination must exist in the nodes list.
  - Edges must have non-negative weights (`weight >= 0`).

## 3. Execution Flow
```text
[JSON Text] ──> GraphController.doAnalyze()
                 │
                 ├─> Parse JSON to GraphRequest
                 ├─> Call AlgorithmClient.solveShortestPath(request)
                 │
                 └─< Return GraphResponse
                     ├─> Update UI Metrics (Cost, Path Array)
                     └─> Call GraphCanvas.drawGraph(response)
```

## 4. Visual Result Hierarchy
- **Primary Focus**: Shortest Path and Total Cost (Top row of the result strip).
- **Metadata**: Algorithm used, Source, Destination (Bottom row).
- **Default/Reset**: Restores the default graph payload (12 nodes, 15 edges) and clears the canvas selection.
