# 06: Graph Feature Contract

## 1. Responsibilities & Separation
The Graph workspace separates UI logic from algorithm execution.
- **`GraphController` (UI)**: Manages layout, captures JSON input, formats output, and coordinates between the user and the canvas.
- **`GraphCanvas` (UI)**: A custom JavaFX `Pane` responsible *only* for rendering the visual representation of nodes, edges, and the active path.
- **`AlgorithmClient` (Service)**: Interface for submitting `GraphRequest` and receiving `GraphResponse`.
- **`DemoAlgorithmAdapter` (Implementation)**: Currently simulates the server algorithm locally. Scheduled for replacement with `Socket` integration.

## 2. Input Contract
- **Algorithm Options**: Dijkstra, A* (current UI).
- **Payload Format**: JSON containing `nodes` (String Array), `edges` (Array of `[source, dest, weight]`).
- **Validation Rules**:
  - Minimum 10 nodes required.
  - Source and Destination must exist in the nodes list.
  - Edges must have non-negative weights (`weight >= 0`).
  - Integer 32-bit weights, unique nonblank vertex IDs, valid edge endpoints and no isolated vertices are enforced by `GraphInputValidator`.
  - Advanced input accepts JSON/plaintext/XML through the shared overlay modal; only Apply commits canonical JSON. File input is UTF-8 and bounded to 2 MB. XML external content is disabled. Source/destination controls own query parameters.

## 3. Execution Flow
```text
[Validated canonical JSON] ──> GraphController.handleRun()
                 │
                 ├─> Parse JSON to GraphRequest
                 ├─> Call AlgorithmClient.solveShortestPath(request)
                 │
                 └─< Return GraphResponse
                     ├─> Update UI Metrics (Cost, Path Array)
                     └─> Call GraphCanvas.renderGraph(response)
```

## 4. Visual Result Hierarchy
- **Primary Focus**: Shortest Path and Total Cost (Top row of the result strip).
- **Metadata**: Algorithm used, Source, Destination (Bottom row).
- **Default/Reset**: Restores the default graph payload (12 nodes, 15 edges) and clears the canvas selection.
