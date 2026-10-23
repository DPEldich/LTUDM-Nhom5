package com.algorithmstudio.service.input;

import java.util.Objects;

/**
 * Detailed diagnostic item for Graph Console input (INPUT-CONSOLE-01).
 * Carries exact line numbers, character boundaries, duplicate cross-references,
 * and sidebar target associations.
 */
public record ConsoleDiagnostic(
        Severity severity,
        String title,
        String message,
        int lineNumber,        // 1-based line number, or -1 if not line-specific
        int startChar,         // 0-based character start in raw text, or -1
        int endChar,           // 0-based character end in raw text, or -1
        int relatedLineNumber, // 1-based original line number (e.g. for duplicate edge), or -1
        String fieldTarget     // "source", "destination", or null
) {
    public enum Severity {
        PARSE_ERROR,
        ERROR,
        WARNING,
        INCOMPLETE
    }

    public ConsoleDiagnostic {
        Objects.requireNonNull(severity, "severity must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(message, "message must not be null");
    }

    public static ConsoleDiagnostic error(String title, String message, int lineNumber, int startChar, int endChar) {
        return new ConsoleDiagnostic(Severity.ERROR, title, message, lineNumber, startChar, endChar, -1, null);
    }

    public static ConsoleDiagnostic parseError(String title, String message, int lineNumber, int startChar, int endChar) {
        return new ConsoleDiagnostic(Severity.PARSE_ERROR, title, message, lineNumber, startChar, endChar, -1, null);
    }

    public static ConsoleDiagnostic warning(String title, String message, int lineNumber, int startChar, int endChar) {
        return new ConsoleDiagnostic(Severity.WARNING, title, message, lineNumber, startChar, endChar, -1, null);
    }

    public static ConsoleDiagnostic incomplete(String title, String message, int lineNumber, int startChar, int endChar) {
        return new ConsoleDiagnostic(Severity.INCOMPLETE, title, message, lineNumber, startChar, endChar, -1, null);
    }

    public static ConsoleDiagnostic duplicateError(String title, String message, int lineNumber, int startChar, int endChar, int relatedLineNumber) {
        return new ConsoleDiagnostic(Severity.ERROR, title, message, lineNumber, startChar, endChar, relatedLineNumber, null);
    }

    public static ConsoleDiagnostic sidebarError(String title, String message, String fieldTarget) {
        return new ConsoleDiagnostic(Severity.ERROR, title, message, -1, -1, -1, -1, fieldTarget);
    }

    public InputDiagnostic toInputDiagnostic() {
        InputDiagnostic.Severity sev = switch (severity) {
            case PARSE_ERROR -> InputDiagnostic.Severity.PARSE_ERROR;
            case WARNING -> InputDiagnostic.Severity.WARNING;
            case ERROR, INCOMPLETE -> InputDiagnostic.Severity.ERROR;
        };
        StringBuilder loc = new StringBuilder();
        if (lineNumber > 0) {
            loc.append("Dòng ").append(lineNumber);
            if (relatedLineNumber > 0) {
                loc.append(" (gốc: Dòng ").append(relatedLineNumber).append(")");
            }
        } else if (fieldTarget != null && !fieldTarget.isBlank()) {
            String targetLower = fieldTarget.toLowerCase(java.util.Locale.ROOT);
            if (targetLower.contains("source") || targetLower.contains("nguồn")) {
                loc.append("Nguồn thanh bên");
            } else if (targetLower.contains("dest") || targetLower.contains("đích")) {
                loc.append("Đích thanh bên");
            } else {
                loc.append("Thanh bên (").append(fieldTarget).append(")");
            }
        } else {
            loc.append("Console");
        }
        return new InputDiagnostic(sev, title, message, loc.toString());
    }

    public String display() {
        String label = switch (severity) {
            case PARSE_ERROR -> "Lỗi cú pháp";
            case ERROR -> "Lỗi dữ liệu";
            case WARNING -> "Cảnh báo";
            case INCOMPLETE -> "Đang nhập";
        };
        StringBuilder sb = new StringBuilder(label).append(" • ").append(title).append("\n").append(message);
        if (lineNumber > 0) {
            sb.append("\nVị trí: Dòng ").append(lineNumber);
            if (relatedLineNumber > 0) {
                sb.append(" (khai báo ban đầu tại dòng ").append(relatedLineNumber).append(")");
            }
        } else if (fieldTarget != null) {
            sb.append("\nVị trí: Tham số thanh bên (").append(fieldTarget).append(")");
        }
        return sb.toString();
    }
}
