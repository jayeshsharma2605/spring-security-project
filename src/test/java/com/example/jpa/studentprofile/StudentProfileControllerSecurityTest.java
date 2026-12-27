package com.example.jpa.studentprofile;

import com.example.jpa.auth.jwt.JwtKeyConfig;
import com.example.jpa.auth.jwt.JwtService;
import com.example.jpa.auth.jwt.TokenVersionService;
import com.example.jpa.auth.token.RefreshTokenService;
import com.example.jpa.auth.user.DatabaseUserDetailsService;
import com.example.jpa.config.PasswordConfig;
import com.example.jpa.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The "own profile" rules: :read / :update for any profile, :read_own / :update_own only for the owner. */
@WebMvcTest(StudentProfileController.class)
@Import({SecurityConfig.class, PasswordConfig.class, JwtKeyConfig.class, JwtService.class})
@TestPropertySource(properties = "app.jwt.secret-key=dGVzdC1vbmx5LWtleS1ub3QtYS1zZWNyZXQtMzJieXQ=")   // test-only key
class StudentProfileControllerSecurityTest {

    private static final String BIO = """
            { "bio": "Updated bio" }""";

    @Autowired MockMvc mvc;

    @MockitoBean StudentProfileService studentProfileService;
    @MockitoBean(name = "profileSecurity") ProfileSecurity profileSecurity;
    @MockitoBean DatabaseUserDetailsService userDetailsService;
    @MockitoBean RefreshTokenService refreshTokenService;   // needed by SecurityConfig (login filter)
    @MockitoBean TokenVersionService tokenVersionService;   // returns version 0 unless stubbed

    private final StudentProfileResponse profile = new StudentProfileResponse(5, "bio", 1, "Riya Patil");

    @Test
    @WithMockUser(username = "riya@example.com", authorities = "student_profile:read_own")
    void readOwn_onOwnProfile_is200() throws Exception {
        when(profileSecurity.isProfileOwner(eq(5), any())).thenReturn(true);
        when(studentProfileService.findById(5)).thenReturn(profile);

        mvc.perform(get("/student-profiles/5")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "student", authorities = "student_profile:read_own")
    void readOwn_onSomeoneElsesProfile_is403() throws Exception {
        when(profileSecurity.isProfileOwner(eq(5), any())).thenReturn(false);

        mvc.perform(get("/student-profiles/5")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "student_profile:read_own")
    void listAll_withOnlyReadOwn_is403() throws Exception {
        mvc.perform(get("/student-profiles")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "student_profile:read")
    void read_anyProfile_withRead_is200() throws Exception {
        when(studentProfileService.findById(5)).thenReturn(profile);

        mvc.perform(get("/student-profiles/5")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "riya@example.com", authorities = "student_profile:update_own")
    void updateOwn_onOwnProfile_is200() throws Exception {
        when(profileSecurity.isProfileOwner(eq(5), any())).thenReturn(true);
        when(studentProfileService.update(eq(5), any())).thenReturn(profile);

        mvc.perform(put("/student-profiles/5").contentType(MediaType.APPLICATION_JSON).content(BIO))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "student", authorities = "student_profile:update_own")
    void updateOwn_onSomeoneElsesProfile_is403() throws Exception {
        when(profileSecurity.isProfileOwner(eq(5), any())).thenReturn(false);

        mvc.perform(put("/student-profiles/5").contentType(MediaType.APPLICATION_JSON).content(BIO))
                .andExpect(status().isForbidden());
    }
}
