package com.algorithmstudio.server;

import com.algorithmstudio.server.connection.RequestLifecycle;
import org.junit.jupiter.api.Test;
import java.util.concurrent.FutureTask;
import static org.junit.jupiter.api.Assertions.*;

class OwnerRequestLifecycleTest {
    @Test void disconnectedRequestCannotClaimResponse() {
        RequestLifecycle rpc = new RequestLifecycle("owner", 1, Long.MAX_VALUE);
        rpc.cancel();
        assertFalse(rpc.tryBeginTerminalResponse(), "A disconnected request cannot win response delivery");
    }

    @Test void cleanupCannotHideInstalledTaskFromDisconnectCancellation() {
        RequestLifecycle rpc = new RequestLifecycle("owner", 1, Long.MAX_VALUE);
        FutureTask<Void> pending = new FutureTask<>(() -> null);
        rpc.setComputeFuture(pending);
        rpc.cleanup();
        rpc.cancel();
        assertTrue(pending.isCancelled(), "Cleanup must terminalize or retain the task until cancellation");
    }
}
