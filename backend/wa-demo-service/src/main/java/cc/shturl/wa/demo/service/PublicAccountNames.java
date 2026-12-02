package cc.shturl.wa.demo.service;

import java.util.Locale;

/** 对外版账号名：内部版名字加 1，例如 Ethan1。旧的 HIH 前缀会去掉。 */
public final class PublicAccountNames {
    private PublicAccountNames() {
    }

    public static String mirrorName(String username, String displayName) {
        String source = username == null || username.isBlank() ? displayName : username;
        String pretty = titleCase(source);
        if (pretty.regionMatches(true, 0, "HIH ", 0, 4)) {
            pretty = pretty.substring(4).trim();
        }
        if (pretty.isEmpty()) {
            return "";
        }
        if (pretty.endsWith("1")) {
            return pretty;
        }
        return pretty + "1";
    }

    public static String titleCase(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        if (trimmed.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (String part : trimmed.split(" ")) {
            if (part.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            if (part.equalsIgnoreCase("hih")) {
                out.append("HIH");
                continue;
            }
            String lower = part.toLowerCase(Locale.ROOT);
            out.append(Character.toUpperCase(lower.charAt(0)));
            if (lower.length() > 1) {
                out.append(lower.substring(1));
            }
        }
        return out.toString();
    }
}
