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
import java.util.List;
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
                // Call DATASET_GET without authenticating
                RequestEnvelope<com.algorithmstudio.protocol.dto.dataset.DatasetGetRequestDto> req = RequestEnvelope.of(
                        OperationType.DATASET_GET,
                        new com.algorithmstudio.protocol.dto.dataset.DatasetGetRequestDto(UUID.randomUUID().toString())
                );

                CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, OperationType.DATASET_GET);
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

    @Test
    @DisplayName("Trial: Protected operations strictly return UNAUTHENTICATED without principal")
    void testProtectedOperationsStrictlyRequireAuthentication() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                List<com.algorithmstudio.protocol.dto.cpu.ProcessInputDto> procs = List.of(
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P1", 0, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P2", 1, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P3", 2, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P4", 3, 1, 1)
                );
                com.algorithmstudio.protocol.dto.graph.GraphInputDto gInput = new com.algorithmstudio.protocol.dto.graph.GraphInputDto(
                        "Dijkstra", "Undirected", "A", "B", List.of("A", "B"),
                        List.of(new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("A", "B", 1))
                );

                java.util.Map<OperationType, Object> protectedRequests = new java.util.LinkedHashMap<>();
                protectedRequests.put(OperationType.CPU_COMPARE, new com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto(procs, 3, "Lower number = higher priority", 2, 4, 8, 20));
                protectedRequests.put(OperationType.GRAPH_TRACE, new com.algorithmstudio.protocol.dto.graph.GraphTraceRequestDto(gInput, null));
                protectedRequests.put(OperationType.CPU_TRACE, new com.algorithmstudio.protocol.dto.cpu.CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20));
                protectedRequests.put(OperationType.DATASET_GET, new com.algorithmstudio.protocol.dto.dataset.DatasetGetRequestDto(UUID.randomUUID().toString()));
                protectedRequests.put(OperationType.DATASET_LOAD, new com.algorithmstudio.protocol.dto.dataset.DatasetLoadRequestDto(UUID.randomUUID().toString(), "key-1"));
                protectedRequests.put(OperationType.DATASET_CREATE, new com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto("key-1", "GRAPH", "Title", "Desc", "PUBLIC", "{}", java.util.Map.of("algorithm", "Dijkstra", "mode", "Undirected", "source", "A", "destination", "B")));
                protectedRequests.put(OperationType.DATASET_UPDATE, new com.algorithmstudio.protocol.dto.dataset.DatasetUpdateRequestDto("key-1", UUID.randomUUID().toString(), 1, "Title", "Desc", "PUBLIC", "{}", java.util.Map.of("algorithm", "Dijkstra", "mode", "Undirected", "source", "A", "destination", "B")));
                protectedRequests.put(OperationType.DATASET_DELETE, new com.algorithmstudio.protocol.dto.dataset.DatasetDeleteRequestDto(UUID.randomUUID().toString()));
                protectedRequests.put(OperationType.DATASET_SET_VISIBILITY, new com.algorithmstudio.protocol.dto.dataset.DatasetSetVisibilityRequestDto(UUID.randomUUID().toString(), 1, "PUBLIC"));
                protectedRequests.put(OperationType.DATASET_SET_STAR, new com.algorithmstudio.protocol.dto.dataset.DatasetSetStarRequestDto(UUID.randomUUID().toString(), true));
                protectedRequests.put(OperationType.AUTH_ME, new com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto());
                protectedRequests.put(OperationType.AUTH_LOGOUT, new com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto());
                protectedRequests.put(OperationType.PROFILE_UPDATE, new com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto("Name", "Nam", "2000-01-01"));
                protectedRequests.put(OperationType.PASSWORD_CHANGE, new com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto("CurrentPassword123", "NewPassword123"));
                protectedRequests.put(OperationType.PASSWORD_VERIFY, new com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto("CurrentPassword123"));
                protectedRequests.put(OperationType.EMAIL_LINK_SEND, new com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto("user@example.com", "CurrentPassword123"));
                protectedRequests.put(OperationType.EMAIL_LINK_VERIFY, new com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto("123456"));
                protectedRequests.put(OperationType.PASSWORD_CHANGE_OTP_SEND, new com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendRequestDto());
                protectedRequests.put(OperationType.PASSWORD_CHANGE_OTP_VERIFY, new com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto("123456"));

                for (var entry : protectedRequests.entrySet()) {
                    OperationType op = entry.getKey();
                    RequestEnvelope<Object> req = RequestEnvelope.of(op, entry.getValue());
                    CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, op);
                    ResponseEnvelope<Object> resp = future.get(5, TimeUnit.SECONDS);

                    assertNotNull(resp, "Response must not be null for " + op);
                    assertFalse(resp.isOk(), "Operation " + op + " must not succeed without principal");
                    assertNotNull(resp.getError(), "Error must be present for " + op);
                    assertEquals(ErrorCode.UNAUTHENTICATED.name(), resp.getError().getCode(),
                            "Operation " + op + " must return UNAUTHENTICATED when called without principal");
                }
            }
        }
    }

    @Test
    @DisplayName("Trial: Allowed operations pass dispatcher auth gate without principal")
    void testTrialOperationsPassAuthGateUnauthenticated() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            // Register mock handler for DATASET_LIST returning valid DatasetListResponseDto (since dbPool is null in ephemeral server)
            server.getDispatcher().registerHandler(OperationType.DATASET_LIST, (r, ctx) ->
                    ResponseEnvelope.success(r.getRequestId(), new com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto(
                            java.util.List.of(), 0L, 1, 10
                    )));

            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                List<com.algorithmstudio.protocol.dto.cpu.ProcessInputDto> procs = List.of(
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P1", 0, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P2", 1, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P3", 2, 1, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P4", 3, 1, 1)
                );
                List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
                List<com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto> edges = List.of(
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("A", "B", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("B", "C", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("C", "D", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("D", "E", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("E", "F", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("F", "G", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("G", "H", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("H", "I", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("I", "J", 1)
                );
                com.algorithmstudio.protocol.dto.graph.GraphInputDto gInput = new com.algorithmstudio.protocol.dto.graph.GraphInputDto(
                        "Dijkstra", "Undirected", "A", "B", nodes, edges
                );

                java.util.Map<OperationType, Object> trialRequests = new java.util.LinkedHashMap<>();
                trialRequests.put(OperationType.GRAPH_VALIDATE, gInput);
                trialRequests.put(OperationType.CPU_VALIDATE, new com.algorithmstudio.protocol.dto.cpu.CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20));
                trialRequests.put(OperationType.GRAPH_SOLVE, gInput);
                trialRequests.put(OperationType.CPU_SCHEDULE, new com.algorithmstudio.protocol.dto.cpu.CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20));
                trialRequests.put(OperationType.DATASET_LIST, new com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto());

                for (var entry : trialRequests.entrySet()) {
                    OperationType op = entry.getKey();
                    RequestEnvelope<Object> req = RequestEnvelope.of(op, entry.getValue());
                    CompletableFuture<ResponseEnvelope<Object>> future = client.send(req, op);
                    ResponseEnvelope<Object> resp = future.get(5, TimeUnit.SECONDS);

                    assertNotNull(resp, "Response must not be null for " + op);
                    assertTrue(resp.isOk(), "Trial operation " + op + " must pass auth gate without principal, error was: " + resp.getError());
                }
            }
        }
    }

    @Test
    @DisplayName("Protected services reject missing principal before parsing payload or enforcing budgets")
    void testProtectedServiceAuthPrecedesPayloadProcessing() {
        var service = new com.algorithmstudio.server.algorithm.AlgorithmService();
        var compare = assertThrows(com.algorithmstudio.server.algorithm.AlgorithmException.class,
                () -> service.compareCpu(null, null));
        var graph = assertThrows(com.algorithmstudio.server.algorithm.AlgorithmException.class,
                () -> service.traceGraph(null, null));
        var cpu = assertThrows(com.algorithmstudio.server.algorithm.AlgorithmException.class,
                () -> service.traceCpu(null, null));
        assertEquals(ErrorCode.UNAUTHENTICATED, compare.getErrorCode());
        assertEquals(ErrorCode.UNAUTHENTICATED, graph.getErrorCode());
        assertEquals(ErrorCode.UNAUTHENTICATED, cpu.getErrorCode());
    }

    @Test
    @DisplayName("Trial: Real unauth Graph/CPU RPC computation, no trace fields, plus direct service denial tests for compare/trace")
    void testUnauthenticatedComputationAndDirectServiceDenial() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // 1. Real unauth GRAPH_SOLVE RPC computation
                List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
                List<com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto> edges = List.of(
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("A", "B", 2),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("B", "C", 3),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("C", "D", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("D", "E", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("E", "F", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("F", "G", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("G", "H", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("H", "I", 1),
                        new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto("I", "J", 1)
                );
                com.algorithmstudio.protocol.dto.graph.GraphInputDto gInput = new com.algorithmstudio.protocol.dto.graph.GraphInputDto(
                        "Dijkstra", "Undirected", "A", "C", nodes, edges
                );
                RequestEnvelope<com.algorithmstudio.protocol.dto.graph.GraphInputDto> graphSolveReq =
                        RequestEnvelope.of(OperationType.GRAPH_SOLVE, gInput);
                ResponseEnvelope<com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto> graphResp =
                        client.<com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto>send(graphSolveReq, OperationType.GRAPH_SOLVE).get(5, TimeUnit.SECONDS);

                assertTrue(graphResp.isOk());
                assertNotNull(graphResp.getData());
                assertEquals("FOUND", graphResp.getData().getStatus());
                assertEquals(List.of("A", "B", "C"), graphResp.getData().getPath());
                assertEquals(5L, graphResp.getData().getTotalCost());

                // Assert no trace or simulation steps leaked in serialized response
                String serializedGraphJson = new com.google.gson.Gson().toJson(graphResp.getData());
                assertFalse(serializedGraphJson.contains("steps"), "GRAPH_SOLVE must not leak simulation trace steps");
                assertFalse(serializedGraphJson.contains("trace"), "GRAPH_SOLVE must not leak trace field");
                assertFalse(serializedGraphJson.contains("visitedNodes"), "GRAPH_SOLVE must not leak internal visited node state");

                // 2. Real unauth CPU_SCHEDULE RPC computation
                List<com.algorithmstudio.protocol.dto.cpu.ProcessInputDto> procs = List.of(
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P1", 0, 4, 1),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P2", 1, 3, 2),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P3", 2, 2, 3),
                        new com.algorithmstudio.protocol.dto.cpu.ProcessInputDto("P4", 3, 1, 4)
                );
                com.algorithmstudio.protocol.dto.cpu.CpuInputDto cpuInput = new com.algorithmstudio.protocol.dto.cpu.CpuInputDto(
                        "FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20
                );
                RequestEnvelope<com.algorithmstudio.protocol.dto.cpu.CpuInputDto> cpuSchedReq =
                        RequestEnvelope.of(OperationType.CPU_SCHEDULE, cpuInput);
                ResponseEnvelope<com.algorithmstudio.protocol.dto.cpu.CpuScheduleResponseDto> cpuResp =
                        client.<com.algorithmstudio.protocol.dto.cpu.CpuScheduleResponseDto>send(cpuSchedReq, OperationType.CPU_SCHEDULE).get(5, TimeUnit.SECONDS);

                assertTrue(cpuResp.isOk());
                assertNotNull(cpuResp.getData());
                assertEquals("FCFS", cpuResp.getData().getAlgorithm());
                assertEquals(4, cpuResp.getData().getMetrics().size());
                assertEquals(10, cpuResp.getData().getMakespan());
                assertTrue(cpuResp.getData().getAvgWait() >= 0);

                // Assert no trace or step-by-step events leaked in serialized response
                String serializedCpuJson = new com.google.gson.Gson().toJson(cpuResp.getData());
                assertFalse(serializedCpuJson.contains("events"), "CPU_SCHEDULE must not leak step simulation events");
                assertFalse(serializedCpuJson.contains("trace"), "CPU_SCHEDULE must not leak trace object");
                assertFalse(serializedCpuJson.contains("stepByStep"), "CPU_SCHEDULE must not leak stepByStep execution");

                // 3. Direct service denial tests for compare/trace (defense-in-depth on AlgorithmService)
                com.algorithmstudio.server.algorithm.AlgorithmService algService = new com.algorithmstudio.server.algorithm.AlgorithmService();
                com.algorithmstudio.server.algorithm.AlgorithmException exCompare = assertThrows(
                        com.algorithmstudio.server.algorithm.AlgorithmException.class,
                        () -> algService.compareCpu(new com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto(procs, 3, "Lower number = higher priority", 2, 4, 8, 20), null)
                );
                assertEquals(ErrorCode.UNAUTHENTICATED, exCompare.getErrorCode());

                com.algorithmstudio.server.algorithm.AlgorithmException exTraceGraph = assertThrows(
                        com.algorithmstudio.server.algorithm.AlgorithmException.class,
                        () -> algService.traceGraph(new com.algorithmstudio.protocol.dto.graph.GraphTraceRequestDto(gInput, null), null)
                );
                assertEquals(ErrorCode.UNAUTHENTICATED, exTraceGraph.getErrorCode());

                com.algorithmstudio.server.algorithm.AlgorithmException exTraceCpu = assertThrows(
                        com.algorithmstudio.server.algorithm.AlgorithmException.class,
                        () -> algService.traceCpu(cpuInput, null)
                );
                assertEquals(ErrorCode.UNAUTHENTICATED, exTraceCpu.getErrorCode());
            }
        }
    }
}
