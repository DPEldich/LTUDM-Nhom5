package com.algorithmstudio;

/**
 * Bootstrap launcher class to bypass JavaFX 11+ runtime check
 * when running directly from IDEs without VM options.
 */
public class Launcher {
    public static void main(String[] args) {
        App.main(args);
    }
}
