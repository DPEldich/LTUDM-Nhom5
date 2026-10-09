> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 13: Risks & Limitations

Updated 2026-10-07.

## Integration and verification

- Authentication/datasets remain local and in-memory; persistent backend/socket integration has not been implemented or verified. CPU scheduling and Graph shortest-path calculations use real local engines through DemoAlgorithmAdapter; they are no longer hardcoded demo solutions.
- Maven Surefire discovers 0 tests. Functional checks require explicitly running the repository's main-entry runners. Graph owner review includes real FXML, controlled lifecycle/keyboard checks and inspected screenshots; build success alone is insufficient.
- Native Windows Save PNG dialog and remote compatibility of additive GraphResponse fields were not tested. Programmatic canvas capture passed.

## UI and scope

- Java17/OpenJFX17 remain the toolchain. The AtlantaFX migration was cancelled; do not revive it as part of Graph work.
- In-memory AppState does not persist across restarts. Graph snapshots are deliberately isolated from later main input changes.
- Graph simulation is bounded to40 vertices/120 edges/2000 frames. Medium-or-smaller fixtures satisfy demo acceptance, not a large-graph performance or heap-leak certification. Dense graphs, parallel edges and long names may still create clutter. Narrow popup content/tables require scrolling. A* is not always faster than Dijkstra.
- Engine arithmetic is checked long internally, but the compatible GraphResponse cost remains int; larger optimal costs return an error.
- Offscreen Scene images and simulated DPI checks are not a certification of every native OS scaling setting.

See [Graph contract](06_GRAPH_CONTRACT.md) and [owner review](../ui/input/SIM_GRAPH_REVIEW.md).
