package com.example.librarymanagementsystem.catalogue;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ExternalBookValues {
    private ExternalBookValues() {}

    static String text(Object value, int maxLength) {
        if (!(value instanceof String text)) return "";
        String normalized = text.strip();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }

    static List<String> strings(Object value, int maxItems, int maxLength) {
        if (!(value instanceof List<?> values)) return List.of();
        List<String> result = new ArrayList<>();
        for (Object item : values) {
            String text = text(item, maxLength);
            if (!text.isBlank() && result.size() < maxItems) result.add(text);
        }
        return List.copyOf(result);
    }

    static Integer year(Object value) {
        if (value instanceof Number number) {
            int year = number.intValue();
            return year >= 1400 && year <= 2200 ? year : null;
        }
        String text = text(value, 32);
        if (text.length() >= 4) {
            try {
                int year = Integer.parseInt(text.substring(0, 4));
                return year >= 1400 && year <= 2200 ? year : null;
            } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    static String safeHttpsLink(Object value, String... allowedHosts) {
        String link = text(value, 2048);
        if (link.isBlank()) return "";
        try {
            URI uri = URI.create(link);
            String host = uri.getHost();
            boolean trusted = host != null && java.util.Arrays.stream(allowedHosts)
                    .anyMatch(allowed -> allowed.equalsIgnoreCase(host));
            if ("https".equalsIgnoreCase(uri.getScheme()) && trusted && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)) return uri.toASCIIString();
        } catch (IllegalArgumentException ignored) { }
        return "";
    }

    static Map<?, ?> map(Object value) { return value instanceof Map<?, ?> map ? map : Map.of(); }
}
