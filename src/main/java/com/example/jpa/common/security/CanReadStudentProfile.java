package com.example.jpa.common.security;

import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** student_profile:read for any profile, or student_profile:read_own for your own.<br>The annotated method needs a parameter named "id" (use {@code @P("id")}) holding the profile id. */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasAuthority('" + Permissions.PROFILE_READ + "') or (hasAuthority('" + Permissions.PROFILE_READ_OWN + "')"
        + " and @profileSecurity.isProfileOwner(#id, authentication))")
public @interface CanReadStudentProfile {
}
