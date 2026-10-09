package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.DatasetsController;
import com.algorithmstudio.protocol.dto.dataset.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import org.junit.jupiter.api.Test;
import java.lang.reflect.*;
import java.util.Map;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Controlled network seam: proves the actual save action leaves FX responsive. */
class OwnerDatasetDialogTest {
    @Test void pendingSaveDoesNotBlockFxAndNavigationCancelsIt() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        CompletableFuture<DatasetDetailDto> pending = new CompletableFuture<>();
        CountDownLatch sent = new CountDownLatch(1);
        RemoteDatasetClient remote = new RemoteDatasetClient() {
            @Override public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto request) {
                sent.countDown();
                return pending;
            }
        };
        DatasetsController controller = new DatasetsController(remote);
        controller.setViewActiveForTesting(true);
        Method show = DatasetsController.class.getDeclaredMethod("showSaveDatasetDialog", String.class, String.class, Map.class);
        show.setAccessible(true);
        Field dialogField = DatasetsController.class.getDeclaredField("activeDialog");
        dialogField.setAccessible(true);
        CompletableFuture<Void> dialogEnded = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { show.invoke(controller, "CPU", "[]", Map.of()); dialogEnded.complete(null); }
            catch (Throwable e) { dialogEnded.completeExceptionally(e); }
        });
        CompletableFuture<Void> clicked = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Dialog<?> dialog = (Dialog<?>) dialogField.get(controller);
                TextField name = (TextField) dialog.getDialogPane().lookupAll(".text-field").iterator().next();
                name.setText("Pending dataset");
                ButtonType save = dialog.getDialogPane().getButtonTypes().get(0);
                ((Button) dialog.getDialogPane().lookupButton(save)).fire();
                clicked.complete(null);
            } catch (Throwable e) { clicked.completeExceptionally(e); }
        });
        try {
            assertTrue(sent.await(5, TimeUnit.SECONDS));
            clicked.get(2, TimeUnit.SECONDS);
            CompletableFuture<Void> sentinel = new CompletableFuture<>();
            Platform.runLater(() -> sentinel.complete(null));
            sentinel.get(2, TimeUnit.SECONDS);
            assertFalse(pending.isDone(), "Network response remains held while FX processes events");
        } finally {
            CompletableFuture<Void> cleanup = new CompletableFuture<>();
            Platform.runLater(() -> {
                try { controller.onNavigatedFrom(); controller.dispose(); cleanup.complete(null); }
                catch (Throwable e) { cleanup.completeExceptionally(e); }
            });
            cleanup.get(5, TimeUnit.SECONDS);
            dialogEnded.get(5, TimeUnit.SECONDS);
        }
        assertTrue(pending.isCancelled(), "Navigation cancels original pending save future");
    }
}
