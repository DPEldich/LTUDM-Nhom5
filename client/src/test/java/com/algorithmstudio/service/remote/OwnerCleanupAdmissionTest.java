package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerCleanupAdmissionTest {
    @Test void cleanupSaturationRejectsNewTransportAndEventuallyClosesEveryLease() throws Exception {
        var field = ClientSessionCoordinator.class.getDeclaredField("DEDICATED_CLEANUP_EXECUTOR");
        field.setAccessible(true);
        ThreadPoolExecutor cleanup = (ThreadPoolExecutor) field.get(null);
        assertTrue(cleanup.getQueue().remainingCapacity() < Integer.MAX_VALUE,
                "Detached transport cleanup must have a finite queue");
        CountDownLatch entered = new CountDownLatch(2), release = new CountDownLatch(1);
        List<ClientSessionCoordinator> sessions = new ArrayList<>();
        List<CompletableFuture<Void>> closed = new ArrayList<>();
        Method create = ClientSessionCoordinator.class.getDeclaredMethod("getOrCreateTransportUnderLock");
        Method close = ClientSessionCoordinator.class.getDeclaredMethod("closeTransportSafely", ClientAsyncTransport.class);
        create.setAccessible(true); close.setAccessible(true);
        var config = ClientTransportConfig.of("127.0.0.1", 1, "0".repeat(64));
        try {
            for (int i = 0; i < 2; i++) cleanup.execute(() -> {
                entered.countDown();
                try { release.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            for (int i = 0; i < 32; i++) {
                var session = new ClientSessionCoordinator(config);
                sessions.add(session);
                var transport = (ClientAsyncTransport) create.invoke(session);
                @SuppressWarnings("unchecked") var future = (CompletableFuture<Void>) close.invoke(session, transport);
                closed.add(future);
            }
            assertEquals(32, cleanup.getQueue().size());
            var rejected = new ClientSessionCoordinator(config);
            sessions.add(rejected);
            var ticket = rejected.loginWithTicket("capacity-test", "unused-password");
            assertThrows(ExecutionException.class, () -> ticket.future().get(1, TimeUnit.SECONDS));
            assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, rejected.getSessionState());
            assertTrue(closed.stream().noneMatch(CompletableFuture::isDone),
                    "Close futures must wait for actual transport cleanup");
        } finally {
            release.countDown();
            for (var future : closed) future.get(5, TimeUnit.SECONDS);
            for (var session : sessions) session.close();
        }
        assertEquals(0, cleanup.getQueue().size());
    }
}
