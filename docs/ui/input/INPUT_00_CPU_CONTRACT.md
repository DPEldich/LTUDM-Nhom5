# INPUT-00: CPU Scheduling Current Contract Audit (Refactored)

> Historical INPUT-00 baseline. ADV-01/ADV-02 superseded CPU scheduling/demo assumptions on 2026-10-06 with six real algorithms and comparison. Current behavior is documented in [07_CPU_CONTRACT](../../technical-handoff/07_CPU_CONTRACT.md), [ADV_01_REVIEW](ADV_01_REVIEW.md) and [ADV_02_REVIEW](ADV_02_REVIEW.md). The original audit below is retained as evidence of its time.

## 1. Executive Summary & Audit Scope
This document locks the CPU Scheduling input contract for **Algorithm Studio (AlgoVisual)** following an empirical code audit of `CpuController.java`, `cpu.fxml`, `CpuRequest.java`, `CpuResponse.java`, `ProcessTask.java`, `ProcessMetric.java`, `GanttSegment.java`, `GanttChartPane.java`, `AlgorithmClient.java`, and `DemoAlgorithmAdapter.java`.

---

## 2. Request Schema & Data Models

### 2.1 Java DTO Schema vs Controller Parsing Fallbacks
An empirical code audit reveals a clear distinction between `ProcessTask` DTO constructor defaults and `CpuController.parsePayload()` JSON parsing fallbacks:

#### `ProcessTask` DTO (`com.algorithmstudio.model.ProcessTask`)
- **No-Arg Constructor Defaults**: `name = null`, `arrival = 0`, `burst = 0`, `priority = 0`.
- **Parametrized Constructor**: `ProcessTask(String name, int arrival, int burst, int priority)`.

#### `CpuRequest` DTO (`com.algorithmstudio.model.CpuRequest`)
| Field Name | Type | DTO Default | Description / Constraint |
| :--- | :--- | :--- | :--- |
| `algorithm` | `String` | `"RR"` | Selected scheduling algorithm (`"FCFS"`, `"SJF"`, `"Priority"`, `"RR"`). |
| `quantum` | `int` | `3` | Time quantum for Round Robin ($>0$). |
| `priorityMode` | `String` | `"Lower number = higher priority"` | Priority sorting convention string. |
| `processes` | `List<ProcessTask>`| `new ArrayList<>()` | Process task definitions. |

#### DTO Defaults vs Controller Parsing Fallbacks
When parsing JSON objects in `CpuController.parsePayload()`, missing fields are supplied with controller-level fallback defaults:

| Field Name | DTO Field Default | `CpuController.parsePayload()` Fallback | Validation Requirement |
| :--- | :--- | :--- | :--- |
| `name` | `null` | `"P" + (index + 1)` (e.g. `"P1"`) | Non-blank String, unique across process list. |
| `arrival` | `0` | `0` | Finite non-negative 32-bit integer ($\ge 0$). |
| `burst` | `0` | `1` | Finite strictly positive 32-bit integer ($> 0$). |
| `priority` | `0` | `1` | Any valid signed 32-bit integer ($-\infty < \text{priority} < \infty$). |

> **Audit Correction — Priority Values Policy**: The CPU scheduling contract does **not** restrict priority values to an artificial range (such as 1–10). Any valid signed 32-bit integer is contract-representable. The active interpretation policy is specified by `priorityMode` (`"Lower number = higher priority"` vs `"Higher number = higher priority"`).

### 2.2 Canonical JSON Structure
The canonical JSON structure for CPU scheduling is a JSON Array of Process Objects:

```json
[
  {"name": "P1", "arrival": 0, "burst": 5, "priority": 2},
  {"name": "P2", "arrival": 1, "burst": 3, "priority": 1},
  {"name": "P3", "arrival": 2, "burst": 6, "priority": 4},
  {"name": "P4", "arrival": 3, "burst": 2, "priority": 3},
  {"name": "P5", "arrival": 5, "burst": 4, "priority": 2},
  {"name": "P6", "arrival": 6, "burst": 5, "priority": 1}
]
```

---

## 3. Current Parsing & Payload Flow vs Planned File Support

### 3.1 Current Code Payload Flow
> **Audit Finding**: `CpuController.java` currently **has NO file-loading path** (no file chooser button or dropzone exists in `cpu.fxml`). The current UI captures input solely via manual typing into the raw JSON `TextArea` (`cpuPayload`).

```text
[Manual Typing in TextArea] ──> TextArea (cpuPayload)
                                     │
                                     ▼
                         CpuController.handleRun()
                                     │
                                     ▼
                         CpuController.parsePayload()
                                     │  ├─ Gson: JsonParser.parseString(raw).getAsJsonArray()
                                     │  ├─ Extract ProcessTask list (applying fallbacks if missing)
                                     │  └─ Read quantum, algorithm, priorityMode from controls
                                     │
                                     ▼
                  DemoAlgorithmAdapter.scheduleCpu(request)
                                     │  ├─ Enforce process count (>=4), burst>0, arrival>=0, quantum>0
                                     │  └─ Return CpuResponse (RR sample case vs dynamic FCFS)
                                     │
                                     ▼
                          CpuController.applyResponse()
                                     │  ├─ Update KPI metrics (Avg Wait, Avg Comp, Throughput, Makespan)
                                     │  ├─ Populate TableView<ProcessMetric> tableCpu
                                     │  └─ GanttChartPane.renderGantt(response)
```

### 3.2 Planned File Support (Advanced Input Workspace Scope)
File loading for CPU (`.json`, `.csv`, `.txt`, `.xml`) will be introduced in `INPUT-03` via the new `CpuInputModal`. File sizes will be bounded (max 2 MB) to prevent thread exhaustion.

---

## 4. Simulated Semantics (`DemoAlgorithmAdapter`)

`DemoAlgorithmAdapter` provides two execution modes:

- **Primary Demo Case (RR Sample)**: If algorithm is `RR`, process count is `6`, and `quantum == 3`:
  - Returns exact pre-computed 10 `GanttSegment` entries and 6 `ProcessMetric` entries.
  - KPI Metrics: `avgWait = 6.8`, `avgCompletion = 17.7`, `throughput = 0.24`, `makespan = 25`.
- **Dynamic Simulation Case**: For all other process list configurations:
  - Sorts process tasks by `arrival`.
  - Simulates non-preemptive execution timelines, inserting `"IDLE"` segments when CPU is unallocated between arrival gaps.
  - Computes `completion`, `waiting` per process, `avgWait`, `avgCompletion`, `throughput`, and `makespan`.

---

## 5. Domain Validation Matrix (Strict Audit Rules)

| Validation Rule | Audit in `DemoAlgorithmAdapter` | Status in Current Code | Proposed Advanced Input Contract | Severity |
| :--- | :--- | :--- | :--- | :--- |
| **Process Count** | `processes.size() < 4` throws `IllegalArgumentException` | **ENFORCED** | Require $\ge 4$ processes; block execution if $< 4$. | **ERROR** |
| **Burst Time** | `p.getBurst() <= 0` throws `IllegalArgumentException` | **ENFORCED** | Strictly positive 32-bit integer ($burst > 0$). | **ERROR** |
| **Arrival Time** | `p.getArrival() < 0` throws `IllegalArgumentException` | **ENFORCED** | Non-negative 32-bit integer ($arrival \ge 0$). | **ERROR** |
| **Quantum (RR)** | `quantum <= 0` when algorithm is `RR` throws `IllegalArgumentException` | **ENFORCED** | Require $quantum > 0$ when Round Robin selected. | **ERROR** |
| **Process Names**| Controller supplies `"P1"`, `"P2"` if missing | **PARTIAL** | Process names must be non-blank String and unique across process list. | **ERROR** |
| **Priority Values**| Any 32-bit `int` accepted | **ENFORCED** | Require valid signed 32-bit integer. No artificial bounds. | **ERROR** |

---

## 6. Client-Side Format Conversion & Security Strategy

All conversion and parsing must use **ONLY existing dependencies** (Standard JDK 17 APIs and Gson 2.10.1):

### 6.1 Secure XML Parsing Specification
XML parsing for CPU processes via `DocumentBuilderFactory` MUST disable DOCTYPE declarations and external entities:

```java
DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
dbf.setXIncludeAware(false);
dbf.setExpandEntityReferences(false);
```

### 6.2 CSV / Plaintext Parser Strategy
- Accepts headers: `Process, Arrival, Burst, Priority` or `name, arrival, burst, priority`.
- Parses numeric fields with `Integer.parseInt(token.trim())`. Floating-point values or non-integer tokens trigger parse error (no silent rounding/truncation).

---

## 7. Renderer Boundary & Visual Constraints (`GanttChartPane` & `tableCpu`)

1. **Gantt Segment Proportions**: `GanttChartPane` binds each segment block's `prefWidth` to `track.widthProperty().multiply(duration / makespan)`.
2. **Gantt Styling Classes**: Color-coded dynamically via style classes: `.gantt-block-idle`, `.gantt-block-a`, `.gantt-block-b`, `.gantt-block-c`, `.gantt-block-d`.
3. **Table Column Mapping**: `tableCpu` maps columns `colProcess` (`processName`), `colArrival` (`arrival`), `colBurst` (`burst`), `colPriority` (`priority`), `colCompletion` (`completion`), `colWaiting` (`waiting`). Process names are left-aligned; all numeric columns are right-aligned.
4. **CSV Export**: `CpuController.handleExportCsv()` formats table rows into CSV format.

---

## 8. Main View Simplification Scope (`cpu.fxml`)

In phase `INPUT-03`, the left inspector panel in `cpu.fxml` will be simplified:
- **Retained Controls**: Algorithm selection segmented buttons (`algToggleGroup`), Quantum field (`txtQuantum`), Priority Mode ComboBox (`cmbPriorityMode`), Run Button (`btnCpuRun`), Reset Button (`btnCpuReset`).
- **Replaced Controls**: Remove raw JSON `TextArea` (`cpuPayload`) from main inspector.
- **New Workspace Trigger**:
  ```text
  ┌─────────────────────────────────────────┐
  │ Dữ liệu tiến trình                      │
  │ [ 6 tiến trình • Canonical JSON ]        │
  │ [ Mở nhập liệu nâng cao ]                │
  └─────────────────────────────────────────┘
  ```
