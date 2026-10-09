package com.algorithmstudio.server;

import com.algorithmstudio.protocol.codec.ProtocolJsonCodec;
import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class ServerAuthGateAndErrorMappingTest {

    private static KeyPair serverKeyPair;
    private static ServerKeyManager keyManager;

    @BeforeAll
    static void setupKeys() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        serverKeyPair = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_server", serverKeyPair.getPrivate(), serverKeyPair.getPublic());
    }

    @Test
    @DisplayName("Protected operation called without principal returns UNAUTHENTICATED before handler execution")
    void testProtectedOperationReturnsUnauthenticated() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // Call DATASET_LIST without authenticating
                RequestEnvelope<DatasetListRequestDto> req = RequestEnvelope.of(
                        OperationType.DATASET_LIST,
                        new DatasetListRequestDto()
                );

                CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, OperationType.DATASET_LIST);
                ResponseEnvelope<Object> resp = future.get(5, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertFalse(resp.isOk());
                assertNotNull(resp.getError());
                assertEquals(ErrorCode.UNAUTHENTICATED.name(), resp.getError().getCode());
                assertFalse(resp.getError().isRetryable());
                assertTrue(resp.getError().getMessage().contains("yêu cầu đăng nhập"));
                assertEquals(req.getRequestId(), resp.getRequestId());
            }
        }
    }

    @Test
    @DisplayName("Unconfigured auth operation returns honest INTERNAL_ERROR without faking success")
    void testUnconfiguredAuthReturnsHonestInternalError() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // AUTH_LOGIN is unauthenticated, but no DB/auth service is configured in BE-04
                RequestEnvelope<LoginRequestDto> req = RequestEnvelope.of(
                        OperationType.AUTH_LOGIN,
                        new LoginRequestDto("testuser", "Password123")
                );

                CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, OperationType.AUTH_LOGIN);
                ResponseEnvelope<Object> resp = future.get(5, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertFalse(resp.isOk());
                assertNotNull(resp.getError());
                assertEquals(ErrorCode.INTERNAL_ERROR.name(), resp.getError().getCode());
                assertFalse(resp.getError().isRetryable());
                assertTrue(resp.getError().getMessage().contains("chưa được cấu hình trên máy chủ"));
                assertEquals(req.getRequestId(), resp.getRequestId());
            }
        }
    }

    @Test
    @DisplayName("Syntax errors (unsupported version, unknown op, bad fields) return correlated error codes")
    void testSyntaxErrorsReturnCorrelatedErrorCodes() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // Ensure channel is established with initial ping
                assertTrue(client.ping().get(5, TimeUnit.SECONDS).isOk());
            }

            // Test raw encrypted frames with syntax anomalies
            try (Socket s = new Socket("127.0.0.1", port)) {
                EncryptedChannel ch = com.algorithmstudio.protocol.crypto.ClientHandshakeHandler.performHandshake(
                        s, keyManager.getPublicKeyPin(), 5000);

                // 1. Unsupported version (version 99)
                String uuid1 = UUID.randomUUID().toString();
                String badVersionJson = "{\"version\":99,\"requestId\":\"" + uuid1 + "\",\"operation\":\"PING\",\"payload\":{}}";
                ch.write(badVersionJson.getBytes(StandardCharsets.UTF_8));
                byte[] respBytes1 = ch.read();
                ResponseEnvelope<?> resp1 = ProtocolJsonCodec.decodeResponse(respBytes1, OperationType.PING);
                assertFalse(resp1.isOk());
                assertEquals(ErrorCode.UNSUPPORTED_VERSION.name(), resp1.getError().getCode());
                assertEquals(uuid1, resp1.getRequestId());

                // 2. Unknown operation ("UNKNOWN_OP_NAME")
                String uuid2 = UUID.randomUUID().toString();
                String unknownOpJson = "{\"version\":1,\"requestId\":\"" + uuid2 + "\",\"operation\":\"UNKNOWN_OP_NAME\",\"payload\":{}}";
                ch.write(unknownOpJson.getBytes(StandardCharsets.UTF_8));
                byte[] respBytes2 = ch.read();
                ResponseEnvelope<?> resp2 = ProtocolJsonCodec.decodeResponse(respBytes2, OperationType.PING);
                assertFalse(resp2.isOk());
                assertEquals(ErrorCode.UNKNOWN_OPERATION.name(), resp2.getError().getCode());
                assertEquals(uuid2, resp2.getRequestId());

                // 3. Bad field (unexpected property in PING payload)
                String uuid3 = UUID.randomUUID().toString();
                String badFieldJson = "{\"version\":1,\"requestId\":\"" + uuid3 + "\",\"operation\":\"PING\",\"payload\":{\"unexpectedField\":\"hack\"}}";
                ch.write(badFieldJson.getBytes(StandardCharsets.UTF_8));
                byte[] respBytes3 = ch.read();
                ResponseEnvelope<?> resp3 = ProtocolJsonCodec.decodeResponse(respBytes3, OperationType.PING);
                assertFalse(resp3.isOk());
                assertEquals(ErrorCode.BAD_REQUEST.name(), resp3.getError().getCode());
                assertEquals(uuid3, resp3.getRequestId());
            }
        }
    }

    @Test
    @DisplayName("Error messages are safely mapped without leaking stack traces or sensitive data")
    void testSafeMappedErrorMessages() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                RequestEnvelope<PingRequestDto> req = RequestEnvelope.of(OperationType.PING, new PingRequestDto());
                // Injected test handler that throws an unhandled RuntimeException
                server.getDispatcher().registerHandler(OperationType.PING, (r, ctx) -> {
                    throw new RuntimeException("Simulated internal DB failure: secret_password_123");
                });

                CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, OperationType.PING);
                ResponseEnvelope<Object> resp = future.get(5, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertFalse(resp.isOk());
                assertNotNull(resp.getError());
                assertEquals(ErrorCode.INTERNAL_ERROR.name(), resp.getError().getCode());

                String msg = resp.getError().getMessage();
                assertFalse(msg.contains("secret_password_123"), "Error message must never leak passwords");
                assertFalse(msg.contains("Exception"), "Error message must never leak Java exception names");
                assertFalse(msg.contains("at com.algorithmstudio"), "Error message must never leak stack traces");
            }
        }
    }
}
