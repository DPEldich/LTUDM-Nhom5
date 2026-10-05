# 07: CPU Scheduling Contract

## 1. Responsibilities & Separation
The CPU Scheduling workspace operates identically in structure to the Graph workspace.
- **`CpuController` (UI)**: Manages layout, captures JSON input, formats the Process Table, and coordinates results.
- **`GanttChartPane` (UI)**: Custom JavaFX component responsible *only* for rendering the visual Gantt timeline blocks and time ticks.
- **`AlgorithmClient` (Service)**: Interface for submitting `CpuRequest` and receiving `CpuResponse`.

## 2. Input Contract
- **Algorithms Supported**: FCFS, SJF, Priority, Round Robin (RR).
- **Quantum**: Only applicable and required for `RR`. Must be `> 0`.
- **Payload Format**: JSON array of objects `[{name, arrival, burst, priority}]`.
- **Validation Rules**:
  - Minimum 4 processes required.
  - `burst > 0` and `arrival >= 0`.
  - Unique nonblank names and signed 32-bit integer fields; priority is required for Priority, defaults to 1 when missing outside Priority. Timeline overflow is rejected.
  - Advanced input accepts JSON/plaintext/CSV through the shared overlay modal; only Apply commits canonical JSON. File input is UTF-8 and bounded to 2 MB. CPU XML is not advertised.

## 3. Execution Flow
```text
[Validated canonical JSON] ──> CpuController.handleRun()
                 │
                 ├─> Parse JSON to CpuRequest
                 ├─> Call AlgorithmClient.scheduleCpu(request)
                 │
                 └─< Return CpuResponse
                     ├─> Update KPI Metrics (Avg Wait, Avg Comp, Throughput, Makespan)
                     ├─> Populate TableView with ProcessMetric rows
                     └─> Call GanttChartPane.renderGantt(response)
```

## 4. Visual Result Hierarchy
- **Dominant Visual**: The Gantt Timeline takes visual priority at the top.
- **Compact Metrics**: Displayed horizontally (`TG chờ TB  6.8 | Hoàn tất TB  17.7 | Thông lượng  0.24 | Makespan  25`).
- **Process Table**: Secondary analytical detail below the metrics.
