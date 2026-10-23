# INPUT-CPU-CONSOLE-01: CPU Scheduling Console Input Implementation Report (Owner Review Loop 2)

## 1. Overview & Objective
Task **INPUT-CPU-CONSOLE-01** implements a dedicated third input mode, **"Nhập tay Console"**, alongside the existing "Nhập tay" (Freeform text) and "Từ file" (File import) modes in the CPU Scheduling Input Workspace Modal (`CpuInputModalController`).

The CPU Console format provides a competitive-programming style raw numeric process specification (`p# arrival burst priority` per row, without headers or declared process counts) with:
- **Canonical Process IDs**: Case-insensitive `p`/`P` prefix with decimal integer $\le 2,147,483,647$ (`P0` permitted). Canonicalized to `P#` without leading zeros (e.g., `p001` and `P1` map to `P1`).
- **Strict Token-Level Validation**: Arrival integer $\ge 0$, burst integer $> 0$, priority signed 32-bit integer (negative, zero, and positive values allowed). ASCII digits only; floats, exponents, and non-ASCII characters rejected.
- **Original Row Order Preservation**: Preserved in raw editor, preview conversions, simulation requests, and simulation engine execution (never sorted by arrival or ID).
- **Duplicate ID Registration**: Registers canonical IDs on first occurrence even on malformed rows (invalid numbers or incomplete arity), ensuring subsequent duplicate IDs are reliably flagged with cross-reference to the first row (Owner Review Loop 1 Finding 1 & Loop 2 Finding 3).
- **Algorithm-Relevant Sidebar Validation**: Sidebar fields for Round Robin (`quantum`), Priority (`priorityMode`), and MLFQ (`mlfqQ0..boost`) validate only when relevant to the active algorithm (Owner Review Loop 1 Finding 4).
- **Unclipped Diagnostics Layout**: Error list items display within `ListView` without clipping or horizontal scroll; hyperlinks (`[Quantum]`, `[Q0]`, `[Dòng #]`) remain fully visible and clickable within the viewport (Owner Review Loop 2 Finding 1).
- **Structured Server Diagnostic Mapping**: Maps `mlfqQ0/Q1/Q2/Boost` before generic `quantum`, maps process errors `processes[i].field` to raw token spans with safe numeric parsing for absurd indexes, and preserves server warnings in cache (Owner Review Loop 1 Finding 2 & Loop 2 Finding 4).
- **Warning State Preservation**: Format conversions and debounced caret checks preserve `"Cảnh báo"` status and warning badges without regressing to green `"Sẵn sàng"` when warnings exist, while still permitting Apply (Owner Review Loop 2 Finding 2).
- **Debounced Typing & Safe Async Cancellation**: ~400ms debounced local validation with lenient `INCOMPLETE` state during typing; immediate cache invalidation on text edits without manual `invalidate()`; stale async callbacks rejected; clean disposal (Owner Review Loop 1 Finding 3 & Loop 2 Finding 5).
- **One-Way Normalization**: Normalizes into canonical JSON, Plaintext, and CSV (`name,arrival,burst,priority`).
- **Strict Isolation**: Zero regressions on Graph Console or simulation engines.

---

## 2. Specification & Contracts

### 2.1 Approved Sample Specification
The approved default sample is:
```text
p5 5 4 2
p1 0 5 2
p4 3 2 3
p2 1 3 1
p6 6 5 1
p3 2 6 4
```
- Exactly 6 processes in the specified order: `P5`, `P1`, `P4`, `P2`, `P6`, `P3`.
- Original row order is strictly preserved throughout validation, serialization, and simulation execution.

### 2.2 Grammar & Rules
- **No Header Line**: The first non-blank, non-comment line is the first process. No declared process count.
- **Data Lines**: Exactly four whitespace-delimited tokens per row: `p# arrival burst priority`.
- **Process ID**: Case-insensitive `p` or `P` prefix followed by decimal nonnegative integer $\le 2,147,483,647$ (`P0` permitted). Canonicalized to `P#` without leading zeros.
- **Arrival Time**: Decimal nonnegative integer $\ge 0$.
- **Burst Time**: Decimal positive integer $> 0$.
- **Priority**: Signed 32-bit integer (range `[-2147483648, 2147483647]`).
- **Comments & Whitespace**: Full-line comments starting with `#` are supported anywhere. Blank lines and arbitrary inter-token spaces/tabs are accepted. Actual line numbers and token offsets (including CRLF) are preserved.
- **Process Count Bounds**: Minimum 4 processes, maximum 1000 processes.
- **Timeline Limit**: Total burst + maximum arrival $\le 2,147,483,647$ (prevents 32-bit simulation overflow).
- **Buffer Bound**: Maximum 2 MB UTF-8 raw text and serialized output.

### 2.3 Validation Matrix
| Rule | Condition | Severity / Behavior |
| :--- | :--- | :--- |
| **Row Arity** | Tokens $\ne 4$ on process row | `ERROR`, points to line character span; `INCOMPLETE` if caret is on line during debounced check |
| **Process ID Prefix** | Does not start with `p` or `P` | `ERROR`, points to ID token span |
| **Process ID Number** | Non-digits, negative, or $> 2^{31}-1$ | `ERROR`, points to ID token span |
| **Arrival Value** | Negative, float, exponent, or $> 2^{31}-1$ | `ERROR`, points to arrival token span |
| **Burst Value** | $\le 0$, float, exponent, or $> 2^{31}-1$ | `ERROR`, points to burst token span |
| **Priority Value** | Out of signed int32 range or non-integer | `ERROR`, points to priority token span |
| **Duplicate Row** | Identical canonical ID and identical values | `ERROR` / duplicate row issue, cross-references first line number |
| **Duplicate ID** | Same canonical ID with differing values | `ERROR`, points to ID token, cross-references first line number |
| **Malformed First ID** | First row has malformed values but resolvable ID | Canonical ID registered immediately; subsequent same ID flagged duplicate |
| **Process Count Range** | $< 4$ or $> 1000$ processes | `ERROR`, global location `-1, -1, -1` |
| **Timeline Range** | Total burst + max arrival $> 2^{31}-1$ | `ERROR`, global location `-1, -1, -1` |
| **Diagnostics Cap** | $> 50$ issues encountered | Capped at 50, item 50 is warning notice: "Quá nhiều lỗi... Các lỗi tiếp theo đã được rút gọn." |
| **Sidebar Validation** | Only relevant fields validated for algorithm | RR validates `quantum`; Priority validates `priorityMode`; MLFQ validates `mlfqQ0..boost`; others ignore |

---

## 3. Owner Review Refactorings (Loops 1 & 2)

### 3.1 Loop 2 Finding 1: Unclipped Hyperlinks & Dynamic Cell Width Binding
- **Problem**: In `target/input-cpu-console-01/screenshots/cpu_console_with_diagnostics_light_940x640.png`, the diagnostic error list rows were clipped at the right with no visible `[Quantum]` or `[Dòng 2]` hyperlinks.
- **Root Causes**:
  1. `lnkRelated.setPrefWidth(Region.USE_PREF_SIZE)` was called. In JavaFX, `Region.USE_PREF_SIZE` is defined as `Double.NEGATIVE_INFINITY` (only valid for `minWidth`/`maxWidth`). Passing it to `setPrefWidth` collapsed the hyperlink preferred width to negative infinity (clamped to 5px padding), rendering the link text invisible.
  2. Guessed constant `lstErrors.getWidth() - 28.0` did not account for actual cell insets and vertical scrollbar width.
- **Resolution**:
  - In `ConsoleEditorPane.setupErrorListCellFactory`:
    - Bound `root.maxWidthProperty()` and `root.prefWidthProperty()` dynamically to `getWidth() - getInsets().getLeft() - getInsets().getRight() - 2.0` using `ListCell`'s own `widthProperty()` and `insetsProperty()`.
    - Removed invalid `setPrefWidth(Region.USE_PREF_SIZE)`.
    - Retained `setMinWidth(Region.USE_PREF_SIZE)` so hyperlink text cannot be shrunk below its computed text width.
    - Added right margin 4px to `lnkRelated` inside `BorderPane` for clean spacing before the scrollbar.
    - `lblContent` in the center of `BorderPane` ellipsizes cleanly (`setTextOverrun(ELLIPSIS)`), preserving full visibility of right-aligned hyperlinks.
  - Added real Scene/CSS layout assertions in `CpuConsoleInteractionTest` and `CpuConsoleVisualCaptureTest` verifying visible bounds within the ListView viewport at 940x640 modal size.

### 3.2 Loop 2 Finding 2: Warning Readiness Preservation across Normalization Format Change
- **Problem**: In `InputWorkspaceController.handleNormalizedTargetFormatChanged`, conversion success unconditionally set status to `"Sẵn sàng"` (`badge-success`), converting valid-but-warning CPU/Graph inputs falsely to green.
- **Resolution**:
  - In `InputWorkspaceController.handleNormalizedTargetFormatChanged`:
    - Checks `warnCount = diagnostics.stream().filter(d -> d.severity() == WARNING).count()`.
    - Sets `"Cảnh báo"` (`badge-warning`) when `warnCount > 0`, restoring `"Sẵn sàng"` (`badge-success`) only when zero warnings exist.
  - In `CpuInputModalController.runLocalConsoleCheck`:
    - Preserves server warnings alongside local warnings (`serverHasWarnings || localHasWarnings` sets `"Cảnh báo"` / `badge-warning`).
  - Added test `testWarningReadinessPreservedAcrossConversionAndDebounce` verifying warning state survives format conversion and caret debounces while still permitting Apply.

### 3.3 Loop 2 Finding 3: Actual Parser Test Suite Expansion in `CpuConsoleParserTest`
- **Problem**: Report previously claimed tests that were not yet in `CpuConsoleParserTest`.
- **Resolution**:
  - Added 3 comprehensive tests to `CpuConsoleParserTest` (now 16 tests in total):
    1. `testDuplicateIdFirstOccurrenceRegisteredEvenIfMalformed`: invalid first row `p001 0 -5 2` (bad burst) followed by `P1 3 2 1`, exactly one duplicate issue pointing to row 1.
    2. `testArityFirstRowThenDuplicateRegistered`: incomplete first row `p001 0` followed by `P1 1 2 3`, duplicate ID pointing to row 1.
    3. `testMassiveInputAccurateProcessCountAndBoundedMemory`: 1050 processes, accurate count 1050, `request == null`, `processRows.size() <= 1000`, `diagnostics.size() <= 50` with truncation notice.

### 3.4 Loop 2 Finding 4: Defensive Parsing of Remote Process Index in `mapServerDiagnostics`
- **Problem**: Remote diagnostics matching `processes[(\d+)]` could throw `NumberFormatException` on absurd index digits (e.g. `processes[999999999999999999].burst`), failing the validation callback.
- **Resolution**:
  - In `CpuInputModalController.mapServerDiagnostics`, wrapped `Integer.parseInt(matcher.group(1))` in `try-catch (NumberFormatException)`, falling back safely to global diagnostic location (`-1, -1, -1`) without failing the callback or leaking internal keys.
  - Added test `testDefensiveAbsurdServerProcessIndex`.

### 3.5 Loop 2 Finding 5: Real UI Delayed Callback & Button Navigation Tests
- **Problem**: Needed verification of actual CPU button interaction with delayed async callbacks and real typing invalidation without manual `invalidate()`.
- **Resolution**:
  - Updated `testExplicitButtonsValidationSuccessAndFailure`:
    - Explicit Normalize with delayed async validator stays on Tab 0 while checking (`btnNormalize.isDisable()` during task execution) and switches to Tab 1 on success.
    - Explicit Normalize failure stays on Tab 0 with error badge and disables Apply.
  - Retained `testRealTextAreaTypingInvalidatesServerCacheAndRejectsStaleDelayedResponses`:
    - Real `txtRawEditor.replaceText(0, 2, "p9")` immediately drops normalized cache and disables Apply/ApplyRun without manual `invalidate()`.
  - Retained `testApplyAndRunCallbackWithOriginalRowOrder`:
    - Apply & Run passes `run == true` and commits tasks in original row order (`P5, P1, P4, P2, P6, P3`).

---

## 4. Verification Evidence & Test Execution

### 4.1 Focused Test Suite Execution Commands & Counts

| Module | Exact Command | Tests Run | Failures | Errors | Result |
| :--- | :--- | :---: | :---: | :---: | :---: |
| **`protocol`** | `.\mvn.cmd -pl protocol test` | 143 | 0 | 0 | **BUILD SUCCESS** |
| **`algorithm-core`** | `.\mvn.cmd -pl algorithm-core test` | 19 | 0 | 0 | **BUILD SUCCESS** |
| **`client` (focused)** | `.\mvn.cmd -pl client -am test "-Dtest=ConsoleInputInteractionTest,ConsoleVisualCaptureTest,ClientInputValidationResponsivenessTest,CpuConsoleInteractionTest,CpuConsoleVisualCaptureTest" "-Dsurefire.failIfNoSpecifiedTests=false"` | 42 | 0 | 0 | **BUILD SUCCESS** |

**Total focused tests across all three modules: 204 tests, 0 failures, 0 errors.**

### 4.2 Breakdown of Tests in `CpuConsoleInteractionTest` (19 tests)
1. `testCpuModalThreeInputModesAndFormatControlVisibility`
2. `testSampleLoadingOrderAndCanonicalRoundtrip`
3. `testProcessCounterAndCustomStatusFormat`
4. `testDuplicateIdFirstOccurrenceRegisteredEvenIfMalformed`
5. `testSidebarInlineErrorsAndFocusNavigationRealScene`
6. `testDefensiveAbsurdServerProcessIndex`
7. `testRelevantOnlySidebarValidation`
8. `testServerDiagnosticsMappingStructuredAndProcessTokens`
9. `testRealTextAreaTypingInvalidatesServerCacheAndRejectsStaleDelayedResponses`
10. `testDisposalCancelsDelayedServerValidationGracefully`
11. `testIncompleteCaretLineInConsoleEditor`
12. `testExplicitButtonsValidationSuccessAndFailure`
13. `testServerValidReadinessSurvivesPendingDebounce`
14. `testWarningReadinessPreservedAcrossConversionAndDebounce`
15. `testModeRoundtripPreservesSeparateDraftsAndEmptyDraft`
16. `testFileLoadingWhileInConsolePreservesConsoleDraft`
17. `testNormalizeOneWayConversionsAndRecovery`
18. `testApplyAndRunCallbackWithOriginalRowOrder`
19. `testGraphModalRegressionSafety`

### 4.3 High-Fidelity Rendered Screenshots
Captured via `CpuConsoleVisualCaptureTest` into `target/input-cpu-console-01/screenshots/`:
1. `cpu_console_light_1366x900.png`: Standard viewport (1366x900) in Light theme with sample loaded and gutter line numbers.
2. `cpu_console_dark_1366x900.png`: Standard viewport (1366x900) in Dark theme.
3. `cpu_console_light_940x640.png`: Small modal layout (940x640) in Light theme.
4. `cpu_console_dark_940x640.png`: Small modal layout (940x640) in Dark theme.
5. `cpu_console_with_diagnostics_light_940x640.png`: Small modal (940x640) in Light theme with invalid burst `-5` on row 2, invalid token `abc` on row 3, visible duplicate ID error on row 4 cross-referencing row 2, **unclipped `[Quantum]` focus hyperlink**, and **unclipped `[Dòng 2]` duplicate cross-reference hyperlink**.
6. `cpu_console_with_diagnostics_dark_940x640.png`: Dark theme counterpart with visible duplicate ID error, unclipped `[Quantum]`, and unclipped `[Dòng 2]` hyperlinks.
7. `cpu_console_normalized_preview_light.png`: CSV preview in Light theme (`name,arrival,burst,priority`).
8. `cpu_console_normalized_preview_dark.png`: CSV preview in Dark theme.

---

## 5. Scope & Regression Safety
- **Graph Console Intact**: Verified via `ConsoleInputInteractionTest` (17 tests) and `ConsoleVisualCaptureTest` (7 screenshots). Base export name remains `graph_normalized`.
- **Freeform & File Modes Intact**: JSON, Plaintext, and CSV freeform parsing in CPU and Graph remain unchanged.
- **Simulation Engines Untouched**: No modifications made to `algorithm-core` execution engines; all 19 tests pass.
- **Protocol Codecs Untouched**: All 143 protocol tests pass without schema alterations.
- **Git baseline**: Clean `14e2fa6` before implementation. Implementation did not modify `RunApplication.md`, trial screenshots, global TODO, CHANGELOG, or matrix files. Owner closeout updates TODO separately.
- **Conversation ID**: `547ecd12-6748-4f97-914a-e032d98ba224`.
- **Owner Review Status**: Completed implementation and verified all review findings. Ready for Owner Review.
