package com.algorithmstudio.util;

import com.algorithmstudio.model.User;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Global application state singleton.
 * Maintains current user, user list, theme, active view, and registers state listeners.
 */
public class AppState {

    private static final AppState INSTANCE = new AppState();

    private User currentUser;
    private final List<User> users = new ArrayList<>();
    private String currentTheme = "light";
    private boolean sidebarCollapsed = false;
    private String currentView = "landing";

    private final List<Consumer<User>> userListeners = new ArrayList<>();
    private final List<Consumer<String>> themeListeners = new ArrayList<>();
    private final List<Consumer<String>> navigationListeners = new ArrayList<>();
    private final List<Consumer<Boolean>> sidebarListeners = new ArrayList<>();

    private com.algorithmstudio.protocol.dto.auth.PublicProfileDto currentProfile;

    private AppState() {
        currentUser = null; // Login is required before entering the app
    }

    public static AppState getInstance() {
        return INSTANCE;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;
        if (user == null) {
            this.currentProfile = null;
        }
        notifyUserListeners();
    }

    public com.algorithmstudio.protocol.dto.auth.PublicProfileDto getCurrentProfile() {
        return currentProfile;
    }

    public void setCurrentProfile(com.algorithmstudio.protocol.dto.auth.PublicProfileDto profile) {
        this.currentProfile = profile;
        if (profile != null) {
            this.currentUser = new User(profile.getUsername(), "", profile.getFullName(), profile.getGender(), profile.getDob());
        } else {
            this.currentUser = null;
        }
        notifyUserListeners();
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    public List<User> getUsers() {
        return users;
    }

    public void addUser(User user) {
        users.add(user);
    }

    public User findUser(String username) {
        if (username == null) return null;
        if (currentUser != null && username.equalsIgnoreCase(currentUser.getUsername())) {
            return currentUser;
        }
        for (User u : users) {
            if (u.getUsername().equalsIgnoreCase(username)) {
                return u;
            }
        }
        return null;
    }

    public String getCurrentTheme() {
        return currentTheme;
    }

    public void setCurrentTheme(String theme) {
        this.currentTheme = theme;
        for (Consumer<String> l : List.copyOf(themeListeners)) {
            l.accept(theme);
        }
    }

    public boolean isSidebarCollapsed() {
        return sidebarCollapsed;
    }

    public void setSidebarCollapsed(boolean collapsed) {
        this.sidebarCollapsed = collapsed;
        for (Consumer<Boolean> l : List.copyOf(sidebarListeners)) {
            l.accept(collapsed);
        }
    }

    private String pendingGraphAlgorithm;
    private String pendingCpuAlgorithm;
    private boolean suppressCalculationOnNavigation = false;

    public String getCurrentView() {
        return currentView;
    }

    public void navigateTo(String viewId) {
        navigateTo(viewId, null);
    }

    public void navigateToFromOverview(String viewId) {
        this.suppressCalculationOnNavigation = true;
        navigateTo(viewId, null);
    }

    public void navigateTo(String viewId, String targetAlgorithm) {
        if ("graph".equalsIgnoreCase(viewId) && targetAlgorithm != null) {
            this.pendingGraphAlgorithm = targetAlgorithm;
            this.suppressCalculationOnNavigation = true;
        } else if ("cpu".equalsIgnoreCase(viewId) && targetAlgorithm != null) {
            this.pendingCpuAlgorithm = targetAlgorithm;
            this.suppressCalculationOnNavigation = true;
        }
        this.currentView = viewId;
        for (Consumer<String> l : List.copyOf(navigationListeners)) {
            l.accept(viewId);
        }
    }

    public boolean isSuppressCalculationOnNavigation() {
        return suppressCalculationOnNavigation;
    }

    public void setSuppressCalculationOnNavigation(boolean suppress) {
        this.suppressCalculationOnNavigation = suppress;
    }

    public void clearSuppressCalculationOnNavigation() {
        this.suppressCalculationOnNavigation = false;
    }

    public String getPendingGraphAlgorithm() {
        return pendingGraphAlgorithm;
    }

    public String consumePendingGraphAlgorithm() {
        String alg = pendingGraphAlgorithm;
        pendingGraphAlgorithm = null;
        return alg;
    }

    public String getPendingCpuAlgorithm() {
        return pendingCpuAlgorithm;
    }

    public String consumePendingCpuAlgorithm() {
        String alg = pendingCpuAlgorithm;
        pendingCpuAlgorithm = null;
        return alg;
    }

    public void addUserListener(Consumer<User> listener) {
        userListeners.add(listener);
    }

    public void removeUserListener(Consumer<User> listener) {
        userListeners.remove(listener);
    }

    public void notifyUserListeners() {
        for (Consumer<User> l : List.copyOf(userListeners)) {
            try {
                if (javafx.application.Platform.isFxApplicationThread()) {
                    l.accept(currentUser);
                } else {
                    try {
                        javafx.application.Platform.runLater(() -> l.accept(currentUser));
                    } catch (IllegalStateException notFx) {
                        l.accept(currentUser);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public void addThemeListener(Consumer<String> listener) {
        themeListeners.add(listener);
    }

    public void addNavigationListener(Consumer<String> listener) {
        navigationListeners.add(listener);
    }

    public void removeNavigationListener(Consumer<String> listener) {
        navigationListeners.remove(listener);
    }

    public void addSidebarListener(Consumer<Boolean> listener) {
        sidebarListeners.add(listener);
    }
}
