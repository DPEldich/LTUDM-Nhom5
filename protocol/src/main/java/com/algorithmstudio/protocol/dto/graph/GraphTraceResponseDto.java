package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by GRAPH_TRACE operation (solveResult, frames, options).
 */
public final class GraphTraceResponseDto implements Serializable {

    private final GraphSolveResponseDto solveResult;
    private final List<GraphTraceFrameDto> frames;
    private final GraphTraceOptionsDto options;

    public GraphTraceResponseDto(
            GraphSolveResponseDto solveResult,
            List<GraphTraceFrameDto> frames,
            GraphTraceOptionsDto options
    ) {
        this.solveResult = Objects.requireNonNull(solveResult, "solveResult không được null.");
        this.frames = frames != null ? Collections.unmodifiableList(new ArrayList<>(frames)) : Collections.emptyList();
        this.options = options != null ? options : GraphTraceOptionsDto.defaults();
    }

    public GraphSolveResponseDto getSolveResult() {
        return solveResult;
    }

    public List<GraphTraceFrameDto> getFrames() {
        return frames;
    }

    public GraphTraceOptionsDto getOptions() {
        return options;
    }

    public int getFrameCount() {
        return frames.size();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphTraceResponseDto that = (GraphTraceResponseDto) o;
        return solveResult.equals(that.solveResult) && frames.equals(that.frames) && options.equals(that.options);
    }

    @Override
    public int hashCode() {
        return Objects.hash(solveResult, frames, options);
    }

    @Override
    public String toString() {
        return "GraphTraceResponseDto{frameCount=" + frames.size() + ", options=" + options + '}';
    }
}
