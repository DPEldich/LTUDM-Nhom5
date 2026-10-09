package com.algorithmstudio.service.remote;

import com.algorithmstudio.model.GraphRequest;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerRemoteInputMappingTest {
    @Test void largeBigIntegerCannotWrapThroughLongValueIntoValidWeight() {
        assertThrows(IllegalArgumentException.class, () -> RemoteAlgorithmClient.toGraphInputDto(
                request(new Object[]{"A", "B", new java.math.BigInteger("18446744073709551617")})));
    }
    private GraphRequest request(Object[] edge) {
        GraphRequest request = new GraphRequest();
        request.setNodes(List.of("A", "B"));
        List<Object[]> edges = new ArrayList<>();
        edges.add(edge);
        request.setEdges(edges);
        return request;
    }

    @Test void fractionalWeightCannotBeSilentlyTruncatedBeforeRemoteValidation() {
        assertThrows(IllegalArgumentException.class, () -> RemoteAlgorithmClient.toGraphInputDto(
                request(new Object[]{"A", "B", 1.5})));
    }

    @Test void OverflowWeightCannotBeSilentlyWrappedBeforeRemoteValidation() {
        assertThrows(IllegalArgumentException.class, () -> RemoteAlgorithmClient.toGraphInputDto(
                request(new Object[]{"A", "B", 4_294_967_297L})));
    }

    @Test void malformedEdgeCannotBeSilentlyRemovedBeforeRemoteValidation() {
        assertThrows(IllegalArgumentException.class, () -> RemoteAlgorithmClient.toGraphInputDto(request(null)));
    }
}
