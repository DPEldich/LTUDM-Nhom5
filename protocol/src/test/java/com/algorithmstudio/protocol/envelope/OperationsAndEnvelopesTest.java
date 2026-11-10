package com.algorithmstudio.protocol.envelope;

import com.algorithmstudio.protocol.codec.ProtocolJsonCodec;
import com.algorithmstudio.protocol.dto.auth.*;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class OperationsAndEnvelopesTest {

    private final String reqId = UUID.randomUUID().toString();

    @Test
    @DisplayName("All 21 operations roundtrip request and response envelopes")
    void testAll21OperationsEnvelopesRoundtrip() throws Exception {
        // 1. PING
        RequestEnvelope<PingRequestDto> pingReq = RequestEnvelope.of(reqId, OperationType.PING, new PingRequestDto());
        byte[] pingBytes = ProtocolJsonCodec.encodeRequest(pingReq);
        RequestEnvelope<?> decPingReq = ProtocolJsonCodec.decodeRequest(pingBytes);
        assertEquals(OperationType.PING.name(), decPingReq.getOperation());
        assertInstanceOf(PingRequestDto.class, decPingReq.getPayload());

        ResponseEnvelope<PingResponseDto> pingResp = ResponseEnvelope.success(reqId, PingResponseDto.ready());
        ResponseEnvelope<?> decPingResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(pingResp), OperationType.PING);
        assertTrue(decPingResp.isOk());
        assertEquals("READY", ((PingResponseDto) decPingResp.getData()).getStatus());

        // 2. AUTH_REGISTER
        RegisterRequestDto regPayload = new RegisterRequestDto("testuser", "securePass123", "Nguyen Van A", "Nam", "2000-01-01");
        RequestEnvelope<RegisterRequestDto> regReq = RequestEnvelope.of(reqId, OperationType.AUTH_REGISTER, regPayload);
        RequestEnvelope<?> decRegReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(regReq));
        assertEquals("testuser", ((RegisterRequestDto) decRegReq.getPayload()).getUsername());

        PublicProfileDto profile = new PublicProfileDto(UUID.randomUUID().toString(), "testuser", "Nguyen Van A", "Nam", "2000-01-01");
        ResponseEnvelope<AuthProfileResponseDto> regResp = ResponseEnvelope.success(reqId, new AuthProfileResponseDto(profile));
        ResponseEnvelope<?> decRegResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(regResp), OperationType.AUTH_REGISTER);
        assertEquals("testuser", ((AuthProfileResponseDto) decRegResp.getData()).getProfile().getUsername());

        // 3. AUTH_LOGIN
        LoginRequestDto loginPayload = new LoginRequestDto("testuser", "securePass123");
        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(reqId, OperationType.AUTH_LOGIN, loginPayload);
        RequestEnvelope<?> decLoginReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(loginReq));
        assertEquals("testuser", ((LoginRequestDto) decLoginReq.getPayload()).getUsername());

        ResponseEnvelope<AuthProfileResponseDto> loginResp = ResponseEnvelope.success(reqId, new AuthProfileResponseDto(profile));
        ResponseEnvelope<?> decLoginResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(loginResp), OperationType.AUTH_LOGIN);
        assertTrue(decLoginResp.isOk());

        // 4. AUTH_ME
        RequestEnvelope<EmptyPayloadDto> meReq = RequestEnvelope.of(reqId, OperationType.AUTH_ME, new EmptyPayloadDto());
        RequestEnvelope<?> decMeReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(meReq));
        assertEquals(OperationType.AUTH_ME.name(), decMeReq.getOperation());

        ResponseEnvelope<AuthProfileResponseDto> meResp = ResponseEnvelope.success(reqId, new AuthProfileResponseDto(profile));
        ResponseEnvelope<?> decMeResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(meResp), OperationType.AUTH_ME);
        assertEquals("testuser", ((AuthProfileResponseDto) decMeResp.getData()).getProfile().getUsername());

        // 5. AUTH_LOGOUT
        RequestEnvelope<EmptyPayloadDto> logoutReq = RequestEnvelope.of(reqId, OperationType.AUTH_LOGOUT, new EmptyPayloadDto());
        RequestEnvelope<?> decLogoutReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(logoutReq));
        assertEquals(OperationType.AUTH_LOGOUT.name(), decLogoutReq.getOperation());

        ResponseEnvelope<SuccessResponseDto> logoutResp = ResponseEnvelope.success(reqId, new SuccessResponseDto(true));
        ResponseEnvelope<?> decLogoutResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(logoutResp), OperationType.AUTH_LOGOUT);
        assertTrue(((SuccessResponseDto) decLogoutResp.getData()).isSuccess());

        // 6. PROFILE_UPDATE
        ProfileUpdateRequestDto updateReq = new ProfileUpdateRequestDto("Nguyen Van B", "Khác", "1999-12-31");
        RequestEnvelope<ProfileUpdateRequestDto> profReq = RequestEnvelope.of(reqId, OperationType.PROFILE_UPDATE, updateReq);
        RequestEnvelope<?> decProfReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(profReq));
        assertEquals("Nguyen Van B", ((ProfileUpdateRequestDto) decProfReq.getPayload()).getFullName());

        // 7. PASSWORD_CHANGE
        PasswordChangeRequestDto pwdReq = new PasswordChangeRequestDto("oldPassword1", "newPassword2");
        RequestEnvelope<PasswordChangeRequestDto> chgReq = RequestEnvelope.of(reqId, OperationType.PASSWORD_CHANGE, pwdReq);
        RequestEnvelope<?> decChgReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(chgReq));
        assertEquals("oldPassword1", ((PasswordChangeRequestDto) decChgReq.getPayload()).getCurrentPassword());

        // 7b. PASSWORD_VERIFY
        PasswordVerifyRequestDto vReq = new PasswordVerifyRequestDto("verifyPassword123");
        RequestEnvelope<PasswordVerifyRequestDto> verifyReq = RequestEnvelope.of(reqId, OperationType.PASSWORD_VERIFY, vReq);
        RequestEnvelope<?> decVerifyReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(verifyReq));
        assertEquals(OperationType.PASSWORD_VERIFY.name(), decVerifyReq.getOperation());
        assertEquals("verifyPassword123", ((PasswordVerifyRequestDto) decVerifyReq.getPayload()).getCurrentPassword());

        ResponseEnvelope<SuccessResponseDto> verifyResp = ResponseEnvelope.success(reqId, new SuccessResponseDto(true));
        ResponseEnvelope<?> decVerifyResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(verifyResp), OperationType.PASSWORD_VERIFY);
        assertTrue(decVerifyResp.isOk());
        assertTrue(((SuccessResponseDto) decVerifyResp.getData()).isSuccess());

        // 8. GRAPH_VALIDATE
        GraphInputDto gInput = new GraphInputDto("Dijkstra", "Undirected", "A", "C",
                List.of("A", "B", "C"),
                List.of(new GraphEdgeInputDto("A", "B", 2), new GraphEdgeInputDto("B", "C", 3)));
        RequestEnvelope<GraphInputDto> gValReq = RequestEnvelope.of(reqId, OperationType.GRAPH_VALIDATE, gInput);
        RequestEnvelope<?> decGValReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(gValReq));
        assertEquals("Dijkstra", ((GraphInputDto) decGValReq.getPayload()).getAlgorithm());

        ResponseEnvelope<ValidationResponseDto> gValResp = ResponseEnvelope.success(reqId, ValidationResponseDto.valid());
        ResponseEnvelope<?> decGValResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(gValResp), OperationType.GRAPH_VALIDATE);
        assertTrue(((ValidationResponseDto) decGValResp.getData()).isValid());

        // 9. CPU_VALIDATE
        CpuInputDto cInput = new CpuInputDto("FCFS",
                List.of(new ProcessInputDto("P1", 0, 5, 1), new ProcessInputDto("P2", 2, 3, 2)),
                3, "Lower number = higher priority", 2, 4, 8, 20);
        RequestEnvelope<CpuInputDto> cValReq = RequestEnvelope.of(reqId, OperationType.CPU_VALIDATE, cInput);
        RequestEnvelope<?> decCValReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(cValReq));
        assertEquals("FCFS", ((CpuInputDto) decCValReq.getPayload()).getAlgorithm());

        // 10. GRAPH_SOLVE
        GraphSolveResponseDto gSolveData = new GraphSolveResponseDto(
                "FOUND", "Dijkstra", "Undirected", "A", "C",
                List.of("A", "B", "C"),
                List.of(new GraphEdgeWireDto(0, "A", "B", 2), new GraphEdgeWireDto(1, "B", "C", 3)),
                List.of("A", "B", "C"), List.of(0, 1), 5L, 0L, "Path found"
        );
        ResponseEnvelope<GraphSolveResponseDto> gSolveResp = ResponseEnvelope.success(reqId, gSolveData);
        ResponseEnvelope<?> decGSolveResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(gSolveResp), OperationType.GRAPH_SOLVE);
        assertEquals(5L, ((GraphSolveResponseDto) decGSolveResp.getData()).getTotalCost());

        // 11. CPU_SCHEDULE
        CpuScheduleResponseDto cSchedData = new CpuScheduleResponseDto(
                "FCFS", 3,
                List.of(new GanttSegmentDto("P1", 0, 5)),
                List.of(new ProcessMetricDto("P1", 5, 0, 5, 0)),
                0.0, 5.0, 5.0, 0.0, 0.2, 5
        );
        ResponseEnvelope<CpuScheduleResponseDto> cSchedResp = ResponseEnvelope.success(reqId, cSchedData);
        ResponseEnvelope<?> decCSchedResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(cSchedResp), OperationType.CPU_SCHEDULE);
        assertEquals(5, ((CpuScheduleResponseDto) decCSchedResp.getData()).getMakespan());

        // 12. CPU_COMPARE
        CpuCompareInputDto compInput = new CpuCompareInputDto(
                List.of(new ProcessInputDto("P1", 0, 5, 1)), 3, "Lower number = higher priority", 2, 4, 8, 20
        );
        RequestEnvelope<CpuCompareInputDto> compReq = RequestEnvelope.of(reqId, OperationType.CPU_COMPARE, compInput);
        RequestEnvelope<?> decCompReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(compReq));
        assertEquals(1, ((CpuCompareInputDto) decCompReq.getPayload()).getProcesses().size());

        // 13. GRAPH_TRACE
        GraphTraceRequestDto gtReq = new GraphTraceRequestDto(gInput, GraphTraceOptionsDto.defaults());
        RequestEnvelope<GraphTraceRequestDto> gtEnv = RequestEnvelope.of(reqId, OperationType.GRAPH_TRACE, gtReq);
        RequestEnvelope<?> decGtEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(gtEnv));
        assertEquals(40, ((GraphTraceRequestDto) decGtEnv.getPayload()).getOptions().getMaxVertices());

        // 14. CPU_TRACE
        RequestEnvelope<CpuInputDto> ctReq = RequestEnvelope.of(reqId, OperationType.CPU_TRACE, cInput);
        RequestEnvelope<?> decCtReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(ctReq));
        assertEquals("FCFS", ((CpuInputDto) decCtReq.getPayload()).getAlgorithm());

        // 15. DATASET_LIST
        DatasetListRequestDto dsListReq = new DatasetListRequestDto("GRAPH", "PUBLIC", "test", 1, 10);
        RequestEnvelope<DatasetListRequestDto> dslEnv = RequestEnvelope.of(reqId, OperationType.DATASET_LIST, dsListReq);
        RequestEnvelope<?> decDslEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dslEnv));
        assertEquals("GRAPH", ((DatasetListRequestDto) decDslEnv.getPayload()).getType());

        DatasetSummaryDto dsSumm = new DatasetSummaryDto(
                UUID.randomUUID().toString(), UUID.randomUUID().toString(), "author", true,
                "GRAPH", "Sample Graph", "Description", "PUBLIC", 1, 42L,
                "2026-10-07T00:00:00Z", "2026-10-07T00:00:00Z"
        );
        DatasetListResponseDto dslResp = new DatasetListResponseDto(List.of(dsSumm), 1L, 1, 10);
        ResponseEnvelope<DatasetListResponseDto> dslRespEnv = ResponseEnvelope.success(reqId, dslResp);
        ResponseEnvelope<?> decDslRespEnv = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(dslRespEnv), OperationType.DATASET_LIST);
        assertEquals(1L, ((DatasetListResponseDto) decDslRespEnv.getData()).getTotal());

        // 16. DATASET_GET
        String datasetUuid = UUID.randomUUID().toString();
        RequestEnvelope<DatasetGetRequestDto> dsgReq = RequestEnvelope.of(reqId, OperationType.DATASET_GET, new DatasetGetRequestDto(datasetUuid));
        RequestEnvelope<?> decDsgReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dsgReq));
        assertEquals(datasetUuid, ((DatasetGetRequestDto) decDsgReq.getPayload()).getDatasetId());

        // 17. DATASET_LOAD
        RequestEnvelope<DatasetLoadRequestDto> dslLoadReq = RequestEnvelope.of(reqId, OperationType.DATASET_LOAD, new DatasetLoadRequestDto(datasetUuid, "idem-key-123"));
        RequestEnvelope<?> decDslLoadReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dslLoadReq));
        assertEquals("idem-key-123", ((DatasetLoadRequestDto) decDslLoadReq.getPayload()).getIdempotencyKey());

        // 18. DATASET_CREATE
        DatasetCreateRequestDto dscReq = new DatasetCreateRequestDto("key-1", "GRAPH", "My Dataset", "Desc", "PRIVATE", "{\"nodes\":[]}", Map.of("mode", "Directed"));
        RequestEnvelope<DatasetCreateRequestDto> dscEnv = RequestEnvelope.of(reqId, OperationType.DATASET_CREATE, dscReq);
        RequestEnvelope<?> decDscEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dscEnv));
        assertEquals("My Dataset", ((DatasetCreateRequestDto) decDscEnv.getPayload()).getTitle());

        // 19. DATASET_UPDATE
        DatasetUpdateRequestDto dsuReq = new DatasetUpdateRequestDto("key-2", datasetUuid, 2, "Updated Title", "Desc 2", "PUBLIC", "{}", Collections.emptyMap());
        RequestEnvelope<DatasetUpdateRequestDto> dsuEnv = RequestEnvelope.of(reqId, OperationType.DATASET_UPDATE, dsuReq);
        RequestEnvelope<?> decDsuEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dsuEnv));
        assertEquals(2, ((DatasetUpdateRequestDto) decDsuEnv.getPayload()).getVersion());

        // 20. DATASET_DELETE
        RequestEnvelope<DatasetDeleteRequestDto> dsdReq = RequestEnvelope.of(reqId, OperationType.DATASET_DELETE, new DatasetDeleteRequestDto(datasetUuid));
        RequestEnvelope<?> decDsdReq = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dsdReq));
        assertEquals(datasetUuid, ((DatasetDeleteRequestDto) decDsdReq.getPayload()).getDatasetId());

        // 21. DATASET_SET_VISIBILITY
        DatasetSetVisibilityRequestDto dsvReq = new DatasetSetVisibilityRequestDto(datasetUuid, 3, "PUBLIC");
        RequestEnvelope<DatasetSetVisibilityRequestDto> dsvEnv = RequestEnvelope.of(reqId, OperationType.DATASET_SET_VISIBILITY, dsvReq);
        RequestEnvelope<?> decDsvEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(dsvEnv));
        assertEquals("PUBLIC", ((DatasetSetVisibilityRequestDto) decDsvEnv.getPayload()).getVisibility());

        // 22. DATASET_SET_STAR
        DatasetSetStarRequestDto starReq = new DatasetSetStarRequestDto(datasetUuid, true);
        RequestEnvelope<DatasetSetStarRequestDto> starEnv = RequestEnvelope.of(reqId, OperationType.DATASET_SET_STAR, starReq);
        RequestEnvelope<?> decStarEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(starEnv));
        assertEquals(datasetUuid, ((DatasetSetStarRequestDto) decStarEnv.getPayload()).getDatasetId());
        assertTrue(((DatasetSetStarRequestDto) decStarEnv.getPayload()).isStarred());

        DatasetSetStarResponseDto starResp = new DatasetSetStarResponseDto(datasetUuid, true, 5L);
        ResponseEnvelope<DatasetSetStarResponseDto> starRespEnv = ResponseEnvelope.success(reqId, starResp);
        ResponseEnvelope<?> decStarRespEnv = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(starRespEnv), OperationType.DATASET_SET_STAR);
        assertTrue(((DatasetSetStarResponseDto) decStarRespEnv.getData()).isStarred());
        assertEquals(5L, ((DatasetSetStarResponseDto) decStarRespEnv.getData()).getStarCount());

        // 23. EMAIL_LINK_SEND
        EmailLinkSendRequestDto linkSendReq = new EmailLinkSendRequestDto("test@example.com", "pass1234");
        RequestEnvelope<EmailLinkSendRequestDto> linkSendEnv = RequestEnvelope.of(reqId, OperationType.EMAIL_LINK_SEND, linkSendReq);
        RequestEnvelope<?> decLinkSendEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(linkSendEnv));
        assertEquals("test@example.com", ((EmailLinkSendRequestDto) decLinkSendEnv.getPayload()).getCandidateEmail());
        ResponseEnvelope<EmailLinkSendResponseDto> linkSendResp = ResponseEnvelope.success(reqId, new EmailLinkSendResponseDto(true, "t***@example.com", 60));
        ResponseEnvelope<?> decLinkSendResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(linkSendResp), OperationType.EMAIL_LINK_SEND);
        assertEquals("t***@example.com", ((EmailLinkSendResponseDto) decLinkSendResp.getData()).getMaskedEmail());

        // 23. EMAIL_LINK_VERIFY
        EmailLinkVerifyRequestDto linkVerifyReq = new EmailLinkVerifyRequestDto("123456");
        RequestEnvelope<EmailLinkVerifyRequestDto> linkVerifyEnv = RequestEnvelope.of(reqId, OperationType.EMAIL_LINK_VERIFY, linkVerifyReq);
        RequestEnvelope<?> decLinkVerifyEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(linkVerifyEnv));
        assertEquals("123456", ((EmailLinkVerifyRequestDto) decLinkVerifyEnv.getPayload()).getCode());
        ResponseEnvelope<EmailLinkVerifyResponseDto> linkVerifyResp = ResponseEnvelope.success(reqId, new EmailLinkVerifyResponseDto(true, "t***@example.com"));
        ResponseEnvelope<?> decLinkVerifyResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(linkVerifyResp), OperationType.EMAIL_LINK_VERIFY);
        assertTrue(((EmailLinkVerifyResponseDto) decLinkVerifyResp.getData()).isSuccess());

        // 24. PASSWORD_CHANGE_OTP_SEND
        PasswordChangeOtpSendRequestDto pwdSendReq = new PasswordChangeOtpSendRequestDto();
        RequestEnvelope<PasswordChangeOtpSendRequestDto> pwdSendEnv = RequestEnvelope.of(reqId, OperationType.PASSWORD_CHANGE_OTP_SEND, pwdSendReq);
        RequestEnvelope<?> decPwdSendEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(pwdSendEnv));
        assertNotNull(decPwdSendEnv.getPayload());
        ResponseEnvelope<PasswordChangeOtpSendResponseDto> pwdSendResp = ResponseEnvelope.success(reqId, new PasswordChangeOtpSendResponseDto(true, "t***@example.com", 60));
        ResponseEnvelope<?> decPwdSendResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(pwdSendResp), OperationType.PASSWORD_CHANGE_OTP_SEND);
        assertEquals("t***@example.com", ((PasswordChangeOtpSendResponseDto) decPwdSendResp.getData()).getMaskedEmail());

        // 25. PASSWORD_CHANGE_OTP_VERIFY
        PasswordChangeOtpVerifyRequestDto pwdVerifyReq = new PasswordChangeOtpVerifyRequestDto("012345");
        RequestEnvelope<PasswordChangeOtpVerifyRequestDto> pwdVerifyEnv = RequestEnvelope.of(reqId, OperationType.PASSWORD_CHANGE_OTP_VERIFY, pwdVerifyReq);
        RequestEnvelope<?> decPwdVerifyEnv = ProtocolJsonCodec.decodeRequest(ProtocolJsonCodec.encodeRequest(pwdVerifyEnv));
        assertEquals("012345", ((PasswordChangeOtpVerifyRequestDto) decPwdVerifyEnv.getPayload()).getCode());
        ResponseEnvelope<PasswordChangeOtpVerifyResponseDto> pwdVerifyResp = ResponseEnvelope.success(reqId, new PasswordChangeOtpVerifyResponseDto(true, "grant-abc", 300));
        ResponseEnvelope<?> decPwdVerifyResp = ProtocolJsonCodec.decodeResponse(ProtocolJsonCodec.encodeResponse(pwdVerifyResp), OperationType.PASSWORD_CHANGE_OTP_VERIFY);
        assertEquals("grant-abc", ((PasswordChangeOtpVerifyResponseDto) decPwdVerifyResp.getData()).getGrant());
    }

    @Test
    @DisplayName("Error catalog contains all 16 error codes with correct retryable defaults")
    void testStandardErrorCatalog() {
        assertEquals(17, ErrorCode.values().length);

        // Retryable errors
        assertTrue(ErrorCode.SERVER_BUSY.isDefaultRetryable());
        assertTrue(ErrorCode.TIMEOUT.isDefaultRetryable());
        assertTrue(ErrorCode.DATABASE_UNAVAILABLE.isDefaultRetryable());

        // Non-retryable errors
        assertFalse(ErrorCode.EMAIL_LINK_REQUIRED.isDefaultRetryable());
        assertFalse(ErrorCode.OTP_REQUIRED.isDefaultRetryable());
        assertFalse(ErrorCode.BAD_REQUEST.isDefaultRetryable());
        assertFalse(ErrorCode.UNSUPPORTED_VERSION.isDefaultRetryable());
        assertFalse(ErrorCode.UNKNOWN_OPERATION.isDefaultRetryable());
        assertFalse(ErrorCode.VALIDATION_FAILED.isDefaultRetryable());
        assertFalse(ErrorCode.UNAUTHENTICATED.isDefaultRetryable());
        assertFalse(ErrorCode.INVALID_CREDENTIALS.isDefaultRetryable());
        assertFalse(ErrorCode.USERNAME_TAKEN.isDefaultRetryable());
        assertFalse(ErrorCode.FORBIDDEN.isDefaultRetryable());
        assertFalse(ErrorCode.NOT_FOUND.isDefaultRetryable());
        assertFalse(ErrorCode.CONFLICT.isDefaultRetryable());
        assertFalse(ErrorCode.RESOURCE_LIMIT.isDefaultRetryable());
        assertFalse(ErrorCode.INTERNAL_ERROR.isDefaultRetryable());
    }

    @Test
    @DisplayName("Failure response envelope with ErrorPayload roundtrips cleanly")
    void testFailureResponseEnvelopeRoundtrip() throws Exception {
        FieldDiagnosticDto diag = FieldDiagnosticDto.error("processes[0].arrival", "Arrival must be >= 0.");
        ErrorPayload error = ErrorPayload.of(ErrorCode.VALIDATION_FAILED, "Dữ liệu đầu vào không hợp lệ.", List.of(diag));

        ResponseEnvelope<?> resp = ResponseEnvelope.failure(reqId, error);
        byte[] bytes = ProtocolJsonCodec.encodeResponse(resp);

        ResponseEnvelope<?> decoded = ProtocolJsonCodec.decodeResponse(bytes, OperationType.PING);
        assertFalse(decoded.isOk());
        assertNull(decoded.getData());
        assertNotNull(decoded.getError());
        assertEquals("VALIDATION_FAILED", decoded.getError().getCode());
        assertFalse(decoded.getError().isRetryable());
        assertEquals(1, decoded.getError().getDetails().size());
        assertEquals("processes[0].arrival", decoded.getError().getDetails().get(0).field());
    }

    @Test
    @DisplayName("PublicProfileDto never exposes password and auth requests mask credentials in toString()")
    void testSecurityMasking() {
        PublicProfileDto prof = new PublicProfileDto(reqId, "nhan", "Phan Thanh Nhan", "Nam", "2000-01-01");
        String profStr = prof.toString();
        assertFalse(profStr.contains("password"));
        assertFalse(profStr.contains("hash"));
        assertFalse(profStr.contains("salt"));

        RegisterRequestDto reg = new RegisterRequestDto("user", "mySecret123", "User Name", "Nam", "2000-01-01");
        assertTrue(reg.toString().contains("[PROTECTED]"));
        assertFalse(reg.toString().contains("mySecret123"));

        LoginRequestDto login = new LoginRequestDto("user", "mySecret123");
        assertTrue(login.toString().contains("[PROTECTED]"));
        assertFalse(login.toString().contains("mySecret123"));

        PasswordChangeRequestDto pwd = new PasswordChangeRequestDto("oldSecret", "newSecret");
        assertTrue(pwd.toString().contains("[PROTECTED]"));
        assertFalse(pwd.toString().contains("oldSecret"));
        assertFalse(pwd.toString().contains("newSecret"));

        PasswordVerifyRequestDto verify = new PasswordVerifyRequestDto("verifySecretPass");
        assertTrue(verify.toString().contains("[PROTECTED]"));
        assertFalse(verify.toString().contains("verifySecretPass"));
    }
}
