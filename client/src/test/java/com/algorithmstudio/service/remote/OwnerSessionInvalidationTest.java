package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.util.AppState;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OwnerSessionInvalidationTest {
    private ClientSessionCoordinator isolatedCoordinator() throws Exception {
        var constructor = ClientSessionCoordinator.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    @Test void endpointChangeClearsPublicProfileAndApplicationLoginState() throws Exception {
        try (var coordinator = isolatedCoordinator()) {
            // Seed session state only; no socket, credential or database required for invalidation.
            var profile = new PublicProfileDto("owner-test-id", "owner_test", "Owner Test", null, null);
            var field = ClientSessionCoordinator.class.getDeclaredField("currentProfile");
            field.setAccessible(true);
            field.set(coordinator, profile);
            AppState.getInstance().setCurrentProfile(profile);
            coordinator.configure(coordinator.getConfig());
            assertNull(coordinator.getCurrentProfile(), "Endpoint change must discard previous principal");
            assertFalse(AppState.getInstance().isLoggedIn(), "UI must not retain a stale logged-in user");
        }
    }

    @Test void endpointChangeAdvancesEpochEvenWithoutAnAttachedTransport() throws Exception {
        try (var coordinator = isolatedCoordinator()) {
            long previous = coordinator.getGeneration();
            coordinator.configure(coordinator.getConfig());
            assertTrue(coordinator.getGeneration() > previous, "Configuration change invalidates prior callbacks");
        }
    }
}
