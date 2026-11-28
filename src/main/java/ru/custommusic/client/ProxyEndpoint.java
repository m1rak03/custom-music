package ru.custommusic.client;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Clipboard import only. Credentials stay in the local form and are never persisted. */
public record ProxyEndpoint(BrowserNetwork.Mode mode, String host, int port, String user, String password) {
    public static ProxyEndpoint parse(String input, BrowserNetwork.Mode selected) {
        try {
            String text = input.strip();
            if (text.isEmpty() || text.length() > 4096 || text.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException();
            if (!text.contains("://")) {
                String scheme = switch (selected) {
                    case SOCKS5 -> "socks5";
                    case HTTPS -> "https";
                    default -> "http";
                };
                text = scheme + "://" + text;
            }
            URI uri = URI.create(text);
            BrowserNetwork.Mode mode = switch (uri.getScheme().toLowerCase(Locale.ROOT)) {
                case "http" -> BrowserNetwork.Mode.HTTP;
                case "https" -> BrowserNetwork.Mode.HTTPS;
                case "socks", "socks5", "socks5h" -> BrowserNetwork.Mode.SOCKS5;
                default -> throw new IllegalArgumentException();
            };
            if (uri.getHost() == null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !(uri.getRawPath() == null || uri.getRawPath().isEmpty() || uri.getRawPath().equals("/")))
                throw new IllegalArgumentException();
            int port = uri.getPort();
            if (port == -1) port = mode == BrowserNetwork.Mode.SOCKS5 ? 1080 : mode == BrowserNetwork.Mode.HTTPS ? 443 : 80;
            String host = uri.getHost();
            if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
            String user = "", pass = "";
            if (uri.getRawUserInfo() != null) {
                String[] parts = uri.getRawUserInfo().split(":", 2);
                user = decode(parts[0]);
                pass = parts.length == 2 ? decode(parts[1]) : "";
            }
            new BrowserNetwork.Settings(mode, host, port, 10000, 60000);
            if (user.length() > 255 || pass.length() > 255 || user.contains(":") || user.chars().anyMatch(Character::isISOControl) || pass.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException();
            return new ProxyEndpoint(mode, host, port, user, pass);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("proxy_endpoint");
        }
    }

    private static String decode(String text) {
        return URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    @Override public String toString() { return mode + "://" + (host.contains(":") ? "[" + host + "]" : host) + ":" + port; }
}
