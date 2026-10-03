# 13: Risks & Limitations

## 1. BLOCKER / HIGH
- **No Backend / Fake Data**: The application currently has ZERO network connectivity. Auth is fake, data is fake, and algorithm solutions are hardcoded for specific demo paths in `DemoAlgorithmAdapter.java`. Any task attempting to "save to database" will fail unless a backend is explicitly built first.
- **Automated Regression Gap**: `mvn test` runs 0 assertions. UI regressions are caught manually via screenshot comparison. Modifying core CSS files (`theme.css`) poses a high risk of breaking layout invisibly.

## 2. MEDIUM
- **Blocked Ecosystem Upgrades**: The `AtlantaFX` UI dependency spike (ATX-01) failed/was cancelled. The project is strictly anchored to Java 17 and OpenJFX 17, preventing the usage of modern JavaFX 21+ libraries without a major toolchain migration.
- **State Loss**: Because `AppState` is purely in-memory, navigating away, modifying profile data, and then restarting the app results in total data loss.

## 3. LOW
- **Simulated DPI**: Some `ValidationRunner` files attempt to simulate HiDPI scaling, which is a close approximation but not a perfect 1:1 match for native Windows OS scaling.
