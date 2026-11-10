package com.algorithmstudio.server.dataset;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.algorithm.AlgorithmMappingAdapter;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.persistence.digest.CanonicalPayloadDigest;
import com.algorithmstudio.server.persistence.exception.RepositoryConflictException;
import com.algorithmstudio.server.persistence.exception.RepositoryForbiddenException;
import com.algorithmstudio.server.persistence.exception.RepositoryNotFoundException;
import com.algorithmstudio.server.persistence.model.DatasetRecord;
import com.algorithmstudio.server.persistence.model.PagedResult;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.DatasetLoadRepository;
import com.algorithmstudio.server.persistence.repository.DatasetLoadService;
import com.algorithmstudio.server.persistence.repository.DatasetRepository;
import com.algorithmstudio.server.persistence.repository.IdempotencyRepository;
import com.algorithmstudio.service.input.*;
import com.google.gson.*;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;

/**
 * Headless server-side dataset service providing authoritative validation,
 * transaction-scoped idempotency, and access control for all 7 dataset operations.
 * (PROTOCOL_V1 §8, §9.2, OPERATION_SCHEMAS.md).
 */
public class DatasetService {

    private static final Gson GSON = new Gson();
    private static final int MAX_CANONICAL_BYTES = 2 * 1024 * 1024; // 2 MiB

    private static final Set<String> GRAPH_WHITELIST = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("algorithm", "mode", "source", "destination")
    ));

    private static final Set<String> CPU_WHITELIST = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("algorithm", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost")
    ));

    private static final Set<String> GRAPH_CANONICAL_KEYS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("nodes", "edges", "algorithm", "mode", "source", "destination")
    ));

    private static final Set<String> CPU_CANONICAL_KEYS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("processes", "algorithm", "quantum", "priorityMode", "mlfqQ0", "mlfqQ1", "mlfqQ2", "mlfqBoost")
    ));

    private static final Set<String> CPU_PROCESS_KEYS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("name", "arrival", "burst", "priority")
    ));

    private final DatabaseConnectionPool pool;
    private final DatasetRepository datasetRepo;
    private final DatasetLoadRepository loadRepo;
    private final IdempotencyRepository idemRepo;
    private final DatasetLoadService loadService;
    private final GraphValidationService graphValidator;
    private final CpuValidationService cpuValidator;

    public DatasetService(DatabaseConnectionPool pool) {
        this(
                Objects.requireNonNull(pool, "pool cannot be null"),
                new DatasetRepository(),
                new DatasetLoadRepository(),
                new IdempotencyRepository(),
                new GraphInputValidator(),
                new CpuInputValidator()
        );
    }

    public DatasetService(
            DatabaseConnectionPool pool,
            DatasetRepository datasetRepo,
            DatasetLoadRepository loadRepo,
            IdempotencyRepository idemRepo,
            GraphValidationService graphValidator,
            CpuValidationService cpuValidator
    ) {
        this.pool = Objects.requireNonNull(pool, "pool cannot be null");
        this.datasetRepo = Objects.requireNonNull(datasetRepo, "datasetRepo cannot be null");
        this.loadRepo = Objects.requireNonNull(loadRepo, "loadRepo cannot be null");
        this.idemRepo = Objects.requireNonNull(idemRepo, "idemRepo cannot be null");
        this.loadService = new DatasetLoadService(pool, datasetRepo, loadRepo, idemRepo);
        this.graphValidator = Objects.requireNonNull(graphValidator, "graphValidator cannot be null");
        this.cpuValidator = Objects.requireNonNull(cpuValidator, "cpuValidator cannot be null");
    }

    // =========================================================================
    // 1. DATASET_LIST
    // =========================================================================

    public DatasetListResponseDto list(DatasetListRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = (ctx != null && ctx.isAuthenticated()) ? ctx.getPrincipal().getUserId() : null;
        if (req == null) {
            req = new DatasetListRequestDto();
        }

        String type = req.getType();
        String visibility = req.getVisibility();
        String search = req.getSearch();
        String sort = req.getSort();

        int page = req.getPage();
        if (page < 1) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "page phải lớn hơn hoặc bằng 1 (giá trị: " + page + ").");
        }
        int pageSize = req.getPageSize();
        if (pageSize < 1 || pageSize > 100) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "pageSize phải nằm trong khoảng từ 1 đến 100 (giá trị: " + pageSize + ").");
        }

        long longOffset = (long) (page - 1) * pageSize;
        if (longOffset > 100_000_000L || page > 1_000_000) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Giá trị page hoặc offset vượt quá giới hạn cho phép.");
        }

        try (Connection conn = pool.getConnection()) {
            PagedResult<DatasetRecord> paged = datasetRepo.listVisible(conn, userId, type, visibility, search, page, pageSize, sort);
            List<DatasetSummaryDto> items = new ArrayList<>(paged.getItems().size());
            for (DatasetRecord record : paged.getItems()) {
                items.add(record.toSummaryDto(userId));
            }
            return new DatasetListResponseDto(items, paged.getTotal(), paged.getPage(), paged.getPageSize());
        }
    }

    // =========================================================================
    // 2. DATASET_GET
    // =========================================================================

    public DatasetDetailDto get(DatasetGetRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null || req.getDatasetId() == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Thiếu thông tin datasetId.");
        }
        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");

        try (Connection conn = pool.getConnection()) {
            DatasetRecord record = datasetRepo.findVisibleById(conn, userId, datasetId)
                    .orElseThrow(() -> new RepositoryNotFoundException("Không tìm thấy dataset ID: " + datasetId));
            return record.toDetailDto(userId);
        }
    }

    // =========================================================================
    // 3. DATASET_LOAD
    // =========================================================================

    public DatasetDetailDto load(DatasetLoadRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Payload yêu cầu không được null.");
        }
        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");
        String key = validateIdempotencyKey(req.getIdempotencyKey());

        // Deterministic canonical digest binding load intent strictly to datasetId
        String digestPayload = "{\"datasetId\":\"" + datasetId + "\"}";
        String payloadDigest;
        try {
            payloadDigest = CanonicalPayloadDigest.computeDigest(digestPayload);
        } catch (Exception e) {
            throw new IllegalStateException("Không thể tính payload digest cho DATASET_LOAD", e);
        }

        DatasetRecord loaded = loadService.loadDataset(userId, datasetId, key, payloadDigest);
        return loaded.toDetailDto(userId);
    }

    // =========================================================================
    // 4. DATASET_CREATE
    // =========================================================================

    public DatasetDetailDto create(DatasetCreateRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Payload yêu cầu không được null.");
        }

        String key = validateIdempotencyKey(req.getIdempotencyKey());
        String type = validateType(req.getType());
        String title = validateTitle(req.getTitle());
        String description = validateDescription(req.getDescription());
        String visibility = validateVisibility(req.getVisibility());
        String canonicalData = req.getCanonicalData();
        Map<String, Object> configMetadata = req.getConfigMetadata() != null ? req.getConfigMetadata() : Collections.emptyMap();

        // Authoritative validation of canonical data and merged config metadata
        validateCanonicalDataAndMetadata(type, canonicalData, configMetadata);

        String configMetadataJson = GSON.toJson(configMetadata);
        String payloadDigest = computeMutationDigest(null, 1, type, title, description, visibility, canonicalData, configMetadata);

        DatasetRecord created = loadService.createDatasetIdempotent(
                userId,
                key,
                payloadDigest,
                type,
                title,
                description,
                visibility,
                canonicalData,
                configMetadataJson
        );

        return created.toDetailDto(userId);
    }

    // =========================================================================
    // 5. DATASET_UPDATE
    // =========================================================================

    public DatasetDetailDto update(DatasetUpdateRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Payload yêu cầu không được null.");
        }

        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");
        String key = validateIdempotencyKey(req.getIdempotencyKey());
        int version = validateVersion(req.getVersion());
        String title = validateTitle(req.getTitle());
        String description = validateDescription(req.getDescription());
        String visibility = validateVisibility(req.getVisibility());
        String canonicalData = req.getCanonicalData();
        Map<String, Object> configMetadata = req.getConfigMetadata() != null ? req.getConfigMetadata() : Collections.emptyMap();

        // Verify existing record existence, ownership, and immutability of type
        String datasetType;
        try (Connection conn = pool.getConnection()) {
            DatasetRecord existing = datasetRepo.findById(conn, datasetId)
                    .orElseThrow(() -> new RepositoryNotFoundException("Không tìm thấy dataset ID: " + datasetId));

            if (existing.isSystemSeed()) {
                throw new RepositoryForbiddenException("Dữ liệu mẫu hệ thống là chỉ đọc (readonly), không thể sửa.");
            }
            if (!existing.isOwnedBy(userId)) {
                throw new RepositoryForbiddenException("Chỉ người sở hữu mới có quyền chỉnh sửa dataset này.");
            }
            datasetType = existing.getType();
        }

        // Authoritative validation against existing dataset type
        validateCanonicalDataAndMetadata(datasetType, canonicalData, configMetadata);

        String configMetadataJson = GSON.toJson(configMetadata);
        String payloadDigest = computeMutationDigest(datasetId, version, datasetType, title, description, visibility, canonicalData, configMetadata);

        DatasetRecord updated = loadService.updateDatasetIdempotent(
                userId,
                key,
                payloadDigest,
                datasetId,
                version,
                title,
                description,
                visibility,
                canonicalData,
                configMetadataJson
        );

        return updated.toDetailDto(userId);
    }

    // =========================================================================
    // 6. DATASET_DELETE
    // =========================================================================

    public SuccessResponseDto delete(DatasetDeleteRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null || req.getDatasetId() == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Thiếu thông tin datasetId.");
        }
        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");

        try (Connection conn = pool.getConnection()) {
            boolean deleted = datasetRepo.delete(conn, userId, datasetId);
            if (!deleted) {
                throw new RepositoryNotFoundException("Không tìm thấy dataset ID: " + datasetId);
            }
            return new SuccessResponseDto(true);
        }
    }

    // =========================================================================
    // 7. DATASET_SET_VISIBILITY
    // =========================================================================

    public DatasetSummaryDto setVisibility(DatasetSetVisibilityRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null || req.getDatasetId() == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Payload yêu cầu không được null.");
        }
        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");
        int version = validateVersion(req.getVersion());
        String visibility = validateVisibility(req.getVisibility());

        try (Connection conn = pool.getConnection()) {
            DatasetRecord updated = datasetRepo.setVisibility(conn, userId, datasetId, version, visibility);
            return updated.toSummaryDto(userId);
        }
    }

    // =========================================================================
    // 8. DATASET_SET_STAR
    // =========================================================================

    public DatasetSetStarResponseDto setStar(DatasetSetStarRequestDto req, ConnectionContext ctx) throws SQLException {
        UUID userId = requireAuthenticated(ctx);
        if (req == null || req.getDatasetId() == null) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Payload yêu cầu không được null.");
        }
        UUID datasetId = parseUuid(req.getDatasetId(), "datasetId");

        try (Connection conn = pool.getConnection()) {
            conn.setAutoCommit(false);
            try {
                DatasetSetStarResponseDto result = datasetRepo.setStar(conn, userId, datasetId, req.isStarred());
                conn.commit();
                return result;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    // =========================================================================
    // AUTHORITATIVE VALIDATION LOGIC
    // =========================================================================

    public void validateCanonicalDataAndMetadata(String type, String canonicalData, Map<String, Object> configMetadata) {
        if (canonicalData == null || canonicalData.isBlank()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "canonicalData không được để trống.");
        }
        byte[] bytes = canonicalData.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_CANONICAL_BYTES) {
            throw new DatasetValidationException(ErrorCode.RESOURCE_LIMIT,
                    "canonicalData vượt quá giới hạn tối đa 2 MiB (" + bytes.length + " bytes).");
        }

        JsonElement parsedElement;
        try {
            parsedElement = CanonicalJson.parse(canonicalData);
        } catch (JsonSyntaxException e) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "canonicalData không phải định dạng JSON hợp lệ: " + e.getMessage());
        }

        Map<String, Object> meta = configMetadata != null ? configMetadata : Collections.emptyMap();

        if ("GRAPH".equalsIgnoreCase(type)) {
            validateGraphCanonicalAndMeta(parsedElement, meta);
        } else if ("CPU".equalsIgnoreCase(type)) {
            validateCpuCanonicalAndMeta(parsedElement, meta);
        } else {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "Loại dataset không được hỗ trợ: " + type);
        }
    }

    private void validateGraphCanonicalAndMeta(JsonElement element, Map<String, Object> metadata) {
        // Whitelist check for metadata
        for (String k : metadata.keySet()) {
            if (!GRAPH_WHITELIST.contains(k)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Cấu hình metadata chứa trường không được phép đối với đồ thị: '" + k + "'.");
            }
        }

        if (!element.isJsonObject()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "canonicalData cho đồ thị phải là JSON Object chứa danh sách nodes và edges.");
        }
        JsonObject obj = element.getAsJsonObject();

        // Whitelist check for canonicalData root keys
        for (String k : obj.keySet()) {
            if (!GRAPH_CANONICAL_KEYS.contains(k)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "canonicalData chứa trường không được phép đối với đồ thị: '" + k + "'.");
            }
        }

        // Check for conflicting overlapping fields between canonicalData and configMetadata
        String dataAlg = getOptionalString(obj, "algorithm");
        String metaAlg = getOptionalMetaString(metadata, "algorithm");
        if (dataAlg != null && metaAlg != null && !dataAlg.equalsIgnoreCase(metaAlg)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'algorithm' giữa canonicalData ('" + dataAlg + "') và configMetadata ('" + metaAlg + "').");
        }
        String effectiveAlg = metaAlg != null ? metaAlg : (dataAlg != null ? dataAlg : "Dijkstra");
        if (!effectiveAlg.equalsIgnoreCase("Dijkstra") && !effectiveAlg.equalsIgnoreCase("A*")) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Thuật toán đồ thị không được hỗ trợ: '" + effectiveAlg + "'.");
        }

        String dataMode = getOptionalString(obj, "mode");
        String metaMode = getOptionalMetaString(metadata, "mode");
        if (dataMode != null && metaMode != null && !dataMode.equalsIgnoreCase(metaMode)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'mode' giữa canonicalData ('" + dataMode + "') và configMetadata ('" + metaMode + "').");
        }
        String effectiveMode = metaMode != null ? metaMode : (dataMode != null ? dataMode : "Undirected");
        if (!effectiveMode.equalsIgnoreCase("Undirected") && !effectiveMode.equalsIgnoreCase("Directed")) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Chế độ đồ thị không được hỗ trợ: '" + effectiveMode + "'.");
        }

        String dataSrc = getOptionalString(obj, "source");
        String metaSrc = getOptionalMetaString(metadata, "source");
        if (dataSrc != null && metaSrc != null && !dataSrc.equals(metaSrc)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'source' giữa canonicalData ('" + dataSrc + "') và configMetadata ('" + metaSrc + "').");
        }
        String effectiveSrc = metaSrc != null ? metaSrc : (dataSrc != null ? dataSrc : "A");

        String dataDst = getOptionalString(obj, "destination");
        String metaDst = getOptionalMetaString(metadata, "destination");
        if (dataDst != null && metaDst != null && !dataDst.equals(metaDst)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'destination' giữa canonicalData ('" + dataDst + "') và configMetadata ('" + metaDst + "').");
        }
        String effectiveDst = metaDst != null ? metaDst : (dataDst != null ? dataDst : "L");

        // Parse nodes
        if (!obj.has("nodes") || !obj.get("nodes").isJsonArray()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "canonicalData thiếu mảng 'nodes'.");
        }
        JsonArray nodesArr = obj.getAsJsonArray("nodes");
        if (nodesArr.size() < 10) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Đồ thị yêu cầu tối thiểu 10 đỉnh (hiện tại có " + nodesArr.size() + " đỉnh).");
        }
        List<String> nodes = new ArrayList<>(nodesArr.size());
        Set<String> uniqueNodes = new LinkedHashSet<>();
        for (int i = 0; i < nodesArr.size(); i++) {
            JsonElement nodeElem = nodesArr.get(i);
            if (!nodeElem.isJsonPrimitive() || !nodeElem.getAsJsonPrimitive().isString()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh tại chỉ mục " + i + " phải là chuỗi ký tự.");
            }
            String n = nodeElem.getAsString().trim();
            if (n.isBlank()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh tại chỉ mục " + i + " không được là chuỗi rỗng.");
            }
            if (!uniqueNodes.add(n)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Trùng lặp đỉnh: '" + n + "'.");
            }
            nodes.add(n);
        }

        // Parse edges
        if (!obj.has("edges") || !obj.get("edges").isJsonArray()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "canonicalData thiếu mảng 'edges'.");
        }
        JsonArray edgesArr = obj.getAsJsonArray("edges");
        List<Object[]> edges = new ArrayList<>(edgesArr.size());
        Set<String> uniqueEdges = new HashSet<>();
        Map<String, Integer> nodeDegree = new HashMap<>();
        for (String n : uniqueNodes) {
            nodeDegree.put(n, 0);
        }

        for (int i = 0; i < edgesArr.size(); i++) {
            JsonElement edgeElem = edgesArr.get(i);
            if (!edgeElem.isJsonArray()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Cạnh tại chỉ mục " + i + " phải là mảng [u, v, weight].");
            }
            JsonArray edgeTuple = edgeElem.getAsJsonArray();
            if (edgeTuple.size() != 3) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Cạnh tại chỉ mục " + i + " phải có đúng 3 phần tử [u, v, weight].");
            }

            if (!edgeTuple.get(0).isJsonPrimitive() || !edgeTuple.get(0).getAsJsonPrimitive().isString()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh u tại cạnh chỉ mục " + i + " phải là chuỗi ký tự.");
            }
            String u = edgeTuple.get(0).getAsString().trim();
            if (!uniqueNodes.contains(u)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh u ('" + u + "') tại cạnh chỉ mục " + i + " không tồn tại trong danh sách nodes.");
            }

            if (!edgeTuple.get(1).isJsonPrimitive() || !edgeTuple.get(1).getAsJsonPrimitive().isString()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh v tại cạnh chỉ mục " + i + " phải là chuỗi ký tự.");
            }
            String v = edgeTuple.get(1).getAsString().trim();
            if (!uniqueNodes.contains(v)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh v ('" + v + "') tại cạnh chỉ mục " + i + " không tồn tại trong danh sách nodes.");
            }

            if (u.equals(v)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Cạnh khuyên không hợp lệ tại chỉ mục " + i + " ('" + u + "' -> '" + v + "').");
            }

            int w = parseExactInt(edgeTuple.get(2), "Trọng số cạnh tại chỉ mục " + i);
            if (w < 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Trọng số cạnh tại chỉ mục " + i + " không được âm (" + w + ").");
            }

            nodeDegree.put(u, nodeDegree.get(u) + 1);
            nodeDegree.put(v, nodeDegree.get(v) + 1);
            edges.add(new Object[]{u, v, w});
        }

        // Check for isolate nodes
        for (String n : uniqueNodes) {
            if (nodeDegree.get(n) == 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Đỉnh cô lập không hợp lệ trong đồ thị: '" + n + "'. Tất cả đỉnh phải được nối với ít nhất một cạnh.");
            }
        }

        // Check source & destination
        if (!uniqueNodes.contains(effectiveSrc)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Đỉnh xuất phát (source) '" + effectiveSrc + "' không tồn tại trong danh sách nodes.");
        }
        if (!uniqueNodes.contains(effectiveDst)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Đỉnh đích (destination) '" + effectiveDst + "' không tồn tại trong danh sách nodes.");
        }
        if (effectiveSrc.equals(effectiveDst)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Đỉnh xuất phát và đỉnh đích không được trùng nhau.");
        }

        // Construct domain GraphRequest and perform authoritative validation
        GraphRequest graphReq = new GraphRequest(effectiveAlg, effectiveMode, effectiveSrc, effectiveDst, nodes, edges);
        List<InputDiagnostic> diagnostics = graphValidator.validate(graphReq);
        List<FieldDiagnosticDto> errors = new ArrayList<>();
        for (InputDiagnostic d : diagnostics) {
            if (d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR) {
                errors.add(new FieldDiagnosticDto(d.location(), d.severity().name(), d.display()));
            }
        }
        if (!errors.isEmpty()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Kiểm tra tính hợp lệ của đồ thị thất bại: " + errors.get(0).message(), errors);
        }
    }

    private void validateCpuCanonicalAndMeta(JsonElement element, Map<String, Object> metadata) {
        // Whitelist check for metadata
        for (String k : metadata.keySet()) {
            if (!CPU_WHITELIST.contains(k)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Cấu hình metadata chứa trường không được phép đối với CPU: '" + k + "'.");
            }
        }

        JsonObject obj = null;
        JsonArray procArr = null;

        if (element.isJsonArray()) {
            procArr = element.getAsJsonArray();
        } else if (element.isJsonObject()) {
            obj = element.getAsJsonObject();
            for (String k : obj.keySet()) {
                if (!CPU_CANONICAL_KEYS.contains(k)) {
                    throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                            "canonicalData chứa trường không được phép đối với CPU: '" + k + "'.");
                }
            }
            if (obj.has("processes") && obj.get("processes").isJsonArray()) {
                procArr = obj.getAsJsonArray("processes");
            } else {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "canonicalData cho CPU phải là mảng tiến trình hoặc JSON Object chứa thuộc tính 'processes'.");
            }
        } else {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "canonicalData cho CPU phải là JSON hợp lệ.");
        }

        if (procArr.size() < 4) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "CPU yêu cầu tối thiểu 4 tiến trình (hiện tại có " + procArr.size() + " tiến trình).");
        }

        // Check for conflicting overlapping fields
        String dataAlg = obj != null ? getOptionalString(obj, "algorithm") : null;
        String metaAlg = getOptionalMetaString(metadata, "algorithm");
        if (dataAlg != null && metaAlg != null && !dataAlg.equalsIgnoreCase(metaAlg)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'algorithm' giữa canonicalData ('" + dataAlg + "') và configMetadata ('" + metaAlg + "').");
        }
        String effectiveAlg = metaAlg != null ? metaAlg : (dataAlg != null ? dataAlg : "FCFS");
        Set<String> supportedCpuAlgs = Set.of("FCFS", "SJF", "SRTF", "RR", "PRIORITY", "MLFQ");
        if (!supportedCpuAlgs.contains(effectiveAlg.toUpperCase())) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Thuật toán CPU không được hỗ trợ: '" + effectiveAlg + "'.");
        }

        Integer dataQuantum = obj != null && obj.has("quantum") && !obj.get("quantum").isJsonNull()
                ? parseExactInt(obj.get("quantum"), "quantum")
                : null;
        Integer metaQuantum = metadata != null && metadata.containsKey("quantum")
                ? parseExactMetaInt(metadata.get("quantum"), "quantum")
                : null;
        if (dataQuantum != null && metaQuantum != null && !dataQuantum.equals(metaQuantum)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'quantum' giữa canonicalData (" + dataQuantum + ") và configMetadata (" + metaQuantum + ").");
        }
        int effectiveQuantum = metaQuantum != null ? metaQuantum : (dataQuantum != null ? dataQuantum : 3);
        if (effectiveAlg.equalsIgnoreCase("RR") && effectiveQuantum <= 0) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Quantum phải là số nguyên dương lớn hơn 0 (giá trị: " + effectiveQuantum + ").");
        }

        String dataPMode = obj != null ? getOptionalString(obj, "priorityMode") : null;
        String metaPMode = getOptionalMetaString(metadata, "priorityMode");
        if (dataPMode != null && metaPMode != null && !dataPMode.equalsIgnoreCase(metaPMode)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường 'priorityMode' giữa canonicalData ('" + dataPMode + "') và configMetadata ('" + metaPMode + "').");
        }
        String effectivePMode = metaPMode != null ? metaPMode : (dataPMode != null ? dataPMode : "Lower number = higher priority");
        if (!effectivePMode.equalsIgnoreCase("Lower number = higher priority") && !effectivePMode.equalsIgnoreCase("Higher number = higher priority")) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "priorityMode không hợp lệ: '" + effectivePMode + "'.");
        }

        int q0 = resolveIntParam(obj, metadata, "mlfqQ0", 2);
        int q1 = resolveIntParam(obj, metadata, "mlfqQ1", 4);
        int q2 = resolveIntParam(obj, metadata, "mlfqQ2", 8);
        int boost = resolveIntParam(obj, metadata, "mlfqBoost", 20);

        if (effectiveAlg.equalsIgnoreCase("MLFQ")) {
            if (q0 <= 0 || q1 <= 0 || q2 <= 0 || boost <= 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Các tham số MLFQ (q0, q1, q2, boost) phải là số nguyên dương lớn hơn 0.");
            }
        }

        // Parse processes
        Set<String> uniqueProcNames = new HashSet<>();
        List<ProcessTask> tasks = new ArrayList<>(procArr.size());
        boolean isPriorityAlg = effectiveAlg.equalsIgnoreCase("Priority");

        for (int i = 0; i < procArr.size(); i++) {
            JsonElement pElem = procArr.get(i);
            if (!pElem.isJsonObject()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Tiến trình tại chỉ mục " + i + " phải là JSON Object {name, arrival, burst, priority}.");
            }
            JsonObject pObj = pElem.getAsJsonObject();
            for (String k : pObj.keySet()) {
                if (!CPU_PROCESS_KEYS.contains(k)) {
                    throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                            "Thuộc tính không được phép trong tiến trình tại chỉ mục " + i + ": '" + k + "'.");
                }
            }

            String name = getOptionalString(pObj, "name");
            if (name == null || name.isBlank()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Tiến trình tại chỉ mục " + i + " thiếu tên tiến trình.");
            }
            if (!uniqueProcNames.add(name)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Trùng lặp tên tiến trình: '" + name + "'.");
            }

            if (!pObj.has("arrival") || pObj.get("arrival").isJsonNull()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Tiến trình '" + name + "' thiếu thuộc tính bắt buộc 'arrival'.");
            }
            int arrival = parseExactInt(pObj.get("arrival"), "Thời điểm đến (arrival) của tiến trình " + name);
            if (arrival < 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Thời điểm đến (arrival) của tiến trình '" + name + "' không được âm (" + arrival + ").");
            }

            if (!pObj.has("burst") || pObj.get("burst").isJsonNull()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Tiến trình '" + name + "' thiếu thuộc tính bắt buộc 'burst'.");
            }
            int burst = parseExactInt(pObj.get("burst"), "Thời gian thực thi (burst) của tiến trình " + name);
            if (burst <= 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Thời gian thực thi (burst) của tiến trình '" + name + "' phải lớn hơn 0 (" + burst + ").");
            }

            int prioVal;
            if (isPriorityAlg) {
                if (!pObj.has("priority") || pObj.get("priority").isJsonNull()) {
                    throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                            "Thuật toán Priority yêu cầu mỗi tiến trình phải có thuộc tính 'priority' (tiến trình '" + name + "' thiếu priority).");
                }
                prioVal = parseExactInt(pObj.get("priority"), "Priority của tiến trình " + name);
            } else {
                if (pObj.has("priority") && !pObj.get("priority").isJsonNull()) {
                    prioVal = parseExactInt(pObj.get("priority"), "Priority của tiến trình " + name);
                } else {
                    prioVal = 1;
                }
            }

            tasks.add(new ProcessTask(name, arrival, burst, prioVal));
        }

        // Construct domain CpuRequest and perform authoritative validation
        CpuRequest cpuReq = new CpuRequest(effectiveAlg, effectiveQuantum, effectivePMode, tasks, q0, q1, q2, boost);
        List<InputDiagnostic> diagnostics = cpuValidator.validate(cpuReq);
        List<FieldDiagnosticDto> errors = new ArrayList<>();
        for (InputDiagnostic d : diagnostics) {
            if (d.severity() == InputDiagnostic.Severity.ERROR || d.severity() == InputDiagnostic.Severity.PARSE_ERROR) {
                errors.add(new FieldDiagnosticDto(d.location(), d.severity().name(), d.display()));
            }
        }
        if (!errors.isEmpty()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Kiểm tra tính hợp lệ của CPU thất bại: " + errors.get(0).message(), errors);
        }
    }

    private static int resolveIntParam(JsonObject obj, Map<String, Object> metadata, String field, int defaultValue) {
        Integer dataVal = (obj != null && obj.has(field) && !obj.get(field).isJsonNull())
                ? parseExactInt(obj.get(field), field)
                : null;
        Integer metaVal = (metadata != null && metadata.containsKey(field))
                ? parseExactMetaInt(metadata.get(field), field)
                : null;
        if (dataVal != null && metaVal != null && !dataVal.equals(metaVal)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "Xung đột trường '" + field + "' giữa canonicalData (" + dataVal + ") và configMetadata (" + metaVal + ").");
        }
        return metaVal != null ? metaVal : (dataVal != null ? dataVal : defaultValue);
    }

    // =========================================================================
    // HELPER METHODS & CHECKS
    // =========================================================================

    public static int parseExactInt(JsonElement elem, String location) {
        if (elem == null || elem.isJsonNull()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, location + " không được để trống.");
        }
        if (!elem.isJsonPrimitive()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, location + " phải là số nguyên, không phải Object/Array.");
        }
        JsonPrimitive prim = elem.getAsJsonPrimitive();
        if (!prim.isNumber()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, location + " không được là kiểu boolean.");
        }
        String raw = prim.getAsString().trim();
        if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    location + " không được là số thực/thập phân (giá trị: '" + raw + "').");
        }
        try {
            java.math.BigInteger bi = new java.math.BigInteger(raw);
            if (bi.compareTo(java.math.BigInteger.valueOf(Integer.MIN_VALUE)) < 0 ||
                bi.compareTo(java.math.BigInteger.valueOf(Integer.MAX_VALUE)) > 0) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        location + " vượt quá giới hạn số nguyên 32-bit (giá trị: " + raw + ").");
            }
            return bi.intValue();
        } catch (NumberFormatException e) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    location + " không phải định dạng số nguyên hợp lệ: '" + raw + "'.");
        }
    }

    public static Integer parseExactMetaInt(Object val, String location) {
        if (!(val instanceof Number)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, location + " phải là số nguyên.");
        }
        try {
            return new java.math.BigDecimal(val.toString()).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, location + " phải là số nguyên 32-bit hợp lệ.");
        }
    }
    private static String getOptionalString(JsonObject obj, String field) {
        if (obj.has(field)) {
            JsonElement elem = obj.get(field);
            if (elem.isJsonNull()) return null;
            if (!elem.isJsonPrimitive() || !elem.getAsJsonPrimitive().isString()) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Trường '" + field + "' phải là chuỗi ký tự.");
            }
            return elem.getAsString().trim();
        }
        return null;
    }

    private static String getOptionalMetaString(Map<String, Object> meta, String field) {
        if (meta != null && meta.containsKey(field)) {
            Object val = meta.get(field);
            if (val == null) return null;
            if (!(val instanceof String)) {
                throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                        "Trường metadata '" + field + "' phải là chuỗi ký tự.");
            }
            return ((String) val).trim();
        }
        return null;
    }

    private static UUID requireAuthenticated(ConnectionContext ctx) {
        if (ctx == null || ctx.getPrincipal() == null || ctx.getPrincipal().getUserId() == null) {
            throw new DatasetValidationException(ErrorCode.UNAUTHENTICATED, "Yêu cầu đăng nhập để truy cập kho dữ liệu.");
        }
        return ctx.getPrincipal().getUserId();
    }

    private static UUID parseUuid(String idStr, String fieldName) {
        if (idStr == null || idStr.isBlank()) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Trường " + fieldName + " không được để trống.");
        }
        try {
            return UUID.fromString(idStr.trim());
        } catch (IllegalArgumentException e) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "Trường " + fieldName + " không phải định dạng UUID hợp lệ: " + idStr);
        }
    }

    private static String validateIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST, "idempotencyKey không được để trống.");
        }
        String trimmed = key.trim();
        if (trimmed.length() > 64) {
            throw new DatasetValidationException(ErrorCode.BAD_REQUEST,
                    "idempotencyKey không được dài quá 64 ký tự (độ dài: " + trimmed.length() + ").");
        }
        return trimmed;
    }

    private static String validateType(String type) {
        if (type == null || type.isBlank()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "type không được để trống.");
        }
        String upper = type.trim().toUpperCase();
        if (!"GRAPH".equals(upper) && !"CPU".equals(upper)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "type không hợp lệ: '" + type + "' (chỉ chấp nhận 'GRAPH' hoặc 'CPU').");
        }
        return upper;
    }

    private static String validateTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "title không được để trống.");
        }
        String trimmed = title.trim();
        if (trimmed.length() > 100) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "title không được vượt quá 100 ký tự (độ dài hiện tại: " + trimmed.length() + ").");
        }
        return trimmed;
    }

    private static String validateDescription(String description) {
        if (description == null) return "";
        String trimmed = description.trim();
        if (trimmed.length() > 1000) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "description không được vượt quá 1000 ký tự (độ dài hiện tại: " + trimmed.length() + ").");
        }
        return trimmed;
    }

    private static String validateVisibility(String visibility) {
        if (visibility == null || visibility.isBlank()) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED, "visibility không được để trống.");
        }
        String upper = visibility.trim().toUpperCase();
        if (!"PRIVATE".equals(upper) && !"PUBLIC".equals(upper)) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "visibility không hợp lệ: '" + visibility + "' (chỉ chấp nhận 'PRIVATE' hoặc 'PUBLIC').");
        }
        return upper;
    }

    private static int validateVersion(int version) {
        if (version <= 0) {
            throw new DatasetValidationException(ErrorCode.VALIDATION_FAILED,
                    "version phải là số nguyên dương lớn hơn 0 (giá trị: " + version + ").");
        }
        return version;
    }

    private static String computeMutationDigest(
            UUID datasetId,
            int version,
            String type,
            String title,
            String description,
            String visibility,
            String canonicalData,
            Map<String, Object> configMetadata
    ) {
        JsonObject obj = new JsonObject();
        if (datasetId != null) {
            obj.addProperty("datasetId", datasetId.toString());
        }
        obj.addProperty("version", version);
        obj.addProperty("type", type);
        obj.addProperty("title", title);
        obj.addProperty("description", description != null ? description : "");
        obj.addProperty("visibility", visibility);
        try {
            obj.add("canonicalData", JsonParser.parseString(canonicalData));
        } catch (Exception e) {
            obj.addProperty("canonicalData", canonicalData);
        }
        obj.add("configMetadata", GSON.toJsonTree(configMetadata));

        try {
            return CanonicalPayloadDigest.computeDigest(obj.toString());
        } catch (Exception e) {
            throw new IllegalStateException("Lỗi khi tính toán payload digest cho mutation", e);
        }
    }
}
