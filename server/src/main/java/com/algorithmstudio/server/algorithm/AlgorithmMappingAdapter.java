package com.algorithmstudio.server.algorithm;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.algorithmstudio.protocol.dto.graph.GraphInputDto;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.input.InputDiagnostic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lossless mapping adapters between protocol wire DTOs and algorithm-core domain models.
 */
public final class AlgorithmMappingAdapter {

    private AlgorithmMappingAdapter() {}

    public static GraphRequest toGraphRequest(GraphInputDto dto) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
        }
        if (dto == null) {
            return null;
        }
        List<String> nodes = dto.getNodes() != null ? new java.util.ArrayList<>(dto.getNodes()) : new java.util.ArrayList<>();
        List<Object[]> edges = new java.util.ArrayList<>();
        if (dto.getEdges() != null) {
            for (GraphEdgeInputDto e : dto.getEdges()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
                }
                if (e != null) {
                    edges.add(new Object[]{e.getU(), e.getV(), e.getWeight()});
                } else {
                    edges.add(null);
                }
            }
        }
        return new GraphRequest(dto.getAlgorithm(), dto.getMode(), dto.getSource(), dto.getDestination(), nodes, edges);
    }

    public static CpuRequest toCpuRequest(CpuInputDto dto) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
        }
        if (dto == null) {
            return null;
        }
        int quantum = dto.getQuantum() != null ? dto.getQuantum() : CpuInputDto.DEFAULT_QUANTUM;
        String priorityMode = dto.getPriorityMode() != null ? dto.getPriorityMode() : CpuInputDto.DEFAULT_PRIORITY_MODE;
        List<ProcessTask> processes = new java.util.ArrayList<>();
        if (dto.getProcesses() != null) {
            for (ProcessInputDto p : dto.getProcesses()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
                }
                if (p != null) {
                    processes.add(new ProcessTask(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
                } else {
                    processes.add(null);
                }
            }
        }
        int q0 = dto.getMlfqQ0() != null ? dto.getMlfqQ0() : CpuInputDto.DEFAULT_MLFQ_Q0;
        int q1 = dto.getMlfqQ1() != null ? dto.getMlfqQ1() : CpuInputDto.DEFAULT_MLFQ_Q1;
        int q2 = dto.getMlfqQ2() != null ? dto.getMlfqQ2() : CpuInputDto.DEFAULT_MLFQ_Q2;
        int boost = dto.getMlfqBoost() != null ? dto.getMlfqBoost() : CpuInputDto.DEFAULT_MLFQ_BOOST;
        return new CpuRequest(dto.getAlgorithm(), quantum, priorityMode, processes, q0, q1, q2, boost);
    }

    public static CpuRequest toCpuRequestForCompare(CpuCompareInputDto dto) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
        }
        if (dto == null) {
            return null;
        }
        int quantum = dto.getQuantum() != null ? dto.getQuantum() : CpuInputDto.DEFAULT_QUANTUM;
        String priorityMode = dto.getPriorityMode() != null ? dto.getPriorityMode() : CpuInputDto.DEFAULT_PRIORITY_MODE;
        List<ProcessTask> processes = new java.util.ArrayList<>();
        if (dto.getProcesses() != null) {
            for (ProcessInputDto p : dto.getProcesses()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
                }
                if (p != null) {
                    processes.add(new ProcessTask(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
                } else {
                    processes.add(null);
                }
            }
        }
        int q0 = dto.getMlfqQ0() != null ? dto.getMlfqQ0() : CpuInputDto.DEFAULT_MLFQ_Q0;
        int q1 = dto.getMlfqQ1() != null ? dto.getMlfqQ1() : CpuInputDto.DEFAULT_MLFQ_Q1;
        int q2 = dto.getMlfqQ2() != null ? dto.getMlfqQ2() : CpuInputDto.DEFAULT_MLFQ_Q2;
        int boost = dto.getMlfqBoost() != null ? dto.getMlfqBoost() : CpuInputDto.DEFAULT_MLFQ_BOOST;
        // Priority algorithm validates priorityMode and per-process priority constraints
        return new CpuRequest("Priority", quantum, priorityMode, processes, q0, q1, q2, boost);
    }

    public static CpuComparisonSnapshot toCpuComparisonSnapshot(CpuCompareInputDto dto) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
        }
        if (dto == null) {
            return null;
        }
        List<ProcessTask> tasks = new java.util.ArrayList<>();
        if (dto.getProcesses() != null) {
            for (ProcessInputDto p : dto.getProcesses()) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
                }
                if (p != null) {
                    tasks.add(new ProcessTask(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
                }
            }
        }
        int quantum = dto.getQuantum() != null ? dto.getQuantum() : CpuInputDto.DEFAULT_QUANTUM;
        String priorityMode = dto.getPriorityMode() != null ? dto.getPriorityMode() : CpuInputDto.DEFAULT_PRIORITY_MODE;
        int q0 = dto.getMlfqQ0() != null ? dto.getMlfqQ0() : CpuInputDto.DEFAULT_MLFQ_Q0;
        int q1 = dto.getMlfqQ1() != null ? dto.getMlfqQ1() : CpuInputDto.DEFAULT_MLFQ_Q1;
        int q2 = dto.getMlfqQ2() != null ? dto.getMlfqQ2() : CpuInputDto.DEFAULT_MLFQ_Q2;
        int boost = dto.getMlfqBoost() != null ? dto.getMlfqBoost() : CpuInputDto.DEFAULT_MLFQ_BOOST;
        return CpuComparisonSnapshot.fromProcesses(tasks, quantum, priorityMode, q0, q1, q2, boost);
    }

    public static List<FieldDiagnosticDto> toFieldDiagnostics(List<InputDiagnostic> diagnostics) {
        if (Thread.currentThread().isInterrupted()) {
            throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
        }
        if (diagnostics == null || diagnostics.isEmpty()) {
            return Collections.emptyList();
        }
        List<FieldDiagnosticDto> list = new java.util.ArrayList<>(diagnostics.size());
        for (InputDiagnostic d : diagnostics) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.util.concurrent.CancellationException("Mapping cancelled: thread interrupted");
            }
            String field = d.location() != null ? d.location() : "";
            String severity = d.severity() != null ? d.severity().name() : "ERROR";
            String msg = (d.title() != null && !d.title().isBlank())
                    ? d.title() + ": " + d.message()
                    : d.message();
            list.add(new FieldDiagnosticDto(field, severity, msg));
        }
        return list;
    }
}
