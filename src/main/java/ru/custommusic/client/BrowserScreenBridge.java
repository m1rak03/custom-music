package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import java.net.URI;

/** Keeps Chromium optional and entirely on the client. */
public final class BrowserScreenBridge {
    public static final String HOME = "https://www.google.com/";
    private BrowserScreenBridge() {}
    public static void open(Screen parent, String url) {
        String initial;
        try { initial = normalize(url); }
        catch (IllegalArgumentException ex) { initial = HOME; }
        Minecraft.getInstance().setScreen(new AccessibleBrowserScreen(parent, initial));
    }
    // Dotted hosts and localhost followed by a numeric port are bare HTTP(S)
    // authorities, not explicit URI schemes. Do not reinterpret javascript:123.
    private static boolean bareHostPort(String value) {
        return value.matches("(?i)^(?:localhost|[a-z0-9.-]+\\.[a-z0-9.-]+):[0-9]+(?:[/?#].*)?$");
    }
    private static boolean bareLocalAddress(String value) {
        return value.matches("(?i)^localhost(?:[/?#].*)?$")
            || value.matches("(?i)^\\[[0-9a-f:.]+\\](?::[0-9]+)?(?:[/?#].*)?$");
    }
    public static String normalize(String input) {
        String value = input == null ? "" : input.trim();
        if (value.isEmpty()) return HOME;
        if (bareHostPort(value) || !value.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) value = "https://" + value;
        URI uri;
        try { uri = URI.create(value); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m035")); }
        if (uri.getHost() == null || uri.getUserInfo() != null || value.length() > 8192 || uri.getPort() == 0 || uri.getPort() > 65535
            || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
            throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m036"));
        return uri.toString();
    }
    /** Searches plain words; explicit URI schemes still pass through the HTTP/HTTPS safety check. */
    public static String omnibox(String input) {
        String value=input==null?"":input.trim();
        if(!value.isEmpty()&&!value.matches("(?i)^[a-z][a-z0-9+.-]*:.*")
            &&(value.contains(" ")||(!value.contains(".")&&!bareLocalAddress(value))))
            return "https://www.google.com/search?q="+java.net.URLEncoder.encode(value,java.nio.charset.StandardCharsets.UTF_8);
        return normalize(value);
    }
}
