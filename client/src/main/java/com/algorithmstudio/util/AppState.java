package com.algorithmstudio.util;

import com.algorithmstudio.model.User;

import java.util.List;
import java.util.function.Consumer;

/**
 * Global application state singleton.
 * Maintains current user, user list, theme, active view, and registers state listeners.
 */
public class AppState {

    public enum AccessMode {
        LOGIN,
        TRIAL,
        AUTHENTICATED
    }

    private static final AppState INSTANCE = new AppState();

    private volatile User currentUser;
    private final List<User> users = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile String currentTheme = "light";
    private volatile boolean sidebarCollapsed = false;
    private volatile String currentView = "landing";
    private volatile AccessMode accessMode = AccessMode.LOGIN;
    private final java.util.concurrent.atomic.AtomicLong sessionGeneration = new java.util.concurrent.atomic.AtomicLong(1);

    private final List<Consumer<User>> userListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Consumer<String>> themeListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Consumer<String>> navigationListeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Consumer<Boolean>> sidebarListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    private volatile com.algorithmstudio.protocol.dto.auth.PublicProfileDto currentProfile;

    private AppState() {
        currentUser = null; // Workspace entry requires login or explicit Trial mode.
    }

    public static AppState getInstance() {
        return INSTANCE;
    }

    public AccessMode getAccessMode() {
        return accessMode;
    }

    public boolean isTrial() {
        return accessMode == AccessMode.TRIAL;
    }

    public synchronized void enterTrial() {
        this.accessMode = AccessMode.TRIAL;
        this.currentUser = null;
        this.currentProfile = null;
        this.pendingGraphAlgorithm = null;
        this.pendingCpuAlgorithm = null;
        this.suppressCalculationOnNavigation = false;
        this.currentView = "overview";
        this.sessionGeneration.incrementAndGet();
        notifyUserListeners();
    }

    public synchronized void exitToLogin() {
        this.accessMode = AccessMode.LOGIN;
        this.currentUser = null;
        this.currentProfile = null;
        this.pendingGraphAlgorithm = null;
        this.pendingCpuAlgorithm = null;
        this.suppressCalculationOnNavigation = false;
        this.currentView = "landing";
        this.sessionGeneration.incrementAndGet();
        notifyUserListeners();
    }

    public long getSessionGeneration() {
        return sessionGeneration.get();
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public void setCurrentUser(User user) {
        this.currentUser = user;
        if (user == null) {
            this.currentProfile = null;
            this.pendingGraphAlgorithm = null;
            this.pendingCpuAlgorithm = null;
            this.suppressCalculationOnNavigation = false;
            if (this.accessMode == AccessMode.AUTHENTICATED) {
                this.accessMode = AccessMode.LOGIN;
            }
        } else {
            this.accessMode = AccessMode.AUTHENTICATED;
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
            this.accessMode = AccessMode.AUTHENTICATED;
        } else {
            this.currentUser = null;
            this.pendingGraphAlgorithm = null;
            this.pendingCpuAlgorithm = null;
            this.suppressCalculationOnNavigation = false;
            if (this.accessMode == AccessMode.AUTHENTICATED) {
                this.accessMode = AccessMode.LOGIN;
            }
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

    private volatile String pendingGraphAlgorithm;
    private volatile String pendingCpuAlgorithm;
    private volatile boolean suppressCalculationOnNavigation = false;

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
        if (isTrial() && "account".equalsIgnoreCase(viewId)) {
            // Strictly block navigating into Account view in Trial mode
            return;
        }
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

    public void resetForTesting() {
        currentUser = null;
        currentProfile = null;
        accessMode = AccessMode.LOGIN;
        currentView = "landing";
        currentTheme = "light";
        sidebarCollapsed = false;
        pendingGraphAlgorithm = null;
        pendingCpuAlgorithm = null;
        suppressCalculationOnNavigation = false;
        navigationListeners.clear();
        userListeners.clear();
        themeListeners.clear();
        sidebarListeners.clear();
        sessionGeneration.incrementAndGet();
    }
}
