package com.example.jpa.common.security;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** student_profile:update for any profile, or student_profile:update_own for your own.<br>The annotated method needs a parameter named "id" (use {@code @P("id")}) holding the profile id. */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasAuthority('" + Permissions.PROFILE_UPDATE + "') or (hasAuthority('" + Permissions.PROFILE_UPDATE_OWN + "')"
        + " and @profileSecurity.isProfileOwner(#id, authentication))")
public @interface CanUpdateStudentProfile {
}
