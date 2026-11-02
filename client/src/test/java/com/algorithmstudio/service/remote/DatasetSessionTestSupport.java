package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.util.AppState;
import java.util.concurrent.atomic.AtomicLong;

/** Session changes for deterministic unit tests; integration tests use the real login/transport. */
public final class DatasetSessionTestSupport {
    private DatasetSessionTestSupport() {}

    public static void authenticate(String userId) {
        try {
            ClientSessionCoordinator session = ClientSessionCoordinator.getInstance();
            var profileField = ClientSessionCoordinator.class.getDeclaredField("currentProfile");
            var stateField = ClientSessionCoordinator.class.getDeclaredField("state");
            var generationField = ClientSessionCoordinator.class.getDeclaredField("sessionGeneration");
            profileField.setAccessible(true);
            stateField.setAccessible(true);
            generationField.setAccessible(true);
            PublicProfileDto profile = userId == null ? null : new PublicProfileDto(userId, "test-user", "Test User", "Nam", null);
            profileField.set(session, profile);
            stateField.set(session, profile == null ? ClientSessionCoordinator.SessionState.DISCONNECTED
                    : ClientSessionCoordinator.SessionState.AUTHENTICATED);
            ((AtomicLong) generationField.get(session)).incrementAndGet();
            AppState.getInstance().setCurrentProfile(profile);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }
}
