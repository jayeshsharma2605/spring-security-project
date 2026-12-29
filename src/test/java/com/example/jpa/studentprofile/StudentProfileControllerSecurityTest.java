package com.example.jpa.studentprofile;

import com.example.jpa.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.oauth2.jwt.JwtDecoder;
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
@Import(SecurityConfig.class)
class StudentProfileControllerSecurityTest {

    private static final String BIO = """
            { "bio": "Updated bio" }""";

    @Autowired MockMvc mvc;

    @MockitoBean StudentProfileService studentProfileService;
    @MockitoBean(name = "profileSecurity") ProfileSecurity profileSecurity;
    @MockitoBean JwtDecoder jwtDecoder;   // auth-server's tokens are verified by a JwtDecoder; mocked here (no network)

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
