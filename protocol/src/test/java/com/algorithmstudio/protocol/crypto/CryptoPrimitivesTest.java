package com.algorithmstudio.protocol.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CryptoPrimitivesTest {

    private final SecureRandom random = new SecureRandom();

    @Test
    @DisplayName("ClientKeyExchangeMaterial packs and unpacks exactly 138 bytes with magic 'AV'")
    void testClientKeyExchangeMaterialLayout() throws Exception {
        byte[] transcriptHash = new byte[32];
        random.nextBytes(transcriptHash);

        ClientKeyExchangeMaterial material = ClientKeyExchangeMaterial.generateFresh(random, transcriptHash);
        byte[] packed = material.pack();
        assertEquals(138, packed.length);
        assertEquals(0x41, packed[0]); // 'A'
        assertEquals(0x56, packed[1]); // 'V'

        ClientKeyExchangeMaterial unpacked = ClientKeyExchangeMaterial.unpack(packed);
        assertArrayEquals(material.getClientNonce(), unpacked.getClientNonce());
        assertArrayEquals(material.getAesKeyClientToServer(), unpacked.getAesKeyClientToServer());
        assertArrayEquals(material.getAesKeyServerToClient(), unpacked.getAesKeyServerToClient());
        assertArrayEquals(material.getClientNoncePrefix(), unpacked.getClientNoncePrefix());
        assertArrayEquals(material.getServerNoncePrefix(), unpacked.getServerNoncePrefix());
        assertArrayEquals(material.getTranscriptHashSoFar(), unpacked.getTranscriptHashSoFar());

        // toString does not leak secrets
        assertFalse(material.toString().contains(Arrays.toString(material.getAesKeyClientToServer())));

        // Tampered magic header fails unpack
        byte[] badMagic = packed.clone();
        badMagic[0] = 0x58; // 'X'
        assertThrows(CryptoException.class, () -> ClientKeyExchangeMaterial.unpack(badMagic));

        // Wrong length fails unpack
        assertThrows(CryptoException.class, () -> ClientKeyExchangeMaterial.unpack(new byte[137]));
        assertThrows(CryptoException.class, () -> ClientKeyExchangeMaterial.unpack(new byte[139]));

        // Zeroize wipes secret arrays
        material.zeroize();
        assertTrue(Arrays.equals(new byte[32], material.getClientNonce()));
        assertTrue(Arrays.equals(new byte[32], material.getAesKeyClientToServer()));
    }

    @Test
    @DisplayName("AadHeader packs and unpacks exactly 29 bytes and constructs 12-byte GCM nonce")
    void testAadHeader() throws Exception {
        UUID sessionId = UUID.randomUUID();
        long seq = 42L;
        byte dir = CryptoConstants.DIRECTION_CLIENT_TO_SERVER;

        AadHeader header = new AadHeader(dir, seq, sessionId);
        byte[] packed = header.pack();
        assertEquals(29, packed.length);

        AadHeader unpacked = AadHeader.unpack(packed);
        assertEquals(1, unpacked.getVersion());
        assertEquals(dir, unpacked.getDirection());
        assertEquals(seq, unpacked.getSequence());
        assertEquals(sessionId, unpacked.getSessionId());

        // Nonce construction: 4 bytes prefix + 8 bytes sequence = 12 bytes
        byte[] prefix = new byte[]{0x01, 0x02, 0x03, 0x04};
        byte[] nonce = AadHeader.constructNonce(prefix, seq);
        assertEquals(12, nonce.length);
        assertEquals(0x01, nonce[0]);
        assertEquals(0x04, nonce[3]);

        // Wrong version fails unpack
        byte[] badVersion = packed.clone();
        badVersion[0] = 0x00;
        badVersion[1] = 0x00;
        badVersion[2] = 0x00;
        badVersion[3] = 0x02; // version 2
        assertThrows(CryptoException.class, () -> AadHeader.unpack(badVersion));

        // Wrong direction fails unpack
        byte[] badDir = packed.clone();
        badDir[4] = 0x05;
        assertThrows(CryptoException.class, () -> AadHeader.unpack(badDir));

        // Wrong length fails unpack
        assertThrows(CryptoException.class, () -> AadHeader.unpack(new byte[28]));
        assertThrows(CryptoException.class, () -> AadHeader.unpack(new byte[30]));
    }

    @Test
    @DisplayName("TranscriptDigest concatenates uint32BE(len) bounds and generates 32-byte SHA-256")
    void testTranscriptDigest() {
        byte[] h = "{\"version\":1,\"sessionId\":\"test\"}".getBytes(StandardCharsets.UTF_8);
        byte[] k = new byte[384];
        random.nextBytes(k);

        byte[] input = TranscriptDigest.buildTranscriptInput(h, k);
        assertEquals(4 + h.length + 4 + k.length, input.length);

        byte[] digest1 = TranscriptDigest.compute(h, k);
        assertEquals(32, digest1.length);

        // Deterministic
        byte[] digest2 = TranscriptDigest.compute(h, k);
        assertArrayEquals(digest1, digest2);

        // Modifying H alters transcript
        byte[] hTampered = h.clone();
        hTampered[0] ^= 0x01;
        byte[] digestTamperedH = TranscriptDigest.compute(hTampered, k);
        assertFalse(Arrays.equals(digest1, digestTamperedH));

        // Modifying K alters transcript
        byte[] kTampered = k.clone();
        kTampered[0] ^= 0x01;
        byte[] digestTamperedK = TranscriptDigest.compute(h, kTampered);
        assertFalse(Arrays.equals(digest1, digestTamperedK));
    }

    @Test
    @DisplayName("HmacVerifyData generates 32-byte HMAC-SHA256 and verifies constant-time")
    void testHmacVerifyData() throws Exception {
        byte[] key = new byte[32];
        random.nextBytes(key);
        byte[] transcriptDigest = new byte[32];
        random.nextBytes(transcriptDigest);

        byte[] verifyData = HmacVerifyData.compute(key, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest);
        assertEquals(32, verifyData.length);

        // Verification passes
        assertDoesNotThrow(() -> HmacVerifyData.verify(key, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest, verifyData));

        // Tampered verifyData fails
        byte[] tamperedData = verifyData.clone();
        tamperedData[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> HmacVerifyData.verify(key, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest, tamperedData));

        // Wrong label fails
        assertThrows(CryptoException.class, () -> HmacVerifyData.verify(key, CryptoConstants.LABEL_CLIENT_ACK, transcriptDigest, verifyData));

        // Wrong key fails
        byte[] wrongKey = key.clone();
        wrongKey[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> HmacVerifyData.verify(wrongKey, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest, verifyData));
    }

    @Test
    @DisplayName("RsaOaepCipher encrypts 138-byte material to 384 bytes and decrypts losslessly")
    void testRsaOaepCipher() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();

        byte[] material138 = new byte[138];
        random.nextBytes(material138);

        byte[] ciphertextK = RsaOaepCipher.encrypt(kp.getPublic(), material138);
        assertEquals(384, ciphertextK.length);

        byte[] decrypted = RsaOaepCipher.decrypt(kp.getPrivate(), ciphertextK);
        assertArrayEquals(material138, decrypted);

        // Tampered ciphertext fails OAEP decryption
        byte[] tamperedK = ciphertextK.clone();
        tamperedK[10] ^= 0xFF;
        assertThrows(CryptoException.class, () -> RsaOaepCipher.decrypt(kp.getPrivate(), tamperedK));

        // Wrong plaintext size rejected
        assertThrows(CryptoException.class, () -> RsaOaepCipher.encrypt(kp.getPublic(), new byte[137]));
        assertThrows(CryptoException.class, () -> RsaOaepCipher.encrypt(kp.getPublic(), new byte[139]));

        // Key size < 3072 rejected
        KeyPairGenerator kpg2048 = KeyPairGenerator.getInstance("RSA");
        kpg2048.initialize(2048);
        KeyPair kp2048 = kpg2048.generateKeyPair();
        assertThrows(CryptoException.class, () -> RsaOaepCipher.encrypt(kp2048.getPublic(), material138));
    }

    @Test
    @DisplayName("AesGcmCipher encrypts with 29B AAD and 12B nonce, verifies tag and rejects tampering")
    void testAesGcmCipher() throws Exception {
        byte[] key = new byte[32];
        random.nextBytes(key);
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] aad = new byte[29];
        random.nextBytes(aad);
        byte[] plaintext = "Hello authenticated AES-256 GCM world!".getBytes(StandardCharsets.UTF_8);

        byte[] cipherWithTag = AesGcmCipher.encrypt(key, nonce, aad, plaintext);
        assertEquals(plaintext.length + 16, cipherWithTag.length);

        byte[] decrypted = AesGcmCipher.decrypt(key, nonce, aad, cipherWithTag);
        assertArrayEquals(plaintext, decrypted);

        // 1. Tampered ciphertext fails tag verification
        byte[] tamperedCipher = cipherWithTag.clone();
        tamperedCipher[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> AesGcmCipher.decrypt(key, nonce, aad, tamperedCipher));

        // 2. Tampered tag fails verification
        byte[] tamperedTag = cipherWithTag.clone();
        tamperedTag[tamperedTag.length - 1] ^= 0x01;
        assertThrows(CryptoException.class, () -> AesGcmCipher.decrypt(key, nonce, aad, tamperedTag));

        // 3. Tampered AAD fails verification
        byte[] tamperedAad = aad.clone();
        tamperedAad[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> AesGcmCipher.decrypt(key, nonce, tamperedAad, cipherWithTag));

        // 4. Tampered nonce fails verification
        byte[] tamperedNonce = nonce.clone();
        tamperedNonce[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> AesGcmCipher.decrypt(key, tamperedNonce, aad, cipherWithTag));

        // 5. Wrong key fails verification
        byte[] wrongKey = key.clone();
        wrongKey[0] ^= 0x01;
        assertThrows(CryptoException.class, () -> AesGcmCipher.decrypt(wrongKey, nonce, aad, cipherWithTag));
    }
}
