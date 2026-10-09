> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 10: Build, Test, & Runbook

## 1. Toolchain
- **Java**: JDK 17 (Source & Target).
- **JavaFX**: OpenJFX 17.0.12 (via Maven dependencies).
- **Build Tool**: Maven 3+.

## 2. Verified Commands (Windows Powershell / CMD)
To compile the project and run the build checks without modifying the source:

```powershell
.\mvn.cmd clean compile
```
*(Expects `BUILD SUCCESS` with 0 compile errors).*

```powershell
.\mvn.cmd test
```
*(Expects `BUILD SUCCESS`; Surefire currently executes0 tests. Explicit assertion runners must be invoked separately using the commands and matrix in [11_TEST_AND_VALIDATION_MATRIX.md](11_TEST_AND_VALIDATION_MATRIX.md). `mvn test` does not invoke those runners.)*

```powershell
.\mvn.cmd javafx:run
```
*(Boots the application by triggering the `javafx-maven-plugin` executing `com.algorithmstudio.App`).*

## 3. Packaging Assumptions
- No explicit `jpackage` configuration is currently embedded in the `pom.xml`.
- The `Launcher.java` class acts as a standard `public static void main` shim to boot the app without requiring complex Java module-path arguments.
