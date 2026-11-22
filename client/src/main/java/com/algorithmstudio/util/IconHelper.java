package com.algorithmstudio.util;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import java.util.HashMap;
import java.util.Map;

/**
 * Lucide icon loader for JavaFX.
 * Renders vector SVG paths equivalent to <i data-lucide="..."></i> in UI.html.
 */
public class IconHelper {

    private static final Map<String, String> ICON_PATHS = new HashMap<>();

    static {
        ICON_PATHS.put("award", "M12 2a6 6 0 1 0 0 12 6 6 0 0 0 0-12zm3.48 10.89L17 22l-5-3-5 3 1.52-9.11");
        ICON_PATHS.put("waypoints", "M12 2a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm7 7a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm-14 7a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm7-7l7 4m-7-4l-7 10");
        ICON_PATHS.put("house", "M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zm6 13V12h6v10");
        ICON_PATHS.put("layout-dashboard", "M3 3h7v9H3zm11 0h7v5h-7zm0 9h7v9h-7zm-11 4h7v5H3z");
        ICON_PATHS.put("blocks", "M10 22V7a1 1 0 0 0-1-1H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-5a1 1 0 0 0-1-1H2 M15 2h6a1 1 0 0 1 1 1v6a1 1 0 0 1-1 1h-6a1 1 0 0 1-1-1V3a1 1 0 0 1 1-1z");
        ICON_PATHS.put("graph-star", "m12.342 9.316 1.764-3.527 m-1.516 8.756 2.35 3.759 M13.982 12.332l4.03.447 M5.414 17.586l3.466-3.466 M9.025 9.742 5.317 5.505 M14 12a3 3 0 1 0-6 0a3 3 0 1 0 6 0z M17 4a2 2 0 1 0-4 0a2 2 0 1 0 4 0z M18 20a2 2 0 1 0-4 0a2 2 0 1 0 4 0z M22 13a2 2 0 1 0-4 0a2 2 0 1 0 4 0z M6 19a2 2 0 1 0-4 0a2 2 0 1 0 4 0z M6 4a2 2 0 1 0-4 0a2 2 0 1 0 4 0z");
        ICON_PATHS.put("cog", "M11 10.27 7 3.34 m4 10.39-4 6.93 M12 22v-2 M12 2v2 M14 12h8 m-5 8.66-1-1.73 m1-15.59-1 1.73 M2 12h2 m16.66 5-1.73-1 m1.73-9-1.73 1 M3.34 17l1.73-1 M3.34 7l1.73 1 M14 12a2 2 0 1 0-4 0a2 2 0 1 0 4 0z M20 12a8 8 0 1 0-16 0a8 8 0 1 0 16 0z");
        ICON_PATHS.put("chart-no-axes-combined", "M12 16v5 M16 14.639V21 M20 10.656V21 m2-18-8.646 8.646a.5.5 0 0 1-.708 0L9.354 8.354a.5.5 0 0 0-.707 0L2 15 M4 18.463V21 M8 14.656V21");
        ICON_PATHS.put("flame", "M12 3q1 4 4 6.5t3 5.5a1 1 0 0 1-14 0 5 5 0 0 1 1-3 1 1 0 0 0 5 0c0-2-1.5-3-1.5-5q0-2 2.5-4");
        ICON_PATHS.put("trophy", "M6 3h12v5a6 6 0 0 1-12 0V3z M12 14v4 M6 5H4.5a2.5 2.5 0 0 0 0 5H6 M18 5h1.5a2.5 2.5 0 0 1 0 5H18 M5 21h14 M8 18h8");
        ICON_PATHS.put("route", "M6 19a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm12-8a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 13V7a2 2 0 0 1 2-2h7m3 6v6a2 2 0 0 1-2 2H9");
        ICON_PATHS.put("bar-chart-3", "M3 3v18h18M18 17V9m-5 8V5m-5 12v-3");
        ICON_PATHS.put("chart-no-axes-gantt", "M8 6h10M6 12h9M11 18h7M3 3v18h18");
        ICON_PATHS.put("database", "M12 2C6.5 2 2 3.8 2 6v12c0 2.2 4.5 4 10 4s10-1.8 10-4V6c0-2.2-4.5-4-10-4zM2 12c0 2.2 4.5 4 10 4s10-1.8 10-4M2 6c0 2.2 4.5 4 10 4s10-1.8 10-4");
        ICON_PATHS.put("user-round", "M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2m8-14a4 4 0 1 0 0 8 4 4 0 0 0 0-8z");
        ICON_PATHS.put("user", "M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2m8-14a4 4 0 1 0 0 8 4 4 0 0 0 0-8z");
        ICON_PATHS.put("panel-left-close", "M3 3h18v18H3zM9 3v18m7-6l-3-3 3-3");
        ICON_PATHS.put("panel-left-open", "M3 3h18v18H3zM9 3v18m4-12l3 3-3 3");
        ICON_PATHS.put("sun", "M12 1v2m0 18v2M4.22 4.22l1.42 1.42m12.72 12.72l1.42 1.42M1 12h2m18 0h2M4.22 19.78l1.42-1.42M18.36 5.64l1.42-1.42M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10z");
        ICON_PATHS.put("moon", "M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z");
        ICON_PATHS.put("plug", "M12 22v-5M9 8V2m6 6V2m3 6v5a4 4 0 0 1-4 4h-4a4 4 0 0 1-4-4V8z");
        ICON_PATHS.put("sparkles", "M12 3l1.9 5.8a2 2 0 0 0 1.3 1.3L21 12l-5.8 1.9a2 2 0 0 0-1.3 1.3L12 21l-1.9-5.8a2 2 0 0 0-1.3-1.3L3 12l5.8-1.9a2 2 0 0 0 1.3-1.3L12 3z");
        ICON_PATHS.put("check-circle-2", "M12 22a10 10 0 1 0-10-10 10 10 0 0 0 10 10zm-3-10l2 2 4-4");
        ICON_PATHS.put("arrow-right", "M5 12h14m-7-7l7 7-7 7");
        ICON_PATHS.put("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4m4-5l5 5 5-5m-5 5V3");
        ICON_PATHS.put("upload", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4m14-7l-5-5-5 5m5-5v12");
        ICON_PATHS.put("folder-open", "M2 6a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v1H6a2 2 0 0 0-1.9 1.4L2 18V6zm20 12l-3-8H5l3 8h14z");
        ICON_PATHS.put("rotate-ccw", "M1 4v6h6M3.51 15a9 9 0 1 0 2.13-9.36L1 10");
        ICON_PATHS.put("send", "M22 2L11 13m11-11l-7 20-4-9-9-4 20-7z");
        ICON_PATHS.put("pencil", "M18 2l4 4-14 14H4v-4L18 2z");
        ICON_PATHS.put("key", "M21 2l-2 2m-7.61 7.61a5.5 5.5 0 1 1-7.778 7.778 5.5 5.5 0 0 1 7.777-7.777zm0 0L15.5 7.5m0 0l3 3L22 7l-3-3m-3.5 3.5L19 4");
        ICON_PATHS.put("settings-2", "M20 7h-9m-5 10H5m0-10h2m13 10h-2m-8-13a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm6 10a3 3 0 1 0 0 6 3 3 0 0 0 0-6z");
        ICON_PATHS.put("log-in", "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4m-5-4l5-5-5-5m5 5H3");
        ICON_PATHS.put("log-out", "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4m7 14l5-5-5-5m5 5H9");
        ICON_PATHS.put("user-plus", "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2m7.5-18a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm11.5 5v6m3-3h-6");
        ICON_PATHS.put("save", "M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2zM17 21v-8H7v8M7 3v5h8");
        ICON_PATHS.put("x", "M18 6L6 18M6 6l12 12");
        ICON_PATHS.put("circle-dot", "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 8a2 2 0 1 0 0 4 2 2 0 0 0 0-4z");
        ICON_PATHS.put("binary", "M4 10V4h4v6H4zm6 0V4h4v6h-4zm-6 10v-6h4v6H4zm6 0v-6h4v6h-4z");
        ICON_PATHS.put("list-checks", "M10 6h11m-11 6h11m-11 6h11M3 6l1.5 1.5L7 4m-4 8l1.5 1.5L7 10m-4 8l1.5 1.5L7 16");
        ICON_PATHS.put("timer", "M10 2h4m-2 12l3-3m-3-5a8 8 0 1 0 8 8 8 8 0 0 0-8-8z");
        ICON_PATHS.put("hourglass", "M5 22h14M5 2h14m-2 20v-4.172a2 2 0 0 0-.586-1.414L12 12l-4.414 4.414A2 2 0 0 0 7 17.828V22M7 2v4.172a2 2 0 0 0 .586 1.414L12 12l4.414-4.414A2 2 0 0 0 17 6.172V2");
        ICON_PATHS.put("clock-3", "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 4v6h4");
        ICON_PATHS.put("gauge", "M12 15h.01M19.07 4.93a10 10 0 0 0-14.14 0M2 12a10 10 0 0 0 20 0M12 15l3.5-3.5");
        ICON_PATHS.put("workflow", "M3 3h6v6H3zm12 12h6v6h-6zM9 6h6v9M6 9v6h9");
        ICON_PATHS.put("shield-check", "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10zm-3-10l2 2 4-4");
        ICON_PATHS.put("layers-3", "M12 2L2 7l10 5 10-5-10-5zM2 17l10 5 10-5M2 12l10 5 10-5");
        ICON_PATHS.put("file-input", "M4 22h14a2 2 0 0 0 2-2V7.5L14.5 2H6a2 2 0 0 0-2 2v4m8-6v6h6M2 15h10m-3 3l3-3-3-3");
        ICON_PATHS.put("network", "M9 2v4m6-4v4m-3 0v6M5 16v-2a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v2M3 16h4v6H3zm14 0h4v6h-4zm-7-14h4v4h-4z");
        ICON_PATHS.put("sliders-horizontal", "M21 4h-7m-4 0H3m18 8h-9m-4 0H3m18 8h-5m-4 0H3m11-18v4M8 10v4m8 4v4");
        ICON_PATHS.put("table-2", "M3 3h18v18H3zm0 6h18m-18 6h18M9 3v18m6-18v18");
        ICON_PATHS.put("plus", "M12 5v14M5 12h14");
        ICON_PATHS.put("play", "M5 3l14 9-14 9V3z");
        ICON_PATHS.put("share-2", "M18 5a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm-12 7a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm12 7a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.59 13.51l6.83 3.98M15.41 6.51l-6.82 3.98");
        ICON_PATHS.put("id-card", "M16 10h2m-2 4h2M6 14h6M2 4h20v16H2zm8 4a2 2 0 1 0-4 0 2 2 0 0 0 4 0z");
        ICON_PATHS.put("venus-and-mars", "M12 2v6m-3-3h6m2 7a5 5 0 1 1-10 0 5 5 0 0 1 10 0zm-5 5v5m-3-2h6");
        ICON_PATHS.put("calendar-days", "M19 4H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm-3-2v4M8 2v4M3 10h18");
        ICON_PATHS.put("chevron-up", "M18 15l-6-6-6 6");
        ICON_PATHS.put("chevron-down", "M6 9l6 6 6-6");
        ICON_PATHS.put("mail-check", "M22 13V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v12c0 1.1.9 2 2 2h9m9-11l-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7m14 12l2 2 4-4");
        ICON_PATHS.put("circle-dashed", "M10.1 2.18a9.93 9.93 0 0 1 3.8 0m3.7 1.53a10.02 10.02 0 0 1 2.69 2.7m1.53 3.69a9.93 9.93 0 0 1 0 3.8m-1.53 3.7a10.02 10.02 0 0 1-2.7 2.69m-3.69 1.53a9.93 9.93 0 0 1-3.8 0m-3.7-1.53a10.02 10.02 0 0 1-2.69-2.7m-1.53-3.69a9.93 9.93 0 0 1 0-3.8m1.53-3.7a10.02 10.02 0 0 1 2.7-2.69");
        ICON_PATHS.put("info", "M12 16v-4m0-4h.01M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z");
        ICON_PATHS.put("mouse-pointer-2", "M3 3l7.07 16.97 2.51-7.39 7.39-2.51L3 3z");
        ICON_PATHS.put("server", "M2 4h20v6H2zm0 10h20v6H2zM6 7h.01M6 17h.01");
        ICON_PATHS.put("cpu", "M4 4h16v16H4zm5 5h6v6H9zm0-8v3m6-3v3m-6 16v3m6-3v3m5-14h3m-3 5h3M1 9h3m-3 5h3");
        ICON_PATHS.put("repeat-2", "M2 9h16a4 4 0 0 1 4 4v1m-4-8l4 4-4 4m4 6H6a4 4 0 0 1-4-4v-1m4 8l-4-4 4-4");
        ICON_PATHS.put("monitor", "M2 3h20v14H2zm6 18h8m-4-4v4");
        ICON_PATHS.put("presentation", "M2 3h20m-1 0v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V3m4 18l5-5 5 5");
        ICON_PATHS.put("panel-top", "M3 3h18v18H3zm0 6h18");
        ICON_PATHS.put("circle-play", "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm-2 13V9l6 3-6 3z");
        ICON_PATHS.put("flag", "M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1zm0 7v-7");
        ICON_PATHS.put("eye", "M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7z M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z");
        ICON_PATHS.put("eye-off", "M9.88 9.88a3 3 0 1 0 4.24 4.24M10.73 5.08A10.43 10.43 0 0 1 12 5c7 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68M6.61 6.61A13.526 13.526 0 0 0 2 12s3 7 10 7a9.74 9.74 0 0 0 5.39-1.61M2 2l20 20");
        ICON_PATHS.put("trash-2", "M3 6h18m-2 0v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2m-6 5v6m4-6v6");
        ICON_PATHS.put("link-2", "M9 17H7A5 5 0 0 1 7 7h2m6 10h2a5 5 0 0 0 0-10h-2m-7 5h8");
        ICON_PATHS.put("link-2-off", "M9 17H7A5 5 0 0 1 7 7m8 0h2a5 5 0 0 1 4 8m-9-3h6M2 2l20 20");
        ICON_PATHS.put("chevron-left", "M15 18l-6-6 6-6");
        ICON_PATHS.put("chevron-right", "M9 18l6-6-6-6");
        ICON_PATHS.put("alert-circle", "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 6v4m0 4h.01");
        ICON_PATHS.put("search", "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16zm10 2l-4.35-4.35");
        ICON_PATHS.put("compass", "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm4.24 5.76l-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12z");
        ICON_PATHS.put("list-ordered", "M10 6h11m-11 6h11m-11 6h11M4 6h1v4m-1 0h2m0 8H4c0-1 2-2 2-3s-1-1.5-2-1");
        ICON_PATHS.put("layers", "M12 2L2 7l10 5 10-5-10-5zM2 17l10 5 10-5M2 12l10 5 10-5");
        ICON_PATHS.put("star", "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z");
    }

    /**
     * Creates a JavaFX Node displaying a Lucide vector icon.
     *
     * @param name Name of icon matching data-lucide="..."
     * @param size Dimension in pixels (width & height)
     * @return Node styled with default icon classes
     */
    public static Node createIcon(String name, double size) {
        return createIcon(name, size, "icon");
    }

    /**
     * Creates a JavaFX Node displaying a Lucide vector icon with custom CSS class.
     *
     * @param name Name of icon
     * @param size Dimension in pixels
     * @param styleClass CSS style class
     * @return Configured Node
     */
    public static Node createIcon(String name, double size, String styleClass) {
        String pathData = ICON_PATHS.getOrDefault(name.toLowerCase(), ICON_PATHS.get("circle-dot"));

        SVGPath path = new SVGPath();
        path.setContent(pathData);
        path.setStrokeLineCap(StrokeLineCap.ROUND);
        path.setStrokeLineJoin(StrokeLineJoin.ROUND);
        path.getStyleClass().add("icon-svg");

        // Lucide icons are defined on a 24x24 coordinate grid
        double scale = size / 24.0;
        path.setScaleX(scale);
        path.setScaleY(scale);

        StackPane container = new StackPane(path);
        container.setPrefSize(size, size);
        container.setMinSize(size, size);
        container.setMaxSize(size, size);
        container.setAlignment(Pos.CENTER);
        if (styleClass != null && !styleClass.isBlank()) {
            container.getStyleClass().add(styleClass);
        }

        return container;
    }

    private static class TwoToneDef {
        public final String primaryPath;
        public final String secondaryPath;
        public final String detailPath;
        public final String specificClass;

        public TwoToneDef(String primaryPath, String secondaryPath, String detailPath, String specificClass) {
            this.primaryPath = primaryPath;
            this.secondaryPath = secondaryPath;
            this.detailPath = detailPath;
            this.specificClass = specificClass;
        }

        public TwoToneDef(String primaryPath, String secondaryPath, String specificClass) {
            this(primaryPath, secondaryPath, null, specificClass);
        }
    }

    private static final Map<String, TwoToneDef> TWO_TONE_ICONS = new HashMap<>();

    static {
        // 1. Sidebar Cống hiến: violet/blue trophy
        TwoToneDef navTrophy = new TwoToneDef(
                "M6 3h12v5a6 6 0 0 1-12 0V3z M12 14v4",
                "M6 5H4.5a2.5 2.5 0 0 0 0 5H6 M18 5h1.5a2.5 2.5 0 0 1 0 5H18 M5 21h14 M8 18h8",
                "nav-icon-contributions"
        );
        TWO_TONE_ICONS.put("nav-contributions", navTrophy);
        TWO_TONE_ICONS.put("trophy-nav", navTrophy);

        // 2. Main page header: golden/orange trophy with small star detail
        TwoToneDef headerTrophy = new TwoToneDef(
                "M6 3h12v5a6 6 0 0 1-12 0V3z",
                "M6 5H4.5a2.5 2.5 0 0 0 0 5H6 M18 5h1.5a2.5 2.5 0 0 1 0 5H18 M12 14v4 M5 21h14 M8 18h8",
                "M12 4.5l.8 1.6 1.8.3-1.3 1.3.3 1.8-1.6-.8-1.6.8.3-1.8-1.3-1.3 1.8-.3z",
                "contributions-header-trophy"
        );
        TWO_TONE_ICONS.put("trophy-header", headerTrophy);
        TWO_TONE_ICONS.put("header-award", headerTrophy);
        TWO_TONE_ICONS.put("award-header", headerTrophy);

        // 3. Được star nhiều nhất: filled gold/yellow star
        TwoToneDef cardStar = new TwoToneDef(
                "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z",
                "M12 2l3.09 6.26L22 9.27l-5 4.87L12 12V2z",
                "contributions-card-star-icon"
        );
        TWO_TONE_ICONS.put("top-star", cardStar);
        TWO_TONE_ICONS.put("star-card", cardStar);
        TWO_TONE_ICONS.put("star", cardStar);

        // 4. Được dùng nhiều nhất: blue/teal ascending bar chart
        TwoToneDef cardUsage = new TwoToneDef(
                "M16 20V4.5a1.5 1.5 0 0 1 1.5-1.5h1a1.5 1.5 0 0 1 1.5 1.5V20 M2 20h20",
                "M4 20V14.5a1.5 1.5 0 0 1 1.5-1.5h1a1.5 1.5 0 0 1 1.5 1.5V20 M10 20V9.5a1.5 1.5 0 0 1 1.5-1.5h1a1.5 1.5 0 0 1 1.5 1.5V20",
                "contributions-card-usage-icon"
        );
        TWO_TONE_ICONS.put("top-usage", cardUsage);
        TWO_TONE_ICONS.put("usage-chart", cardUsage);
        TWO_TONE_ICONS.put("bar-chart", cardUsage);

        // 5. All refresh buttons: blue circular two-arrow refresh
        TwoToneDef refreshIcon = new TwoToneDef(
                "M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8 M3 3v5h5",
                "M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16 M21 21v-5h-5",
                "contributions-refresh-icon"
        );
        TWO_TONE_ICONS.put("refresh", refreshIcon);
        TWO_TONE_ICONS.put("refresh-cw", refreshIcon);
        TWO_TONE_ICONS.put("rotate-ccw", refreshIcon);

        // 6. Each row star: small filled warm yellow star
        TwoToneDef rowStar = new TwoToneDef(
                "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z",
                null,
                "row-cell-star-icon"
        );
        TWO_TONE_ICONS.put("star-row", rowStar);

        // 7. Error icons: orange/red warning
        TwoToneDef errorIcon = new TwoToneDef(
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z",
                "M12 7v7 M12 17h.01",
                "contributions-error-icon"
        );
        TWO_TONE_ICONS.put("error", errorIcon);
        TWO_TONE_ICONS.put("alert-circle", errorIcon);
        TWO_TONE_ICONS.put("warning", errorIcon);

        // 8. Empty dataset icons: muted lavender database
        TwoToneDef emptyDb = new TwoToneDef(
                "M2 6v12c0 2.2 4.5 4 10 4s10-1.8 10-4V6 M2 12c0 2.2 4.5 4 10 4s10-1.8 10-4 M2 18c0 2.2 4.5 4 10 4s10-1.8 10-4",
                "M12 2C6.5 2 2 3.8 2 6s4.5 4 10 4 10-1.8 10-4-4.5-4-10-4z",
                "contributions-empty-icon"
        );
        TWO_TONE_ICONS.put("empty-database", emptyDb);
        TWO_TONE_ICONS.put("database", emptyDb);
    }

    /**
     * Creates an opt-in colored two-tone vector icon.
     * Existing createIcon() remains completely untouched for standard Lucide icons.
     *
     * @param name Name of colored icon
     * @param size Dimension in pixels
     * @return Styled two-tone icon Node
     */
    public static Node createColoredIcon(String name, double size) {
        return createColoredIcon(name, size, null);
    }

    /**
     * Creates an opt-in colored two-tone vector icon with an optional extra style class.
     *
     * @param name Name of colored icon
     * @param size Dimension in pixels
     * @param styleClass Optional CSS style class to add to container
     * @return Styled two-tone icon Node
     */
    public static Node createColoredIcon(String name, double size, String styleClass) {
        TwoToneDef def = TWO_TONE_ICONS.get(name.toLowerCase());
        if (def == null) {
            return createIcon(name, size, styleClass);
        }

        Group group = new Group();

        // 24x24 bounds guide to maintain exact registration across layers
        SVGPath boundsGuide = new SVGPath();
        boundsGuide.setContent("M0 0h24v24H0z");
        boundsGuide.setFill(javafx.scene.paint.Color.TRANSPARENT);
        boundsGuide.setStroke(javafx.scene.paint.Color.TRANSPARENT);
        boundsGuide.getStyleClass().add("icon-bounds-guide");
        boundsGuide.setMouseTransparent(true);
        group.getChildren().add(boundsGuide);

        if (def.primaryPath != null) {
            SVGPath p1 = new SVGPath();
            p1.setContent(def.primaryPath);
            p1.setStrokeLineCap(StrokeLineCap.ROUND);
            p1.setStrokeLineJoin(StrokeLineJoin.ROUND);
            p1.getStyleClass().addAll("icon-two-tone-primary", "icon-path-primary");
            group.getChildren().add(p1);
        }

        if (def.secondaryPath != null) {
            SVGPath p2 = new SVGPath();
            p2.setContent(def.secondaryPath);
            p2.setStrokeLineCap(StrokeLineCap.ROUND);
            p2.setStrokeLineJoin(StrokeLineJoin.ROUND);
            p2.getStyleClass().addAll("icon-two-tone-secondary", "icon-path-secondary");
            group.getChildren().add(p2);
        }

        if (def.detailPath != null) {
            SVGPath p3 = new SVGPath();
            p3.setContent(def.detailPath);
            p3.setStrokeLineCap(StrokeLineCap.ROUND);
            p3.setStrokeLineJoin(StrokeLineJoin.ROUND);
            p3.getStyleClass().addAll("icon-two-tone-detail", "icon-path-detail");
            group.getChildren().add(p3);
        }

        double scale = size / 24.0;
        group.setScaleX(scale);
        group.setScaleY(scale);

        StackPane container = new StackPane(group);
        container.setPrefSize(size, size);
        container.setMinSize(size, size);
        container.setMaxSize(size, size);
        container.setAlignment(Pos.CENTER);
        container.getStyleClass().add("icon-two-tone");
        if (def.specificClass != null && !def.specificClass.isBlank()) {
            container.getStyleClass().add(def.specificClass);
        }
        if (styleClass != null && !styleClass.isBlank() && !styleClass.equals(def.specificClass)) {
            container.getStyleClass().add(styleClass);
        }

        return container;
    }
}
