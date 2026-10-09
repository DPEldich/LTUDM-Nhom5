package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import java.util.List;

/**
 * Protocol service seam for graph input validation.
 * In production client, maps to GRAPH_VALIDATE operation (BE-04/BE-08).
 */
public interface GraphValidationService {
    List<InputDiagnostic> validate(GraphRequest request);
}
