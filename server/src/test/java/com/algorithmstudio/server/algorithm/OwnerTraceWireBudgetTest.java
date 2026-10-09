package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.server.connection.BoundedResponseSerializer;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
import com.algorithmstudio.service.graph.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerTraceWireBudgetTest {
    @ParameterizedTest
    @ValueSource(ints = {17000, 18000, 19000})
    void recordingBudgetMustCoverBothMapKeysAndRepeatedVertexFields(int labelLength) throws Exception {
        // Ten-vertex chain: medium graph, bounded input below 1 MiB.
        List<String> nodes = new ArrayList<>();
        List<GraphEdgeInputDto> edges = new ArrayList<>();
        for (int i = 0; i < 10; i++) nodes.add("V" + i + "_".repeat(labelLength));
        for (int i = 0; i < 9; i++) edges.add(new GraphEdgeInputDto(nodes.get(i), nodes.get(i + 1), 1));
        var graph = new GraphInputDto("Dijkstra", "Directed", nodes.get(0), nodes.get(9), nodes, edges);
        try {
            var domainTrace = new GraphShortestPathEngine().solveWithTrace(
                    AlgorithmMappingAdapter.toGraphRequest(graph), new GraphTraceOptions(40, 120, 2000));
            var trace = DomainWireMapper.mapGraphTraceToDto(domainTrace);
            // A returned trace must fit the final wire bound. Rejection must happen in recording,
            // before materializing an oversize response, rather than relying on final serialization.
            assertDoesNotThrow(() -> BoundedResponseSerializer.serializeResponse(
                    ResponseEnvelope.success(UUID.randomUUID().toString(), trace)),
                    "Recorder accepted an oversize trace: repeated map-key/vertex fields were undercounted");
        } catch (GraphTraceLimitExceededException e) {
            assertNotNull(e.getMessage());
        }
    }
}
