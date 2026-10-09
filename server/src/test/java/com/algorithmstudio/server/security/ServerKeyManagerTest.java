package com.algorithmstudio.server.security;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.PinValidator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import static org.junit.jupiter.api.Assertions.*;

class ServerKeyManagerTest {

    @TempDir
    static Path tempDir;

    private static Path keystorePath;
    private static Path passwordPath;
    private static char[] password;
    private static String expectedPin;
    private static final String ALIAS = "algovisual_server";

    @BeforeAll
    static void generateTestKeystore() throws Exception {
        keystorePath = tempDir.resolve("server_keystore.p12");
        passwordPath = tempDir.resolve("keystore_password.txt");

        expectedPin = ServerKeyBootstrap.bootstrapKeyStore(
                keystorePath, passwordPath, ALIAS, CryptoConstants.RSA_KEY_SIZE_BITS);
        password = Files.readString(passwordPath).trim().toCharArray();
    }

    @Test
    @DisplayName("ServerKeyManager loads RSA-3072 PKCS12 keystore and exposes validated keys and public pin")
    void testLoadValidKeystore() throws Exception {
        ServerKeyManager manager = ServerKeyManager.loadFromKeystore(keystorePath, password, ALIAS, password);

        assertNotNull(manager);
        assertEquals(ALIAS, manager.getAlias());
        assertNotNull(manager.getPrivateKey());
        assertNotNull(manager.getPublicKey());

        // Validate RSA bit lengths
        RSAPrivateKey priv = (RSAPrivateKey) manager.getPrivateKey();
        RSAPublicKey pub = (RSAPublicKey) manager.getPublicKey();
        assertEquals(3072, priv.getModulus().bitLength());
        assertEquals(3072, pub.getModulus().bitLength());

        // Validate public key pin
        assertEquals(expectedPin, manager.getPublicKeyPin());
        assertEquals(expectedPin, PinValidator.computePin(manager.getPublicKey()));

        // Security: private key is NOT in toString()
        assertFalse(manager.toString().contains("PrivateKey"));
        assertFalse(manager.toString().contains(priv.getModulus().toString()));
    }

    @Test
    @DisplayName("ServerKeyManager fails when keystore file does not exist")
    void testNonExistentFile() {
        Path missing = tempDir.resolve("missing.p12");
        assertThrows(IOException.class, () ->
                ServerKeyManager.loadFromKeystore(missing, password, ALIAS, password));
    }

    @Test
    @DisplayName("ServerKeyManager fails when password is wrong")
    void testWrongPassword() {
        char[] wrongPass = "wrong_password_12345".toCharArray();
        assertThrows(Exception.class, () ->
                ServerKeyManager.loadFromKeystore(keystorePath, wrongPass, ALIAS, wrongPass));
    }

    @Test
    @DisplayName("ServerKeyManager fails when alias is not found")
    void testWrongAlias() {
        assertThrows(GeneralSecurityException.class, () ->
                ServerKeyManager.loadFromKeystore(keystorePath, password, "non_existent_alias", password));
    }

    @Test
    @DisplayName("ServerKeyManager fails on corrupt keystore file")
    void testCorruptedKeystoreFile() throws Exception {
        Path corrupt = tempDir.resolve("corrupt.p12");
        Files.write(corrupt, new byte[]{0x00, 0x01, 0x02, 0x03, 0x04});

        assertThrows(Exception.class, () ->
                ServerKeyManager.loadFromKeystore(corrupt, password, ALIAS, password));
    }
}
