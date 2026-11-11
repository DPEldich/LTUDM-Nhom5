package com.algorithmstudio.component;

import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.dto.usage.UsageDayDto;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Standard JavaFX BarChart rendering a 7-day algorithm usage chart (ACCOUNT-USAGE-01).
 *
 * Invariants:
 * 1. Standard JavaFX BarChart with CategoryAxis and NumberAxis (zero external dependencies).
 * 2. Exactly 7 date categories ordered chronologically old-to-new.
 * 3. Genuine linear zero-based integer Y-axis (lowerBound=0, integer ticks only).
 * 4. Zero counts render with zero bar height (no fake nonzero height).
 * 5. Full date and count in tooltips and accessible text.
 * 6. Liquid Glass blue/teal gradient styling responsive across light and dark themes.
 */
public class AccountUsageChart extends StackPane {

    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DISPLAY_FORMATTER = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FULL_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CategoryAxis xAxis;
    private final NumberAxis yAxis;
    private final BarChart<String, Number> barChart;
    private final XYChart.Series<String, Number> series;

    private final List<UsageDayDto> currentDays = new ArrayList<>();
    private long currentTotal = 0;

    public AccountUsageChart() {
        getStyleClass().add("account-usage-chart");

        xAxis = new CategoryAxis();
        xAxis.setSide(Side.BOTTOM);
        xAxis.setTickLabelsVisible(true);
        xAxis.setTickMarkVisible(false);
        xAxis.setAnimated(false);
        xAxis.getStyleClass().add("usage-x-axis");

        yAxis = new NumberAxis();
        yAxis.setSide(Side.LEFT);
        yAxis.setAutoRanging(false);
        yAxis.setLowerBound(0);
        yAxis.setUpperBound(4);
        yAxis.setTickUnit(1);
        yAxis.setMinorTickVisible(false);
        yAxis.setAnimated(false);
        yAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number object) {
                if (object == null) return "";
                long val = object.longValue();
                if (Math.abs(object.doubleValue() - val) < 0.001) {
                    return String.valueOf(val);
                }
                return "";
            }

            @Override
            public Number fromString(String string) {
                return Long.parseLong(string);
            }
        });
        yAxis.getStyleClass().add("usage-y-axis");

        barChart = new BarChart<>(xAxis, yAxis);
        barChart.setLegendVisible(false);
        barChart.setAnimated(false);
        barChart.setCategoryGap(14);
        barChart.setBarGap(0);
        barChart.setMinHeight(180);
        barChart.setPrefHeight(200);
        VBox.setVgrow(barChart, Priority.ALWAYS);

        series = new XYChart.Series<>();
        barChart.getData().add(series);

        getChildren().add(barChart);
    }

    public void setData(AccountUsageStatsResponseDto stats) {
        if (stats == null || stats.getDailyUsages() == null || stats.getDailyUsages().isEmpty()) {
            clear();
            return;
        }
        this.currentDays.clear();
        this.currentDays.addAll(stats.getDailyUsages());
        this.currentTotal = stats.getTotalCount();
        render();
    }

    public void clear() {
        this.currentDays.clear();
        this.currentTotal = 0;
        series.getData().clear();
        xAxis.getCategories().clear();
        yAxis.setLowerBound(0);
        yAxis.setUpperBound(4);
        yAxis.setTickUnit(1);
    }

    private void render() {
        series.getData().clear();
        xAxis.getCategories().clear();

        long maxCount = 0;
        for (UsageDayDto day : currentDays) {
            if (day.getCount() > maxCount) {
                maxCount = day.getCount();
            }
        }

        long ceiling = Math.max(4, maxCount);
        if (ceiling % 2 != 0) ceiling++;
        yAxis.setLowerBound(0);
        yAxis.setUpperBound(ceiling);
        long tickUnit = Math.max(1, ceiling <= 8 ? 1 : (ceiling <= 20 ? 2 : (ceiling / 5)));
        yAxis.setTickUnit(tickUnit);

        List<String> categories = new ArrayList<>();
        for (UsageDayDto day : currentDays) {
            String rawDate = day.getDate();
            String displayDate = rawDate;
            String fullDate = rawDate;
            try {
                LocalDate parsed = LocalDate.parse(rawDate, ISO_FORMATTER);
                displayDate = parsed.format(DISPLAY_FORMATTER);
                fullDate = parsed.format(FULL_FORMATTER);
            } catch (Exception ignored) {}

            categories.add(displayDate);

            XYChart.Data<String, Number> data = new XYChart.Data<>(displayDate, day.getCount());
            series.getData().add(data);

            if (data.getNode() != null) {
                attachTooltipAndAccessibility(data.getNode(), fullDate, day.getCount());
            } else {
                final String fDate = fullDate;
                final long count = day.getCount();
                data.nodeProperty().addListener((obs, oldN, newN) -> {
                    if (newN != null) {
                        attachTooltipAndAccessibility(newN, fDate, count);
                    }
                });
            }
        }
        xAxis.getCategories().setAll(categories);
    }

    private void attachTooltipAndAccessibility(Node node, String fullDate, long count) {
        if (node == null) return;
        Tooltip tooltip = new Tooltip("Ngày: " + fullDate + "\nSố lượng sử dụng: " + count + " lượt");
        tooltip.setShowDelay(Duration.millis(100));
        tooltip.getStyleClass().add("usage-tooltip");
        Tooltip.install(node, tooltip);
        // BarChart binds accessibleText to its data; provide the full date as help.
        node.setAccessibleHelp("Ngày " + fullDate + ": " + count + " lượt");
        node.getStyleClass().add("usage-bar-node");
    }

    public BarChart<String, Number> getBarChart() {
        return barChart;
    }

    public NumberAxis getYAxis() {
        return yAxis;
    }

    public CategoryAxis getXAxis() {
        return xAxis;
    }

    public List<UsageDayDto> getCurrentDays() {
        return List.copyOf(currentDays);
    }

    public long getCurrentTotal() {
        return currentTotal;
    }
}
