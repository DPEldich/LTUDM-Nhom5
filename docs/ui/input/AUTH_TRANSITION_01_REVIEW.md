# AUTH-TRANSITION-01 — Login/workspace scene bridge

2026-10-07 — DONE, owner review PASS.

Successful login calls App.enterWorkspace(); logout clears the account immediately and uses the same transition coordinator in reverse. Startup still loads its initial scene directly. The outgoing scene snapshot fades180ms into a minimal brand screen, which receives a painted pulse before destination FXML loading. After destination creation/size setup, a300ms fade plus10px settle reveals the real UI. A90ms bridge delay gives the short transition a coherent rhythm; actual duration also includes loading time. There is no fake percentage/progress animation or prolonged artificial wait.

AppSceneTransition admits one transition at a time. Destination content is disabled until cover removal; duplicate/conflicting requests are ignored. It cancels delayed loading/playback on Window hidden and guards queued callbacks with a generation. Load failures expose a retry button rather than leaving an indefinitely busy screen. The brand screen follows the light/dark palette. Snapshot is released after outgoing fade.

App scenes record their controller owner. Stage scene replacement alone does not detach the old Scene's nodes, so the coordinator explicitly disposes LoginController/MainController. This covers account-page logout as well as the sidebar menu, stopping workers/replay and removing owned listeners. Wrapped dark-auth destinations retain their gradient via the ancestor-theme selector. Existing form fields, authentication validation and window-size policy remain intact.

Verification: SceneTransitionRunner14 PASS: actual successful login, duplicate/conflicting requests, main reveal/cover removal/input restored, immediate account clearing, actual logout to login with focus restored, login again, hiding during transition and no delayed restart. AuthRefreshRunner22 PASS as form regression. Maven test-compile passed. Inspected [light bridge](../screenshots/scene-transition/login-bridge.png) and [dark logout bridge](../screenshots/scene-transition/logout-bridge-dark.png). These are exact Scene captures, not a native video/performance certification. Window sizes still follow the existing auth/main policies; the opaque bridge covers destination preparation and resize.

Reproduce: `mvn.cmd -q test-compile exec:java -Dexec.mainClass=com.algorithmstudio.SceneTransitionRunner -Dexec.classpathScope=test -Dexec.cleanupDaemonThreads=false`.
