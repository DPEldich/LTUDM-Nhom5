package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class StrictJsonCodecNegativeTest {

    @Test
    @DisplayName("Malformed UTF-8 bytes are rejected with BAD_REQUEST")
    void testMalformedUtf8Rejected() {
        // 0xC3 0x28 is an illegal UTF-8 sequence
        byte[] malformedBytes = new byte[]{(byte) 0xC3, (byte) 0x28};
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> StrictJsonParser.parse(malformedBytes));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("UTF-8"));
    }

    @Test
    @DisplayName("Nesting depth up to 64 succeeds, but depth 65 is rejected with BAD_REQUEST")
    void testNestingDepthLimits() throws Exception {
        // Build 64 nested arrays
        StringBuilder sb64 = new StringBuilder();
        for (int i = 0; i < 64; i++) sb64.append("[");
        sb64.append("1");
        for (int i = 0; i < 64; i++) sb64.append("]");
        StrictElement elem64 = StrictJsonParser.parse(sb64.toString());
        assertNotNull(elem64);

        // Build 65 nested arrays
        StringBuilder sb65 = new StringBuilder();
        for (int i = 0; i < 65; i++) sb65.append("[");
        sb65.append("1");
        for (int i = 0; i < 65; i++) sb65.append("]");
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> StrictJsonParser.parse(sb65.toString()));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("64 cấp"));
    }

    @Test
    @DisplayName("Duplicate fields in JSON object are rejected with BAD_REQUEST")
    void testDuplicateFieldRejection() {
        String json = "{\"name\":\"P1\",\"arrival\":0,\"burst\":5,\"arrival\":2}";
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> StrictJsonParser.parse(json));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("duplicate key") || ex.getMessage().contains("trùng lặp"));
    }

    @Test
    @DisplayName("Unknown fields violate strict whitelist and are rejected with BAD_REQUEST")
    void testUnknownFieldRejected() {
        // Extra field "hacked" in request envelope
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "PING",
                  "payload": {},
                  "hacked": true
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("hacked"));

        // Extra field "unauthorized" in CPU payload
        String cpuJson = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": 0, "burst": 5}],
                    "unauthorized": "exploit"
                  }
                }
                """;
        ProtocolSyntaxException ex2 = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(cpuJson.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());
        assertTrue(ex2.getMessage().contains("unauthorized"));
    }

    @Test
    @DisplayName("Missing required fields are rejected with BAD_REQUEST")
    void testMissingRequiredFields() {
        // Missing "operation" in RequestEnvelope
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "payload": {}
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("operation"));

        // Missing "burst" in ProcessInput
        String procJson = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": 0}]
                  }
                }
                """;
        ProtocolSyntaxException ex2 = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(procJson.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());
        assertTrue(ex2.getMessage().contains("burst"));
    }

    @Test
    @DisplayName("Explicit null for required fields is rejected with BAD_REQUEST, not silently defaulted")
    void testExplicitNullRejected() {
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": null,
                    "processes": [{"name": "P1", "arrival": 0, "burst": 5}]
                  }
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("null") && ex.getMessage().contains("algorithm"));
    }

    @Test
    @DisplayName("Type mismatches (e.g. array for object, string for int) are rejected with BAD_REQUEST")
    void testTypeMismatchRejection() {
        // payload is array instead of object
        String json1 = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "PING",
                  "payload": []
                }
                """;
        ProtocolSyntaxException ex1 = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json1.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex1.getErrorCode());

        // arrival is string instead of int
        String json2 = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": "zero", "burst": 5}]
                  }
                }
                """;
        ProtocolSyntaxException ex2 = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json2.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());
    }

    @Test
    @DisplayName("Trailing characters or multiple documents are rejected with BAD_REQUEST")
    void testTrailingContentRejected() {
        String jsonWithTrailing = "{\"version\":1} extra_garbage";
        ProtocolSyntaxException ex1 = assertThrows(ProtocolSyntaxException.class, () -> StrictJsonParser.parse(jsonWithTrailing));
        assertEquals(ErrorCode.BAD_REQUEST, ex1.getErrorCode());

        String twoDocs = "{\"version\":1}{\"version\":2}";
        ProtocolSyntaxException ex2 = assertThrows(ProtocolSyntaxException.class, () -> StrictJsonParser.parse(twoDocs));
        assertEquals(ErrorCode.BAD_REQUEST, ex2.getErrorCode());
        assertTrue(ex2.getMessage().contains("trailing"));
    }

    @Test
    @DisplayName("Fractions and exponents for integer fields are strictly rejected")
    void testFractionForIntegerRejected() {
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": 1.5, "burst": 5}]
                  }
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("thập phân"));
    }

    @Test
    @DisplayName("Integer and long overflow are rejected, and diagnostic token is length-capped")
    void testIntegerOverflowAndDiagnosticCapping() {
        // 32-bit int overflow: 999999999999
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": 0, "burst": 999999999999}]
                  }
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("overflow") || ex.getMessage().contains("tràn số"));

        // Giant token (1000 digits) - test that it is rejected and capped in diagnostic output
        String giantDigits = "9".repeat(1000);
        String giantJson = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "CPU_SCHEDULE",
                  "payload": {
                    "algorithm": "FCFS",
                    "processes": [{"name": "P1", "arrival": 0, "burst": %s}]
                  }
                }
                """.formatted(giantDigits);
        ProtocolSyntaxException exGiant = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(giantJson.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exGiant.getErrorCode());
        // Message must NOT echo all 1000 digits
        assertTrue(exGiant.getMessage().length() < 300);
        assertTrue(exGiant.getMessage().contains("..."));
    }

    @Test
    @DisplayName("Protocol version other than 1 is rejected with UNSUPPORTED_VERSION")
    void testUnsupportedVersion() {
        String json = """
                {
                  "version": 2,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "PING",
                  "payload": {}
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.UNSUPPORTED_VERSION, ex.getErrorCode());
    }

    @Test
    @DisplayName("Unknown operation name is rejected with UNKNOWN_OPERATION")
    void testUnknownOperation() {
        String json = """
                {
                  "version": 1,
                  "requestId": "550e8400-e29b-41d4-a716-446655440000",
                  "operation": "NON_EXISTENT_OP",
                  "payload": {}
                }
                """;
        ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.UNKNOWN_OPERATION, ex.getErrorCode());
    }

    @Test
    @DisplayName("Nested Graph trace enums are strictly validated")
    void testNestedGraphEnumsStrictlyValidated() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        // Invalid frame type
        String frameTypeAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "solveResult":{"status":"FOUND","algorithm":"Dijkstra","mode":"Undirected","source":"A","destination":"B","nodes":["A","B"],"edges":[[0,"A","B",1]],"path":["A","B"],"pathEdgeIds":[0],"totalCost":1,"heuristicMinWeight":0,"message":""},
                  "frames":[{"frameIndex":0,"type":"ALIEN","currentVertex":null,"currentEdge":null,"decision":"NONE","candidateG":null,"candidateF":null,"vertexStates":{},"frontier":[],"reconstructedPath":[],"reconstructedEdgeIds":[],"explanation":"","totalCostSoFar":null}],
                  "options":{"maxVertices":100,"maxEdges":500,"maxFrames":1000}
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(frameTypeAlien.getBytes(StandardCharsets.UTF_8), OperationType.GRAPH_TRACE));

        // Invalid edge decision
        String edgeDecisionAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "solveResult":{"status":"FOUND","algorithm":"Dijkstra","mode":"Undirected","source":"A","destination":"B","nodes":["A","B"],"edges":[[0,"A","B",1]],"path":["A","B"],"pathEdgeIds":[0],"totalCost":1,"heuristicMinWeight":0,"message":""},
                  "frames":[{"frameIndex":0,"type":"INITIAL","currentVertex":null,"currentEdge":null,"decision":"ALIEN","candidateG":null,"candidateF":null,"vertexStates":{},"frontier":[],"reconstructedPath":[],"reconstructedEdgeIds":[],"explanation":"","totalCostSoFar":null}],
                  "options":{"maxVertices":100,"maxEdges":500,"maxFrames":1000}
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(edgeDecisionAlien.getBytes(StandardCharsets.UTF_8), OperationType.GRAPH_TRACE));

        // Invalid vertex status
        String vertexStatusAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "solveResult":{"status":"FOUND","algorithm":"Dijkstra","mode":"Undirected","source":"A","destination":"B","nodes":["A","B"],"edges":[[0,"A","B",1]],"path":["A","B"],"pathEdgeIds":[0],"totalCost":1,"heuristicMinWeight":0,"message":""},
                  "frames":[{"frameIndex":0,"type":"INITIAL","currentVertex":null,"currentEdge":null,"decision":"NONE","candidateG":null,"candidateF":null,"vertexStates":{"A":{"vertex":"A","status":"ALIEN","g":null,"h":null}},"frontier":[],"reconstructedPath":[],"reconstructedEdgeIds":[],"explanation":"","totalCostSoFar":null}],
                  "options":{"maxVertices":100,"maxEdges":500,"maxFrames":1000}
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(vertexStatusAlien.getBytes(StandardCharsets.UTF_8), OperationType.GRAPH_TRACE));
    }

    @Test
    @DisplayName("Nested CPU trace enums are strictly validated")
    void testNestedCpuEnumsStrictlyValidated() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        // Invalid CPU event type
        String eventTypeAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"FCFS","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[{"frameIndex":0,"timestamp":0,"events":[{"timestamp":0,"type":"ALIEN","processName":"P1","reason":{"code":"ARRIVE","targetProcess":"P1","secondaryProcess":null,"queueIndex":-1,"remainingBurst":1,"quantum":0,"priority":0,"description":"","details":{}}}],"runningProcess":null,"cpuIdle":true,"queueStates":{},"processDeltas":[],"queueOperations":[]}],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(eventTypeAlien.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));

        // Invalid CPU process status in process delta
        String procStatusAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"FCFS","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[{"frameIndex":0,"timestamp":0,"events":[],"runningProcess":null,"cpuIdle":true,"queueStates":{},"processDeltas":[{"name":"P1","remainingBurst":1,"status":"ALIEN","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}],"queueOperations":[]}],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(procStatusAlien.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));

        // Invalid queue operation type
        String queueOpAlien = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"FCFS","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[{"frameIndex":0,"timestamp":0,"events":[],"runningProcess":null,"cpuIdle":true,"queueStates":{},"processDeltas":[],"queueOperations":[{"queueIndex":-1,"type":"ALIEN","processName":"P1","processNames":[]}]}],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(queueOpAlien.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));
    }

    @Test
    @DisplayName("Validation severity enum is strict")
    void testValidationSeverityEnumStrict() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        String invalidSeverity = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "valid":false,
                  "diagnostics":[{"field":"arrival","severity":"FATAL","message":"Invalid arrival"}]
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(invalidSeverity.getBytes(StandardCharsets.UTF_8), OperationType.CPU_VALIDATE));
    }

    @Test
    @DisplayName("Dataset creation rejects ALL as type or visibility")
    void testDatasetCreationRejectsAllTypeOrVisibility() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        // Type ALL is not allowed when creating a dataset
        String createAllType = """
                {"version":1,"requestId":"%s","operation":"DATASET_CREATE","payload":{
                  "idempotencyKey":"test-key","type":"ALL","title":"Test","description":"","visibility":"PUBLIC","canonicalData":"[]","configMetadata":{}
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(createAllType.getBytes(StandardCharsets.UTF_8)));

        // Visibility ALL is not allowed when creating a dataset
        String createAllVis = """
                {"version":1,"requestId":"%s","operation":"DATASET_CREATE","payload":{
                  "idempotencyKey":"test-key","type":"CPU","title":"Test","description":"","visibility":"ALL","canonicalData":"[]","configMetadata":{}
                }}
                """.formatted(id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeRequest(createAllVis.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("Reason details reject number overflow and non-finite double")
    void testReasonDetailsNumberValidation() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        // Double overflow / Infinity in details
        String nonFiniteDetail = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"FCFS","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[{"frameIndex":0,"timestamp":0,"events":[{"timestamp":0,"type":"ARRIVAL","processName":"P1","reason":{"code":"ARRIVE","targetProcess":"P1","secondaryProcess":null,"queueIndex":-1,"remainingBurst":1,"quantum":0,"priority":0,"description":"","details":{"overflowVal":1e309}}}],"runningProcess":null,"cpuIdle":true,"queueStates":{},"processDeltas":[],"queueOperations":[]}],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(nonFiniteDetail.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));

        // Long overflow in details
        String longOverflowDetail = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"FCFS","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[{"frameIndex":0,"timestamp":0,"events":[{"timestamp":0,"type":"ARRIVAL","processName":"P1","reason":{"code":"ARRIVE","targetProcess":"P1","secondaryProcess":null,"queueIndex":-1,"remainingBurst":1,"quantum":0,"priority":0,"description":"","details":{"overflowVal":9223372036854775808}}}],"runningProcess":null,"cpuIdle":true,"queueStates":{},"processDeltas":[],"queueOperations":[]}],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(longOverflowDetail.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));
    }

    @Test
    @DisplayName("COMPARE snapshot algorithm is rejected in CPU_TRACE")
    void testCompareAlgorithmRejectedInCpuTrace() {
        String id = "550e8400-e29b-41d4-a716-446655440000";
        String compareInTrace = """
                {"version":1,"requestId":"%s","ok":true,"error":null,"data":{
                  "traceId":"%s","algorithm":"FCFS","processCount":1,"frameCount":1,"totalTime":1,
                  "snapshot":{"algorithm":"COMPARE","quantum":null,"priorityMode":null,"mlfqQ0":null,"mlfqQ1":null,"mlfqQ2":null,"mlfqBoost":null,"processes":[{"name":"P1","arrival":0,"burst":1,"priority":0,"remainingBurst":1,"status":"NOT_ARRIVED","currentQueue":-1,"remainingQuantum":-1,"firstStart":-1,"completionTime":-1}]},
                  "frames":[],
                  "checkpoints":[]
                }}
                """.formatted(id, id);
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(compareInTrace.getBytes(StandardCharsets.UTF_8), OperationType.CPU_TRACE));
    }

    @Test
    @DisplayName("PASSWORD_VERIFY strictly rejects extra fields, missing fields, and invalid types")
    void testPasswordVerifyStrictSchemaAndNegativeCases() {
        String id = "550e8400-e29b-41d4-a716-446655440000";

        // 1. Extra unknown field
        String extraField = """
                {"version":1,"requestId":"%s","operation":"PASSWORD_VERIFY","payload":{"currentPassword":"secret123","extraField":"leak"}}
                """.formatted(id);
        ProtocolSyntaxException exExtra = assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeRequest(extraField.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exExtra.getErrorCode());
        assertTrue(exExtra.getMessage().contains("extraField"));

        // 2. Missing currentPassword
        String missingField = """
                {"version":1,"requestId":"%s","operation":"PASSWORD_VERIFY","payload":{}}
                """.formatted(id);
        ProtocolSyntaxException exMissing = assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeRequest(missingField.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exMissing.getErrorCode());
        assertTrue(exMissing.getMessage().contains("currentPassword"));

        // 3. Non-string currentPassword (e.g. integer)
        String nonStringField = """
                {"version":1,"requestId":"%s","operation":"PASSWORD_VERIFY","payload":{"currentPassword":12345}}
                """.formatted(id);
        ProtocolSyntaxException exType = assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeRequest(nonStringField.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exType.getErrorCode());
    }
}
