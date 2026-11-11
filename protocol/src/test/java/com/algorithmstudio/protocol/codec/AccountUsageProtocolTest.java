package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.dto.usage.UsageDayDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class AccountUsageProtocolTest {

    private final String reqId = UUID.randomUUID().toString();

    @Test
    @DisplayName("OperationType.ACCOUNT_USAGE_STATS strictly requires authenticated principal")
    void testOperationRequiresPrincipal() {
        OperationType op = OperationType.fromString("ACCOUNT_USAGE_STATS");
        assertNotNull(op);
        assertTrue(op.isRequiresPrincipal(), "ACCOUNT_USAGE_STATS must require authenticated principal");
        assertTrue(OperationType.isValidOperation("ACCOUNT_USAGE_STATS"));
    }

    @Test
    @DisplayName("ACCOUNT_USAGE_STATS request and response envelope roundtrip")
    void testAccountUsageStatsRoundtrip() throws Exception {
        // Request roundtrip
        RequestEnvelope<EmptyPayloadDto> req = RequestEnvelope.of(reqId, OperationType.ACCOUNT_USAGE_STATS, new EmptyPayloadDto());
        byte[] reqBytes = ProtocolJsonCodec.encodeRequest(req);
        RequestEnvelope<?> decReq = ProtocolJsonCodec.decodeRequest(reqBytes);
        assertEquals(OperationType.ACCOUNT_USAGE_STATS.name(), decReq.getOperation());
        assertInstanceOf(EmptyPayloadDto.class, decReq.getPayload());

        // Response roundtrip
        List<UsageDayDto> days = new ArrayList<>();
        for (int i = 4; i <= 10; i++) {
            days.add(new UsageDayDto("2026-11-" + String.format("%02d", i), i * 2L));
        }
        AccountUsageStatsResponseDto data = new AccountUsageStatsResponseDto("2026-11-04", "2026-11-10", 98L, days);
        ResponseEnvelope<AccountUsageStatsResponseDto> resp = ResponseEnvelope.success(reqId, data);
        byte[] respBytes = ProtocolJsonCodec.encodeResponse(resp);
        ResponseEnvelope<?> decResp = ProtocolJsonCodec.decodeResponse(respBytes, OperationType.ACCOUNT_USAGE_STATS);

        assertTrue(decResp.isOk());
        assertInstanceOf(AccountUsageStatsResponseDto.class, decResp.getData());
        AccountUsageStatsResponseDto decData = (AccountUsageStatsResponseDto) decResp.getData();
        assertEquals("2026-11-04", decData.getStartDate());
        assertEquals("2026-11-10", decData.getEndDate());
        assertEquals(98L, decData.getTotalCount());
        assertEquals(7, decData.getDailyUsages().size());
        assertEquals("2026-11-04", decData.getDailyUsages().get(0).getDate());
        assertEquals(8L, decData.getDailyUsages().get(0).getCount());
        assertEquals("2026-11-10", decData.getDailyUsages().get(6).getDate());
        assertEquals(20L, decData.getDailyUsages().get(6).getCount());
    }

    @Test
    @DisplayName("GraphInputDto and CpuInputDto support optional runId and strict UUID validation")
    void testRunIdInGraphAndCpuInput() throws Exception {
        String runId = UUID.randomUUID().toString();

        // 1. Graph with valid runId
        GraphInputDto graphWithRun = new GraphInputDto("Dijkstra", "Undirected", "A", "B",
                List.of("A", "B"), List.of(new GraphEdgeInputDto("A", "B", 5)), runId);
        assertEquals(runId, graphWithRun.getRunId());

        byte[] graphBytes = ProtocolJsonCodec.encodeRequest(RequestEnvelope.of(reqId, OperationType.GRAPH_SOLVE, graphWithRun));
        RequestEnvelope<?> decGraph = ProtocolJsonCodec.decodeRequest(graphBytes);
        assertInstanceOf(GraphInputDto.class, decGraph.getPayload());
        assertEquals(runId, ((GraphInputDto) decGraph.getPayload()).getRunId());

        // 2. Graph without runId (backward compatibility)
        GraphInputDto graphNoRun = new GraphInputDto("Dijkstra", "Undirected", "A", "B",
                List.of("A", "B"), List.of(new GraphEdgeInputDto("A", "B", 5)));
        assertNull(graphNoRun.getRunId());
        byte[] graphNoRunBytes = ProtocolJsonCodec.encodeRequest(RequestEnvelope.of(reqId, OperationType.GRAPH_SOLVE, graphNoRun));
        RequestEnvelope<?> decGraphNoRun = ProtocolJsonCodec.decodeRequest(graphNoRunBytes);
        assertNull(((GraphInputDto) decGraphNoRun.getPayload()).getRunId());

        // 3. CPU with valid runId
        CpuInputDto cpuWithRun = new CpuInputDto("FCFS",
                List.of(new ProcessInputDto("P1", 0, 5, 1),
                        new ProcessInputDto("P2", 1, 4, 1),
                        new ProcessInputDto("P3", 2, 3, 1),
                        new ProcessInputDto("P4", 3, 2, 1)),
                3, "Lower number = higher priority", 2, 4, 8, 20, runId);
        assertEquals(runId, cpuWithRun.getRunId());
        byte[] cpuBytes = ProtocolJsonCodec.encodeRequest(RequestEnvelope.of(reqId, OperationType.CPU_SCHEDULE, cpuWithRun));
        RequestEnvelope<?> decCpu = ProtocolJsonCodec.decodeRequest(cpuBytes);
        assertEquals(runId, ((CpuInputDto) decCpu.getPayload()).getRunId());

        // 4. Invalid runId (not a UUID) is rejected with BAD_REQUEST
        String invalidGraphJson = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"operation\":\"GRAPH_SOLVE\",\"payload\":{" +
                "\"algorithm\":\"Dijkstra\",\"mode\":\"Undirected\",\"source\":\"A\",\"destination\":\"B\",\"nodes\":[\"A\",\"B\"]," +
                "\"edges\":[[\"A\",\"B\",5]],\"runId\":\"invalid-not-uuid\"}}";
        ProtocolSyntaxException exG = assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeRequest(invalidGraphJson.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exG.getErrorCode());

        String invalidCpuJson = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"operation\":\"CPU_SCHEDULE\",\"payload\":{" +
                "\"algorithm\":\"FCFS\",\"processes\":[{\"name\":\"P1\",\"arrival\":0,\"burst\":1},{\"name\":\"P2\",\"arrival\":1,\"burst\":1}," +
                "{\"name\":\"P3\",\"arrival\":2,\"burst\":1},{\"name\":\"P4\",\"arrival\":3,\"burst\":1}],\"runId\":\"not-uuid\"}}";
        ProtocolSyntaxException exC = assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeRequest(invalidCpuJson.getBytes(StandardCharsets.UTF_8)));
        assertEquals(ErrorCode.BAD_REQUEST, exC.getErrorCode());
    }

    @Test
    @DisplayName("ACCOUNT_USAGE_STATS response enforces strict schema whitelist and 7-day length")
    void testResponseEnforcesStrictValidation() {
        // Unknown field rejected
        String withUnknownField = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"2026-11-04\",\"endDate\":\"2026-11-10\",\"totalCount\":0,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":0},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-06\",\"count\":0}," +
                "{\"date\":\"2026-11-07\",\"count\":0},{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0}," +
                "{\"date\":\"2026-11-10\",\"count\":0}],\"extra\":\"not-allowed\"}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(withUnknownField.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));

        // Wrong number of days (e.g. 6 days) rejected
        String sixDays = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"2026-11-04\",\"endDate\":\"2026-11-10\",\"totalCount\":0,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":0},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-06\",\"count\":0}," +
                "{\"date\":\"2026-11-07\",\"count\":0},{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0}]}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(sixDays.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));

        // Negative count rejected
        String negCount = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"2026-11-04\",\"endDate\":\"2026-11-10\",\"totalCount\":0,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":-1},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-06\",\"count\":0}," +
                "{\"date\":\"2026-11-07\",\"count\":0},{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0}," +
                "{\"date\":\"2026-11-10\",\"count\":0}]}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(negCount.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));

        // Invalid date format rejected
        String badDate = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"04/11/2026\",\"endDate\":\"2026-11-10\",\"totalCount\":0,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":0},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-06\",\"count\":0}," +
                "{\"date\":\"2026-11-07\",\"count\":0},{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0}," +
                "{\"date\":\"2026-11-10\",\"count\":0}]}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(badDate.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));

        // Non-contiguous dates (gap between day 2 and day 3) rejected
        String gapDates = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"2026-11-04\",\"endDate\":\"2026-11-11\",\"totalCount\":0,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":0},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-07\",\"count\":0}," +
                "{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0},{\"date\":\"2026-11-10\",\"count\":0}," +
                "{\"date\":\"2026-11-11\",\"count\":0}]}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(gapDates.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));

        // Sum mismatch (totalCount 10 vs sum 5) rejected
        String sumMismatch = "{\"version\":1,\"requestId\":\"" + reqId + "\",\"ok\":true,\"error\":null,\"data\":{" +
                "\"startDate\":\"2026-11-04\",\"endDate\":\"2026-11-10\",\"totalCount\":10,\"dailyUsages\":[" +
                "{\"date\":\"2026-11-04\",\"count\":5},{\"date\":\"2026-11-05\",\"count\":0},{\"date\":\"2026-11-06\",\"count\":0}," +
                "{\"date\":\"2026-11-07\",\"count\":0},{\"date\":\"2026-11-08\",\"count\":0},{\"date\":\"2026-11-09\",\"count\":0}," +
                "{\"date\":\"2026-11-10\",\"count\":0}]}}";
        assertThrows(ProtocolSyntaxException.class,
                () -> ProtocolJsonCodec.decodeResponse(sumMismatch.getBytes(StandardCharsets.UTF_8), OperationType.ACCOUNT_USAGE_STATS));
    }
}
