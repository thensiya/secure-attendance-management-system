public enum Role {
    ADMIN,
    FACULTY,
    VIEWER;

    public boolean canAddStudent() {
        return this == ADMIN;
    }

    public boolean canMarkAttendance() {
        return this == ADMIN || this == FACULTY;
    }

    public boolean canViewAttendance() {
        return true;
    }

    public boolean canManageUsers() {
        return this == ADMIN;
    }

    public static Role fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Role must not be empty.");
        }
        return Role.valueOf(value.trim().toUpperCase());
    }
}
