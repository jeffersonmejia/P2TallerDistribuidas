package edu.restaurant.features.auth.domain;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public enum AuthRole {
    VIEWER("viewer", List.of("read:orders")),
    ADMIN("admin", List.of("read:orders", "write:orders", "read:audit"));

    private final String code;
    private final List<String> defaultPermissions;

    AuthRole(String code, List<String> defaultPermissions) {
        this.code = code;
        this.defaultPermissions = defaultPermissions;
    }

    public String code() {
        return code;
    }

    public List<String> defaultPermissions() {
        return defaultPermissions;
    }

    public static AuthRole fromCode(String rawRole) {
        if (rawRole != null && rawRole.trim().equalsIgnoreCase("admin")) {
            return ADMIN;
        }
        return VIEWER;
    }

    public static AuthRole inferFromPermissions(Set<String> permissions) {
        if (permissions != null && (permissions.contains("read:audit") || permissions.contains("write:orders"))) {
            return ADMIN;
        }
        return VIEWER;
    }

    public String springRoleName() {
        return name().toUpperCase(Locale.ROOT);
    }
}
