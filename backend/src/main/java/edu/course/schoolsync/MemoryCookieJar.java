package edu.course.schoolsync;

import java.net.URI;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存级 RFC 6265 CookieJar，仅服务于单次同步任务，用完即清空。
 */
public final class MemoryCookieJar {
    private static final Set<String> ALLOWED_HOSTS =
            Set.of("authserver.nju.edu.cn", "ehall.nju.edu.cn", "ehallapp.nju.edu.cn");

    private final Map<String, StoredCookie> cookies = new ConcurrentHashMap<>();
    private final Set<String> extraAllowedHosts;

    public MemoryCookieJar() {
        this(Set.of());
    }

    public MemoryCookieJar(Set<String> extraAllowedHosts) {
        this.extraAllowedHosts = extraAllowedHosts == null ? Set.of() : Set.copyOf(extraAllowedHosts);
    }

    public boolean isHostAllowed(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        return ALLOWED_HOSTS.contains(normalized) || extraAllowedHosts.contains(normalized);
    }

    public void ingestSetCookieHeaders(URI requestUri, List<String> setCookieHeaders) {
        if (setCookieHeaders == null || setCookieHeaders.isEmpty()) {
            return;
        }
        String requestHost = requestUri.getHost().toLowerCase(Locale.ROOT);
        String defaultPath = defaultPath(requestUri.getRawPath());
        for (String header : setCookieHeaders) {
            parseAndStore(header, requestHost, defaultPath);
        }
    }

    public String cookieHeaderFor(URI uri) {
        if (uri == null || uri.getHost() == null) {
            return "";
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        long now = System.currentTimeMillis();

        List<StoredCookie> matched = new ArrayList<>();
        for (var entry : cookies.entrySet()) {
            StoredCookie c = entry.getValue();
            if (c.expiresAtMs > 0 && c.expiresAtMs <= now) {
                cookies.remove(entry.getKey());
                continue;
            }
            if (domainMatches(host, c.domain, c.hostOnly) && pathMatches(path, c.path)) {
                matched.add(c);
            }
        }
        // RFC 6265: 更长路径优先
        matched.sort((a, b) -> Integer.compare(b.path.length(), a.path.length()));
        StringBuilder sb = new StringBuilder();
        for (StoredCookie c : matched) {
            if (!sb.isEmpty()) {
                sb.append("; ");
            }
            sb.append(c.name).append('=').append(c.value);
        }
        return sb.toString();
    }

    /** 换取业务会话后立即销毁 CAS 根凭据（CASTGC 等）。 */
    public void purgeCasCredentials() {
        cookies.entrySet()
                .removeIf(
                        e -> {
                            String name = e.getValue().name.toUpperCase(Locale.ROOT);
                            String domain = e.getValue().domain.toLowerCase(Locale.ROOT);
                            return name.contains("CASTGC")
                                    || name.contains("TGC")
                                    || domain.contains("authserver.nju.edu.cn");
                        });
    }

    public void clear() {
        cookies.clear();
    }

    private void parseAndStore(String header, String requestHost, String defaultPath) {
        if (header == null || header.isBlank()) {
            return;
        }
        String[] segments = header.split(";");
        int eq = segments[0].indexOf('=');
        if (eq <= 0) {
            return;
        }
        String name = segments[0].substring(0, eq).trim();
        String value = segments[0].substring(eq + 1).trim();
        if (name.isEmpty()) {
            return;
        }

        String domain = requestHost;
        boolean hostOnly = true;
        String path = defaultPath;
        long expiresAtMs = -1L;

        for (int i = 1; i < segments.length; i++) {
            String attr = segments[i].trim();
            if (attr.isEmpty()) continue;
            int aeq = attr.indexOf('=');
            String key = (aeq > 0 ? attr.substring(0, aeq) : attr).trim().toLowerCase(Locale.ROOT);
            String val = aeq > 0 ? attr.substring(aeq + 1).trim() : "";
            switch (key) {
                case "domain" -> {
                    String cleaned = val.startsWith(".") ? val.substring(1) : val;
                    cleaned = cleaned.toLowerCase(Locale.ROOT);
                    if (!cleaned.isEmpty() && (requestHost.equals(cleaned) || requestHost.endsWith("." + cleaned))) {
                        domain = cleaned;
                        hostOnly = false;
                    }
                }
                case "path" -> {
                    if (val.startsWith("/")) {
                        path = val;
                    }
                }
                case "max-age" -> {
                    try {
                        long seconds = Long.parseLong(val);
                        expiresAtMs = seconds <= 0 ? 1L : System.currentTimeMillis() + seconds * 1000L;
                    } catch (NumberFormatException ignored) {
                    }
                }
                case "expires" -> {
                    if (expiresAtMs < 0) {
                        try {
                            Instant inst = ZonedDateTime.parse(val, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                            expiresAtMs = inst.toEpochMilli();
                        } catch (Exception ignored) {
                        }
                    }
                }
                default -> {}
            }
        }

        String mapKey = domain + "|" + path + "|" + name;
        if (expiresAtMs > 0 && expiresAtMs <= System.currentTimeMillis()) {
            cookies.remove(mapKey);
        } else {
            cookies.put(mapKey, new StoredCookie(name, value, domain, hostOnly, path, expiresAtMs));
        }
    }

    private static boolean domainMatches(String host, String cookieDomain, boolean hostOnly) {
        if (hostOnly) {
            return host.equals(cookieDomain);
        }
        return host.equals(cookieDomain) || host.endsWith("." + cookieDomain);
    }

    private static boolean pathMatches(String requestPath, String cookiePath) {
        if (requestPath.equals(cookiePath)) {
            return true;
        }
        if (requestPath.startsWith(cookiePath)) {
            return cookiePath.endsWith("/") || requestPath.charAt(cookiePath.length()) == '/';
        }
        return false;
    }

    private static String defaultPath(String rawPath) {
        if (rawPath == null || !rawPath.startsWith("/")) {
            return "/";
        }
        int lastSlash = rawPath.lastIndexOf('/');
        return lastSlash <= 0 ? "/" : rawPath.substring(0, lastSlash);
    }

    private record StoredCookie(
            String name, String value, String domain, boolean hostOnly, String path, long expiresAtMs) {}
}
