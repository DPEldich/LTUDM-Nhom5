package com.algorithmstudio.util;

import javafx.scene.text.Font;
import java.io.InputStream;

/**
 * Utility helper to load and verify the Cormorant Garamond brand font.
 * Ensures the font is bundled, loaded, and matches the expected family without silent fallback.
 */
public final class FontHelper {

    public static final String FONT_RESOURCE_PATH = "/com/algorithmstudio/fonts/CormorantGaramond-SemiBold.ttf";
    public static final String EXPECTED_FAMILY_PREFIX = "Cormorant Garamond";

    private static volatile Font cachedBrandFont = null;
    private static volatile String verifiedFamily = null;

    private FontHelper() {}

    /**
     * Loads and confirms the Cormorant Garamond brand font with the requested size.
     * Throws IllegalStateException if the font fails to load or resolves to an unexpected family.
     */
    public static synchronized Font loadBrandFont(double size) {
        if (verifiedFamily != null) {
            // Already verified, instantiate at requested size
            try (InputStream stream = FontHelper.class.getResourceAsStream(FONT_RESOURCE_PATH)) {
                if (stream != null) {
                    Font font = Font.loadFont(stream, size);
                    if (font != null) {
                        return font;
                    }
                }
            } catch (Exception ignored) {
            }
            return Font.font(verifiedFamily, size);
        }

        try (InputStream stream = FontHelper.class.getResourceAsStream(FONT_RESOURCE_PATH)) {
            if (stream == null) {
                throw new IllegalStateException("Cormorant Garamond font resource not found at " + FONT_RESOURCE_PATH);
            }
            Font font = Font.loadFont(stream, size);
            if (font == null) {
                throw new IllegalStateException("JavaFX Font.loadFont returned null for " + FONT_RESOURCE_PATH);
            }
            String family = font.getFamily();
            if (family == null || !family.toLowerCase().contains("cormorant")) {
                throw new IllegalStateException("Font family verification failed! Expected containing 'Cormorant', but got: " + family);
            }
            verifiedFamily = family;
            cachedBrandFont = font;
            return font;
        } catch (Exception e) {
            throw new IllegalStateException("Could not load bundled Cormorant Garamond font: " + e.getMessage(), e);
        }
    }

    /**
     * Returns the verified family name of the bundled Cormorant Garamond font.
     */
    public static String getBrandFontFamily() {
        if (verifiedFamily == null) {
            loadBrandFont(24.0);
        }
        return verifiedFamily;
    }

    public static boolean isBrandFontLoaded() {
        return verifiedFamily != null;
    }
}
