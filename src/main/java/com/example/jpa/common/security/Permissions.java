package com.example.jpa.common.security;

/**
 * Every permission name, in ONE place. Must match app_permission.name (db/migration/V2__...).
 * Used by the @Can... annotations in this package, so a typo is a compile error, not a silent 403.
 */
public final class Permissions {

    public static final String STUDENT_READ = "student:read";
    public static final String STUDENT_WRITE = "student:write";

    // Schools are guarded by the course:* permissions (name kept from the original tutorial)
    public static final String SCHOOL_READ = "course:read";
    public static final String SCHOOL_WRITE = "course:write";

    public static final String PROFILE_READ = "student_profile:read";
    public static final String PROFILE_READ_OWN = "student_profile:read_own";
    public static final String PROFILE_CREATE = "student_profile:create";
    public static final String PROFILE_UPDATE = "student_profile:update";
    public static final String PROFILE_UPDATE_OWN = "student_profile:update_own";
    public static final String PROFILE_DELETE = "student_profile:delete";

    public static final String USER_MANAGE = "user:manage";

    private Permissions() {
    }
}
