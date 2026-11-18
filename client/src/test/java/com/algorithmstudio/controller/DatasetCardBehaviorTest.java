package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSetStarResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.TrialLockHelper;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused UI acceptance test for DATASET-CARDS-20261118:
 * - Card tiers, 40px square avatar, author initials, typography, rich tooltip.
 * - Top Right Nạp, Sửa, Xóa buttons (No Thu hồi / Chia sẻ).
 * - Bottom Left usage count + Star button.
 * - Bottom Right two-state sliding segmented choice ('Công khai' / 'Riêng tư') for owners.
 * - Read-only visibility labels for non-owners and system seeds.
 * - Selector no-op on already-selected option, confirmation cancel, pending disable, success/error, session guards.
 * - Sliding transition and authoritative position update.
 * - Synchronous failure handling.
 * - Trial mode affordances, keyboard and adaptive narrow layout.
 */
public class DatasetCardBehaviorTest {

    private final List<ControllerFixture> fixtures = new ArrayList<>();

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        runFx(() -> {
            for (ControllerFixture f : fixtures) {
                f.controller.dispose();
            }
            fixtures.clear();
            TrialLockHelper.closeActiveDialog();
            AppState.getInstance().setCurrentUser(null);
            AppState.getInstance().exitToLogin();
        });
    }

    private static void runFx(Runnable action) throws Exception {
        CompletableFuture<Void> cf = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                cf.complete(null);
            } catch (Throwable t) {
                cf.completeExceptionally(t);
            }
        });
        cf.get(10, TimeUnit.SECONDS);
    }

    private static class StubDatasetClient extends RemoteDatasetClient {
        final List<DatasetSummaryDto> items = new ArrayList<>();
        final AtomicInteger setVisibilityCallCount = new AtomicInteger(0);
        volatile String lastVisibilityRequested = null;
        volatile CompletableFuture<DatasetSummaryDto> pendingVisibilityFuture = null;
        volatile boolean failVisibility = false;
        volatile boolean syncFailVisibility = false;

        StubDatasetClient(List<DatasetSummaryDto> initial) {
            this.items.addAll(initial);
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            int pageSize = request.getPageSize() > 0 ? request.getPageSize() : DatasetsController.PAGE_SIZE;
            int page = request.getPage() > 0 ? request.getPage() : 1;
            List<DatasetSummaryDto> subList = items.stream()
                    .skip((long) (page - 1) * pageSize)
                    .limit(pageSize)
                    .toList();
            return CompletableFuture.completedFuture(new DatasetListResponseDto(new ArrayList<>(subList), items.size(), page, pageSize));
        }

        @Override
        public CompletableFuture<DatasetSummaryDto> setVisibilityAsync(String datasetId, int version, String visibility) {
            setVisibilityCallCount.incrementAndGet();
            lastVisibilityRequested = visibility;
            if (syncFailVisibility) {
                throw new RuntimeException("Simulated synchronous network failure");
            }
            if (failVisibility) {
                CompletableFuture<DatasetSummaryDto> err = new CompletableFuture<>();
                err.completeExceptionally(new RuntimeException("Simulated server permission error"));
                return err;
            }
            if (pendingVisibilityFuture != null) {
                return pendingVisibilityFuture;
            }
            // Update item in local stub
            for (int i = 0; i < items.size(); i++) {
                DatasetSummaryDto d = items.get(i);
                if (d.getId().equals(datasetId)) {
                    DatasetSummaryDto updated = new DatasetSummaryDto(
                            d.getId(), d.getOwnerId(), d.getOwnerUsername(), d.isOwner(),
                            d.getType(), d.getTitle(), d.getDescription(), visibility,
                            d.getVersion() + 1, d.getUsageCount(), d.getCreatedAt(), d.getUpdatedAt(),
                            d.getStarCount(), d.isStarredByMe()
                    );
                    items.set(i, updated);
                    return CompletableFuture.completedFuture(updated);
                }
            }
            return CompletableFuture.completedFuture(null);
        }
    }

    private static class TestableDatasetsController extends DatasetsController {
        volatile ButtonType dialogResultToReturn = ButtonType.OK;
        final AtomicInteger dialogShownCount = new AtomicInteger(0);

        TestableDatasetsController(RemoteDatasetClient client) {
            super(client);
        }

        @Override
        <T> Optional<T> showDatasetDialog(Dialog<T> dialog) {
            dialogShownCount.incrementAndGet();
            if (dialogResultToReturn == null) {
                return Optional.empty();
            }
            @SuppressWarnings("unchecked")
            T res = (T) dialogResultToReturn;
            return Optional.of(res);
        }
    }

    private static class ControllerFixture {
        final TestableDatasetsController controller;
        final StubDatasetClient client;
        final Parent root;
        final Scene scene;

        ControllerFixture(TestableDatasetsController controller, StubDatasetClient client, Parent root, Scene scene) {
            this.controller = controller;
            this.client = client;
            this.root = root;
            this.scene = scene;
        }
    }

    private ControllerFixture createFixture(List<DatasetSummaryDto> initialItems) throws Exception {
        StubDatasetClient client = new StubDatasetClient(initialItems);
        AtomicReference<ControllerFixture> ref = new AtomicReference<>();
        runFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                TestableDatasetsController controller = new TestableDatasetsController(client);
                loader.setControllerFactory(param -> controller);
                Parent content = loader.load();
                StackPane root = new StackPane(content);
                Scene scene = new Scene(root, 1000, 700);
                scene.getStylesheets().setAll(com.algorithmstudio.util.ThemeManager.getThemeStylesheets("light"));
                controller.onNavigatedTo();
                root.applyCss();
                root.layout();
                ref.set(new ControllerFixture(controller, client, root, scene));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        ControllerFixture fixture = ref.get();
        fixtures.add(fixture);
        awaitLoaded(fixture);
        return fixture;
    }

    private static void awaitLoaded(ControllerFixture fixture) throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            runFx(() -> {});
            AtomicBoolean loaded = new AtomicBoolean();
            AtomicBoolean hasError = new AtomicBoolean();
            AtomicReference<String> errorMsg = new AtomicReference<>("");
            runFx(() -> {
                loaded.set(!fixture.controller.isLoading());
                Node errBox = fixture.root.lookup("#errorStateBox");
                if (errBox != null && errBox.isVisible()) {
                    hasError.set(true);
                    Label lbl = (Label) fixture.root.lookup("#lblErrorMessage");
                    if (lbl != null) errorMsg.set(lbl.getText());
                }
            });
            if (hasError.get()) {
                fail("DatasetsController loaded into error state: " + errorMsg.get());
            }
            if (loaded.get()) {
                AtomicBoolean hasRows = new AtomicBoolean();
                runFx(() -> hasRows.set(fixture.root.lookup(".dataset-row") != null));
                if (fixture.client.items.isEmpty() || hasRows.get()) {
                    return;
                }
            }
            Thread.sleep(20);
        }
        fail("Dataset render did not finish");
    }

    @Test
    @DisplayName("1. Owner Card: Avatar initials, typography, tooltip, Nạp/Sửa/Xóa, usage/star, segmented choice")
    void testOwnerDatasetCardStructureAndControls() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-1", "user1", "John Doe", true, "GRAPH",
                "Đồ thị Mạng lưới Giao thông", "Mô tả chi tiết giải thuật Dijkstra",
                "PUBLIC", 2, 42, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 7, true
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row, ".dataset-row must exist");

            // Top Left: Avatar
            StackPane avatar = (StackPane) row.lookup(".dataset-avatar");
            assertNotNull(avatar, "Avatar StackPane must exist");
            assertEquals(40.0, avatar.getPrefWidth(), 0.1);
            assertEquals(40.0, avatar.getPrefHeight(), 0.1);

            Label initialsLbl = (Label) avatar.lookup(".dataset-avatar-text");
            assertNotNull(initialsLbl, "Initials label must exist in avatar");
            assertEquals("JD", initialsLbl.getText(), "Initials for 'John Doe' must be 'JD'");

            // Title and Author
            Label titleLbl = (Label) row.lookup(".dataset-name");
            assertNotNull(titleLbl);
            assertEquals("Đồ thị Mạng lưới Giao thông", titleLbl.getText());
            assertNotNull(titleLbl.getTooltip(), "Title must have tooltip");
            assertTrue(titleLbl.getTooltip().getText().contains("v2"), "Tooltip must contain version");
            assertTrue(titleLbl.getTooltip().getText().contains("Mô tả chi tiết"), "Tooltip must contain description");

            Label authorLbl = (Label) row.lookup(".dataset-author");
            assertNotNull(authorLbl);
            assertEquals("John Doe", authorLbl.getText());

            // No description node rendered in row (moved to tooltip)
            assertNull(row.lookup(".dataset-description"), "No visible .dataset-description node allowed");

            // Top Right: Nạp, Sửa, Xóa (No Thu hồi / Chia sẻ)
            FlowPane actions = (FlowPane) row.lookup(".dataset-actions");
            assertNotNull(actions);
            Button btnLoad = (Button) actions.lookup(".dataset-btn-load");
            Button btnEdit = (Button) actions.lookup(".dataset-btn-edit");
            Button btnDelete = (Button) actions.lookup(".dataset-btn-delete");
            assertNotNull(btnLoad, "Nạp button must exist");
            assertNotNull(btnEdit, "Sửa button must exist for owner");
            assertNotNull(btnDelete, "Xóa button must exist for owner");
            assertNull(actions.lookup(".dataset-btn-revoke"), "Thu hồi button must NOT be in top actions");
            assertNull(actions.lookup(".dataset-btn-share"), "Chia sẻ button must NOT be in top actions");

            // Bottom Left: Usage count & Star button
            Label usageLbl = (Label) row.lookup(".dataset-usage-count");
            assertNotNull(usageLbl);
            assertEquals("42 lượt nạp", usageLbl.getText());

            Button btnStar = (Button) row.lookup(".dataset-btn-star");
            assertNotNull(btnStar);
            assertEquals("7", btnStar.getText(), "Star button must show numeric star count only");
            assertEquals(ContentDisplay.RIGHT, btnStar.getContentDisplay(), "Star button icon must be on the right");
            assertTrue(btnStar.getGraphic().getStyleClass().contains("icon-star-filled"), "Active star icon must be filled");
            assertEquals(15.0, ((Region) btnStar.getGraphic()).getPrefWidth(), 0.5, "Star icon size must be 15px");

            // Ensure scene CSS and layout are computed before inspecting layout and skins
            fixture.root.applyCss();
            fixture.root.layout();

            // Order check: Star button FIRST, then usage count
            HBox botLeft = (HBox) row.lookup(".dataset-bottom-left");
            assertNotNull(botLeft);
            int starIdx = -1;
            for (int i = 0; i < botLeft.getChildren().size(); i++) {
                Node child = botLeft.getChildren().get(i);
                if (child == btnStar || (child instanceof Parent p && p.getChildrenUnmodifiable().contains(btnStar))) {
                    starIdx = i;
                    break;
                }
            }
            int usageIdx = botLeft.getChildren().indexOf(usageLbl);
            assertTrue(starIdx >= 0, "Star button node must be found in bottom-left container");
            assertEquals(0, starIdx, "Star button must be the first child in bottom-left container");
            assertTrue(starIdx < usageIdx, "Star button must appear BEFORE usage count in bottom-left");

            // Card background type class check
            assertTrue(row.getStyleClass().contains("dataset-row-graph"), "Graph dataset card must have dataset-row-graph class");

            // Font check: numeric counters must render IBM Plex Sans Regular
            assertEquals("IBM Plex Sans", btnStar.getFont().getFamily(), "Star count must render IBM Plex Sans");
            assertTrue(btnStar.getFont().getStyle().toLowerCase().contains("regular") || btnStar.getFont().getStyle().equalsIgnoreCase("normal"),
                    "Star button font style must be Regular");

            Node graphic = usageLbl.getGraphic();
            assertNotNull(graphic, "Usage label graphic must be attached");
            Label numLbl = (Label) graphic.lookup(".dataset-usage-number");
            if (numLbl == null) {
                numLbl = (Label) usageLbl.lookup(".dataset-usage-number");
            }
            assertNotNull(numLbl, "Usage count numeric Label must exist");
            assertEquals("IBM Plex Sans", numLbl.getFont().getFamily(), "Usage count numeric part must render IBM Plex Sans");
            assertTrue(numLbl.getFont().getStyle().toLowerCase().contains("regular") || numLbl.getFont().getStyle().equalsIgnoreCase("normal"),
                    "Usage count numeric font style must be Regular");

            Label textLbl = (Label) graphic.lookup(".dataset-usage-label");
            if (textLbl == null) {
                textLbl = (Label) usageLbl.lookup(".dataset-usage-label");
            }
            assertNotNull(textLbl, "Usage count non-numeric Label must exist");
            assertEquals("lượt nạp", textLbl.getText());
            assertFalse(textLbl.getFont().getFamily().contains("Plex"), "Non-numeric usage label must keep its existing font");

            // Bottom Right: Segmented Choice
            Node seg = row.lookup(".dataset-visibility-segmented");
            assertNotNull(seg, "Owner card must have .dataset-visibility-segmented in bottom-right");
            ToggleButton btnPub = (ToggleButton) seg.lookup("#btnVisPublic");
            ToggleButton btnPriv = (ToggleButton) seg.lookup("#btnVisPrivate");
            assertNotNull(btnPub);
            assertNotNull(btnPriv);
            assertTrue(btnPub.isSelected(), "Public option must be selected for PUBLIC item");
            assertFalse(btnPriv.isSelected(), "Private option must be unselected");
            Region indicator = (Region) seg.lookup(".dataset-visibility-indicator");
            assertNotNull(indicator, "Sliding indicator must exist");
            assertEquals(2.0, indicator.getTranslateX(), 0.5, "Indicator should be at public position (2.0)");
        });
    }

    @Test
    @DisplayName("2. Non-Owner Card: Only Nạp button, read-only visibility label, no Sửa/Xóa/selector")
    void testNonOwnerDatasetCardPermissions() throws Exception {
        DatasetSummaryDto nonOwnerItem = new DatasetSummaryDto(
                "other-ds-1", "otherUser", "Alice Nguyen", false, "GRAPH",
                "Đồ thị Luồng Cực đại", "Thuật toán Ford-Fulkerson",
                "PUBLIC", 1, 10, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 3, false
        );
        ControllerFixture fixture = createFixture(List.of(nonOwnerItem));

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row);

            // Avatar initials for Alice Nguyen -> AN
            Label initialsLbl = (Label) row.lookup(".dataset-avatar-text");
            assertEquals("AN", initialsLbl.getText());

            // Top Right: Only Nạp
            FlowPane actions = (FlowPane) row.lookup(".dataset-actions");
            assertNotNull(actions.lookup(".dataset-btn-load"), "Nạp button must exist");
            assertNull(actions.lookup(".dataset-btn-edit"), "Sửa button must NOT exist for non-owner");
            assertNull(actions.lookup(".dataset-btn-delete"), "Xóa button must NOT exist for non-owner");

            // Bottom Right: Read-only label "Công khai", NO segmented control
            assertNull(row.lookup(".dataset-visibility-segmented"), "No segmented control for non-owner");
            Label visLbl = (Label) row.lookup(".dataset-visibility-label");
            assertNotNull(visLbl, "Read-only visibility label must exist");
            assertEquals("Công khai", visLbl.getText());
        });
    }

    @Test
    @DisplayName("3. System Seed Card: Initials HT, author Hệ thống, only Nạp, read-only label")
    void testSystemSeedDatasetCard() throws Exception {
        DatasetSummaryDto systemSeed = new DatasetSummaryDto(
                "sys-seed-1", null, null, false, "CPU",
                "Lập lịch CPU Chuẩn Hệ Thống", "Bộ dữ liệu tiến trình FCFS và Round Robin",
                "PUBLIC", 1, 100, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 20, false
        );
        ControllerFixture fixture = createFixture(List.of(systemSeed));

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row);

            Label initialsLbl = (Label) row.lookup(".dataset-avatar-text");
            assertEquals("HT", initialsLbl.getText(), "Fallback initials must be HT");

            Label authorLbl = (Label) row.lookup(".dataset-author");
            assertEquals("Hệ thống", authorLbl.getText());

            // Top Right: Only Nạp
            FlowPane actions = (FlowPane) row.lookup(".dataset-actions");
            assertNotNull(actions.lookup(".dataset-btn-load"));
            assertNull(actions.lookup(".dataset-btn-edit"));
            assertNull(actions.lookup(".dataset-btn-delete"));

            // Bottom Right: Read-only label "Hệ thống"
            Label visLbl = (Label) row.lookup(".dataset-visibility-label");
            assertNotNull(visLbl);
            assertEquals("Hệ thống", visLbl.getText());
        });
    }

    @Test
    @DisplayName("4. Visibility Selector: Selecting already-current option must do nothing (no confirmation/request)")
    void testVisibilitySelectorAlreadyCurrentOptionNoOp() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-2", "user1", "John", true, "CPU",
                "Lập lịch Tiến trình", "Test no-op",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            ToggleButton btnPub = (ToggleButton) row.lookup("#btnVisPublic");
            assertTrue(btnPub.isSelected());

            // Fire already-current option
            btnPub.fire();

            // Assert no dialog was shown and no network request was triggered
            assertEquals(0, fixture.controller.dialogShownCount.get(), "No dialog should be shown for current option");
            assertEquals(0, fixture.client.setVisibilityCallCount.get(), "No network call for current option");
            assertTrue(btnPub.isSelected(), "Public remains selected");
        });
    }

    @Test
    @DisplayName("5. Visibility Selector: Confirmation cancel keeps previous state without sending request")
    void testVisibilitySelectorCancelKeepsPreviousState() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-3", "user1", "John", true, "GRAPH",
                "Đồ thị Dijkstra", "Test cancel",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));
        fixture.controller.dialogResultToReturn = ButtonType.CANCEL;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            ToggleButton btnPub = (ToggleButton) row.lookup("#btnVisPublic");
            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");

            // Click private option
            btnPriv.fire();

            // Dialog was shown
            assertEquals(1, fixture.controller.dialogShownCount.get(), "Confirmation dialog must be shown");
            // No network request sent
            assertEquals(0, fixture.client.setVisibilityCallCount.get(), "Network call must not be made on Cancel");
            // Previous state kept
            assertTrue(btnPub.isSelected(), "Public remains selected after Cancel");
            assertFalse(btnPriv.isSelected(), "Private remains unselected after Cancel");
        });
    }

    @Test
    @DisplayName("6. Visibility Selector: Pending disable, sliding transition, and authoritative success")
    void testVisibilitySelectorPendingDisableAndSuccessWithAnimation() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-4", "user1", "John", true, "GRAPH",
                "Đồ thị A*", "Test success",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));
        fixture.controller.dialogResultToReturn = ButtonType.OK;

        CompletableFuture<DatasetSummaryDto> heldFuture = new CompletableFuture<>();
        fixture.client.pendingVisibilityFuture = heldFuture;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            Node seg = row.lookup(".dataset-visibility-segmented");
            Region indicator = (Region) seg.lookup(".dataset-visibility-indicator");
            assertEquals(2.0, indicator.getTranslateX(), 0.5, "Initial indicator at public (2.0)");

            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");
            btnPriv.fire();

            assertEquals(1, fixture.client.setVisibilityCallCount.get(), "Request must be sent on OK");
            assertEquals("PRIVATE", fixture.client.lastVisibilityRequested);
            assertTrue(seg.isDisabled(), "Segmented choice must be disabled while request is in-flight");
            assertEquals(2.0, indicator.getTranslateX(), 0.5, "Indicator must NOT animate to unconfirmed state");
        });

        // Complete future successfully with private state
        runFx(() -> {
            DatasetSummaryDto updated = new DatasetSummaryDto(
                    "owner-ds-4", "user1", "John", true, "GRAPH",
                    "Đồ thị A*", "Test success",
                    "PRIVATE", 2, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
            );
            fixture.client.items.set(0, updated);
            heldFuture.complete(updated);
        });

        // Allow TranslateTransition to finish and trigger fetchDatasets
        Thread.sleep(250);
        awaitLoaded(fixture);

        // Verify authoritative state refreshed and indicator position updated
        runFx(() -> {
            VBox newRow = (VBox) fixture.root.lookup(".dataset-row");
            Node newSeg = newRow.lookup(".dataset-visibility-segmented");
            assertFalse(newSeg.isDisabled(), "Control enabled after success");
            ToggleButton newBtnPriv = (ToggleButton) newSeg.lookup("#btnVisPrivate");
            assertTrue(newBtnPriv.isSelected(), "Private must now be selected authoritatively");
            ToggleButton newBtnPub = (ToggleButton) newSeg.lookup("#btnVisPublic");
            assertFalse(newBtnPub.isSelected(), "Public must now be unselected authoritatively");
            Region newIndicator = (Region) newSeg.lookup(".dataset-visibility-indicator");
            assertEquals(94.0, newIndicator.getTranslateX(), 1.0, "Indicator must be at private position (94.0)");
        });
    }

    @Test
    @DisplayName("7. Visibility Selector: Error re-enables control and restores state")
    void testVisibilitySelectorErrorHandling() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-5", "user1", "John", true, "GRAPH",
                "Đồ thị Bellman", "Test error",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));
        fixture.controller.dialogResultToReturn = ButtonType.OK;
        fixture.client.failVisibility = true;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");
            btnPriv.fire();
        });

        awaitLoaded(fixture);

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            Node seg = row.lookup(".dataset-visibility-segmented");
            assertFalse(seg.isDisabled(), "Control must be re-enabled on error");
            ToggleButton btnPub = (ToggleButton) seg.lookup("#btnVisPublic");
            assertTrue(btnPub.isSelected(), "Public remains selected after error");
            Region indicator = (Region) seg.lookup(".dataset-visibility-indicator");
            assertEquals(2.0, indicator.getTranslateX(), 0.5, "Indicator remains at 2.0");
        });
    }

    @Test
    @DisplayName("8. Visibility Selector: Synchronous failure restores selector and displays error UI")
    void testVisibilitySelectorSynchronousFailureHandling() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-sync-err", "user1", "John", true, "GRAPH",
                "Đồ thị Sync Error", "Test sync error",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));
        fixture.controller.dialogResultToReturn = ButtonType.OK;
        fixture.client.syncFailVisibility = true;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            Node seg = row.lookup(".dataset-visibility-segmented");
            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");

            // Fire toggle - triggers synchronous RuntimeException
            btnPriv.fire();

            // Assert control is restored to enabled
            assertFalse(seg.isDisabled(), "Control must not remain disabled on synchronous failure");
            ToggleButton btnPub = (ToggleButton) row.lookup("#btnVisPublic");
            assertTrue(btnPub.isSelected(), "Public option remains selected after sync failure");
            assertFalse(btnPriv.isSelected(), "Private option remains unselected after sync failure");
        });
    }

    @Test
    @DisplayName("9. Trial Mode Affordances: Sửa, Xóa, Star, visibility wrapped in trial-lock-wrapper")
    void testTrialModeAffordances() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-6", "user1", "John", true, "GRAPH",
                "Đồ thị Kruskal", "Test trial",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );

        runFx(() -> AppState.getInstance().enterTrial());
        ControllerFixture fixture = createFixture(List.of(ownerItem));

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row);

            // Sửa, Xóa, Star wrapped
            Set<Node> trialWrappers = row.lookupAll(".trial-lock-wrapper");
            assertFalse(trialWrappers.isEmpty(), "Trial lock wrappers must be present");

            // Segmented control is locked
            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");
            assertNotNull(btnPriv);
            assertTrue(btnPriv.isDisabled(), "Buttons inside trial wrapper must be disabled");

            // Clicking visibility wrapper triggers trial prompt
            for (Node wrapper : trialWrappers) {
                if (wrapper.lookup("#btnVisPrivate") != null) {
                    AtomicBoolean wasShowing = new AtomicBoolean(false);
                    Platform.runLater(() -> {
                        wasShowing.set(TrialLockHelper.isDialogShowing());
                        TrialLockHelper.closeActiveDialog();
                    });
                    wrapper.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                            true, true, true, true, true, true, true, true, true, true, null));
                    assertTrue(wasShowing.get(), "Trial prompt must show on clicking locked visibility selector");
                    break;
                }
            }
        });
    }

    @Test
    @DisplayName("10. Stale Session Guard: Visibility future completed after session epoch change is ignored")
    void testStaleSessionGuardIgnored() throws Exception {
        DatasetSummaryDto ownerItem = new DatasetSummaryDto(
                "owner-ds-7", "user1", "John", true, "GRAPH",
                "Đồ thị Prim", "Test stale",
                "PUBLIC", 1, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
        );
        ControllerFixture fixture = createFixture(List.of(ownerItem));
        fixture.controller.dialogResultToReturn = ButtonType.OK;

        CompletableFuture<DatasetSummaryDto> heldFuture = new CompletableFuture<>();
        fixture.client.pendingVisibilityFuture = heldFuture;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            ToggleButton btnPriv = (ToggleButton) row.lookup("#btnVisPrivate");
            btnPriv.fire();

            // Invalidate session generation before future completes
            ClientSessionCoordinator.getInstance().logout();
        });

        runFx(() -> {
            // Complete future after session invalidation
            DatasetSummaryDto updated = new DatasetSummaryDto(
                    "owner-ds-7", "user1", "John", true, "GRAPH",
                    "Đồ thị Prim", "Test stale",
                    "PRIVATE", 2, 5, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 2, false
            );
            heldFuture.complete(updated);
        });

        // Controller must ignore callback without crashing or corrupting state
        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row, "Controller remains healthy after stale response discard");
        });
    }

    @Test
    @DisplayName("11. Responsive Adaptive Layout: Scene coordinates and non-colliding layout at desktop vs narrow width")
    void testResponsiveAdaptiveLayoutAndCoordinates() throws Exception {
        DatasetSummaryDto longTextItem = new DatasetSummaryDto(
                "owner-ds-8", "user1", "Nguyễn Văn Người Đóng Góp Rất Dài", true, "GRAPH",
                "Tên Bộ Dữ Liệu Giải Thuật Đồ Thị Cực Kỳ Dài Với Rất Nhiều Ký Tự Để Kiểm Tra Ellipsis",
                "Mô tả chi tiết",
                "PUBLIC", 1, 100, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 5, false
        );
        ControllerFixture fixture = createFixture(List.of(longTextItem));

        // Part A: Desktop Width (1000px) -> Side-by-side layout
        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row);
            row.resize(960, 120);
            fixture.root.applyCss();
            fixture.root.layout();

            Label titleLbl = (Label) row.lookup(".dataset-name");
            assertNotNull(titleLbl);
            assertEquals("...", titleLbl.getEllipsisString());

            Label authorLbl = (Label) row.lookup(".dataset-author");
            assertNotNull(authorLbl);
            assertEquals("...", authorLbl.getEllipsisString());

            Node topLeft = row.lookup(".dataset-title-box");
            Node actions = row.lookup(".dataset-actions");
            Node botLeft = row.lookup(".dataset-bottom-left");
            Node botRight = row.lookup(".dataset-visibility-container");
            assertNotNull(topLeft);
            assertNotNull(actions);
            assertNotNull(botLeft);
            assertNotNull(botRight);

            Bounds tlBounds = topLeft.localToScene(topLeft.getBoundsInLocal());
            Bounds actBounds = actions.localToScene(actions.getBoundsInLocal());
            assertFalse(tlBounds.intersects(actBounds), "Desktop: Top Left and Actions must not intersect");

            Bounds blBounds = botLeft.localToScene(botLeft.getBoundsInLocal());
            Bounds brBounds = botRight.localToScene(botRight.getBoundsInLocal());
            assertFalse(blBounds.intersects(brBounds), "Desktop: Bottom Left and Visibility must not intersect");
        });

        // Part B: Narrow Width (460px) -> Adaptive vertical stacking
        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            row.setPrefWidth(460);
            row.setMaxWidth(460);
            row.resize(460, 240);
            fixture.root.applyCss();
            fixture.root.layout();

            Node topLeft = row.lookup(".dataset-title-box");
            Node actions = row.lookup(".dataset-actions");
            Node botLeft = row.lookup(".dataset-bottom-left");
            Node botRight = row.lookup(".dataset-visibility-container");

            Bounds tlBounds = topLeft.localToScene(topLeft.getBoundsInLocal());
            Bounds actBounds = actions.localToScene(actions.getBoundsInLocal());
            assertFalse(tlBounds.intersects(actBounds), "Narrow: Title box and Actions must not collide");

            Bounds blBounds = botLeft.localToScene(botLeft.getBoundsInLocal());
            Bounds brBounds = botRight.localToScene(botRight.getBoundsInLocal());
            assertFalse(blBounds.intersects(brBounds), "Narrow: Bottom left and Visibility must not collide");

            // Verify actual vertical stacking: Actions is positioned below TopLeft
            assertTrue(actBounds.getMinY() >= tlBounds.getMaxY() - 1.0, "Narrow: Actions should stack below Title box");
            // Visibility is positioned below BottomLeft
            assertTrue(brBounds.getMinY() >= blBounds.getMaxY() - 1.0, "Narrow: Visibility should stack below BottomLeft");
        });
    }

    @Test
    @DisplayName("12. Typography Contract: Numeric counters and pager buttons render IBM Plex Sans Regular")
    void testNumericCountersAndPagerTypography() throws Exception {
        List<DatasetSummaryDto> items = new ArrayList<>();
        for (int i = 1; i <= DatasetsController.PAGE_SIZE + 1; i++) {
            items.add(new DatasetSummaryDto(
                    "ds-page-" + i, "user1", "John", true, "GRAPH",
                    "Đồ thị trang " + i, "Mô tả " + i,
                    "PUBLIC", 1, 10 * i, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", i, false
            ));
        }
        ControllerFixture fixture = createFixture(items);

        runFx(() -> {
            fixture.root.applyCss();
            fixture.root.layout();

            // Pager verification (Page 1 selected, Page 2 unselected)
            HBox pagerNumbersBox = (HBox) fixture.root.lookup("#pagerNumbersBox");
            assertNotNull(pagerNumbersBox, "pagerNumbersBox must exist for multi-page fixture");
            List<Button> pageButtons = new ArrayList<>();
            for (Node n : pagerNumbersBox.getChildren()) {
                if (n instanceof Button b) {
                    pageButtons.add(b);
                }
            }
            assertTrue(pageButtons.size() >= 2, "There must be at least 2 page buttons");
            Button curPageBtn = pageButtons.get(0);
            Button otherPageBtn = pageButtons.get(1);

            assertTrue(curPageBtn.getStyleClass().contains("pager-current"), "Page 1 button must be selected current page");
            assertFalse(otherPageBtn.getStyleClass().contains("pager-current"), "Page 2 button must not be selected current page");

            // Verify IBM Plex Sans Regular on selected pager button
            assertEquals("IBM Plex Sans", curPageBtn.getFont().getFamily(), "Selected pager button must use IBM Plex Sans");
            assertTrue(curPageBtn.getFont().getStyle().toLowerCase().contains("regular") || curPageBtn.getFont().getStyle().equalsIgnoreCase("normal"),
                    "Selected pager button font style must be Regular");

            // Verify IBM Plex Sans Regular on non-selected pager button
            assertEquals("IBM Plex Sans", otherPageBtn.getFont().getFamily(), "Non-selected pager button must use IBM Plex Sans");
            assertTrue(otherPageBtn.getFont().getStyle().toLowerCase().contains("regular") || otherPageBtn.getFont().getStyle().equalsIgnoreCase("normal"),
                    "Non-selected pager button font style must be Regular");
        });
    }
}
