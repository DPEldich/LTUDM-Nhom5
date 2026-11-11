package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.dto.auth.*;
import com.algorithmstudio.protocol.dto.cpu.*;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.dto.graph.*;
import com.algorithmstudio.protocol.dto.usage.*;
import com.algorithmstudio.protocol.envelope.*;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationEventType;
import com.algorithmstudio.service.cpu.CpuSimulationProcessStatus;
import com.algorithmstudio.service.cpu.CpuSimulationQueueOperation;
import com.algorithmstudio.service.graph.GraphEdgeDecision;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import com.algorithmstudio.service.graph.GraphTraceFrameType;
import com.algorithmstudio.service.graph.GraphVertexStatus;
import com.algorithmstudio.service.input.InputDiagnostic;

import java.time.LocalDate;
import java.util.*;

/**
 * Strict schema binder for AlgoVisual Protocol v1.
 * Enforces strict whitelist, required/optional fields, and type safety for all 21 operations.
 */
public final class SchemaBinder {

    private SchemaBinder() {}

    // =========================================================================
    // Envelopes
    // =========================================================================

    private static final Set<String> REQUEST_ENVELOPE_FIELDS = Set.of("version", "requestId", "operation", "payload");
    private static final Set<String> RESPONSE_ENVELOPE_FIELDS = Set.of("version", "requestId", "ok", "data", "error");
    private static final Set<String> ERROR_PAYLOAD_FIELDS = Set.of("code", "message", "details", "retryable");
    private static final Set<String> FIELD_DIAGNOSTIC_FIELDS = Set.of("field", "severity", "message");

    public static RequestEnvelope<?> bindRequestEnvelope(StrictElement root) throws ProtocolSyntaxException {
        StrictObject obj = root.asObject("RequestEnvelope");
        obj.validateWhitelist(REQUEST_ENVELOPE_FIELDS, "RequestEnvelope");

        int version = obj.getRequired("version", "RequestEnvelope").asPrimitive("version").asInt("version");
        if (version != RequestEnvelope.PROTOCOL_VERSION) {
            throw new ProtocolSyntaxException(ErrorCode.UNSUPPORTED_VERSION,
                    "Phiên bản giao thức không được hỗ trợ: " + version + " (yêu cầu phiên bản 1).");
        }

        String requestId = obj.getRequired("requestId", "RequestEnvelope").asPrimitive("requestId").asString("requestId");
        validateUuid(requestId, "requestId");

        String opStr = obj.getRequired("operation", "RequestEnvelope").asPrimitive("operation").asString("operation");
        OperationType op = OperationType.fromString(opStr);
        if (op == null) {
            throw new ProtocolSyntaxException(ErrorCode.UNKNOWN_OPERATION,
                    "Tên thao tác không thuộc danh mục 21 operations hợp lệ: '" + opStr + "'.");
        }

        StrictElement payloadElem = obj.getRequired("payload", "RequestEnvelope");
        StrictObject payloadObj = payloadElem.asObject("payload");

        Object payload = bindRequestPayload(op, payloadObj);
        return new RequestEnvelope<>(version, requestId, op.name(), payload);
    }

    public static ResponseEnvelope<?> bindResponseEnvelope(StrictElement root, OperationType expectedOp) throws ProtocolSyntaxException {
        StrictObject obj = root.asObject("ResponseEnvelope");
        obj.validateWhitelist(RESPONSE_ENVELOPE_FIELDS, "ResponseEnvelope");

        int version = obj.getRequired("version", "ResponseEnvelope").asPrimitive("version").asInt("version");
        if (version != ResponseEnvelope.PROTOCOL_VERSION) {
            throw new ProtocolSyntaxException(ErrorCode.UNSUPPORTED_VERSION,
                    "Phiên bản giao thức phản hồi không hợp lệ: " + version);
        }

        String requestId = obj.getRequired("requestId", "ResponseEnvelope").asPrimitive("requestId").asString("requestId");
        validateUuid(requestId, "requestId");

        boolean ok = obj.getRequired("ok", "ResponseEnvelope").asPrimitive("ok").asBoolean("ok");

        if (ok) {
            StrictElement errorElem = obj.get("error");
            if (errorElem != null && !errorElem.isNull()) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trường 'error' phải là null khi 'ok' = true.");
            }
            StrictElement dataElem = obj.getRequired("data", "ResponseEnvelope");
            Object data = bindResponseData(expectedOp, dataElem);
            return ResponseEnvelope.success(requestId, data);
        } else {
            StrictElement dataElem = obj.get("data");
            if (dataElem != null && !dataElem.isNull()) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trường 'data' phải là null khi 'ok' = false.");
            }
            StrictElement errorElem = obj.getRequired("error", "ResponseEnvelope");
            ErrorPayload error = bindErrorPayload(errorElem.asObject("error"));
            return ResponseEnvelope.failure(requestId, error);
        }
    }

    public static ErrorPayload bindErrorPayload(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(ERROR_PAYLOAD_FIELDS, "ErrorPayload");
        String code = obj.getRequired("code", "ErrorPayload").asPrimitive("code").asString("code");
        ErrorCode ec = ErrorCode.validateErrorCode(code);
        String message = obj.getRequired("message", "ErrorPayload").asPrimitive("message").asString("message");
        boolean retryable = obj.getRequired("retryable", "ErrorPayload").asPrimitive("retryable").asBoolean("retryable");

        List<FieldDiagnosticDto> details = new ArrayList<>();
        StrictElement detailsElem = obj.getOptional("details");
        if (detailsElem != null) {
            StrictArray detailsArr = detailsElem.asArray("details");
            for (StrictElement elem : detailsArr) {
                details.add(bindFieldDiagnostic(elem.asObject("details[]")));
            }
        }
        return new ErrorPayload(ec.name(), message, details, retryable);
    }

    public static FieldDiagnosticDto bindFieldDiagnostic(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(FIELD_DIAGNOSTIC_FIELDS, "FieldDiagnostic");
        String field = null;
        StrictElement fieldElem = obj.getOptional("field");
        if (fieldElem != null) {
            field = fieldElem.asPrimitive("field").asString("field");
        }
        String severity = validateDiagnosticSeverity(
                obj.getRequired("severity", "FieldDiagnostic").asPrimitive("severity").asString("severity"),
                "FieldDiagnostic.severity");
        String message = obj.getRequired("message", "FieldDiagnostic").asPrimitive("message").asString("message");
        return new FieldDiagnosticDto(field, severity, message);
    }

    // =========================================================================
    // Request Payload Dispatcher
    // =========================================================================

    public static Object bindRequestPayload(OperationType op, StrictObject payload) throws ProtocolSyntaxException {
        return switch (op) {
            case PING -> bindPingRequest(payload);
            case AUTH_REGISTER -> bindRegisterRequest(payload);
            case AUTH_LOGIN -> bindLoginRequest(payload);
            case AUTH_ME, AUTH_LOGOUT -> bindEmptyPayload(payload, op.name());
            case PROFILE_UPDATE -> bindProfileUpdateRequest(payload);
            case PASSWORD_CHANGE -> bindPasswordChangeRequest(payload);
            case PASSWORD_VERIFY -> bindPasswordVerifyRequest(payload);
            case GRAPH_VALIDATE, GRAPH_SOLVE -> bindGraphInput(payload, op.name());
            case CPU_VALIDATE, CPU_SCHEDULE, CPU_TRACE -> bindCpuInput(payload, op.name());
            case CPU_COMPARE -> bindCpuCompareInput(payload);
            case GRAPH_TRACE -> bindGraphTraceRequest(payload);
            case DATASET_LIST -> bindDatasetListRequest(payload);
            case DATASET_GET -> bindDatasetGetRequest(payload);
            case DATASET_LOAD -> bindDatasetLoadRequest(payload);
            case DATASET_CREATE -> bindDatasetCreateRequest(payload);
            case DATASET_UPDATE -> bindDatasetUpdateRequest(payload);
            case DATASET_DELETE -> bindDatasetDeleteRequest(payload);
            case DATASET_SET_VISIBILITY -> bindDatasetSetVisibilityRequest(payload);
            case DATASET_SET_STAR -> bindDatasetSetStarRequest(payload);
            case EMAIL_LINK_SEND -> bindEmailLinkSendRequest(payload);
            case EMAIL_LINK_VERIFY -> bindEmailLinkVerifyRequest(payload);
            case PASSWORD_CHANGE_OTP_SEND -> bindPasswordChangeOtpSendRequest(payload);
            case PASSWORD_CHANGE_OTP_VERIFY -> bindPasswordChangeOtpVerifyRequest(payload);
            case ACCOUNT_USAGE_STATS -> bindEmptyPayload(payload, op.name());
        };
    }

    // =========================================================================
    // Response Data Dispatcher
    // =========================================================================

    public static Object bindResponseData(OperationType op, StrictElement dataElem) throws ProtocolSyntaxException {
        StrictObject data = dataElem.asObject(op.name() + ".data");
        return switch (op) {
            case PING -> bindPingResponse(data);
            case AUTH_REGISTER, AUTH_LOGIN, AUTH_ME, PROFILE_UPDATE -> bindAuthProfileResponse(data, op.name());
            case AUTH_LOGOUT, PASSWORD_CHANGE, PASSWORD_VERIFY, DATASET_DELETE -> bindSuccessResponse(data, op.name());
            case GRAPH_VALIDATE, CPU_VALIDATE -> bindValidationResponse(data, op.name());
            case GRAPH_SOLVE -> bindGraphSolveResponse(data);
            case CPU_SCHEDULE -> bindCpuScheduleResponse(data);
            case CPU_COMPARE -> bindCpuCompareResponse(data);
            case GRAPH_TRACE -> bindGraphTraceResponse(data);
            case CPU_TRACE -> bindCpuTraceResponse(data);
            case DATASET_LIST -> bindDatasetListResponse(data);
            case DATASET_GET, DATASET_LOAD, DATASET_CREATE, DATASET_UPDATE -> bindDatasetDetail(data);
            case DATASET_SET_VISIBILITY -> bindDatasetSummary(data);
            case DATASET_SET_STAR -> bindDatasetSetStarResponse(data);
            case EMAIL_LINK_SEND -> bindEmailLinkSendResponse(data);
            case EMAIL_LINK_VERIFY -> bindEmailLinkVerifyResponse(data);
            case PASSWORD_CHANGE_OTP_SEND -> bindPasswordChangeOtpSendResponse(data);
            case PASSWORD_CHANGE_OTP_VERIFY -> bindPasswordChangeOtpVerifyResponse(data);
            case ACCOUNT_USAGE_STATS -> bindAccountUsageStatsResponse(data);
        };
    }

    // =========================================================================
    // Auth & Profile Payloads
    // =========================================================================

    private static final Set<String> PING_REQ_FIELDS = Collections.emptySet();
    private static final Set<String> PING_RESP_FIELDS = Set.of("status", "serverTime", "protocolVersion");
    private static final Set<String> REGISTER_REQ_FIELDS = Set.of("username", "password", "fullName", "gender", "dob");
    private static final Set<String> LOGIN_REQ_FIELDS = Set.of("username", "password");
    private static final Set<String> PROFILE_RESP_FIELDS = Set.of("profile");
    private static final Set<String> PUBLIC_PROFILE_FIELDS = Set.of("userId", "username", "fullName", "gender", "dob");
    private static final Set<String> SUCCESS_RESP_FIELDS = Set.of("success");
    private static final Set<String> PROFILE_UPDATE_REQ_FIELDS = Set.of("fullName", "gender", "dob");
    private static final Set<String> PASSWORD_CHANGE_REQ_FIELDS = Set.of("currentPassword", "newPassword", "grant");
    private static final Set<String> PASSWORD_VERIFY_REQ_FIELDS = Set.of("currentPassword");
    private static final Set<String> EMAIL_LINK_SEND_REQ_FIELDS = Set.of("candidateEmail", "currentPassword");
    private static final Set<String> EMAIL_LINK_SEND_RESP_FIELDS = Set.of("success", "maskedEmail", "cooldownSeconds");
    private static final Set<String> EMAIL_LINK_VERIFY_REQ_FIELDS = Set.of("code");
    private static final Set<String> EMAIL_LINK_VERIFY_RESP_FIELDS = Set.of("success", "maskedEmail");
    private static final Set<String> PASSWORD_CHANGE_OTP_SEND_REQ_FIELDS = Collections.emptySet();
    private static final Set<String> PASSWORD_CHANGE_OTP_SEND_RESP_FIELDS = Set.of("success", "maskedEmail", "cooldownSeconds");
    private static final Set<String> PASSWORD_CHANGE_OTP_VERIFY_REQ_FIELDS = Set.of("code");
    private static final Set<String> PASSWORD_CHANGE_OTP_VERIFY_RESP_FIELDS = Set.of("success", "grant", "expiresInSeconds");

    public static PingRequestDto bindPingRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PING_REQ_FIELDS, "PING");
        return new PingRequestDto();
    }

    public static PingResponseDto bindPingResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PING_RESP_FIELDS, "PING.data");
        String status = obj.getRequired("status", "PING.data").asPrimitive("status").asString("status");
        String serverTime = obj.getRequired("serverTime", "PING.data").asPrimitive("serverTime").asString("serverTime");
        int version = obj.getRequired("protocolVersion", "PING.data").asPrimitive("protocolVersion").asInt("protocolVersion");
        return new PingResponseDto(status, serverTime, version);
    }

    public static RegisterRequestDto bindRegisterRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(REGISTER_REQ_FIELDS, "AUTH_REGISTER");
        String username = obj.getRequired("username", "AUTH_REGISTER").asPrimitive("username").asString("username");
        String password = obj.getRequired("password", "AUTH_REGISTER").asPrimitive("password").asString("password");
        String fullName = obj.getRequired("fullName", "AUTH_REGISTER").asPrimitive("fullName").asString("fullName");

        String gender = "Chưa cập nhật";
        StrictElement genderElem = obj.getOptional("gender", "AUTH_REGISTER");
        if (genderElem != null) {
            gender = genderElem.asPrimitive("gender").asString("gender");
            if (!PublicProfileDto.ALLOWED_GENDERS.contains(gender)) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Giới tính không hợp lệ: " + gender);
            }
        }

        String dob = null;
        StrictElement dobElem = obj.getNullable("dob");
        if (dobElem != null) {
            dob = dobElem.asPrimitive("dob").asString("dob");
        }

        return new RegisterRequestDto(username, password, fullName, gender, dob);
    }

    public static LoginRequestDto bindLoginRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(LOGIN_REQ_FIELDS, "AUTH_LOGIN");
        String username = obj.getRequired("username", "AUTH_LOGIN").asPrimitive("username").asString("username");
        String password = obj.getRequired("password", "AUTH_LOGIN").asPrimitive("password").asString("password");
        return new LoginRequestDto(username, password);
    }

    public static EmptyPayloadDto bindEmptyPayload(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(Collections.emptySet(), context);
        return new EmptyPayloadDto();
    }

    public static ProfileUpdateRequestDto bindProfileUpdateRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PROFILE_UPDATE_REQ_FIELDS, "PROFILE_UPDATE");
        String fullName = obj.getRequired("fullName", "PROFILE_UPDATE").asPrimitive("fullName").asString("fullName");
        String gender = obj.getRequired("gender", "PROFILE_UPDATE").asPrimitive("gender").asString("gender");
        if (!PublicProfileDto.ALLOWED_GENDERS.contains(gender)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Giới tính không hợp lệ: " + gender);
        }

        String dob = null;
        StrictElement dobElem = obj.getNullable("dob");
        if (dobElem != null) {
            dob = dobElem.asPrimitive("dob").asString("dob");
        }

        return new ProfileUpdateRequestDto(fullName, gender, dob);
    }

    public static PasswordChangeRequestDto bindPasswordChangeRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_CHANGE_REQ_FIELDS, "PASSWORD_CHANGE");
        String cur = obj.getRequired("currentPassword", "PASSWORD_CHANGE").asPrimitive("currentPassword").asString("currentPassword");
        String next = obj.getRequired("newPassword", "PASSWORD_CHANGE").asPrimitive("newPassword").asString("newPassword");
        StrictElement grantElem = obj.getNullable("grant");
        String grant = (grantElem != null && !grantElem.isNull()) ? grantElem.asPrimitive("grant").asString("grant") : null;
        return new PasswordChangeRequestDto(cur, next, grant);
    }

    public static EmailLinkSendRequestDto bindEmailLinkSendRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(EMAIL_LINK_SEND_REQ_FIELDS, "EMAIL_LINK_SEND");
        String email = obj.getRequired("candidateEmail", "EMAIL_LINK_SEND").asPrimitive("candidateEmail").asString("candidateEmail");
        String currentPassword = obj.getRequired("currentPassword", "EMAIL_LINK_SEND").asPrimitive("currentPassword").asString("currentPassword");
        return new EmailLinkSendRequestDto(email, currentPassword);
    }

    public static EmailLinkSendResponseDto bindEmailLinkSendResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(EMAIL_LINK_SEND_RESP_FIELDS, "EMAIL_LINK_SEND.data");
        boolean success = obj.getRequired("success", "EMAIL_LINK_SEND.data").asPrimitive("success").asBoolean("success");
        String maskedEmail = obj.getRequired("maskedEmail", "EMAIL_LINK_SEND.data").asPrimitive("maskedEmail").asString("maskedEmail");
        int cooldown = obj.getRequired("cooldownSeconds", "EMAIL_LINK_SEND.data").asPrimitive("cooldownSeconds").asInt("cooldownSeconds");
        return new EmailLinkSendResponseDto(success, maskedEmail, cooldown);
    }

    public static EmailLinkVerifyRequestDto bindEmailLinkVerifyRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(EMAIL_LINK_VERIFY_REQ_FIELDS, "EMAIL_LINK_VERIFY");
        String code = obj.getRequired("code", "EMAIL_LINK_VERIFY").asPrimitive("code").asString("code");
        validateOtpCode(code, "EMAIL_LINK_VERIFY");
        return new EmailLinkVerifyRequestDto(code);
    }

    public static EmailLinkVerifyResponseDto bindEmailLinkVerifyResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(EMAIL_LINK_VERIFY_RESP_FIELDS, "EMAIL_LINK_VERIFY.data");
        boolean success = obj.getRequired("success", "EMAIL_LINK_VERIFY.data").asPrimitive("success").asBoolean("success");
        String maskedEmail = obj.getRequired("maskedEmail", "EMAIL_LINK_VERIFY.data").asPrimitive("maskedEmail").asString("maskedEmail");
        return new EmailLinkVerifyResponseDto(success, maskedEmail);
    }

    public static PasswordChangeOtpSendRequestDto bindPasswordChangeOtpSendRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_CHANGE_OTP_SEND_REQ_FIELDS, "PASSWORD_CHANGE_OTP_SEND");
        return new PasswordChangeOtpSendRequestDto();
    }

    public static PasswordChangeOtpSendResponseDto bindPasswordChangeOtpSendResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_CHANGE_OTP_SEND_RESP_FIELDS, "PASSWORD_CHANGE_OTP_SEND.data");
        boolean success = obj.getRequired("success", "PASSWORD_CHANGE_OTP_SEND.data").asPrimitive("success").asBoolean("success");
        String maskedEmail = obj.getRequired("maskedEmail", "PASSWORD_CHANGE_OTP_SEND.data").asPrimitive("maskedEmail").asString("maskedEmail");
        int cooldown = obj.getRequired("cooldownSeconds", "PASSWORD_CHANGE_OTP_SEND.data").asPrimitive("cooldownSeconds").asInt("cooldownSeconds");
        return new PasswordChangeOtpSendResponseDto(success, maskedEmail, cooldown);
    }

    public static PasswordChangeOtpVerifyRequestDto bindPasswordChangeOtpVerifyRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_CHANGE_OTP_VERIFY_REQ_FIELDS, "PASSWORD_CHANGE_OTP_VERIFY");
        String code = obj.getRequired("code", "PASSWORD_CHANGE_OTP_VERIFY").asPrimitive("code").asString("code");
        validateOtpCode(code, "PASSWORD_CHANGE_OTP_VERIFY");
        return new PasswordChangeOtpVerifyRequestDto(code);
    }

    public static PasswordChangeOtpVerifyResponseDto bindPasswordChangeOtpVerifyResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_CHANGE_OTP_VERIFY_RESP_FIELDS, "PASSWORD_CHANGE_OTP_VERIFY.data");
        boolean success = obj.getRequired("success", "PASSWORD_CHANGE_OTP_VERIFY.data").asPrimitive("success").asBoolean("success");
        String grant = obj.getRequired("grant", "PASSWORD_CHANGE_OTP_VERIFY.data").asPrimitive("grant").asString("grant");
        int expiresInSeconds = obj.getRequired("expiresInSeconds", "PASSWORD_CHANGE_OTP_VERIFY.data").asPrimitive("expiresInSeconds").asInt("expiresInSeconds");
        return new PasswordChangeOtpVerifyResponseDto(success, grant, expiresInSeconds);
    }

    private static void validateOtpCode(String code, String context) throws ProtocolSyntaxException {
        if (code == null || !code.matches("^\\d{6}$")) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Mã OTP phải gồm đúng 6 chữ số: " + context);
        }
    }

    public static PasswordVerifyRequestDto bindPasswordVerifyRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PASSWORD_VERIFY_REQ_FIELDS, "PASSWORD_VERIFY");
        String cur = obj.getRequired("currentPassword", "PASSWORD_VERIFY").asPrimitive("currentPassword").asString("currentPassword");
        return new PasswordVerifyRequestDto(cur);
    }

    public static AuthProfileResponseDto bindAuthProfileResponse(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(PROFILE_RESP_FIELDS, context + ".data");
        StrictElement profileElem = obj.getRequired("profile", context + ".data");
        PublicProfileDto profile = bindPublicProfile(profileElem.asObject("profile"));
        return new AuthProfileResponseDto(profile);
    }

    public static PublicProfileDto bindPublicProfile(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(PUBLIC_PROFILE_FIELDS, "PublicProfile");
        String userId = obj.getRequired("userId", "PublicProfile").asPrimitive("userId").asString("userId");
        validateUuid(userId, "userId");
        String username = obj.getRequired("username", "PublicProfile").asPrimitive("username").asString("username");
        String fullName = obj.getRequired("fullName", "PublicProfile").asPrimitive("fullName").asString("fullName");
        String gender = obj.getRequired("gender", "PublicProfile").asPrimitive("gender").asString("gender");
        if (!PublicProfileDto.ALLOWED_GENDERS.contains(gender)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Giới tính trong profile không hợp lệ: " + gender);
        }
        String dob = null;
        StrictElement dobElem = obj.getNullable("dob");
        if (dobElem != null) {
            dob = dobElem.asPrimitive("dob").asString("dob");
        }
        return new PublicProfileDto(userId, username, fullName, gender, dob);
    }

    public static SuccessResponseDto bindSuccessResponse(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(SUCCESS_RESP_FIELDS, context + ".data");
        boolean success = obj.getRequired("success", context + ".data").asPrimitive("success").asBoolean("success");
        return new SuccessResponseDto(success);
    }

    // =========================================================================
    // Graph Payloads & Types
    // =========================================================================

    private static final Set<String> GRAPH_INPUT_FIELDS = Set.of("algorithm", "mode", "source", "destination", "nodes", "edges", "runId");
    private static final Set<String> GRAPH_EDGE_OBJECT_FIELDS = Set.of("u", "v", "from", "to", "weight");
    private static final Set<String> GRAPH_EDGE_WIRE_FIELDS = Set.of("id", "u", "v", "weight");
    private static final Set<String> GRAPH_TRACE_OPTIONS_FIELDS = Set.of("maxVertices", "maxEdges", "maxFrames");
    private static final Set<String> GRAPH_TRACE_REQ_FIELDS = Set.of("algorithm", "mode", "source", "destination", "nodes", "edges", "options");
    private static final Set<String> GRAPH_SOLVE_RESP_FIELDS = Set.of(
            "status", "algorithm", "mode", "source", "destination", "nodes", "edges",
            "path", "pathEdgeIds", "totalCost", "heuristicMinWeight", "message"
    );
    private static final Set<String> GRAPH_TRACE_RESP_FIELDS = Set.of("solveResult", "frames", "options");
    private static final Set<String> GRAPH_VERTEX_STATE_FIELDS = Set.of(
            "vertex", "status", "g", "h", "f", "parentVertex", "parentEdgeId", "reachableToGoal"
    );
    private static final Set<String> GRAPH_FRONTIER_ITEM_FIELDS = Set.of(
            "vertex", "vertexIndex", "priority", "g", "h", "f", "parentVertex", "parentEdgeId"
    );
    private static final Set<String> GRAPH_TRACE_FRAME_FIELDS = Set.of(
            "frameIndex", "type", "currentVertex", "currentEdge", "decision", "candidateG", "candidateF",
            "vertexStates", "frontier", "reconstructedPath", "reconstructedEdgeIds", "explanation", "totalCostSoFar"
    );

    public static GraphInputDto bindGraphInput(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_INPUT_FIELDS, context);
        String alg = validateGraphAlgorithm(obj.getRequired("algorithm", context).asPrimitive("algorithm").asString("algorithm"), context + ".algorithm");
        String mode = validateGraphMode(obj.getRequired("mode", context).asPrimitive("mode").asString("mode"), context + ".mode");
        String src = obj.getRequired("source", context).asPrimitive("source").asString("source");
        String dst = obj.getRequired("destination", context).asPrimitive("destination").asString("destination");

        StrictArray nodesArr = obj.getRequired("nodes", context).asArray("nodes");
        List<String> nodes = new ArrayList<>(nodesArr.size());
        for (StrictElement elem : nodesArr) {
            nodes.add(elem.asPrimitive("nodes[]").asString("nodes[]"));
        }

        StrictArray edgesArr = obj.getRequired("edges", context).asArray("edges");
        List<GraphEdgeInputDto> edges = new ArrayList<>(edgesArr.size());
        for (int i = 0; i < edgesArr.size(); i++) {
            StrictElement edgeElem = edgesArr.get(i);
            edges.add(bindGraphEdgeInput(edgeElem, "edges[" + i + "]"));
        }

        StrictElement runIdElem = obj.getNullable("runId");
        String runId = null;
        if (runIdElem != null && !runIdElem.isNull()) {
            runId = runIdElem.asPrimitive("runId").asString("runId");
            validateUuid(runId, context + ".runId");
        }

        return new GraphInputDto(alg, mode, src, dst, nodes, edges, runId);
    }

    public static GraphEdgeInputDto bindGraphEdgeInput(StrictElement elem, String loc) throws ProtocolSyntaxException {
        if (!elem.isArray()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Cạnh đồ thị (" + loc + ") phải là mảng tuple 3 phần tử [u, v, weight], không chấp nhận đối tượng hoặc kiểu khác.");
        }
        StrictArray arr = elem.asArray(loc);
        if (arr.size() != 3) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Cạnh đồ thị dạng mảng (" + loc + ") phải có đúng 3 phần tử [u, v, weight], nhận được: " + arr.size());
        }
        String u = arr.get(0).asPrimitive(loc + "[0]").asString(loc + "[0]");
        String v = arr.get(1).asPrimitive(loc + "[1]").asString(loc + "[1]");
        int w = arr.get(2).asPrimitive(loc + "[2]").asInt(loc + "[2]");
        return new GraphEdgeInputDto(u, v, w);
    }

    public static GraphEdgeWireDto bindGraphEdgeWire(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_EDGE_WIRE_FIELDS, loc);
        int id = obj.getRequired("id", loc).asPrimitive("id").asInt("id");
        String u = obj.getRequired("u", loc).asPrimitive("u").asString("u");
        String v = obj.getRequired("v", loc).asPrimitive("v").asString("v");
        int w = obj.getRequired("weight", loc).asPrimitive("weight").asInt("weight");
        return new GraphEdgeWireDto(id, u, v, w);
    }

    public static GraphTraceOptionsDto bindGraphTraceOptions(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_TRACE_OPTIONS_FIELDS, "GraphTraceOptions");
        int maxV = GraphTraceOptionsDto.DEFAULT_MAX_VERTICES;
        StrictElement vElem = obj.getOptional("maxVertices", "GraphTraceOptions");
        if (vElem != null) maxV = vElem.asPrimitive("maxVertices").asInt("maxVertices");

        int maxE = GraphTraceOptionsDto.DEFAULT_MAX_EDGES;
        StrictElement eElem = obj.getOptional("maxEdges", "GraphTraceOptions");
        if (eElem != null) maxE = eElem.asPrimitive("maxEdges").asInt("maxEdges");

        int maxF = GraphTraceOptionsDto.DEFAULT_MAX_FRAMES;
        StrictElement fElem = obj.getOptional("maxFrames", "GraphTraceOptions");
        if (fElem != null) maxF = fElem.asPrimitive("maxFrames").asInt("maxFrames");

        return new GraphTraceOptionsDto(maxV, maxE, maxF);
    }

    public static GraphTraceRequestDto bindGraphTraceRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_TRACE_REQ_FIELDS, "GRAPH_TRACE");
        String alg = validateGraphAlgorithm(obj.getRequired("algorithm", "GRAPH_TRACE").asPrimitive("algorithm").asString("algorithm"), "GRAPH_TRACE.algorithm");
        String mode = validateGraphMode(obj.getRequired("mode", "GRAPH_TRACE").asPrimitive("mode").asString("mode"), "GRAPH_TRACE.mode");
        String src = obj.getRequired("source", "GRAPH_TRACE").asPrimitive("source").asString("source");
        String dst = obj.getRequired("destination", "GRAPH_TRACE").asPrimitive("destination").asString("destination");

        StrictArray nodesArr = obj.getRequired("nodes", "GRAPH_TRACE").asArray("nodes");
        List<String> nodes = new ArrayList<>(nodesArr.size());
        for (StrictElement elem : nodesArr) {
            nodes.add(elem.asPrimitive("nodes[]").asString("nodes[]"));
        }

        StrictArray edgesArr = obj.getRequired("edges", "GRAPH_TRACE").asArray("edges");
        List<GraphEdgeInputDto> edges = new ArrayList<>(edgesArr.size());
        for (int i = 0; i < edgesArr.size(); i++) {
            edges.add(bindGraphEdgeInput(edgesArr.get(i), "edges[" + i + "]"));
        }

        GraphTraceOptionsDto options = GraphTraceOptionsDto.defaults();
        StrictElement optElem = obj.getOptional("options", "GRAPH_TRACE");
        if (optElem != null) {
            options = bindGraphTraceOptions(optElem.asObject("options"));
        }

        return new GraphTraceRequestDto(new GraphInputDto(alg, mode, src, dst, nodes, edges), options);
    }

    public static GraphSolveResponseDto bindGraphSolveResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_SOLVE_RESP_FIELDS, "GRAPH_SOLVE.data");
        String status = validateGraphSolveStatus(obj.getRequired("status", "GRAPH_SOLVE.data").asPrimitive("status").asString("status"), "GRAPH_SOLVE.data.status").name();
        String alg = validateGraphAlgorithm(obj.getRequired("algorithm", "GRAPH_SOLVE.data").asPrimitive("algorithm").asString("algorithm"), "GRAPH_SOLVE.data.algorithm");
        String mode = validateGraphMode(obj.getRequired("mode", "GRAPH_SOLVE.data").asPrimitive("mode").asString("mode"), "GRAPH_SOLVE.data.mode");
        String src = obj.getRequired("source", "GRAPH_SOLVE.data").asPrimitive("source").asString("source");
        String dst = obj.getRequired("destination", "GRAPH_SOLVE.data").asPrimitive("destination").asString("destination");

        StrictArray nodesArr = obj.getRequired("nodes", "GRAPH_SOLVE.data").asArray("nodes");
        List<String> nodes = new ArrayList<>(nodesArr.size());
        for (StrictElement elem : nodesArr) {
            nodes.add(elem.asPrimitive("nodes[]").asString("nodes[]"));
        }

        StrictArray edgesArr = obj.getRequired("edges", "GRAPH_SOLVE.data").asArray("edges");
        List<GraphEdgeWireDto> edges = new ArrayList<>(edgesArr.size());
        for (int i = 0; i < edgesArr.size(); i++) {
            edges.add(bindGraphEdgeWire(edgesArr.get(i).asObject("edges[" + i + "]"), "edges[" + i + "]"));
        }

        List<String> path = Collections.emptyList();
        StrictElement pathElem = obj.getRequired("path", "GRAPH_SOLVE.data");
        if (pathElem != null) {
            StrictArray pathArr = pathElem.asArray("path");
            path = new ArrayList<>(pathArr.size());
            for (StrictElement elem : pathArr) {
                path.add(elem.asPrimitive("path[]").asString("path[]"));
            }
        }

        List<Integer> pathEdgeIds = Collections.emptyList();
        StrictElement peElem = obj.getRequired("pathEdgeIds", "GRAPH_SOLVE.data");
        if (peElem != null) {
            StrictArray pathIdsArr = peElem.asArray("pathEdgeIds");
            pathEdgeIds = new ArrayList<>(pathIdsArr.size());
            for (StrictElement elem : pathIdsArr) {
                pathEdgeIds.add(elem.asPrimitive("pathEdgeIds[]").asInt("pathEdgeIds[]"));
            }
        }

        Long totalCost = null;
        StrictElement tcElem = obj.getNullable("totalCost");
        if (tcElem != null) {
            totalCost = tcElem.asPrimitive("totalCost").asLong("totalCost");
        }

        Long hMin = null;
        StrictElement hElem = obj.getNullable("heuristicMinWeight");
        if (hElem != null) {
            hMin = hElem.asPrimitive("heuristicMinWeight").asLong("heuristicMinWeight");
        }

        String msg = "";
        StrictElement msgElem = obj.getNullable("message");
        if (msgElem != null) {
            msg = msgElem.asPrimitive("message").asString("message");
        }

        return new GraphSolveResponseDto(status, alg, mode, src, dst, nodes, edges, path, pathEdgeIds, totalCost, hMin, msg);
    }

    public static GraphTraceResponseDto bindGraphTraceResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_TRACE_RESP_FIELDS, "GRAPH_TRACE.data");
        StrictObject solveObj = obj.getRequired("solveResult", "GRAPH_TRACE.data").asObject("solveResult");
        GraphSolveResponseDto solveResult = bindGraphSolveResponse(solveObj);

        StrictArray framesArr = obj.getRequired("frames", "GRAPH_TRACE.data").asArray("frames");
        List<GraphTraceFrameDto> frames = new ArrayList<>(framesArr.size());
        for (int i = 0; i < framesArr.size(); i++) {
            frames.add(bindGraphTraceFrame(framesArr.get(i).asObject("frames[" + i + "]"), "frames[" + i + "]"));
        }

        GraphTraceOptionsDto options = GraphTraceOptionsDto.defaults();
        StrictElement optElem = obj.getOptional("options");
        if (optElem != null) {
            options = bindGraphTraceOptions(optElem.asObject("options"));
        }

        return new GraphTraceResponseDto(solveResult, frames, options);
    }

    public static GraphTraceFrameDto bindGraphTraceFrame(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_TRACE_FRAME_FIELDS, loc);
        int frameIdx = obj.getRequired("frameIndex", loc).asPrimitive("frameIndex").asInt("frameIndex");
        String type = validateGraphTraceFrameType(obj.getRequired("type", loc).asPrimitive("type").asString("type"), loc + ".type").name();

        String curV = null;
        StrictElement vElem = obj.getNullable("currentVertex");
        if (vElem != null) curV = vElem.asPrimitive("currentVertex").asString("currentVertex");

        GraphEdgeWireDto curEdge = null;
        StrictElement eElem = obj.getNullable("currentEdge");
        if (eElem != null) curEdge = bindGraphEdgeWire(eElem.asObject(loc + ".currentEdge"), loc + ".currentEdge");

        String decision = validateGraphEdgeDecision(obj.getRequired("decision", loc).asPrimitive("decision").asString("decision"), loc + ".decision").name();

        Long candG = null;
        StrictElement cgElem = obj.getNullable("candidateG");
        if (cgElem != null) candG = cgElem.asPrimitive("candidateG").asLong("candidateG");

        Long candF = null;
        StrictElement cfElem = obj.getNullable("candidateF");
        if (cfElem != null) candF = cfElem.asPrimitive("candidateF").asLong("candidateF");

        StrictObject vStatesObj = obj.getRequired("vertexStates", loc).asObject("vertexStates");
        Map<String, GraphVertexStateDto> vStates = new LinkedHashMap<>();
        for (String vName : vStatesObj.keySet()) {
            vStates.put(vName, bindGraphVertexState(vStatesObj.getRequired(vName, "vertexStates." + vName).asObject("vertexStates." + vName), "vertexStates." + vName));
        }

        StrictArray frontierArr = obj.getRequired("frontier", loc).asArray("frontier");
        List<GraphFrontierItemDto> frontier = new ArrayList<>(frontierArr.size());
        for (int i = 0; i < frontierArr.size(); i++) {
            frontier.add(bindGraphFrontierItem(frontierArr.get(i).asObject("frontier[" + i + "]"), loc + ".frontier[" + i + "]"));
        }

        StrictArray pathArr = obj.getRequired("reconstructedPath", loc).asArray("reconstructedPath");
        List<String> recPath = new ArrayList<>(pathArr.size());
        for (StrictElement elem : pathArr) recPath.add(elem.asPrimitive("reconstructedPath[]").asString("reconstructedPath[]"));

        StrictArray edgeIdsArr = obj.getRequired("reconstructedEdgeIds", loc).asArray("reconstructedEdgeIds");
        List<Integer> recEdgeIds = new ArrayList<>(edgeIdsArr.size());
        for (StrictElement elem : edgeIdsArr) recEdgeIds.add(elem.asPrimitive("reconstructedEdgeIds[]").asInt("reconstructedEdgeIds[]"));

        String expl = obj.getRequired("explanation", loc).asPrimitive("explanation").asString("explanation");

        Long costSoFar = null;
        StrictElement csfElem = obj.getNullable("totalCostSoFar");
        if (csfElem != null) costSoFar = csfElem.asPrimitive("totalCostSoFar").asLong("totalCostSoFar");

        return new GraphTraceFrameDto(frameIdx, type, curV, curEdge, decision, candG, candF, vStates, frontier, recPath, recEdgeIds, expl, costSoFar);
    }

    public static GraphVertexStateDto bindGraphVertexState(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_VERTEX_STATE_FIELDS, loc);
        String vertex = obj.getRequired("vertex", loc).asPrimitive("vertex").asString("vertex");
        String status = validateGraphVertexStatus(obj.getRequired("status", loc).asPrimitive("status").asString("status"), loc + ".status").name();

        Long g = null;
        StrictElement gElem = obj.getNullable("g");
        if (gElem != null) g = gElem.asPrimitive("g").asLong("g");

        Long h = null;
        StrictElement hElem = obj.getNullable("h");
        if (hElem != null) h = hElem.asPrimitive("h").asLong("h");

        Long f = null;
        StrictElement fElem = obj.getNullable("f");
        if (fElem != null) f = fElem.asPrimitive("f").asLong("f");

        String pV = null;
        StrictElement pvElem = obj.getNullable("parentVertex");
        if (pvElem != null) pV = pvElem.asPrimitive("parentVertex").asString("parentVertex");

        Integer peId = null;
        StrictElement peElem = obj.getNullable("parentEdgeId");
        if (peElem != null) peId = peElem.asPrimitive("parentEdgeId").asInt("parentEdgeId");

        boolean rGoal = obj.getRequired("reachableToGoal", loc).asPrimitive("reachableToGoal").asBoolean("reachableToGoal");

        return new GraphVertexStateDto(vertex, status, g, h, f, pV, peId, rGoal);
    }

    public static GraphFrontierItemDto bindGraphFrontierItem(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(GRAPH_FRONTIER_ITEM_FIELDS, loc);
        String vertex = obj.getRequired("vertex", loc).asPrimitive("vertex").asString("vertex");
        int vIdx = obj.getRequired("vertexIndex", loc).asPrimitive("vertexIndex").asInt("vertexIndex");
        long priority = obj.getRequired("priority", loc).asPrimitive("priority").asLong("priority");
        long g = obj.getRequired("g", loc).asPrimitive("g").asLong("g");

        Long h = null;
        StrictElement hElem = obj.getNullable("h");
        if (hElem != null) h = hElem.asPrimitive("h").asLong("h");

        Long f = null;
        StrictElement fElem = obj.getNullable("f");
        if (fElem != null) f = fElem.asPrimitive("f").asLong("f");

        String pV = null;
        StrictElement pvElem = obj.getNullable("parentVertex");
        if (pvElem != null) pV = pvElem.asPrimitive("parentVertex").asString("parentVertex");

        Integer peId = null;
        StrictElement peElem = obj.getNullable("parentEdgeId");
        if (peElem != null) peId = peElem.asPrimitive("parentEdgeId").asInt("parentEdgeId");

        return new GraphFrontierItemDto(vertex, vIdx, priority, g, h, f, pV, peId);
    }

    // =========================================================================
    // CPU Payloads & Types
    // =========================================================================

    private static final Set<String> CPU_INPUT_FIELDS = Set.of(
            "algorithm", "processes", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost", "runId"
    );
    private static final Set<String> CPU_COMPARE_INPUT_FIELDS = Set.of(
            "processes", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost"
    );
    private static final Set<String> PROCESS_INPUT_FIELDS = Set.of("name", "arrival", "burst", "priority");
    private static final Set<String> GANTT_SEGMENT_FIELDS = Set.of("name", "start", "end");
    private static final Set<String> PROCESS_METRIC_FIELDS = Set.of(
            "processName", "completion", "waiting", "turnaround", "response",
            "arrival", "burst", "priority", "firstStart"
    );
    private static final Set<String> CPU_SCHEDULE_RESP_FIELDS = Set.of(
            "algorithm", "quantum", "segments", "metrics", "avgWait", "avgCompletion",
            "avgTurnaround", "avgResponse", "throughput", "makespan"
    );
    private static final Set<String> CPU_METRIC_ENTRY_FIELDS = Set.of(
            "algorithm", "avgWait", "avgTurnaround", "avgResponse", "makespan", "throughput",
            "rank", "segments", "metrics", "avgCompletion", "bestWait", "bestTurnaround"
    );
    private static final Set<String> CPU_COMPARE_RESP_FIELDS = Set.of(
            "entries", "snapshot", "minWait", "minTurnaround", "maxWait", "maxTurnaround",
            "bestWaitAlgorithms", "bestTurnaroundAlgorithms"
    );
    private static final Set<String> CPU_PROC_SNAPSHOT_FIELDS = Set.of(
            "name", "arrival", "burst", "priority", "remainingBurst", "status",
            "currentQueue", "remainingQuantum", "firstStart", "completionTime"
    );
    private static final Set<String> CPU_SIM_SNAPSHOT_FIELDS = Set.of(
            "algorithm", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost", "processes"
    );
    private static final Set<String> CPU_SIM_REASON_FIELDS = Set.of(
            "code", "targetProcess", "secondaryProcess", "queueIndex", "remainingBurst",
            "quantum", "priority", "description", "details"
    );
    private static final Set<String> CPU_SIM_EVENT_FIELDS = Set.of("timestamp", "type", "processName", "reason");
    private static final Set<String> PROC_STATE_DELTA_FIELDS = Set.of(
            "name", "remainingBurst", "status", "currentQueue", "remainingQuantum", "firstStart", "completionTime"
    );
    private static final Set<String> CPU_QUEUE_OP_FIELDS = Set.of("queueIndex", "type", "processName", "processNames");
    private static final Set<String> CPU_SIM_DELTA_FIELDS = Set.of("processDeltas", "queueOperations", "runningProcess");
    private static final Set<String> CPU_CHECKPOINT_FIELDS = Set.of(
            "frameIndex", "timestamp", "processSnapshots", "runningProcess", "readyQueue", "mlfqQueues", "cellCount"
    );
    private static final Set<String> CPU_FRAME_FIELDS = Set.of(
            "index", "timestamp", "events", "runningProcess", "delta", "checkpointIndex"
    );
    private static final Set<String> CPU_TRACE_RESP_FIELDS = Set.of(
            "snapshot", "frames", "checkpoints", "response", "totalOperations", "totalCheckpointCells", "totalReasonCharacters"
    );

    public static CpuInputDto bindCpuInput(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_INPUT_FIELDS, context);
        String rawAlg = obj.getRequired("algorithm", context).asPrimitive("algorithm").asString("algorithm");
        String alg = validateCpuAlgorithm(rawAlg);
        boolean priorityRequired = "Priority".equalsIgnoreCase(alg);

        StrictArray procsArr = obj.getRequired("processes", context).asArray("processes");
        List<ProcessInputDto> procs = new ArrayList<>(procsArr.size());
        for (int i = 0; i < procsArr.size(); i++) {
            procs.add(bindProcessInput(procsArr.get(i).asObject("processes[" + i + "]"), "processes[" + i + "]", priorityRequired));
        }

        Integer q = null;
        StrictElement qElem = obj.getOptional("quantum", context);
        if (qElem != null) {
            q = qElem.asPrimitive("quantum").asInt("quantum");
            if (q <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quantum phải > 0: " + q);
            }
        }

        String pMode = null;
        StrictElement pmElem = obj.getOptional("priorityMode", context);
        if (pmElem != null) {
            pMode = validatePriorityMode(pmElem.asPrimitive("priorityMode").asString("priorityMode"));
        }

        Integer q0 = null;
        StrictElement q0Elem = obj.getOptional("mlfqQ0", context);
        if (q0Elem != null) {
            q0 = q0Elem.asPrimitive("mlfqQ0").asInt("mlfqQ0");
            if (q0 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ0 phải > 0: " + q0);
            }
        }

        Integer q1 = null;
        StrictElement q1Elem = obj.getOptional("mlfqQ1", context);
        if (q1Elem != null) {
            q1 = q1Elem.asPrimitive("mlfqQ1").asInt("mlfqQ1");
            if (q1 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ1 phải > 0: " + q1);
            }
        }

        Integer q2 = null;
        StrictElement q2Elem = obj.getOptional("mlfqQ2", context);
        if (q2Elem != null) {
            q2 = q2Elem.asPrimitive("mlfqQ2").asInt("mlfqQ2");
            if (q2 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ2 phải > 0: " + q2);
            }
        }

        Integer boost = null;
        StrictElement bElem = obj.getOptional("mlfqBoost", context);
        if (bElem != null) {
            boost = bElem.asPrimitive("mlfqBoost").asInt("mlfqBoost");
            if (boost <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqBoost phải > 0: " + boost);
            }
        }

        StrictElement runIdElem = obj.getNullable("runId");
        String runId = null;
        if (runIdElem != null && !runIdElem.isNull()) {
            runId = runIdElem.asPrimitive("runId").asString("runId");
            validateUuid(runId, context + ".runId");
        }

        return new CpuInputDto(alg, procs, q, pMode, q0, q1, q2, boost, runId);
    }

    public static CpuCompareInputDto bindCpuCompareInput(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_COMPARE_INPUT_FIELDS, "CPU_COMPARE");

        StrictArray procsArr = obj.getRequired("processes", "CPU_COMPARE").asArray("processes");
        List<ProcessInputDto> procs = new ArrayList<>(procsArr.size());
        for (int i = 0; i < procsArr.size(); i++) {
            procs.add(bindProcessInput(procsArr.get(i).asObject("processes[" + i + "]"), "processes[" + i + "]", true));
        }

        Integer q = null;
        StrictElement qElem = obj.getOptional("quantum", "CPU_COMPARE");
        if (qElem != null) {
            q = qElem.asPrimitive("quantum").asInt("quantum");
            if (q <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quantum phải > 0: " + q);
            }
        }

        String pMode = null;
        StrictElement pmElem = obj.getOptional("priorityMode", "CPU_COMPARE");
        if (pmElem != null) {
            pMode = validatePriorityMode(pmElem.asPrimitive("priorityMode").asString("priorityMode"));
        }

        Integer q0 = null;
        StrictElement q0Elem = obj.getOptional("mlfqQ0", "CPU_COMPARE");
        if (q0Elem != null) {
            q0 = q0Elem.asPrimitive("mlfqQ0").asInt("mlfqQ0");
            if (q0 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ0 phải > 0: " + q0);
            }
        }

        Integer q1 = null;
        StrictElement q1Elem = obj.getOptional("mlfqQ1", "CPU_COMPARE");
        if (q1Elem != null) {
            q1 = q1Elem.asPrimitive("mlfqQ1").asInt("mlfqQ1");
            if (q1 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ1 phải > 0: " + q1);
            }
        }

        Integer q2 = null;
        StrictElement q2Elem = obj.getOptional("mlfqQ2", "CPU_COMPARE");
        if (q2Elem != null) {
            q2 = q2Elem.asPrimitive("mlfqQ2").asInt("mlfqQ2");
            if (q2 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ2 phải > 0: " + q2);
            }
        }

        Integer boost = null;
        StrictElement bElem = obj.getOptional("mlfqBoost", "CPU_COMPARE");
        if (bElem != null) {
            boost = bElem.asPrimitive("mlfqBoost").asInt("mlfqBoost");
            if (boost <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqBoost phải > 0: " + boost);
            }
        }

        return new CpuCompareInputDto(procs, q, pMode, q0, q1, q2, boost);
    }

    public static ProcessInputDto bindProcessInput(StrictObject obj, String loc, boolean priorityRequired) throws ProtocolSyntaxException {
        obj.validateWhitelist(PROCESS_INPUT_FIELDS, loc);
        String name = obj.getRequired("name", loc).asPrimitive("name").asString("name");
        int arrival = obj.getRequired("arrival", loc).asPrimitive("arrival").asInt("arrival");
        if (arrival < 0) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Thời điểm đến (" + loc + ".arrival) phải >= 0: " + arrival);
        }
        int burst = obj.getRequired("burst", loc).asPrimitive("burst").asInt("burst");
        if (burst <= 0) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Thời gian thực thi (" + loc + ".burst) phải > 0: " + burst);
        }
        int priority = 1;
        if (priorityRequired) {
            priority = obj.getRequired("priority", loc).asPrimitive("priority").asInt("priority");
        } else {
            StrictElement prioElem = obj.getOptional("priority", loc);
            if (prioElem != null) {
                priority = prioElem.asPrimitive("priority").asInt("priority");
            }
        }
        return new ProcessInputDto(name, arrival, burst, priority);
    }

    public static ProcessInputDto bindProcessInput(StrictObject obj, String loc) throws ProtocolSyntaxException {
        return bindProcessInput(obj, loc, false);
    }

    public static GanttSegmentDto bindGanttSegment(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(GANTT_SEGMENT_FIELDS, loc);
        String name = obj.getRequired("name", loc).asPrimitive("name").asString("name");
        int start = obj.getRequired("start", loc).asPrimitive("start").asInt("start");
        int end = obj.getRequired("end", loc).asPrimitive("end").asInt("end");
        if (start < 0 || end < start) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Khoảng thời gian Gantt không hợp lệ (" + loc + "): start=" + start + ", end=" + end);
        }
        return new GanttSegmentDto(name, start, end);
    }

    public static ProcessMetricDto bindProcessMetric(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(PROCESS_METRIC_FIELDS, loc);
        String name = obj.getRequired("processName", loc).asPrimitive("processName").asString("processName");
        int comp = obj.getRequired("completion", loc).asPrimitive("completion").asInt("completion");
        int wait = obj.getRequired("waiting", loc).asPrimitive("waiting").asInt("waiting");
        int tat = obj.getRequired("turnaround", loc).asPrimitive("turnaround").asInt("turnaround");
        int resp = obj.getRequired("response", loc).asPrimitive("response").asInt("response");

        Integer arrival = null;
        StrictElement arrElem = obj.getNullable("arrival");
        if (arrElem != null) arrival = arrElem.asPrimitive("arrival").asInt("arrival");

        Integer burst = null;
        StrictElement bElem = obj.getNullable("burst");
        if (bElem != null) burst = bElem.asPrimitive("burst").asInt("burst");

        Integer priority = null;
        StrictElement pElem = obj.getNullable("priority");
        if (pElem != null) priority = pElem.asPrimitive("priority").asInt("priority");

        Integer firstStart = null;
        StrictElement fsElem = obj.getNullable("firstStart");
        if (fsElem != null) firstStart = fsElem.asPrimitive("firstStart").asInt("firstStart");

        return new ProcessMetricDto(name, comp, wait, tat, resp, arrival, burst, priority, firstStart);
    }

    public static CpuScheduleResponseDto bindCpuScheduleResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_SCHEDULE_RESP_FIELDS, "CPU_SCHEDULE.data");
        String alg = validateCpuAlgorithm(obj.getRequired("algorithm", "CPU_SCHEDULE.data").asPrimitive("algorithm").asString("algorithm"));
        int q = obj.getRequired("quantum", "CPU_SCHEDULE.data").asPrimitive("quantum").asInt("quantum");

        StrictArray segsArr = obj.getRequired("segments", "CPU_SCHEDULE.data").asArray("segments");
        List<GanttSegmentDto> segs = new ArrayList<>(segsArr.size());
        for (int i = 0; i < segsArr.size(); i++) {
            segs.add(bindGanttSegment(segsArr.get(i).asObject("segments[" + i + "]"), "segments[" + i + "]"));
        }

        StrictArray metricsArr = obj.getRequired("metrics", "CPU_SCHEDULE.data").asArray("metrics");
        List<ProcessMetricDto> metrics = new ArrayList<>(metricsArr.size());
        for (int i = 0; i < metricsArr.size(); i++) {
            metrics.add(bindProcessMetric(metricsArr.get(i).asObject("metrics[" + i + "]"), "metrics[" + i + "]"));
        }

        double avgWait = obj.getRequired("avgWait", "CPU_SCHEDULE.data").asPrimitive("avgWait").asDouble("avgWait");
        double avgComp = obj.getRequired("avgCompletion", "CPU_SCHEDULE.data").asPrimitive("avgCompletion").asDouble("avgCompletion");
        double avgTat = obj.getRequired("avgTurnaround", "CPU_SCHEDULE.data").asPrimitive("avgTurnaround").asDouble("avgTurnaround");
        double avgResp = obj.getRequired("avgResponse", "CPU_SCHEDULE.data").asPrimitive("avgResponse").asDouble("avgResponse");
        double tp = obj.getRequired("throughput", "CPU_SCHEDULE.data").asPrimitive("throughput").asDouble("throughput");
        int ms = obj.getRequired("makespan", "CPU_SCHEDULE.data").asPrimitive("makespan").asInt("makespan");

        return new CpuScheduleResponseDto(alg, q, segs, metrics, avgWait, avgComp, avgTat, avgResp, tp, ms);
    }

    public static CpuAlgorithmMetricEntryDto bindCpuAlgorithmMetricEntry(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_METRIC_ENTRY_FIELDS, loc);
        String alg = validateCpuAlgorithm(obj.getRequired("algorithm", loc).asPrimitive("algorithm").asString("algorithm"));
        double avgWait = obj.getRequired("avgWait", loc).asPrimitive("avgWait").asDouble("avgWait");
        double avgTat = obj.getRequired("avgTurnaround", loc).asPrimitive("avgTurnaround").asDouble("avgTurnaround");
        double avgResp = obj.getRequired("avgResponse", loc).asPrimitive("avgResponse").asDouble("avgResponse");
        int ms = obj.getRequired("makespan", loc).asPrimitive("makespan").asInt("makespan");
        double tp = obj.getRequired("throughput", loc).asPrimitive("throughput").asDouble("throughput");
        int rank = obj.getRequired("rank", loc).asPrimitive("rank").asInt("rank");

        StrictArray segsArr = obj.getRequired("segments", loc).asArray("segments");
        List<GanttSegmentDto> segs = new ArrayList<>(segsArr.size());
        for (int i = 0; i < segsArr.size(); i++) {
            segs.add(bindGanttSegment(segsArr.get(i).asObject("segments[" + i + "]"), loc + ".segments[" + i + "]"));
        }

        StrictArray metricsArr = obj.getRequired("metrics", loc).asArray("metrics");
        List<ProcessMetricDto> metrics = new ArrayList<>(metricsArr.size());
        for (int i = 0; i < metricsArr.size(); i++) {
            metrics.add(bindProcessMetric(metricsArr.get(i).asObject("metrics[" + i + "]"), loc + ".metrics[" + i + "]"));
        }

        Double avgComp = null;
        StrictElement acElem = obj.getNullable("avgCompletion");
        if (acElem != null) avgComp = acElem.asPrimitive("avgCompletion").asDouble("avgCompletion");

        Boolean bestW = null;
        StrictElement bwElem = obj.getNullable("bestWait");
        if (bwElem != null) bestW = bwElem.asPrimitive("bestWait").asBoolean("bestWait");

        Boolean bestT = null;
        StrictElement btElem = obj.getNullable("bestTurnaround");
        if (btElem != null) bestT = btElem.asPrimitive("bestTurnaround").asBoolean("bestTurnaround");

        return new CpuAlgorithmMetricEntryDto(alg, avgWait, avgTat, avgResp, ms, tp, rank, segs, metrics, avgComp, bestW, bestT);
    }

    public static CpuCompareResponseDto bindCpuCompareResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_COMPARE_RESP_FIELDS, "CPU_COMPARE.data");

        StrictArray entriesArr = obj.getRequired("entries", "CPU_COMPARE.data").asArray("entries");
        if (entriesArr.size() != 6) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Phản hồi so sánh CPU phải chứa đúng 6 thuật toán chuẩn, nhận được: " + entriesArr.size());
        }

        List<CpuAlgorithmMetricEntryDto> entries = new ArrayList<>(entriesArr.size());
        Set<String> seenAlgs = new LinkedHashSet<>();
        for (int i = 0; i < entriesArr.size(); i++) {
            CpuAlgorithmMetricEntryDto entry = bindCpuAlgorithmMetricEntry(entriesArr.get(i).asObject("entries[" + i + "]"), "entries[" + i + "]");
            if (!CpuComparisonSnapshot.STABLE_ALGORITHMS.contains(entry.getAlgorithm())) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Thuật toán không thuộc danh mục so sánh chuẩn: '" + entry.getAlgorithm() + "'.");
            }
            if (!seenAlgs.add(entry.getAlgorithm())) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Thuật toán bị trùng lặp trong so sánh: '" + entry.getAlgorithm() + "'.");
            }
            entries.add(entry);
        }

        StrictObject snapObj = obj.getRequired("snapshot", "CPU_COMPARE.data").asObject("snapshot");
        CpuSimulationSnapshotDto snapshot = bindCpuSimulationSnapshot(snapObj, "CPU_COMPARE.data.snapshot", true);

        double minWait = obj.getRequired("minWait", "CPU_COMPARE.data").asPrimitive("minWait").asDouble("minWait");
        double minTat = obj.getRequired("minTurnaround", "CPU_COMPARE.data").asPrimitive("minTurnaround").asDouble("minTurnaround");
        double maxWait = obj.getRequired("maxWait", "CPU_COMPARE.data").asPrimitive("maxWait").asDouble("maxWait");
        double maxTat = obj.getRequired("maxTurnaround", "CPU_COMPARE.data").asPrimitive("maxTurnaround").asDouble("maxTurnaround");

        StrictArray bwArr = obj.getRequired("bestWaitAlgorithms", "CPU_COMPARE.data").asArray("bestWaitAlgorithms");
        List<String> bestWait = new ArrayList<>(bwArr.size());
        for (StrictElement elem : bwArr) {
            String a = validateCpuAlgorithm(elem.asPrimitive("bestWaitAlgorithms[]").asString("bestWaitAlgorithms[]"));
            bestWait.add(a);
        }

        StrictArray btArr = obj.getRequired("bestTurnaroundAlgorithms", "CPU_COMPARE.data").asArray("bestTurnaroundAlgorithms");
        List<String> bestTat = new ArrayList<>(btArr.size());
        for (StrictElement elem : btArr) {
            String a = validateCpuAlgorithm(elem.asPrimitive("bestTurnaroundAlgorithms[]").asString("bestTurnaroundAlgorithms[]"));
            bestTat.add(a);
        }

        return new CpuCompareResponseDto(entries, snapshot, minWait, minTat, maxWait, maxTat, bestWait, bestTat);
    }

    public static CpuSimulationProcessSnapshotDto bindCpuSimulationProcessSnapshot(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_PROC_SNAPSHOT_FIELDS, loc);
        String name = obj.getRequired("name", loc).asPrimitive("name").asString("name");
        int arrival = obj.getRequired("arrival", loc).asPrimitive("arrival").asInt("arrival");
        int burst = obj.getRequired("burst", loc).asPrimitive("burst").asInt("burst");
        int priority = obj.getRequired("priority", loc).asPrimitive("priority").asInt("priority");
        int remBurst = obj.getRequired("remainingBurst", loc).asPrimitive("remainingBurst").asInt("remainingBurst");
        String status = validateCpuProcessStatus(obj.getRequired("status", loc).asPrimitive("status").asString("status"), loc + ".status").name();
        int curQ = obj.getRequired("currentQueue", loc).asPrimitive("currentQueue").asInt("currentQueue");
        int remQ = obj.getRequired("remainingQuantum", loc).asPrimitive("remainingQuantum").asInt("remainingQuantum");
        int fStart = obj.getRequired("firstStart", loc).asPrimitive("firstStart").asInt("firstStart");
        int cTime = obj.getRequired("completionTime", loc).asPrimitive("completionTime").asInt("completionTime");

        return new CpuSimulationProcessSnapshotDto(name, arrival, burst, priority, remBurst, status, curQ, remQ, fStart, cTime);
    }

    public static CpuSimulationSnapshotDto bindCpuSimulationSnapshot(StrictObject obj, String loc) throws ProtocolSyntaxException {
        return bindCpuSimulationSnapshot(obj, loc, false);
    }

    public static CpuSimulationSnapshotDto bindCpuSimulationSnapshot(StrictObject obj, String loc, boolean allowCompareAlgorithm) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_SIM_SNAPSHOT_FIELDS, loc);
        String rawAlg = obj.getRequired("algorithm", loc).asPrimitive("algorithm").asString("algorithm");
        String alg;
        if ("COMPARE".equalsIgnoreCase(rawAlg)) {
            if (!allowCompareAlgorithm) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Thuật toán 'COMPARE' chỉ được phép trong snapshot so sánh CPU (CPU_COMPARE), không được phép trong " + loc);
            }
            alg = "COMPARE";
        } else {
            alg = validateCpuAlgorithm(rawAlg);
        }

        Integer q = null;
        StrictElement qElem = obj.getOptional("quantum", loc);
        if (qElem != null) {
            q = qElem.asPrimitive("quantum").asInt("quantum");
            if (q <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quantum phải > 0: " + q);
            }
        }

        String pMode = null;
        StrictElement pmElem = obj.getOptional("priorityMode", loc);
        if (pmElem != null) {
            pMode = validatePriorityMode(pmElem.asPrimitive("priorityMode").asString("priorityMode"));
        }

        Integer q0 = null;
        StrictElement q0Elem = obj.getOptional("mlfqQ0", loc);
        if (q0Elem != null) {
            q0 = q0Elem.asPrimitive("mlfqQ0").asInt("mlfqQ0");
            if (q0 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ0 phải > 0: " + q0);
            }
        }

        Integer q1 = null;
        StrictElement q1Elem = obj.getOptional("mlfqQ1", loc);
        if (q1Elem != null) {
            q1 = q1Elem.asPrimitive("mlfqQ1").asInt("mlfqQ1");
            if (q1 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ1 phải > 0: " + q1);
            }
        }

        Integer q2 = null;
        StrictElement q2Elem = obj.getOptional("mlfqQ2", loc);
        if (q2Elem != null) {
            q2 = q2Elem.asPrimitive("mlfqQ2").asInt("mlfqQ2");
            if (q2 <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ2 phải > 0: " + q2);
            }
        }

        Integer boost = null;
        StrictElement bElem = obj.getOptional("mlfqBoost", loc);
        if (bElem != null) {
            boost = bElem.asPrimitive("mlfqBoost").asInt("mlfqBoost");
            if (boost <= 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqBoost phải > 0: " + boost);
            }
        }

        StrictArray procsArr = obj.getRequired("processes", loc).asArray("processes");
        List<CpuSimulationProcessSnapshotDto> procs = new ArrayList<>(procsArr.size());
        for (int i = 0; i < procsArr.size(); i++) {
            procs.add(bindCpuSimulationProcessSnapshot(procsArr.get(i).asObject("processes[" + i + "]"), loc + ".processes[" + i + "]"));
        }

        return new CpuSimulationSnapshotDto(alg, q, pMode, q0, q1, q2, boost, procs);
    }

    public static CpuSimulationReasonDto bindCpuSimulationReason(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_SIM_REASON_FIELDS, loc);
        String code = obj.getRequired("code", loc).asPrimitive("code").asString("code");

        String target = null;
        StrictElement tElem = obj.getNullable("targetProcess");
        if (tElem != null) target = tElem.asPrimitive("targetProcess").asString("targetProcess");

        String sec = null;
        StrictElement sElem = obj.getNullable("secondaryProcess");
        if (sElem != null) sec = sElem.asPrimitive("secondaryProcess").asString("secondaryProcess");

        int qIdx = obj.getRequired("queueIndex", loc).asPrimitive("queueIndex").asInt("queueIndex");
        int remBurst = obj.getRequired("remainingBurst", loc).asPrimitive("remainingBurst").asInt("remainingBurst");
        int quantum = obj.getRequired("quantum", loc).asPrimitive("quantum").asInt("quantum");
        int priority = obj.getRequired("priority", loc).asPrimitive("priority").asInt("priority");
        String desc = obj.getRequired("description", loc).asPrimitive("description").asString("description");

        Map<String, Object> details = new LinkedHashMap<>();
        StrictElement detElem = obj.getOptional("details", loc);
        if (detElem != null) {
            StrictObject detObj = detElem.asObject(loc + ".details");
            for (String key : detObj.keySet()) {
                details.put(key, convertStrictToJava(detObj.get(key), loc + ".details." + key));
            }
        }

        return new CpuSimulationReasonDto(code, target, sec, qIdx, remBurst, quantum, priority, desc, details);
    }

    public static CpuSimulationEventDto bindCpuSimulationEvent(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_SIM_EVENT_FIELDS, loc);
        int timestamp = obj.getRequired("timestamp", loc).asPrimitive("timestamp").asInt("timestamp");
        String type = validateCpuSimulationEventType(obj.getRequired("type", loc).asPrimitive("type").asString("type"), loc + ".type").name();

        String proc = null;
        StrictElement pElem = obj.getNullable("processName");
        if (pElem != null) proc = pElem.asPrimitive("processName").asString("processName");

        StrictObject rObj = obj.getRequired("reason", loc).asObject("reason");
        CpuSimulationReasonDto reason = bindCpuSimulationReason(rObj, loc + ".reason");

        return new CpuSimulationEventDto(timestamp, type, proc, reason);
    }

    public static ProcessStateDeltaDto bindProcessStateDelta(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(PROC_STATE_DELTA_FIELDS, loc);
        String name = obj.getRequired("name", loc).asPrimitive("name").asString("name");
        int rem = obj.getRequired("remainingBurst", loc).asPrimitive("remainingBurst").asInt("remainingBurst");
        String status = validateCpuProcessStatus(obj.getRequired("status", loc).asPrimitive("status").asString("status"), loc + ".status").name();
        int curQ = obj.getRequired("currentQueue", loc).asPrimitive("currentQueue").asInt("currentQueue");
        int remQ = obj.getRequired("remainingQuantum", loc).asPrimitive("remainingQuantum").asInt("remainingQuantum");
        int fStart = obj.getRequired("firstStart", loc).asPrimitive("firstStart").asInt("firstStart");
        int cTime = obj.getRequired("completionTime", loc).asPrimitive("completionTime").asInt("completionTime");

        return new ProcessStateDeltaDto(name, rem, status, curQ, remQ, fStart, cTime);
    }

    public static CpuSimulationQueueOperationDto bindCpuSimulationQueueOperation(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_QUEUE_OP_FIELDS, loc);
        int qIdx = obj.getRequired("queueIndex", loc).asPrimitive("queueIndex").asInt("queueIndex");
        String type = validateCpuQueueOperationType(obj.getRequired("type", loc).asPrimitive("type").asString("type"), loc + ".type").name();

        String proc = null;
        StrictElement pElem = obj.getNullable("processName");
        if (pElem != null) proc = pElem.asPrimitive("processName").asString("processName");

        List<String> procs = new ArrayList<>();
        StrictElement psElem = obj.getNullable("processNames");
        if (psElem != null) {
            for (StrictElement elem : psElem.asArray(loc + ".processNames")) {
                procs.add(elem.asPrimitive(loc + ".processNames[]").asString(loc + ".processNames[]"));
            }
        }

        return new CpuSimulationQueueOperationDto(qIdx, type, proc, procs);
    }

    public static CpuSimulationDeltaDto bindCpuSimulationDelta(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_SIM_DELTA_FIELDS, loc);

        StrictArray pDeltasArr = obj.getRequired("processDeltas", loc).asArray("processDeltas");
        List<ProcessStateDeltaDto> pDeltas = new ArrayList<>(pDeltasArr.size());
        for (int i = 0; i < pDeltasArr.size(); i++) {
            pDeltas.add(bindProcessStateDelta(pDeltasArr.get(i).asObject("processDeltas[" + i + "]"), loc + ".processDeltas[" + i + "]"));
        }

        StrictArray qOpsArr = obj.getRequired("queueOperations", loc).asArray("queueOperations");
        List<CpuSimulationQueueOperationDto> qOps = new ArrayList<>(qOpsArr.size());
        for (int i = 0; i < qOpsArr.size(); i++) {
            qOps.add(bindCpuSimulationQueueOperation(qOpsArr.get(i).asObject("queueOperations[" + i + "]"), loc + ".queueOperations[" + i + "]"));
        }

        String running = null;
        StrictElement rElem = obj.getNullable("runningProcess");
        if (rElem != null) running = rElem.asPrimitive("runningProcess").asString("runningProcess");

        return new CpuSimulationDeltaDto(pDeltas, qOps, running);
    }

    public static CpuSimulationCheckpointDto bindCpuSimulationCheckpoint(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_CHECKPOINT_FIELDS, loc);
        int frameIdx = obj.getRequired("frameIndex", loc).asPrimitive("frameIndex").asInt("frameIndex");
        int timestamp = obj.getRequired("timestamp", loc).asPrimitive("timestamp").asInt("timestamp");

        StrictObject pSnapshotsObj = obj.getRequired("processSnapshots", loc).asObject("processSnapshots");
        Map<String, CpuSimulationProcessSnapshotDto> pSnapshots = new LinkedHashMap<>();
        for (String pName : pSnapshotsObj.keySet()) {
            pSnapshots.put(pName, bindCpuSimulationProcessSnapshot(pSnapshotsObj.getRequired(pName, "processSnapshots." + pName).asObject("processSnapshots." + pName), loc + ".processSnapshots." + pName));
        }

        String running = null;
        StrictElement rElem = obj.getNullable("runningProcess");
        if (rElem != null) running = rElem.asPrimitive("runningProcess").asString("runningProcess");

        StrictArray rqArr = obj.getRequired("readyQueue", loc).asArray("readyQueue");
        List<String> rq = new ArrayList<>(rqArr.size());
        for (StrictElement elem : rqArr) rq.add(elem.asPrimitive("readyQueue[]").asString("readyQueue[]"));

        StrictArray mlfqArr = obj.getRequired("mlfqQueues", loc).asArray("mlfqQueues");
        List<List<String>> mlfq = new ArrayList<>(mlfqArr.size());
        for (int i = 0; i < mlfqArr.size(); i++) {
            StrictArray subArr = mlfqArr.get(i).asArray("mlfqQueues[" + i + "]");
            List<String> subList = new ArrayList<>(subArr.size());
            for (StrictElement elem : subArr) subList.add(elem.asPrimitive("mlfqQueues[" + i + "][]").asString("mlfqQueues[" + i + "][]"));
            mlfq.add(subList);
        }

        int cellCount = obj.getRequired("cellCount", loc).asPrimitive("cellCount").asInt("cellCount");

        return new CpuSimulationCheckpointDto(frameIdx, timestamp, pSnapshots, running, rq, mlfq, cellCount);
    }

    public static CpuSimulationFrameDto bindCpuSimulationFrame(StrictObject obj, String loc) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_FRAME_FIELDS, loc);
        int index = obj.getRequired("index", loc).asPrimitive("index").asInt("index");
        int timestamp = obj.getRequired("timestamp", loc).asPrimitive("timestamp").asInt("timestamp");

        StrictArray eventsArr = obj.getRequired("events", loc).asArray("events");
        List<CpuSimulationEventDto> events = new ArrayList<>(eventsArr.size());
        for (int i = 0; i < eventsArr.size(); i++) {
            events.add(bindCpuSimulationEvent(eventsArr.get(i).asObject("events[" + i + "]"), loc + ".events[" + i + "]"));
        }

        String running = null;
        StrictElement rElem = obj.getNullable("runningProcess");
        if (rElem != null) running = rElem.asPrimitive("runningProcess").asString("runningProcess");

        StrictObject deltaObj = obj.getRequired("delta", loc).asObject("delta");
        CpuSimulationDeltaDto delta = bindCpuSimulationDelta(deltaObj, loc + ".delta");

        int cpIdx = obj.getRequired("checkpointIndex", loc).asPrimitive("checkpointIndex").asInt("checkpointIndex");

        return new CpuSimulationFrameDto(index, timestamp, events, running, delta, cpIdx);
    }

    public static CpuTraceResponseDto bindCpuTraceResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(CPU_TRACE_RESP_FIELDS, "CPU_TRACE.data");

        StrictObject snapObj = obj.getRequired("snapshot", "CPU_TRACE.data").asObject("snapshot");
        CpuSimulationSnapshotDto snapshot = bindCpuSimulationSnapshot(snapObj, "CPU_TRACE.data.snapshot");

        StrictArray framesArr = obj.getRequired("frames", "CPU_TRACE.data").asArray("frames");
        List<CpuSimulationFrameDto> frames = new ArrayList<>(framesArr.size());
        for (int i = 0; i < framesArr.size(); i++) {
            frames.add(bindCpuSimulationFrame(framesArr.get(i).asObject("frames[" + i + "]"), "frames[" + i + "]"));
        }

        StrictArray cpsArr = obj.getRequired("checkpoints", "CPU_TRACE.data").asArray("checkpoints");
        List<CpuSimulationCheckpointDto> cps = new ArrayList<>(cpsArr.size());
        for (int i = 0; i < cpsArr.size(); i++) {
            cps.add(bindCpuSimulationCheckpoint(cpsArr.get(i).asObject("checkpoints[" + i + "]"), "checkpoints[" + i + "]"));
        }

        StrictObject respObj = obj.getRequired("response", "CPU_TRACE.data").asObject("response");
        CpuScheduleResponseDto resp = bindCpuScheduleResponse(respObj);

        int totalOps = obj.getRequired("totalOperations", "CPU_TRACE.data").asPrimitive("totalOperations").asInt("totalOperations");
        int totalCells = obj.getRequired("totalCheckpointCells", "CPU_TRACE.data").asPrimitive("totalCheckpointCells").asInt("totalCheckpointCells");
        long totalChars = obj.getRequired("totalReasonCharacters", "CPU_TRACE.data").asPrimitive("totalReasonCharacters").asLong("totalReasonCharacters");

        return new CpuTraceResponseDto(snapshot, frames, cps, resp, totalOps, totalCells, totalChars);
    }

    // =========================================================================
    // Dataset Payloads & Types
    // =========================================================================

    private static final Set<String> DATASET_LIST_REQ_FIELDS = Set.of("type", "visibility", "search", "page", "pageSize", "sort");
    private static final Set<String> DATASET_SUMMARY_FIELDS = Set.of(
            "id", "ownerId", "ownerUsername", "isOwner", "type", "title", "description",
            "visibility", "version", "usageCount", "createdAt", "updatedAt", "starCount", "starredByMe"
    );
    private static final Set<String> DATASET_DETAIL_FIELDS = Set.of(
            "id", "ownerId", "ownerUsername", "isOwner", "type", "title", "description",
            "visibility", "version", "usageCount", "createdAt", "updatedAt", "canonicalData", "configMetadata",
            "starCount", "starredByMe"
    );
    private static final Set<String> GRAPH_CONFIG_METADATA_FIELDS = Set.of(
            "algorithm", "mode", "source", "destination"
    );
    private static final Set<String> CPU_CONFIG_METADATA_FIELDS = Set.of(
            "algorithm", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost"
    );
    private static final Set<String> UNION_CONFIG_METADATA_FIELDS = Set.of(
            "algorithm", "mode", "source", "destination",
            "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost"
    );
    private static final Set<String> DATASET_LIST_RESP_FIELDS = Set.of("items", "total", "page", "pageSize");
    private static final Set<String> DATASET_GET_REQ_FIELDS = Set.of("datasetId");
    private static final Set<String> DATASET_LOAD_REQ_FIELDS = Set.of("datasetId", "idempotencyKey");
    private static final Set<String> DATASET_CREATE_REQ_FIELDS = Set.of(
            "idempotencyKey", "type", "title", "description", "visibility", "canonicalData", "configMetadata"
    );
    private static final Set<String> DATASET_UPDATE_REQ_FIELDS = Set.of(
            "idempotencyKey", "datasetId", "version", "title", "description", "visibility", "canonicalData", "configMetadata"
    );
    private static final Set<String> DATASET_DELETE_REQ_FIELDS = Set.of("datasetId");
    private static final Set<String> DATASET_SET_VISIBILITY_REQ_FIELDS = Set.of("datasetId", "version", "visibility");
    private static final Set<String> DATASET_SET_STAR_REQ_FIELDS = Set.of("datasetId", "starred");
    private static final Set<String> DATASET_SET_STAR_RESP_FIELDS = Set.of("datasetId", "starred", "starCount");
    private static final Set<String> VALIDATION_RESP_FIELDS = Set.of("valid", "diagnostics");

    public static DatasetListRequestDto bindDatasetListRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_LIST_REQ_FIELDS, "DATASET_LIST");
        String type = "ALL";
        StrictElement tElem = obj.getOptional("type", "DATASET_LIST");
        if (tElem != null) type = validateDatasetFilterType(tElem.asPrimitive("type").asString("type"));

        String vis = "ALL";
        StrictElement vElem = obj.getOptional("visibility", "DATASET_LIST");
        if (vElem != null) vis = validateDatasetFilterVisibility(vElem.asPrimitive("visibility").asString("visibility"));

        String search = "";
        StrictElement sElem = obj.getOptional("search", "DATASET_LIST");
        if (sElem != null) search = sElem.asPrimitive("search").asString("search");

        int page = 1;
        StrictElement pElem = obj.getOptional("page", "DATASET_LIST");
        if (pElem != null) page = pElem.asPrimitive("page").asInt("page");

        int pageSize = 10;
        StrictElement psElem = obj.getOptional("pageSize", "DATASET_LIST");
        if (psElem != null) pageSize = psElem.asPrimitive("pageSize").asInt("pageSize");

        String sort = "DEFAULT";
        StrictElement sortElem = obj.getOptional("sort", "DATASET_LIST");
        if (sortElem != null) sort = validateDatasetSort(sortElem.asPrimitive("sort").asString("sort"));

        return new DatasetListRequestDto(type, vis, search, page, pageSize, sort);
    }

    public static DatasetSummaryDto bindDatasetSummary(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_SUMMARY_FIELDS, "DatasetSummary");
        String id = obj.getRequired("id", "DatasetSummary").asPrimitive("id").asString("id");
        validateUuid(id, "id");

        String ownerId = null;
        StrictElement oiElem = obj.getNullable("ownerId");
        if (oiElem != null) {
            ownerId = oiElem.asPrimitive("ownerId").asString("ownerId");
            validateUuid(ownerId, "ownerId");
        }

        String ownerUsername = null;
        StrictElement ouElem = obj.getNullable("ownerUsername");
        if (ouElem != null) {
            ownerUsername = ouElem.asPrimitive("ownerUsername").asString("ownerUsername");
        }

        boolean isOwner = obj.getRequired("isOwner", "DatasetSummary").asPrimitive("isOwner").asBoolean("isOwner");
        String type = validateDatasetType(obj.getRequired("type", "DatasetSummary").asPrimitive("type").asString("type"), "DatasetSummary.type");
        String title = obj.getRequired("title", "DatasetSummary").asPrimitive("title").asString("title");
        String desc = obj.getRequired("description", "DatasetSummary").asPrimitive("description").asString("description");
        String visibility = validateDatasetVisibility(obj.getRequired("visibility", "DatasetSummary").asPrimitive("visibility").asString("visibility"), "DatasetSummary.visibility");
        int version = obj.getRequired("version", "DatasetSummary").asPrimitive("version").asInt("version");
        long usageCount = obj.getRequired("usageCount", "DatasetSummary").asPrimitive("usageCount").asLong("usageCount");
        String createdAt = obj.getRequired("createdAt", "DatasetSummary").asPrimitive("createdAt").asString("createdAt");
        String updatedAt = obj.getRequired("updatedAt", "DatasetSummary").asPrimitive("updatedAt").asString("updatedAt");

        long starCount = 0L;
        StrictElement scElem = obj.getOptional("starCount", "DatasetSummary");
        if (scElem != null) {
            starCount = scElem.asPrimitive("starCount").asLong("starCount");
            if (starCount < 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "starCount trong DatasetSummary không được âm: " + starCount);
            }
        }

        boolean starredByMe = false;
        StrictElement sbmElem = obj.getOptional("starredByMe", "DatasetSummary");
        if (sbmElem != null) {
            starredByMe = sbmElem.asPrimitive("starredByMe").asBoolean("starredByMe");
        }

        return new DatasetSummaryDto(id, ownerId, ownerUsername, isOwner, type, title, desc, visibility, version, usageCount, createdAt, updatedAt, starCount, starredByMe);
    }

    public static Map<String, Object> bindConfigMetadata(StrictElement elem, String datasetType, String context) throws ProtocolSyntaxException {
        if (elem == null || !elem.isObject()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, context + " phải là một JSON object, không được là mảng hay kiểu khác.");
        }
        StrictObject metaObj = elem.asObject(context);

        if ("GRAPH".equalsIgnoreCase(datasetType)) {
            metaObj.validateWhitelist(GRAPH_CONFIG_METADATA_FIELDS, context);
        } else if ("CPU".equalsIgnoreCase(datasetType)) {
            metaObj.validateWhitelist(CPU_CONFIG_METADATA_FIELDS, context);
        } else {
            metaObj.validateWhitelist(UNION_CONFIG_METADATA_FIELDS, context);
        }

        Map<String, Object> meta = new LinkedHashMap<>();

        StrictElement algElem = metaObj.getOptional("algorithm", context);
        if (algElem != null) {
            String alg = algElem.asPrimitive("algorithm").asString("algorithm");
            if ("GRAPH".equalsIgnoreCase(datasetType)) {
                alg = validateGraphAlgorithm(alg, context + ".algorithm");
            } else if ("CPU".equalsIgnoreCase(datasetType)) {
                alg = validateCpuAlgorithm(alg);
            } else {
                boolean isGraph = "Dijkstra".equalsIgnoreCase(alg) || "A*".equalsIgnoreCase(alg) || "ASTAR".equalsIgnoreCase(alg) || "A_STAR".equalsIgnoreCase(alg);
                if (isGraph) {
                    alg = validateGraphAlgorithm(alg, context + ".algorithm");
                } else {
                    alg = validateCpuAlgorithm(alg);
                }
            }
            meta.put("algorithm", alg);
        }

        StrictElement modeElem = metaObj.getOptional("mode", context);
        if (modeElem != null) {
            String mode = validateGraphMode(modeElem.asPrimitive("mode").asString("mode"), context + ".mode");
            meta.put("mode", mode);
        }

        StrictElement srcElem = metaObj.getOptional("source", context);
        if (srcElem != null) {
            meta.put("source", srcElem.asPrimitive("source").asString("source"));
        }

        StrictElement dstElem = metaObj.getOptional("destination", context);
        if (dstElem != null) {
            meta.put("destination", dstElem.asPrimitive("destination").asString("destination"));
        }

        StrictElement qElem = metaObj.getOptional("quantum", context);
        if (qElem != null) {
            int q = qElem.asPrimitive("quantum").asInt("quantum");
            if (q <= 0) throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "quantum trong " + context + " phải > 0: " + q);
            meta.put("quantum", q);
        }

        StrictElement pmElem = metaObj.getOptional("priorityMode", context);
        if (pmElem != null) {
            meta.put("priorityMode", validatePriorityMode(pmElem.asPrimitive("priorityMode").asString("priorityMode")));
        }

        StrictElement q0Elem = metaObj.getOptional("mlfqQ0", context);
        if (q0Elem != null) {
            int q0 = q0Elem.asPrimitive("mlfqQ0").asInt("mlfqQ0");
            if (q0 <= 0) throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ0 trong " + context + " phải > 0: " + q0);
            meta.put("mlfqQ0", q0);
        }

        StrictElement q1Elem = metaObj.getOptional("mlfqQ1", context);
        if (q1Elem != null) {
            int q1 = q1Elem.asPrimitive("mlfqQ1").asInt("mlfqQ1");
            if (q1 <= 0) throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ1 trong " + context + " phải > 0: " + q1);
            meta.put("mlfqQ1", q1);
        }

        StrictElement q2Elem = metaObj.getOptional("mlfqQ2", context);
        if (q2Elem != null) {
            int q2 = q2Elem.asPrimitive("mlfqQ2").asInt("mlfqQ2");
            if (q2 <= 0) throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqQ2 trong " + context + " phải > 0: " + q2);
            meta.put("mlfqQ2", q2);
        }

        StrictElement bElem = metaObj.getOptional("mlfqBoost", context);
        if (bElem != null) {
            int b = bElem.asPrimitive("mlfqBoost").asInt("mlfqBoost");
            if (b <= 0) throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "mlfqBoost trong " + context + " phải > 0: " + b);
            meta.put("mlfqBoost", b);
        }

        return meta;
    }

    public static DatasetDetailDto bindDatasetDetail(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_DETAIL_FIELDS, "DatasetDetail");

        String id = obj.getRequired("id", "DatasetDetail").asPrimitive("id").asString("id");
        validateUuid(id, "id");

        String ownerId = null;
        StrictElement oiElem = obj.getNullable("ownerId");
        if (oiElem != null) {
            ownerId = oiElem.asPrimitive("ownerId").asString("ownerId");
            validateUuid(ownerId, "ownerId");
        }

        String ownerUsername = null;
        StrictElement ouElem = obj.getNullable("ownerUsername");
        if (ouElem != null) {
            ownerUsername = ouElem.asPrimitive("ownerUsername").asString("ownerUsername");
        }

        boolean isOwner = obj.getRequired("isOwner", "DatasetDetail").asPrimitive("isOwner").asBoolean("isOwner");
        String type = validateDatasetType(obj.getRequired("type", "DatasetDetail").asPrimitive("type").asString("type"), "DatasetDetail.type");
        String title = obj.getRequired("title", "DatasetDetail").asPrimitive("title").asString("title");
        String desc = obj.getRequired("description", "DatasetDetail").asPrimitive("description").asString("description");
        String visibility = validateDatasetVisibility(obj.getRequired("visibility", "DatasetDetail").asPrimitive("visibility").asString("visibility"), "DatasetDetail.visibility");
        int version = obj.getRequired("version", "DatasetDetail").asPrimitive("version").asInt("version");
        long usageCount = obj.getRequired("usageCount", "DatasetDetail").asPrimitive("usageCount").asLong("usageCount");
        String createdAt = obj.getRequired("createdAt", "DatasetDetail").asPrimitive("createdAt").asString("createdAt");
        String updatedAt = obj.getRequired("updatedAt", "DatasetDetail").asPrimitive("updatedAt").asString("updatedAt");

        String canonicalData = obj.getRequired("canonicalData", "DatasetDetail").asPrimitive("canonicalData").asString("canonicalData");

        StrictElement metaElem = obj.getRequired("configMetadata", "DatasetDetail");
        Map<String, Object> configMetadata = bindConfigMetadata(metaElem, type, "DatasetDetail.configMetadata");

        long starCount = 0L;
        StrictElement scElem = obj.getOptional("starCount", "DatasetDetail");
        if (scElem != null) {
            starCount = scElem.asPrimitive("starCount").asLong("starCount");
            if (starCount < 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "starCount trong DatasetDetail không được âm: " + starCount);
            }
        }

        boolean starredByMe = false;
        StrictElement sbmElem = obj.getOptional("starredByMe", "DatasetDetail");
        if (sbmElem != null) {
            starredByMe = sbmElem.asPrimitive("starredByMe").asBoolean("starredByMe");
        }

        return new DatasetDetailDto(
                id, ownerId, ownerUsername, isOwner, type, title, desc, visibility,
                version, usageCount, createdAt, updatedAt, starCount, starredByMe, canonicalData, configMetadata
        );
    }

    public static DatasetListResponseDto bindDatasetListResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_LIST_RESP_FIELDS, "DATASET_LIST.data");

        StrictArray itemsArr = obj.getRequired("items", "DATASET_LIST.data").asArray("items");
        List<DatasetSummaryDto> items = new ArrayList<>(itemsArr.size());
        for (int i = 0; i < itemsArr.size(); i++) {
            items.add(bindDatasetSummary(itemsArr.get(i).asObject("items[" + i + "]")));
        }

        long total = obj.getRequired("total", "DATASET_LIST.data").asPrimitive("total").asLong("total");
        int page = obj.getRequired("page", "DATASET_LIST.data").asPrimitive("page").asInt("page");
        int pageSize = obj.getRequired("pageSize", "DATASET_LIST.data").asPrimitive("pageSize").asInt("pageSize");

        return new DatasetListResponseDto(items, total, page, pageSize);
    }

    public static DatasetGetRequestDto bindDatasetGetRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_GET_REQ_FIELDS, "DATASET_GET");
        String id = obj.getRequired("datasetId", "DATASET_GET").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        return new DatasetGetRequestDto(id);
    }

    public static DatasetLoadRequestDto bindDatasetLoadRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_LOAD_REQ_FIELDS, "DATASET_LOAD");
        String id = obj.getRequired("datasetId", "DATASET_LOAD").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        String key = obj.getRequired("idempotencyKey", "DATASET_LOAD").asPrimitive("idempotencyKey").asString("idempotencyKey");
        if (key.isBlank() || key.length() > 64) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "idempotencyKey phải từ 1 đến 64 ký tự: " + key);
        }
        return new DatasetLoadRequestDto(id, key);
    }

    public static DatasetCreateRequestDto bindDatasetCreateRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_CREATE_REQ_FIELDS, "DATASET_CREATE");
        String key = obj.getRequired("idempotencyKey", "DATASET_CREATE").asPrimitive("idempotencyKey").asString("idempotencyKey");
        String type = validateDatasetType(obj.getRequired("type", "DATASET_CREATE").asPrimitive("type").asString("type"), "DATASET_CREATE.type");
        String title = obj.getRequired("title", "DATASET_CREATE").asPrimitive("title").asString("title");
        String desc = obj.getRequired("description", "DATASET_CREATE").asPrimitive("description").asString("description");
        String vis = validateDatasetVisibility(obj.getRequired("visibility", "DATASET_CREATE").asPrimitive("visibility").asString("visibility"), "DATASET_CREATE.visibility");
        String canonical = obj.getRequired("canonicalData", "DATASET_CREATE").asPrimitive("canonicalData").asString("canonicalData");

        StrictElement metaElem = obj.getRequired("configMetadata", "DATASET_CREATE");
        Map<String, Object> meta = bindConfigMetadata(metaElem, type, "DATASET_CREATE.configMetadata");

        return new DatasetCreateRequestDto(key, type, title, desc, vis, canonical, meta);
    }

    public static DatasetUpdateRequestDto bindDatasetUpdateRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_UPDATE_REQ_FIELDS, "DATASET_UPDATE");
        String key = obj.getRequired("idempotencyKey", "DATASET_UPDATE").asPrimitive("idempotencyKey").asString("idempotencyKey");
        String id = obj.getRequired("datasetId", "DATASET_UPDATE").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        int version = obj.getRequired("version", "DATASET_UPDATE").asPrimitive("version").asInt("version");
        String title = obj.getRequired("title", "DATASET_UPDATE").asPrimitive("title").asString("title");
        String desc = obj.getRequired("description", "DATASET_UPDATE").asPrimitive("description").asString("description");
        String vis = validateDatasetVisibility(obj.getRequired("visibility", "DATASET_UPDATE").asPrimitive("visibility").asString("visibility"), "DATASET_UPDATE.visibility");
        String canonical = obj.getRequired("canonicalData", "DATASET_UPDATE").asPrimitive("canonicalData").asString("canonicalData");

        StrictElement metaElem = obj.getRequired("configMetadata", "DATASET_UPDATE");
        Map<String, Object> meta = bindConfigMetadata(metaElem, "UPDATE", "DATASET_UPDATE.configMetadata");

        return new DatasetUpdateRequestDto(key, id, version, title, desc, vis, canonical, meta);
    }

    public static DatasetDeleteRequestDto bindDatasetDeleteRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_DELETE_REQ_FIELDS, "DATASET_DELETE");
        String id = obj.getRequired("datasetId", "DATASET_DELETE").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        return new DatasetDeleteRequestDto(id);
    }

    public static DatasetSetVisibilityRequestDto bindDatasetSetVisibilityRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_SET_VISIBILITY_REQ_FIELDS, "DATASET_SET_VISIBILITY");
        String id = obj.getRequired("datasetId", "DATASET_SET_VISIBILITY").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        int version = obj.getRequired("version", "DATASET_SET_VISIBILITY").asPrimitive("version").asInt("version");
        String vis = validateDatasetVisibility(obj.getRequired("visibility", "DATASET_SET_VISIBILITY").asPrimitive("visibility").asString("visibility"), "DATASET_SET_VISIBILITY.visibility");
        return new DatasetSetVisibilityRequestDto(id, version, vis);
    }

    public static DatasetSetStarRequestDto bindDatasetSetStarRequest(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_SET_STAR_REQ_FIELDS, "DATASET_SET_STAR");
        String id = obj.getRequired("datasetId", "DATASET_SET_STAR").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        boolean starred = obj.getRequired("starred", "DATASET_SET_STAR").asPrimitive("starred").asBoolean("starred");
        return new DatasetSetStarRequestDto(id, starred);
    }

    public static DatasetSetStarResponseDto bindDatasetSetStarResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(DATASET_SET_STAR_RESP_FIELDS, "DATASET_SET_STAR.data");
        String id = obj.getRequired("datasetId", "DATASET_SET_STAR.data").asPrimitive("datasetId").asString("datasetId");
        validateUuid(id, "datasetId");
        boolean starred = obj.getRequired("starred", "DATASET_SET_STAR.data").asPrimitive("starred").asBoolean("starred");
        long starCount = obj.getRequired("starCount", "DATASET_SET_STAR.data").asPrimitive("starCount").asLong("starCount");
        if (starCount < 0) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "starCount trong DATASET_SET_STAR.data không được âm: " + starCount);
        }
        return new DatasetSetStarResponseDto(id, starred, starCount);
    }

    public static ValidationResponseDto bindValidationResponse(StrictObject obj, String context) throws ProtocolSyntaxException {
        obj.validateWhitelist(VALIDATION_RESP_FIELDS, context + ".data");
        boolean valid = obj.getRequired("valid", context + ".data").asPrimitive("valid").asBoolean("valid");
        List<FieldDiagnosticDto> diags = new ArrayList<>();
        StrictElement diagsElem = obj.getOptional("diagnostics", context + ".data");
        if (diagsElem != null) {
            for (StrictElement elem : diagsElem.asArray(context + ".data.diagnostics")) {
                diags.add(bindFieldDiagnostic(elem.asObject(context + ".data.diagnostics[]")));
            }
        }
        return new ValidationResponseDto(valid, diags);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    public static String validateDiagnosticSeverity(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Mức độ lỗi (severity) không được để trống tại " + loc);
        }
        try {
            return InputDiagnostic.Severity.valueOf(raw.trim().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Mức độ lỗi không hợp lệ tại " + loc + ": " + raw + ". Chỉ chấp nhận PARSE_ERROR, ERROR, WARNING.");
        }
    }

    public static String validateGraphAlgorithm(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Thuật toán đồ thị không được để trống tại " + loc);
        }
        String trimmed = raw.trim();
        if ("Dijkstra".equalsIgnoreCase(trimmed)) return "Dijkstra";
        if ("A*".equalsIgnoreCase(trimmed) || "ASTAR".equalsIgnoreCase(trimmed) || "A_STAR".equalsIgnoreCase(trimmed)) return "A*";
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Thuật toán đồ thị không hợp lệ tại " + loc + ": " + raw + ". Chỉ chấp nhận Dijkstra hoặc A*.");
    }

    public static String validateGraphMode(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Chế độ đồ thị không được để trống tại " + loc);
        }
        String trimmed = raw.trim();
        if ("Directed".equalsIgnoreCase(trimmed)) return "Directed";
        if ("Undirected".equalsIgnoreCase(trimmed)) return "Undirected";
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Chế độ đồ thị không hợp lệ tại " + loc + ": " + raw + ". Chỉ chấp nhận Directed hoặc Undirected.");
    }

    public static GraphSolveStatus validateGraphSolveStatus(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái giải đồ thị không được để trống tại " + loc);
        }
        try {
            return GraphSolveStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái giải đồ thị không hợp lệ tại " + loc + ": " + raw + ". Chỉ chấp nhận FOUND hoặc NO_PATH.");
        }
    }

    public static GraphTraceFrameType validateGraphTraceFrameType(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Frame type đồ thị không được để trống tại " + loc);
        }
        try {
            return GraphTraceFrameType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Frame type đồ thị không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static GraphEdgeDecision validateGraphEdgeDecision(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return GraphEdgeDecision.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quyết định cạnh không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static GraphVertexStatus validateGraphVertexStatus(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái đỉnh đồ thị không được để trống tại " + loc);
        }
        try {
            return GraphVertexStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái đỉnh đồ thị không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static CpuSimulationProcessStatus validateCpuProcessStatus(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái tiến trình CPU không được để trống tại " + loc);
        }
        try {
            return CpuSimulationProcessStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trạng thái tiến trình CPU không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static CpuSimulationEventType validateCpuSimulationEventType(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Event type CPU không được để trống tại " + loc);
        }
        try {
            return CpuSimulationEventType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Event type CPU không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static CpuSimulationQueueOperation.Type validateCpuQueueOperationType(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Queue operation type CPU không được để trống tại " + loc);
        }
        try {
            return CpuSimulationQueueOperation.Type.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Queue operation type CPU không hợp lệ tại " + loc + ": " + raw);
        }
    }

    public static String validateDatasetFilterType(String raw) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Loại dataset lọc không được để trống.");
        }
        String upper = raw.trim().toUpperCase();
        if ("ALL".equals(upper) || "GRAPH".equals(upper) || "CPU".equals(upper)) {
            return upper;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Loại dataset lọc không hợp lệ: '" + raw + "'. Chỉ chấp nhận ALL, GRAPH, CPU.");
    }

    public static String validateDatasetFilterVisibility(String raw) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quyền hiển thị dataset lọc không được để trống.");
        }
        String upper = raw.trim().toUpperCase();
        if ("ALL".equals(upper) || "PRIVATE".equals(upper) || "PUBLIC".equals(upper)) {
            return upper;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quyền hiển thị dataset lọc không hợp lệ: '" + raw + "'. Chỉ chấp nhận ALL, PRIVATE, PUBLIC.");
    }

    public static String validateDatasetSort(String raw) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            return "DEFAULT";
        }
        String upper = raw.trim().toUpperCase();
        if ("DEFAULT".equals(upper)) {
            return "DEFAULT";
        }
        if ("TOP_STAR".equals(upper)) {
            return "TOP_STAR";
        }
        if ("TOP_USAGE".equals(upper)) {
            return "TOP_USAGE";
        }
        if ("STARED".equals(upper) || "STARRED".equals(upper)) {
            return "STARED";
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Chế độ sắp xếp dataset không hợp lệ: '" + raw + "'. Chỉ chấp nhận DEFAULT, TOP_STAR, TOP_USAGE, STARED.");
    }

    public static String validateDatasetType(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Loại dataset không được để trống tại " + loc);
        }
        String upper = raw.trim().toUpperCase();
        if ("GRAPH".equals(upper) || "CPU".equals(upper)) {
            return upper;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Loại dataset không hợp lệ tại " + loc + ": '" + raw + "'. Chỉ chấp nhận GRAPH hoặc CPU.");
    }

    public static String validateDatasetVisibility(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quyền hiển thị dataset không được để trống tại " + loc);
        }
        String upper = raw.trim().toUpperCase();
        if ("PRIVATE".equals(upper) || "PUBLIC".equals(upper)) {
            return upper;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Quyền hiển thị dataset không hợp lệ tại " + loc + ": '" + raw + "'. Chỉ chấp nhận PRIVATE hoặc PUBLIC.");
    }

    public static String validateCpuAlgorithm(String raw) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Thuật toán CPU không được để trống.");
        }
        String trimmed = raw.trim().toUpperCase();
        return switch (trimmed) {
            case "FCFS" -> "FCFS";
            case "SJF" -> "SJF";
            case "PRIORITY" -> "Priority";
            case "RR", "ROUND ROBIN", "ROUND_ROBIN" -> "RR";
            case "SRTF" -> "SRTF";
            case "MLFQ" -> "MLFQ";
            default -> throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Thuật toán CPU không được hỗ trợ: '" + raw + "'. Chỉ chấp nhận FCFS, SJF, Priority, RR, SRTF, MLFQ.");
        };
    }

    public static String validatePriorityMode(String mode) throws ProtocolSyntaxException {
        if (mode == null) return null;
        String trimmed = mode.trim();
        if ("Lower number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Lower number = higher priority";
        }
        if ("Higher number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Higher number = higher priority";
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                "Chế độ ưu tiên không hợp lệ: '" + mode + "'. Chỉ chấp nhận 'Lower number = higher priority' hoặc 'Higher number = higher priority'.");
    }

    private static void validateUuid(String uuid, String fieldName) throws ProtocolSyntaxException {
        if (uuid == null || uuid.length() != 36) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trường '" + fieldName + "' phải là UUID v4 hợp lệ: " + uuid);
        }
        try {
            UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Trường '" + fieldName + "' không phải UUID hợp lệ: " + uuid);
        }
    }

    private static Object convertStrictToJava(StrictElement elem, String loc) throws ProtocolSyntaxException {
        if (elem == null || elem.isNull()) {
            return null;
        }
        if (elem.isPrimitive()) {
            StrictPrimitive p = (StrictPrimitive) elem;
            if (p.isBoolean()) return p.asBoolean(loc);
            if (p.isString()) return p.asString(loc);
            if (p.isNumber()) {
                String raw = p.getRawValue();
                if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
                    return p.asDouble(loc);
                }
                return p.asLong(loc);
            }
        }
        if (elem.isArray()) {
            StrictArray arr = (StrictArray) elem;
            List<Object> list = new ArrayList<>(arr.size());
            for (int i = 0; i < arr.size(); i++) {
                list.add(convertStrictToJava(arr.get(i), loc + "[" + i + "]"));
            }
            return list;
        }
        if (elem.isObject()) {
            StrictObject obj = (StrictObject) elem;
            Map<String, Object> map = new LinkedHashMap<>();
            for (String key : obj.keySet()) {
                map.put(key, convertStrictToJava(obj.get(key), loc + "." + key));
            }
            return map;
        }
        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Phần tử không hợp lệ tại " + loc);
    }

    private static Object convertStrictToJava(StrictElement elem) throws ProtocolSyntaxException {
        return convertStrictToJava(elem, "payload");
    }

    // =========================================================================
    // Account Usage Statistics (ACCOUNT-USAGE-01)
    // =========================================================================

    private static final Set<String> ACCOUNT_USAGE_STATS_RESP_FIELDS = Set.of("startDate", "endDate", "totalCount", "dailyUsages");
    private static final Set<String> USAGE_DAY_FIELDS = Set.of("date", "count");

    public static AccountUsageStatsResponseDto bindAccountUsageStatsResponse(StrictObject obj) throws ProtocolSyntaxException {
        obj.validateWhitelist(ACCOUNT_USAGE_STATS_RESP_FIELDS, "ACCOUNT_USAGE_STATS.data");
        String startDate = validateIsoDate(obj.getRequired("startDate", "ACCOUNT_USAGE_STATS.data").asPrimitive("startDate").asString("startDate"), "ACCOUNT_USAGE_STATS.data.startDate");
        String endDate = validateIsoDate(obj.getRequired("endDate", "ACCOUNT_USAGE_STATS.data").asPrimitive("endDate").asString("endDate"), "ACCOUNT_USAGE_STATS.data.endDate");
        long totalCount = obj.getRequired("totalCount", "ACCOUNT_USAGE_STATS.data").asPrimitive("totalCount").asLong("totalCount");
        if (totalCount < 0) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "totalCount không thể âm: " + totalCount);
        }

        StrictArray arr = obj.getRequired("dailyUsages", "ACCOUNT_USAGE_STATS.data").asArray("dailyUsages");
        if (arr.size() != 7) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "dailyUsages phải có đúng 7 phần tử, nhận được: " + arr.size());
        }

        List<UsageDayDto> list = new ArrayList<>(7);
        long calculatedTotal = 0;
        LocalDate prevDate = null;
        for (int i = 0; i < arr.size(); i++) {
            StrictObject dayObj = arr.get(i).asObject("dailyUsages[" + i + "]");
            dayObj.validateWhitelist(USAGE_DAY_FIELDS, "dailyUsages[" + i + "]");
            String date = validateIsoDate(dayObj.getRequired("date", "dailyUsages[" + i + "]").asPrimitive("date").asString("date"), "dailyUsages[" + i + "].date");
            long count = dayObj.getRequired("count", "dailyUsages[" + i + "]").asPrimitive("count").asLong("count");
            if (count < 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "count không thể âm tại phần tử " + i + ": " + count);
            }
            LocalDate parsedDate = LocalDate.parse(date);
            if (prevDate != null) {
                if (!parsedDate.equals(prevDate.plusDays(1))) {
                    throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                            "dailyUsages phải là 7 ngày liên tiếp tăng dần: ngày " + date + " không theo sau ngày " + prevDate);
                }
            }
            prevDate = parsedDate;
            calculatedTotal += count;
            list.add(new UsageDayDto(date, count));
        }

        if (!list.get(0).getDate().equals(startDate)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "startDate (" + startDate + ") không khớp với ngày đầu tiên trong dailyUsages (" + list.get(0).getDate() + ")");
        }
        if (!list.get(6).getDate().equals(endDate)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "endDate (" + endDate + ") không khớp với ngày cuối cùng trong dailyUsages (" + list.get(6).getDate() + ")");
        }
        if (calculatedTotal != totalCount) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "totalCount (" + totalCount + ") không khớp với tổng số lượt các ngày (" + calculatedTotal + ")");
        }

        return new AccountUsageStatsResponseDto(startDate, endDate, totalCount, list);
    }

    public static String validateIsoDate(String raw, String loc) throws ProtocolSyntaxException {
        if (raw == null || raw.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, loc + " không được để trống.");
        }
        try {
            LocalDate.parse(raw.trim());
            return raw.trim();
        } catch (Exception e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, loc + " phải có định dạng ngày ISO (YYYY-MM-DD): " + raw);
        }
    }
}
