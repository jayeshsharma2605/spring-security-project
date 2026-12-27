package com.example.jpa.user;

/**
 * Names of the built-in roles as stored in app_role.name.
 * Services use these instead of the seed enum, so they don't depend on startup data classes.
 */
public final class RoleNames {

    public static final String ADMIN = "ADMIN";
    public static final String ADMINTRAINEE = "ADMINTRAINEE";
    public static final String STUDENT = "STUDENT";

    private RoleNames() {
    }
}
