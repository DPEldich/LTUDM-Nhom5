package com.algorithmstudio;

import com.algorithmstudio.controller.LoginController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class ClientLoginFxmlSmokeTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already initialized
        }
    }

    @Test
    @DisplayName("Login FXML loads cleanly and binds LoginController")
    void testLoginFxmlLoadsSuccessfully() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Parent> rootRef = new AtomicReference<>();
        AtomicReference<Object> controllerRef = new AtomicReference<>();
        AtomicReference<Throwable> errorRef = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
                controllerRef.set(loader.getController());
            } catch (Throwable t) {
                errorRef.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS), "FXML load timeout");
        assertNull(errorRef.get(), () -> "Failed to load login.fxml: " + errorRef.get());
        assertNotNull(rootRef.get(), "Root node must not be null");
        assertNotNull(controllerRef.get(), "Controller must be instantiated");
        assertTrue(controllerRef.get() instanceof LoginController, "Controller must be LoginController");
    }

    @Test
    @DisplayName("Landing FXML loads cleanly")
    void testLandingFxmlLoadsSuccessfully() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Parent> rootRef = new AtomicReference<>();
        AtomicReference<Throwable> errorRef = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/landing.fxml"));
                Parent root = loader.load();
                rootRef.set(root);
            } catch (Throwable t) {
                errorRef.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS), "FXML load timeout");
        assertNull(errorRef.get(), () -> "Failed to load landing.fxml: " + errorRef.get());
        assertNotNull(rootRef.get(), "Landing root must not be null");
    }
}
