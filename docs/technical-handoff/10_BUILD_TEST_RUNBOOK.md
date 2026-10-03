# 10: Build, Test, & Runbook

## 1. Toolchain
- **Java**: JDK 17 (Source & Target).
- **JavaFX**: OpenJFX 17.0.12 (via Maven dependencies).
- **Build Tool**: Maven 3+.

## 2. Verified Commands (Windows Powershell / CMD)
To ensure the project compiles correctly and all tests pass without modifying the source:

```powershell
.\mvn.cmd clean compile
```
*(Expects `BUILD SUCCESS` with 0 compile errors).*

```powershell
.\mvn.cmd test
```
*(Expects `BUILD SUCCESS` and `Tests run: X, Failures: 0, Errors: 0`). Note: Tests currently only invoke validation runners.*

```powershell
.\mvn.cmd javafx:run
```
*(Boots the application by triggering the `javafx-maven-plugin` executing `com.algorithmstudio.App`).*

## 3. Packaging Assumptions
- No explicit `jpackage` configuration is currently embedded in the `pom.xml`.
- The `Launcher.java` class acts as a standard `public static void main` shim to boot the app without requiring complex Java module-path arguments. 
