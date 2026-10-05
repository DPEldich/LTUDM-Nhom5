# INPUT-00: Graph Current Contract Audit (Refactored)

## 1. Executive Summary & Audit Scope
This document locks the Graph input contract for **Algorithm Studio (AlgoVisual)** following an empirical code audit of `GraphController.java`, `graph.fxml`, `GraphRequest.java`, `GraphResponse.java`, `GraphCanvas.java`, `AlgorithmClient.java`, and `DemoAlgorithmAdapter.java`, alongside technical handoff specifications.

---

## 2. Request Schema & Data Models

### 2.1 Java DTO Schema (`com.algorithmstudio.model.GraphRequest`)
The `GraphRequest` class is a `Serializable` model with the following exact field definitions:

| Field Name | Type | Default Value | Description / Constraint |
| :--- | :--- | :--- | :--- |
| `algorithm` | `String` | `"Dijkstra"` | Algorithm identifier (`"Dijkstra"`, `"A*"`). |
| `mode` | `String` | `"Undirected"` | Graph orientation (`"Undirected"`, `"Directed"`). |
| `source` | `String` | `"A"` | Starting vertex identifier (any arbitrary non-blank String). |
| `destination` | `String` | `"L"` | Target destination vertex identifier (any arbitrary non-blank String). |
| `nodes` | `List<String>` | `new ArrayList<>()` | List of arbitrary vertex String identifiers (e.g., `"A"`, `"V1"`, `"Seattle"`). |
| `edges` | `List<Object[]>` | `new ArrayList<>()` | List of 3-element tuples `[u, v, weight]`, where $u, v \in \text{nodes}$ and $weight \in \mathbb{Z}_{\ge 0}$. |

> **Audit Correction — Arbitrary Vertex IDs**: User vertex identifiers are **not** restricted to the characters `A`–`L`. Vertices may be any unique, non-blank String (e.g. `"Node_10"`, `"Location_B"`). Data models and parsers must fully preserve arbitrary vertex IDs.

### 2.2 Canonical JSON Structure
The canonical JSON structure expected by `GraphController.parsePayload()` is:

```json
{
  "nodes": ["A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L"],
  "edges": [
    ["A", "B", 4],
    ["A", "C", 2],
    ["B", "D", 5],
    ["C", "E", 3],
    ["E", "F", 2],
    ["J", "L", 2]
  ],
  "source": "A",
  "destination": "L"
}
```

> **Audit Observation**: In the current `GraphController.parsePayload()` implementation, `source` and `destination` are read from the UI TextFields (`sourceNode.getText()` and `destinationNode.getText()`), overriding any `source`/`destination` keys inside the JSON text block if present.

---

## 3. Current Parsing & Payload Flow

### 3.1 Execution Flow Sequence
```text
[File / Manual Input] ──> TextArea (graphPayload)
                               │
                               ▼
                   GraphController.handleRun()
                               │
                               ▼
                   GraphController.parsePayload()
                               │  ├─ Gson: JsonParser.parseString(raw)
                               │  ├─ Extract nodes: List<String>
                               │  ├─ Extract edges: List<Object[]> ([u, v, int(w)])
                               │  └─ Fetch src/dst/alg/mode from UI controls
                               │
                               ▼
           DemoAlgorithmAdapter.solveShortestPath(request)
                               │  ├─ Enforce validation rules
                               │  └─ Return GraphResponse (hardcoded A→L or fallback)
                               │
                               ▼
                   GraphController.applyResponse()
                               │  ├─ Update KPI chips (Nodes, Edges, Cost)
                               │  ├─ Render path & cost in Result Strip
                               │  └─ GraphCanvas.renderGraph(response)
```

### 3.2 Current Parser Nuances & Limitations
1. **JSON Parser**: Uses `com.google.code.gson.JsonParser.parseString(raw).getAsJsonObject()`.
2. **Numeric Field Truncation**: Edge weights are parsed via `arr.get(2).getAsInt()`. Floating-point numbers (e.g., `4.7`) are silently truncated to integer `4` without error or warning.
3. **Payload Size Bounds**: Current code reads entire file content via `Files.readString(file.toPath())` with no size check. A maximum payload size (e.g., 2 MB) must be enforced to prevent UI freezing or memory exhaustion.

---

## 4. Simulated Semantics (`DemoAlgorithmAdapter`)

`DemoAlgorithmAdapter` simulates backend execution locally:

- **Primary Demo Case**: If `source.equals("A")` and `destination.equals("L")`:
  - **Path**: `["A", "C", "E", "F", "H", "I", "J", "L"]`
  - **Total Cost**: `16`
- **Fallback Case**: For any other valid source and destination:
  - **Path**: `[source, destination]`
  - **Total Cost**: `0`
- **Return Object**: Constructs `GraphResponse` containing `algorithm`, `nodes`, `edges`, `source`, `destination`, `path`, and `totalCost`.

---

## 5. Domain Validation Matrix (Strict Audit Rules)

| Validation Rule | Audit in `DemoAlgorithmAdapter` | Status in Current Code | Proposed Advanced Input Contract | Severity |
| :--- | :--- | :--- | :--- | :--- |
| **Node Count** | `request.getNodes().size() < 10` throws `IllegalArgumentException` | **ENFORCED** | Require $\ge 10$ vertices; block execution if $< 10$. | **ERROR** |
| **Isolated Vertices**| *Not checked in current code* | **MISSING IN CODE** | **MUST BE ENFORCED**: Every vertex $v \in \text{nodes}$ MUST appear in at least one edge in `edges` (degree $> 0$). | **ERROR** (Blocks Apply & Run) |
| **Source Vertex** | `!request.getNodes().contains(request.getSource())` throws exception | **ENFORCED** | Verify source exists in `nodes` list and is non-blank. | **ERROR** |
| **Destination Vertex**| `!request.getNodes().contains(request.getDestination())` throws exception | **ENFORCED** | Verify destination exists in `nodes` list and is non-blank. | **ERROR** |
| **Edge Endpoints** | *Not checked in current code* | **MISSING IN CODE** | Every edge tuple `[u, v, w]` must satisfy $u, v \in \text{nodes}$. | **ERROR** |
| **Edge Weights** | `((Number) edge[2]).doubleValue() < 0` throws exception | **ENFORCED** | Non-negative weight validation ($w \ge 0$). Must be valid 32-bit signed integer ($0 \le w \le 2,147,483,647$). Floating-point or non-numeric values trigger parse error. | **ERROR** |
| **Unique Vertex IDs**| *Not checked in current code* | **MISSING IN CODE** | All vertex IDs in `nodes` must be non-blank and strictly unique. | **ERROR** |
| **Duplicate Edges** | *Not checked in current code* | **MISSING IN CODE** | Detect duplicate edges between identical pairs $(u, v)$. | **WARNING** |
| **Self Loops** | *Not checked in current code* | **MISSING IN CODE** | Detect self-loop edges $(u, u)$. | **WARNING** |

---

## 6. Client-Side Format Conversion & Security Strategy

All conversion and parsing must use **ONLY existing dependencies** (Standard JDK 17 APIs and Gson 2.10.1):

### 6.1 Secure XML Parsing Specification
To prevent XML External Entity (XXE) vulnerabilities and Denial of Service, all XML parsing via `DocumentBuilderFactory` MUST explicitly enforce secure configuration flags:

```java
DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
dbf.setXIncludeAware(false);
dbf.setExpandEntityReferences(false);
```

### 6.2 Plaintext Parser Strategy
- Parses edge list lines (`u v weight`) or adjacency list (`u: v1(w1) v2(w2)`).
- Enforces strict 32-bit integer parsing using `Integer.parseInt(token)` without silent float truncation.

---

## 7. Renderer Boundary & Visual Constraints (`GraphCanvas`)

1. **Fixed Canvas Node Mapping Warning**:
   - `GraphCanvas.java` contains a hardcoded static map `NODE_POSITIONS` with pixel coordinates for nodes `"A"` through `"L"`.
   - **Contract Clarification**: Data models and validation logic **must preserve arbitrary vertex IDs** (e.g. `"V1"`, `"Seattle"`). `GraphCanvas` must **not** be modified per protected contracts. Any vertex outside `"A"`–`"L"` falls back to `NODE_POSITIONS.getOrDefault(node, new double[]{100, 100})`, resulting in overlapping nodes on the visual canvas. This visual limitation must be documented as a canvas renderer constraint without altering vertex data contracts.
2. **Responsive Canvas Scaling**: `scaleTransform` scales content between $0.40\times$ and $1.30\times$ based on canvas viewport dimensions ($1180 \times 580$).
3. **PNG Export**: `GraphCanvas.captureImage()` snapshots the node group using `SnapshotParameters` with transparent background.

---

## 8. Main View Simplification Scope (`graph.fxml`)

In phase `INPUT-02`, the left inspector panel in `graph.fxml` will be simplified:
- **Retained Controls**: Source TextField (`sourceNode`), Destination TextField (`destinationNode`), Algorithm ComboBox (`graphAlgorithm`), Mode ComboBox (`graphMode`), Run Button (`btnGraphRun`), Reset Button (`btnGraphReset`).
- **Replaced Controls**: Remove inline JSON `TextArea` (`graphPayload`) and dropzone from main inspector.
- **New Workspace Trigger**:
  ```text
  ┌─────────────────────────────────────────┐
  │ Dữ liệu đồ thị                          │
  │ [ 12 đỉnh • 18 cạnh • Canonical JSON ]  │
  │ [ Mở nhập liệu nâng cao ]                │
  └─────────────────────────────────────────┘
  ```
