> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 14: Roadmap & Work History

## ACTIVE
*(No active implementation roadmap currently open. Project is ready for release/demo or next major feature cycle).*

## COMPLETE
- **NAV-RESP-01** (Cached navigation and CPU listener disposal; reviewed2026-10-07; [review](../ui/input/NAV_RESP_01_REVIEW.md)).
- **SIM-GRAPH-01 → SIM-GRAPH-05 / 02-FIX1** (Real Dijkstra/A* and step-by-step replay; owner reviewed2026-10-07 PASS_WITH_LIMITATIONS; [roadmap](../TODO_SimulationGraph.md), [review](../ui/input/SIM_GRAPH_REVIEW.md), [Graph contract](06_GRAPH_CONTRACT.md)).
- **ANIM-CPU-01 → ANIM-CPU-05** (Six-algorithm step-by-step replay; reviewed2026-10-06; [roadmap](../TODO_AnimationCPU.md), [owner review](../ui/input/ANIM_CPU_REVIEW.md)).
- **ADV-01 / ADV-02** (SRTF/MLFQ and six-algorithm comparison; reviewed2026-10-06; [roadmap](../TODO_ADV.md), [comparison review](../ui/input/ADV_02_REVIEW.md)).
- **INPUT-00 → INPUT-06** (Advanced Graph/CPU input modals; reviewed 2026-10-05; see `../ui/input/INPUT_06_FINAL_REVIEW.md`).
- **AUTH-04** (Final Auth Rebuild Verification & Release Closure)
- **AUTH-03** (Responsive / Compact / Window Polish)
- **AUTH-02** (Visual / Typography / Form Refinement)
- **AUTH-01** (Structural Rebuild of Login/Register)
- **AUTH-00** (Current Auth Audit & Contract Lock)
- **ATX-00.1** (AtlantaFX Version Compatibility Correction)
- **UX-02** (Interaction States & Affordance Polish)
- **UX-01** (Result Hierarchy & Core Workspace Clarity)
- **UI-00 → UI-13.1** (Complete UI redesign from Legacy to Modern 248px Sidebar architecture)

## CANCELLED
- **ATX-01+ (AtlantaFX / LAF Integration)**: Attempted to replace the native `theme.css` with AtlantaFX Primer. **CANCELLED/BLOCKED**. Do not resume this roadmap; the current custom JavaFX CSS is the absolute source of truth.

## HISTORICAL
- Legacy FXML and messy inline CSS have been entirely purged in the UI-13 phase. Do not attempt to revert to absolute `layoutX/Y` positioning.
