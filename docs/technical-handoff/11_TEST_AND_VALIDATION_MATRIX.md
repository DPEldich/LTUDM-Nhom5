# 11: Test & Validation Matrix

## 1. Automated Unit Tests (JUnit)
**WARNING**: There are currently **NO active automated unit tests with assertions** in this project.
Running `mvn test` successfully compiles the test classes but executes 0 valid assertion paths. Do not report "All tests pass" as proof of business logic validity; it only proves compilation success.

## 2. Visual Validation Runners
The `src/test/java/com/algorithmstudio/` directory contains numerous utility classes ending in `*ValidationRunner.java`.
- **Type**: Custom JavaFX Application execution scripts (`public static void main`).
- **How Executed**: Manually via IDE or Maven Exec Plugin (`mvn exec:java`).
- **What they prove**: They boot isolated instances of the UI (e.g. `Auth03ValidationRunner` boots only the Auth window) and use JavaFX `Robot` or `WritableImage` to automatically capture screenshots in various resolutions and themes.
- **Has Assertions?**: No. They rely on human manual review of the generated `.png` artifacts in `docs/ui/screenshots/`.

| File | Type | How Executed | Has Assertions? | What It Proves |
|------|------|--------------|-----------------|----------------|
| `Auth*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Auth layout and 2/3 window rule renders correctly. |
| `Ui*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Typography, states, and responsive breakpoints render without clipping. |
| `Ux*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Interaction states and workspace visual hierarchies. |
| `Ui10SidebarBreakpointTest` | JUnit (Empty/No-op) | `mvn test` | No | Currently executes 0 tests. |
