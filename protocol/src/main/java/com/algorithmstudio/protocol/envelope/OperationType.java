package com.algorithmstudio.protocol.envelope;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Operations supported by AlgoVisual Protocol v1 (PROTOCOL_V1 §7 and OPERATION_SCHEMAS).
 */
public enum OperationType {
    PING(false),
    AUTH_REGISTER(false),
    AUTH_LOGIN(false),
    AUTH_ME(true),
    AUTH_LOGOUT(true),
    PROFILE_UPDATE(true),
    PASSWORD_CHANGE(true),
    PASSWORD_VERIFY(true),
    GRAPH_VALIDATE(false),
    CPU_VALIDATE(false),
    GRAPH_SOLVE(false),
    CPU_SCHEDULE(false),
    CPU_COMPARE(true),
    GRAPH_TRACE(true),
    CPU_TRACE(true),
    DATASET_LIST(false),
    DATASET_GET(true),
    DATASET_LOAD(true),
    DATASET_CREATE(true),
    DATASET_UPDATE(true),
    DATASET_DELETE(true),
    DATASET_SET_VISIBILITY(true),
    DATASET_SET_STAR(true),
    EMAIL_LINK_SEND(true),
    EMAIL_LINK_VERIFY(true),
    PASSWORD_CHANGE_OTP_SEND(true),
    PASSWORD_CHANGE_OTP_VERIFY(true),
    ACCOUNT_USAGE_STATS(true);

    private final boolean requiresPrincipal;

    OperationType(boolean requiresPrincipal) {
        this.requiresPrincipal = requiresPrincipal;
    }

    /**
     * Whether this operation requires an authenticated principal.
     * Unauthenticated/Trial allowed operations: PING, AUTH_REGISTER, AUTH_LOGIN,
     * GRAPH_VALIDATE, CPU_VALIDATE, GRAPH_SOLVE, CPU_SCHEDULE, DATASET_LIST.
     * All remaining operations require an authenticated principal.
     */
    public boolean isRequiresPrincipal() {
        return requiresPrincipal;
    }

    private static final Set<String> ALL_NAMES;

    static {
        Set<String> set = new HashSet<>();
        for (OperationType op : values()) {
            set.add(op.name());
        }
        ALL_NAMES = Collections.unmodifiableSet(set);
    }

    public static boolean isValidOperation(String name) {
        return name != null && ALL_NAMES.contains(name.trim());
    }

    public static OperationType fromString(String name) {
        if (name == null) {
            return null;
        }
        try {
            return OperationType.valueOf(name.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
