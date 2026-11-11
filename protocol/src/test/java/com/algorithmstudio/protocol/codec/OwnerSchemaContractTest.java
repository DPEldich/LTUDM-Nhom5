package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

/** Independent owner acceptance cases derived from OPERATION_SCHEMAS.md. */
class OwnerSchemaContractTest {
    private static final String ID = "550e8400-e29b-41d4-a716-446655440000";
    private static final String PROCESSES = "[{\"name\":\"P1\",\"arrival\":0,\"burst\":1},{\"name\":\"P2\",\"arrival\":1,\"burst\":1},{\"name\":\"P3\",\"arrival\":2,\"burst\":1},{\"name\":\"P4\",\"arrival\":3,\"burst\":1}]";
    private static void decode(String operation, String payload) throws Exception {
        ProtocolJsonCodec.decodeRequest(("{\"version\":1,\"requestId\":\"" + ID + "\",\"operation\":\"" + operation + "\",\"payload\":" + payload + "}").getBytes(StandardCharsets.UTF_8));
    }
    private static String cpu(String algorithm, String extra) {
        return "{\"algorithm\":\"" + algorithm + "\",\"processes\":" + PROCESSES + extra + "}";
    }
    private static String create(String metadata) {
        return "{\"idempotencyKey\":\"owner-test\",\"type\":\"CPU\",\"title\":\"Fixture\",\"description\":\"\",\"visibility\":\"PRIVATE\",\"canonicalData\":\"[]\",\"configMetadata\":" + metadata + "}";
    }
    @Test void explicitNullQuantumIsNotAnOmittedDefault() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("CPU_SCHEDULE", cpu("FCFS", ",\"quantum\":null")));
    }
    @Test void metadataArrayCannotSilentlyBecomeAnEmptyObject() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_CREATE", create("[]")));
    }
    @Test void metadataUnknownFieldsAreRejected() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_CREATE", create("{\"admin\":true}")));
    }
    @Test void metadataIntegerOverflowCannotBecomeFloatingPoint() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_CREATE", create("{\"quantum\":9223372036854775808}")));
    }
    @Test void missingPriorityIsRejectedForPriorityAndCompare() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("CPU_SCHEDULE", cpu("Priority", "")));
        assertThrows(ProtocolSyntaxException.class, () -> decode("CPU_COMPARE", "{\"processes\":" + PROCESSES + "}"));
    }
    @Test void unsupportedAlgorithmAndPriorityEnumAreRejected() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("CPU_SCHEDULE", cpu("INVENTED", "")));
        assertThrows(ProtocolSyntaxException.class, () -> decode("CPU_SCHEDULE", cpu("FCFS", ",\"priorityMode\":\"HIGHER_HIGHER\"")));
    }
    @Test void graphWireRejectsNoncanonicalObjectEdges() {
        String graph = "{\"algorithm\":\"Dijkstra\",\"mode\":\"Undirected\",\"source\":\"A\",\"destination\":\"B\",\"nodes\":[\"A\",\"B\"],\"edges\":[{\"u\":\"A\",\"v\":\"B\",\"weight\":1}]}";
        assertThrows(ProtocolSyntaxException.class, () -> decode("GRAPH_SOLVE", graph));
    }
    @Test void normativeFlatDatasetDetailResponseIsDecodable() {
        String data = "{\"id\":\"" + ID + "\",\"ownerId\":null,\"ownerUsername\":null,\"isOwner\":false,\"type\":\"CPU\",\"title\":\"Fixture\",\"description\":\"\",\"visibility\":\"PUBLIC\",\"version\":1,\"usageCount\":0,\"createdAt\":\"2026-10-07T00:00:00Z\",\"updatedAt\":\"2026-10-07T00:00:00Z\",\"canonicalData\":\"[]\",\"configMetadata\":{}}";
        assertDoesNotThrow(() -> ProtocolJsonCodec.decodeResponse(("{\"version\":1,\"requestId\":\"" + ID + "\",\"ok\":true,\"data\":" + data + ",\"error\":null}").getBytes(StandardCharsets.UTF_8), OperationType.DATASET_GET));
    }
    @Test void datasetFilterEnumsAreStrict() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_LIST", "{\"type\":\"ALIEN\"}"));
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_LIST", "{\"visibility\":\"ALIEN\"}"));
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_LIST", "{\"sort\":\"ALIEN\"}"));
        assertDoesNotThrow(() -> decode("DATASET_LIST", "{\"sort\":\"TOP_STAR\"}"));
        assertDoesNotThrow(() -> decode("DATASET_LIST", "{\"sort\":\"TOP_USAGE\"}"));
        assertDoesNotThrow(() -> decode("DATASET_LIST", "{\"sort\":\"STARED\"}"));
        assertDoesNotThrow(() -> decode("DATASET_LIST", "{\"sort\":\"STARRED\"}"));
        assertDoesNotThrow(() -> decode("DATASET_LIST", "{\"sort\":\"DEFAULT\"}"));
    }
    @Test void datasetSetStarValidationIsStrict() {
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_SET_STAR", "{\"datasetId\":\"not-a-uuid\",\"starred\":true}"));
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_SET_STAR", "{\"datasetId\":\"" + ID + "\"}"));
        assertThrows(ProtocolSyntaxException.class, () -> decode("DATASET_SET_STAR", "{\"datasetId\":\"" + ID + "\",\"starred\":true,\"extra\":1}"));
        assertDoesNotThrow(() -> decode("DATASET_SET_STAR", "{\"datasetId\":\"" + ID + "\",\"starred\":true}"));
    }
    @Test void unrecognizedErrorCodesAreNotSilentlyRewritten() {
        String reply = "{\"version\":1,\"requestId\":\"" + ID + "\",\"ok\":false,\"data\":null,\"error\":{\"code\":\"ALIEN\",\"message\":\"Invalid peer response\",\"details\":[],\"retryable\":false}}";
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(reply.getBytes(StandardCharsets.UTF_8), OperationType.PING));
    }
    @Test void graphResponseStatusMustBelongToTheExistingDomainEnum() {
        String reply = "{\"version\":1,\"requestId\":\"" + ID + "\",\"ok\":true,\"error\":null,\"data\":{\"status\":\"ALIEN\",\"algorithm\":\"Dijkstra\",\"mode\":\"Undirected\",\"source\":\"A\",\"destination\":\"B\",\"nodes\":[\"A\",\"B\"],\"edges\":[{\"id\":0,\"u\":\"A\",\"v\":\"B\",\"weight\":1}],\"path\":[\"A\",\"B\"],\"pathEdgeIds\":[0],\"totalCost\":1,\"heuristicMinWeight\":0,\"message\":\"\"}}";
        assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(reply.getBytes(StandardCharsets.UTF_8), OperationType.GRAPH_SOLVE));
    }
    @Test void graphPathsCannotDisappearFromAnOtherwiseValidReply() throws Exception {
        var result = new com.algorithmstudio.protocol.dto.graph.GraphSolveResponseDto("FOUND", "Dijkstra", "Undirected", "A", "B", java.util.List.of("A", "B"), java.util.List.of(new com.algorithmstudio.protocol.dto.graph.GraphEdgeWireDto(0, "A", "B", 1)), java.util.List.of("A", "B"), java.util.List.of(0), 1L, 0L, "");
        byte[] valid = ProtocolJsonCodec.encodeResponse(com.algorithmstudio.protocol.envelope.ResponseEnvelope.success(ID, result));
        assertDoesNotThrow(() -> ProtocolJsonCodec.decodeResponse(valid, OperationType.GRAPH_SOLVE));
        for (String field : java.util.List.of("path", "pathEdgeIds")) {
            for (boolean nullLiteral : java.util.List.of(false, true)) {
                var reply = com.google.gson.JsonParser.parseString(new String(valid, StandardCharsets.UTF_8)).getAsJsonObject();
                var data = reply.getAsJsonObject("data");
                if (nullLiteral) data.add(field, com.google.gson.JsonNull.INSTANCE); else data.remove(field);
                byte[] malformed = reply.toString().getBytes(StandardCharsets.UTF_8);
                assertThrows(ProtocolSyntaxException.class, () -> ProtocolJsonCodec.decodeResponse(malformed, OperationType.GRAPH_SOLVE), field + (nullLiteral ? " null" : " missing"));
            }
        }
    }
}
