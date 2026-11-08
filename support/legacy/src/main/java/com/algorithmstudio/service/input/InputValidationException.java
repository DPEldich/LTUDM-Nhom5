package com.algorithmstudio.service.input;

/** Source syntax is readable, but required fields or domain values are invalid. */
public final class InputValidationException extends IllegalArgumentException {
    public InputValidationException(String message) { super(message); }
}
