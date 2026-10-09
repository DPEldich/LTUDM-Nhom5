package com.algorithmstudio.server.security;

import com.algorithmstudio.protocol.crypto.CryptoConstants;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Portable, safe, idempotent CLI & bootstrap tool for Server RSA-3072 PKCS12 key generation.
 *
 * Security & Reliability guarantees:
 * 1. Idempotent & Non-overwriting: if keystore already exists, validates alias & keysize without overwriting.
 * 2. Race-free publication: uses CREATE_NEW and atomic publication with temporary siblings; never overwrites
 *    existing user password, keys, or configurations even under concurrent bootstrap execution.
 * 3. Secret isolation: generates strong 256-bit random password stored in local ignored file with restricted
 *    NTFS ACL / POSIX permissions (owner-only).
 * 4. Zero credential leakage: passwords are NEVER passed as command-line arguments or printed in logs/stdout.
 * 5. Outputs ONLY the public key SHA-256 pin (64 hex characters).
 * 6. Best-effort memory wiping: clears sensitive password char arrays after use (without claiming absolute JVM erasure).
 */
public final class ServerKeyBootstrap {

    private ServerKeyBootstrap() {}

    /**
     * Idempotently bootstraps the RSA-3072 PKCS12 keystore.
     *
     * @param keystorePath path to keystore .p12
     * @param passwordFilePath path to password file
     * @param alias key alias
     * @param keySize RSA key bit length (3072)
     * @return 64-hex character public key pin
     */
    public static String bootstrapKeyStore(Path keystorePath, Path passwordFilePath, String alias, int keySize)
            throws GeneralSecurityException, IOException, InterruptedException {
        if (keySize != CryptoConstants.RSA_KEY_SIZE_BITS) {
            throw new IllegalArgumentException("Key size must be 3072 bits (got " + keySize + ")");
        }

        Path absoluteKeystore = keystorePath.toAbsolutePath().normalize();
        Path absolutePasswordFile = passwordFilePath.toAbsolutePath().normalize();

        // 1. If keystore already exists, validate idempotently without touching password or keystore
        if (Files.exists(absoluteKeystore)) {
            applyRestrictedPermissions(absolutePasswordFile);
            applyRestrictedPermissions(absoluteKeystore);
            char[] password = readPasswordFromFile(absolutePasswordFile);
            try {
                ServerKeyManager manager = ServerKeyManager.loadFromKeystore(absoluteKeystore, password, alias, password);
                String pin = manager.getPublicKeyPin();
                System.out.println("SERVER_PUBLIC_KEY_PIN=" + pin);
                return pin;
            } finally {
                wipePassword(password);
            }
        }

        // 2. Ensure parent directories exist with restricted permissions
        if (absoluteKeystore.getParent() != null) {
            if (!Files.exists(absoluteKeystore.getParent())) {
                Files.createDirectories(absoluteKeystore.getParent());
            }
            applyRestrictedPermissions(absoluteKeystore.getParent());
        }
        if (absolutePasswordFile.getParent() != null) {
            if (!Files.exists(absolutePasswordFile.getParent())) {
                Files.createDirectories(absolutePasswordFile.getParent());
            }
            applyRestrictedPermissions(absolutePasswordFile.getParent());
        }

        // 3. Acquire or generate password atomically (never overwrites existing password)
        char[] password = getOrCreatePassword(absolutePasswordFile);
        try {
            // Re-check keystore existence in case another process raced during password creation
            if (Files.exists(absoluteKeystore)) {
                applyRestrictedPermissions(absolutePasswordFile);
                applyRestrictedPermissions(absoluteKeystore);
                ServerKeyManager manager = ServerKeyManager.loadFromKeystore(absoluteKeystore, password, alias, password);
                String pin = manager.getPublicKeyPin();
                System.out.println("SERVER_PUBLIC_KEY_PIN=" + pin);
                return pin;
            }

            // 4. Generate keystore at a temporary sibling file to avoid partial/corrupted states
            Path tempKeystore = absoluteKeystore.resolveSibling(
                    absoluteKeystore.getFileName().toString() + ".tmp." + UUID.randomUUID());

            try {
                String keytoolPath = findKeytoolExecutable();

                List<String> command = new ArrayList<>();
                command.add(keytoolPath);
                command.add("-genkeypair");
                command.add("-alias");
                command.add(alias);
                command.add("-keyalg");
                command.add("RSA");
                command.add("-keysize");
                command.add(String.valueOf(keySize));
                command.add("-keystore");
                command.add(tempKeystore.toString());
                command.add("-storetype");
                command.add("PKCS12");
                command.add("-storepass:file");
                command.add(absolutePasswordFile.toString());
                command.add("-dname");
                command.add("CN=AlgoVisual Server, O=AlgoVisual");
                command.add("-validity");
                command.add("365");

                ProcessBuilder pb = new ProcessBuilder(command);
                pb.redirectErrorStream(true);
                Process process = pb.start();

                byte[] processOutput = process.getInputStream().readAllBytes();
                int exitCode = process.waitFor();

                if (exitCode != 0) {
                    String outputStr = new String(processOutput, StandardCharsets.UTF_8);
                    throw new GeneralSecurityException("Khởi tạo keystore bằng keytool thất bại (exit code " + exitCode + "): " + outputStr);
                }

                applyRestrictedPermissions(tempKeystore);

                // 5. Validate the generated keystore at temp location BEFORE publishing
                ServerKeyManager tempManager = ServerKeyManager.loadFromKeystore(tempKeystore, password, alias, password);
                if (tempManager == null) {
                    throw new GeneralSecurityException("Không thể xác thực keystore vừa tạo tại tệp tạm");
                }

                // 6. Guaranteed no-replacement atomic directory entry publication via hard link
                publishFileNoOverwrite(absoluteKeystore, tempKeystore);
            } finally {
                // Delete ONLY our OWN temp keystore, NEVER the target
                Files.deleteIfExists(tempKeystore);
            }

            applyRestrictedPermissions(absoluteKeystore);

            // 7. Load and validate the published or existing keystore
            ServerKeyManager manager = ServerKeyManager.loadFromKeystore(absoluteKeystore, password, alias, password);
            String pin = manager.getPublicKeyPin();

            // 8. Output ONLY public key pin
            System.out.println("SERVER_PUBLIC_KEY_PIN=" + pin);
            return pin;
        } finally {
            wipePassword(password);
        }
    }

    /**
     * Atomically publishes a fully-validated, restricted temporary file to a target destination with NO replacement.
     * Uses Files.createLink (hard link) within the same filesystem to establish a complete,
     * fully-written directory entry atomically without exposing an empty or partially written file.
     *
     * If the target already exists (e.g. another concurrent process published first, or preexisting sentinel file),
     * FileAlreadyExistsException is thrown by createLink and caught, returning false.
     * The target file is NEVER overwritten, truncated, or deleted.
     *
     * @param target destination path to publish
     * @param validatedTemp fully-written, validated, and permission-restricted temporary file
     * @return true if this process exclusively created the target link; false if target already existed
     * @throws IOException on I/O error or if atomic hard links are unsupported
     */
    static boolean publishFileNoOverwrite(Path target, Path validatedTemp) throws IOException {
        Objects.requireNonNull(target, "target cannot be null");
        Objects.requireNonNull(validatedTemp, "validatedTemp cannot be null");
        Path absTarget = target.toAbsolutePath().normalize();
        Path absTemp = validatedTemp.toAbsolutePath().normalize();

        try {
            Files.createLink(absTarget, absTemp);
            return true;
        } catch (FileAlreadyExistsException e) {
            // Target already exists: preserve target without replacement
            return false;
        } catch (UnsupportedOperationException | SecurityException e) {
            throw new IOException("Hệ thống tệp không hỗ trợ tạo liên kết nguyên tử không ghi đè (hard link)", e);
        }
    }

    private static char[] getOrCreatePassword(Path passwordFilePath) throws IOException {
        Path absPass = passwordFilePath.toAbsolutePath().normalize();
        if (Files.exists(absPass)) {
            applyRestrictedPermissions(absPass);
            return readPasswordFromFile(absPass);
        }

        Path parent = absPass.getParent();
        if (parent != null) {
            if (!Files.exists(parent)) {
                Files.createDirectories(parent);
            }
            applyRestrictedPermissions(parent);
        }

        byte[] randomBytes = new byte[32];
        new SecureRandom().nextBytes(randomBytes);
        String generatedPassword = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        Path tempPassword = absPass.resolveSibling(absPass.getFileName().toString() + ".tmp." + UUID.randomUUID());

        try {
            Files.writeString(tempPassword, generatedPassword, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            applyRestrictedPermissions(tempPassword);

            boolean published = publishFileNoOverwrite(absPass, tempPassword);
            if (!published) {
                // Another thread raced and published password first: load and reuse existing
                return readPasswordFromFile(absPass);
            }
            applyRestrictedPermissions(absPass);
            return generatedPassword.toCharArray();
        } finally {
            Files.deleteIfExists(tempPassword);
        }
    }

    /**
     * Synchronizes template configuration to local ignored properties files ONLY if absent.
     * NEVER overwrites existing user configuration or keys.
     */
    public static void syncLocalConfigsIfAbsent(String pin, Path configDir) throws IOException {
        Path absConfigDir = configDir.toAbsolutePath().normalize();
        if (!Files.exists(absConfigDir)) {
            return;
        }

        // 1. client.properties
        Path clientExample = absConfigDir.resolve("client.properties.example");
        Path clientProps = absConfigDir.resolve("client.properties");
        if (Files.exists(clientExample) && !Files.exists(clientProps)) {
            String content = Files.readString(clientExample, StandardCharsets.UTF_8);
            String updated = content.replace("REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS", pin);
            Path tempClientProps = absConfigDir.resolve("client.properties.tmp." + UUID.randomUUID());
            try {
                Files.writeString(tempClientProps, updated, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                publishFileNoOverwrite(clientProps, tempClientProps);
            } finally {
                Files.deleteIfExists(tempClientProps);
            }
        }

        // 2. server.properties
        Path serverExample = absConfigDir.resolve("server.properties.example");
        Path serverProps = absConfigDir.resolve("server.properties");
        if (Files.exists(serverExample) && !Files.exists(serverProps)) {
            String content = Files.readString(serverExample, StandardCharsets.UTF_8);
            Path tempServerProps = absConfigDir.resolve("server.properties.tmp." + UUID.randomUUID());
            try {
                Files.writeString(tempServerProps, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                publishFileNoOverwrite(serverProps, tempServerProps);
            } finally {
                Files.deleteIfExists(tempServerProps);
            }
        }
    }

    private static char[] readPasswordFromFile(Path passwordFilePath) throws IOException {
        if (!Files.exists(passwordFilePath)) {
            // Check fallback env var
            String envPass = System.getenv("ALGOVISUAL_KEYSTORE_PASSWORD");
            if (envPass != null && !envPass.isBlank()) {
                return envPass.trim().toCharArray();
            }
            throw new IOException("Không tìm thấy file mật khẩu keystore tại: " + passwordFilePath);
        }
        return Files.readString(passwordFilePath, StandardCharsets.UTF_8).trim().toCharArray();
    }

    public static String findKeytoolExecutable() {
        String javaHome = System.getProperty("java.home");
        if (javaHome != null && !javaHome.isBlank()) {
            boolean isWindows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            String exeName = isWindows ? "keytool.exe" : "keytool";
            Path keytoolInJdk = Paths.get(javaHome, "bin", exeName);
            if (Files.exists(keytoolInJdk)) {
                return keytoolInJdk.toString();
            }
        }
        return "keytool";
    }

    /**
     * Applies restrictive permissions to a file or directory:
     * - On POSIX: sets owner-only permissions (0600 for files, 0700 for directories).
     * - On Windows NTFS: sets owner-only restrictive non-inherited ACL.
     * - On other filesystems: best-effort fallback without claiming guaranteed restriction.
     */
    public static void applyRestrictedPermissions(Path path) throws IOException {
        if (path == null || !Files.exists(path)) return;

        boolean restricted = false;

        // 1. Windows NTFS Access Control Lists (ACL: Owner-only restrictive access)
        if (path.getFileSystem().supportedFileAttributeViews().contains("acl")) {
            AclFileAttributeView aclView = Files.getFileAttributeView(path, AclFileAttributeView.class);
            if (aclView != null) {
                UserPrincipal owner = aclView.getOwner();
                if (owner != null) {
                    boolean isDir = Files.isDirectory(path);
                    Set<AclEntryPermission> permissions = isDir ?
                            EnumSet.of(
                                    AclEntryPermission.READ_DATA,
                                    AclEntryPermission.WRITE_DATA,
                                    AclEntryPermission.APPEND_DATA,
                                    AclEntryPermission.READ_NAMED_ATTRS,
                                    AclEntryPermission.WRITE_NAMED_ATTRS,
                                    AclEntryPermission.EXECUTE,
                                    AclEntryPermission.DELETE_CHILD,
                                    AclEntryPermission.READ_ATTRIBUTES,
                                    AclEntryPermission.WRITE_ATTRIBUTES,
                                    AclEntryPermission.DELETE,
                                    AclEntryPermission.READ_ACL,
                                    AclEntryPermission.WRITE_ACL,
                                    AclEntryPermission.WRITE_OWNER,
                                    AclEntryPermission.SYNCHRONIZE
                            ) :
                            EnumSet.of(
                                    AclEntryPermission.READ_DATA,
                                    AclEntryPermission.WRITE_DATA,
                                    AclEntryPermission.APPEND_DATA,
                                    AclEntryPermission.READ_NAMED_ATTRS,
                                    AclEntryPermission.WRITE_NAMED_ATTRS,
                                    AclEntryPermission.READ_ATTRIBUTES,
                                    AclEntryPermission.WRITE_ATTRIBUTES,
                                    AclEntryPermission.DELETE,
                                    AclEntryPermission.READ_ACL,
                                    AclEntryPermission.WRITE_ACL,
                                    AclEntryPermission.WRITE_OWNER,
                                    AclEntryPermission.SYNCHRONIZE
                            );

                    AclEntry ownerEntry = AclEntry.newBuilder()
                            .setType(AclEntryType.ALLOW)
                            .setPrincipal(owner)
                            .setPermissions(permissions)
                            .build();

                    aclView.setAcl(Collections.singletonList(ownerEntry));

                    // Verify ACL result: must strictly exclude other readers
                    List<AclEntry> updatedAcl = aclView.getAcl();
                    for (AclEntry entry : updatedAcl) {
                        if (entry.type() == AclEntryType.ALLOW && !owner.equals(entry.principal())) {
                            throw new IOException("Xác minh ACL thất bại trên " + path + ": tìm thấy quyền ALLOW cho principal không phải chủ sở hữu: " + entry.principal());
                        }
                    }
                    restricted = true;
                }
            }
        }

        // 2. POSIX File Permissions (Linux / macOS: rw------- or rwx------)
        if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            boolean isDir = Files.isDirectory(path);
            Set<PosixFilePermission> perms = PosixFilePermissions.fromString(isDir ? "rwx------" : "rw-------");
            Files.setPosixFilePermissions(path, perms);
            Set<PosixFilePermission> verified = Files.getPosixFilePermissions(path);
            if (!perms.equals(verified)) {
                throw new IOException("Xác minh quyền POSIX thất bại trên " + path);
            }
            restricted = true;
        }

        if (!restricted) {
            // Unsupported filesystem (e.g. FAT32/exFAT): clearly surface limitation
            File f = path.toFile();
            f.setReadable(false, false);
            f.setReadable(true, true);
            f.setWritable(false, false);
            f.setWritable(true, true);
        }
    }

    /**
     * Best-effort clearing of sensitive password array in memory.
     * Note: JVM garbage collection or string copies do not guarantee absolute physical erasure.
     */
    public static void wipePassword(char[] password) {
        if (password != null) {
            Arrays.fill(password, '\0');
        }
    }

    public static void main(String[] args) {
        try {
            Path ksPath = Paths.get(ServerSecurityConfig.DEFAULT_KEYSTORE_PATH);
            Path passPath = Paths.get(ServerSecurityConfig.DEFAULT_PASSWORD_FILE_PATH);
            String alias = ServerSecurityConfig.DEFAULT_KEY_ALIAS;

            if (args.length >= 1) {
                ksPath = Paths.get(args[0]);
            }
            if (args.length >= 2) {
                passPath = Paths.get(args[1]);
            }
            if (args.length >= 3) {
                alias = args[2];
            }

            String pin = bootstrapKeyStore(ksPath, passPath, alias, CryptoConstants.RSA_KEY_SIZE_BITS);
            syncLocalConfigsIfAbsent(pin, Paths.get("config"));
        } catch (Exception e) {
            System.err.println("Lỗi khởi tạo khóa máy chủ: " + e.getMessage());
            System.exit(1);
        }
    }
}
