package com.algorithmstudio.service.input;

public record InputDiagnostic(Severity severity, String title, String message, String location) {
    public enum Severity { PARSE_ERROR, ERROR, WARNING }
    public String display() {
        String label = switch (severity) { case PARSE_ERROR -> "Lỗi cú pháp"; case ERROR -> "Lỗi dữ liệu"; case WARNING -> "Cảnh báo"; };
        return label + " • " + title + "\n" + message + (location == null || location.isBlank() ? "" : "\nVị trí: " + location);
    }
}
