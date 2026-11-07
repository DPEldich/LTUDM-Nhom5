package com.algorithmstudio.protocol.util;

/**
 * Utility to mask email addresses for private display on UI / logs.
 * Example: test.user@gmail.com -> t***r@gmail.com
 */
public final class EmailMasker {

    private EmailMasker() {}

    public static String mask(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        String trimmed = email.trim();
        int atIdx = trimmed.indexOf('@');
        if (atIdx <= 0 || atIdx == trimmed.length() - 1) {
            return "***";
        }
        String local = trimmed.substring(0, atIdx);
        String domain = trimmed.substring(atIdx);

        if (local.length() <= 2) {
            return local.charAt(0) + "***" + domain;
        } else {
            return local.charAt(0) + "***" + local.charAt(local.length() - 1) + domain;
        }
    }
}
