> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 07: CPU Scheduling Contract

## 1. Responsibilities & Separation
The CPU Scheduling workspace operates identically in structure to the Graph workspace.
- **`CpuController` (UI)**: Manages layout, captures JSON input, formats the Process Table, and coordinates results.
- **`GanttChartPane` (UI)**: Custom JavaFX component responsible *only* for rendering the visual Gantt timeline blocks and time ticks.
- **`AlgorithmClient` (Service)**: Interface for submitting `CpuRequest` and receiving `CpuResponse`.

## 2. Input Contract
- **Algorithms Supported**: FCFS, non-preemptive SJF/Priority, Round Robin (RR), SRTF, MLFQ.
- **MLFQ**: Three RR queues with positive integer quanta (defaults 2/4/8) and periodic boost (default 20). Higher-queue arrivals preempt and preserve the remaining quantum; boost preserves FIFO Q0→Q1→Q2 with the unfinished running process at the front of its old queue. Arrivals at the boost time join Q0 before boost. No I/O, one CPU, zero context-switch cost.
- **Quantum**: Only applicable and required for `RR`. Must be `> 0`.
- **Payload Format**: JSON array of objects `[{name, arrival, burst, priority}]`.
- **Validation Rules**:
  - Minimum 4 processes required.
  - `burst > 0` and `arrival >= 0`.
  - Unique nonblank names (IDLE is reserved) and signed 32-bit integer fields; priority is required for Priority, defaults to 1 when missing outside Priority. Timeline overflow is rejected.
  - Advanced input accepts JSON/plaintext/CSV through the shared overlay modal; only Apply commits canonical JSON. File input is UTF-8 and bounded to 2 MB. CPU XML is not advertised.

## 3. Execution Flow
`CpuSchedulingEngine` is the shared pure Java event-driven implementation. Limits: 1,000 processes, 2,000 segments, 50,000 events and signed 32-bit timeline. The adapter/UI enforce at least four processes; the pure engine accepts one-process fixtures. It copies input and returns no partial success on a budget error. Parsing/scheduling run on a daemon worker; generation tokens discard stale completions after configuration changes, Apply, navigation or window closure. Selection changes parameters only; Run, Reset and Apply & Run explicitly execute.

Metrics: CT=completion, TAT=CT−arrival, WT=TAT−burst, RT=firstStart−arrival. `avgCompletion` remains average absolute CT; `avgTurnaround` is average TAT, never interchangeable. CSV exports Process/Arrival/Burst/Priority/CT/TAT/WT/RT with quoted names.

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
- **Compact Metrics**: Default RR q=3 sample displays Avg WT 9.67, average CT 16.67, throughput 0.24, makespan 25 (Avg TAT is 13.83). Values come from the engine.
- **Process Table**: Secondary analytical detail below the metrics.
- **Selector**: Equal 36px buttons in two rows of three, horizontal/vertical gaps 8px. RR/Priority/MLFQ show only applicable parameters, including in advanced input. Cancel preserves committed data; Apply commits; Apply & Run executes once.
- **Gantt**: Track and ticks share cumulative coordinates; horizontal scrolling and complete segment tooltips. Rendering width is bounded to 24,000px; very dense/extreme-duration labels may require tooltips. Inspector and modal configuration scroll vertically in small windows.

## 5. Algorithm comparison (ADV-02)

`Compare Algorithms` follows Run and precedes Reset. It opens a shared-shell overlay with loading/error/ready states. `CpuController` captures committed canonical JSON and all raw configuration values on click; a separate daemon worker calls strict `CpuComparisonSnapshot.capture(...)` and `CpuComparisonService.compare(...)`. Compare validates RR, Priority mode and all four MLFQ values even when another algorithm is selected. Cancelled advanced-input drafts never become comparison input.

The immutable snapshot creates independent requests for FCFS, SJF, Priority, RR, SRTF and MLFQ. The service executes the same real CPU engine, fails without partial results, and scalar-copies all six responses into immutable metric entries. Charts preserve that algorithm order; the table sorts by raw Avg WT. Ties within 1e-9 use competition ranks (1,1,3) with stable algorithm order; every minimum WT/TAT tie receives its respective best badge. Display rounding to two decimals never determines ranking. RT measures first response, TAT turnaround; neither substitutes average CT.

Compare never applies a scheduling response to the main process table/Gantt, edits committed input or changes selected/configured algorithms. X, footer/error close, Escape, backdrop, navigation, another modal and window hiding cancel the Future with interruption and invalidate the generation. Reopening starts a fresh snapshot; late results cannot populate it. Default Run buttons are temporarily suspended, Tab/ShiftTab stay inside the overlay and focus returns to Compare.

The modal reuses application light/dark tokens, fixed header/footer and a scrollable body. Two equally sized chart cards sit beside each other when their actual available inner width is at least 900px; otherwise they stack. Each chart has six consistently colored rows, a numeric value and its own scale starting at zero. Zero maxima produce empty finite bars. The table has six rows and WT/TAT/RT/rank columns. Times are simulated units, not assumed milliseconds. Configuration values remain visible through wrapping.

Evidence and execution commands: `docs/ui/input/ADV_02A_REPORT.md`, `ADV_02B_REPORT.md`, `ADV_02_REVIEW.md`; screenshots under `docs/ui/screenshots/advanced-cpu/adv02/`.

## 6. Step-by-step CPU simulation (ANIM-CPU)

The **Mô phỏng từng bước** button in the Gantt header opens a shared overlay for the currently selected algorithm. It captures committed Apply data and relevant configuration at click time, independently of an older main scheduling result. Draft input is excluded. Snapshot parsing/validation and trace generation run on a separate daemon worker; the popup starts at frame0 without autoplay.

`CpuSimulationSnapshot.capture(...)` follows Run applicability: FCFS/SJF/SRTF ignore unrelated hidden configuration, RR validates quantum, Priority validates mode/priority and MLFQ validates Q0/Q1/Q2/boost. This differs deliberately from Compare's validate-all contract. UI requires at least four processes; the pure engine accepts one-process fixtures.

`CpuSchedulingEngine.scheduleWithTrace(request)` or `scheduleWithTrace(snapshot)` records decisions inside the same scheduling loops used by ordinary `schedule(request)`. Normal Run/Compare allocate no recorder. `CpuSimulationTrace` holds immutable frames/events/reasons, sparse process/queue deltas, checkpoints every128 frames including frame0, snapshot and a defensive-copy final response. Restore uses checkpoint+delta rather than calling the scheduler again. Reasons recursively freeze nested collections/scalars; mutable numeric values are copied or rejected.

Frame0 is pre-admission at t=0. Later frames describe the state after all events at their timestamp: execution/completion → arrivals → MLFQ boost → expiry/requeue/demotion if boost did not replace it → dispatch. Event types include arrival, dispatch, retain, preempt, quantum expiry, requeue, demote, boost, complete and idle boundaries. Gantt segment merging never removes a quantum/boost decision from trace. In particular, SRTF equality retains the running process with reason `SRTF_EQUAL_RETAIN`; inspect the reason rather than assuming that this case has event type RETAIN.

Trace-only limits, checked before retained appends:

| Budget | Limit |
| --- | ---: |
| Frames, including frame0/final | 10,000 |
| Events plus process/queue delta operations | 100,000 |
| Total checkpoint process records plus queue memberships | 200,000 |
| Retained explanation UTF-16 characters | 4,000,000 |

Ordinary engine limits remain 1,000 processes, 2,000 segments, 50,000 scheduling iterations/events and signed32-bit timeline. Exceeding trace limits produces a guided error with no partial session; valid ordinary Run can still succeed. Large process names can amplify repeated explanations, which is why operation count alone is insufficient. These are retained-data bounds, not a claim that all temporary allocations or JavaFX nodes are constant-size.

`CpuReplaySession` is pure Java, with injectable `LongSupplier` clock and READY/PLAYING/PAUSED/FINISHED states. It supports play/pause, previous/next, reset, tick and speeds0.5×/1×/2×. At1× each positive event interval takes one wall-clock second; simulated time interpolates between timestamps. Long idle intervals are compressed similarly. Same-timestamp admission is atomic during play but remains reachable by individual step controls. Clock handling preserves elapsed overshoot and prevents backward-clock reuse. Reset returns frame0 and keeps snapshot/speed; finishing stops playback and requires Reset before replaying.

`CpuReplayView` exposes immutable queue/process views, playhead and button capabilities. Only the running process consumes burst/quantum during interpolation; executed+remaining=burst. CT/WT/TAT/RT stay unavailable until each process completes. Final averages/throughput/makespan are optional until FINISHED; UI formatting uses `OrThrow` accessors only after that guard. `avgCompletion` and `avgTurnaround` retain their distinct meanings.

The popup uses independent Gantt nodes, a persistent virtualized table and lists for Ready or Q0/Q1/Q2. Queue/explanation items change only at milestones; row identities survive interpolation. Remaining quantum and the growing block update with playhead. Future blocks are hidden; current tooltips report the executed endpoint/duration rather than future final duration. All close routes stop the Timeline, close/clear replay models, interrupt pending work and invalidate generation; late callbacks cannot populate a reopened session. Main canonical data, selection/configuration, response, Gantt/table and CSV source are preserved by replay and dismissal.

Measured limit case: 2,000 Gantt segments retain2,001 track children and take approximately1.87–2.01s initial layout and150–162ms for one measured update/layout on the validation machine. Replay clock catches elapsed time; rendering at this maximum can visibly drop frames. Trace serialization1.41–1.58MB for1,000 simultaneous arrivals is not heap usage. Use the small canonical fixtures in [owner review](../ui/input/ANIM_CPU_REVIEW.md) for classroom demonstration; native CSV Save and heap leak profiling remain outside automated evidence.
