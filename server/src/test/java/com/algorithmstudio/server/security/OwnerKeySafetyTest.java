package com.algorithmstudio.server.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.AclEntryType;
import static org.junit.jupiter.api.Assertions.*;

class OwnerKeySafetyTest {
    @TempDir Path directory;

    @Test void bootstrapDoesNotOverwriteExistingPasswordWithoutKeystore() throws Exception {
        Path password = directory.resolve("password.txt");
        String original = "owner-existing-password-value";
        Files.writeString(password, original);
        try {
            ServerKeyBootstrap.bootstrapKeyStore(directory.resolve("server.p12"), password, "algovisual_server", 3072);
        } catch (Exception safeFailureAllowed) {
            // Reusing the file or failing safely are both acceptable; replacing it is not.
        }
        assertEquals(original, Files.readString(password));
    }

    @Test void mismatchedPrivateAndPublicKeysAreRejected() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(3072);
        var first = generator.generateKeyPair(); var second = generator.generateKeyPair();
        assertThrows(IllegalArgumentException.class,
                () -> new ServerKeyManager("algovisual_server", first.getPrivate(), second.getPublic()));
    }

    @Test void supportedAclActuallyExcludesOtherReaders() throws Exception {
        Path file = directory.resolve("acl-check.txt");
        Files.writeString(file, "test-fixture-only");
        ServerKeyBootstrap.applyRestrictedPermissions(file);
        var view = Files.getFileAttributeView(file, AclFileAttributeView.class);
        if (view != null) {
            var owner = view.getOwner();
            for (var entry : view.getAcl()) {
                if (entry.type() == AclEntryType.ALLOW) {
                    assertEquals(owner, entry.principal(), "ACL must exclude inherited broad readers");
                }
            }
        } else {
            assertEquals(java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"),
                    Files.getPosixFilePermissions(file));
        }
    }

    @Test void unsupportedConfigPublicationReportsFailure() throws Exception {
        var uri = java.net.URI.create("jar:" + directory.resolve("config-fixture.zip").toUri());
        try (var filesystem = java.nio.file.FileSystems.newFileSystem(uri, java.util.Map.of("create", "true"))) {
            Path config = Files.createDirectory(filesystem.getPath("/config"));
            Files.writeString(config.resolve("client.properties.example"), "server.public_key_pin=REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS\n");
            assertThrows(java.io.IOException.class,
                    () -> ServerKeyBootstrap.syncLocalConfigsIfAbsent("0".repeat(64), config));
        }
    }
}
