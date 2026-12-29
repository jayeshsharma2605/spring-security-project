package com.example.jpa.student;

import com.example.jpa.common.exception.NotFoundException;
import com.example.jpa.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real HTTP calls through the real security setup (SecurityConfig + @PreAuthorize + GlobalExceptionHandler),
 * with the service mocked. Checks: not logged in -> 401, wrong permission -> 403, right permission -> 2xx,
 * invalid body -> 400 with field errors.
 */
@WebMvcTest(StudentController.class)
@Import(SecurityConfig.class)
class StudentControllerSecurityTest {

    private static final String VALID_STUDENT = """
            { "firstname": "Riya", "lastname": "Patil", "email": "riya@example.com" }""";

    @Autowired MockMvc mvc;

    @MockitoBean StudentService studentService;
    @MockitoBean JwtDecoder jwtDecoder;   // auth-server's tokens are verified by a JwtDecoder; mocked here (no network)

    @Test
    void notLoggedIn_is401() throws Exception {
        mvc.perform(get("/students")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(authorities = "student:read")
    void list_withStudentRead_is200() throws Exception {
        when(studentService.findAll()).thenReturn(List.of(
                new StudentResponse(1, "Riya", "Patil", "riya@example.com", null, null)));

        mvc.perform(get("/students"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].email").value("riya@example.com"));
    }

    @Test
    @WithMockUser(authorities = "course:read")
    void list_withoutStudentRead_is403() throws Exception {
        mvc.perform(get("/students")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = "student:write")
    void create_withStudentWrite_is201() throws Exception {
        when(studentService.create(any())).thenReturn(new StudentRegistrationResponse(
                3, "Riya", "Patil", "riya@example.com", "riya@example.com", "Temp12345678"));

        mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(VALID_STUDENT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("riya@example.com"))
                .andExpect(jsonPath("$.temporaryPassword").value("Temp12345678"));
    }

    @Test
    @WithMockUser(authorities = "student:read")
    void create_withOnlyStudentRead_is403_andServiceNotCalled() throws Exception {
        mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(VALID_STUDENT))
                .andExpect(status().isForbidden());
        verify(studentService, never()).create(any());
    }

    @Test
    @WithMockUser(authorities = "student:write")
    void create_invalidBody_is400_withFieldErrors() throws Exception {
        mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "firstname": "", "lastname": "Patil", "email": "not-an-email" }"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.firstname").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists());
    }

    @Test
    @WithMockUser(authorities = "student:read")
    void getById_unknown_is404_withErrorBody() throws Exception {
        when(studentService.findById(42)).thenThrow(new NotFoundException("Student 42 not found"));

        mvc.perform(get("/students/42"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Student 42 not found"))
                .andExpect(jsonPath("$.path").value("/students/42"));
    }

    @Test
    @WithMockUser(authorities = "student:read")
    void delete_withoutStudentWrite_is403() throws Exception {
        mvc.perform(delete("/students/1")).andExpect(status().isForbidden());
        verify(studentService, never()).delete(any());
    }

    // ---------- auth-server tokens: "Authorization: Bearer <token>" instead of a mock user ----------
    // jwt() builds an already-verified token; the authorities are mapped with the SAME converter as production.

    private static org.springframework.test.web.servlet.request.RequestPostProcessor token(String... authorities) {
        return jwt()
                .jwt(token -> token.subject("trainee1").claim("authorities", List.of(authorities)))
                .authorities(SecurityConfig.authoritiesConverter());
    }

    @Test
    void list_withAuthServerTokenHavingStudentRead_is200() throws Exception {
        when(studentService.findAll()).thenReturn(List.of());

        mvc.perform(get("/students").with(token("ROLE_ADMINTRAINEE", "student:read")))
                .andExpect(status().isOk());
    }

    @Test
    void create_withAuthServerTokenWithoutStudentWrite_is403() throws Exception {
        mvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON).content(VALID_STUDENT)
                        .with(token("student:read")))
                .andExpect(status().isForbidden());
        verify(studentService, never()).create(any());
    }

    @Test
    void invalidToken_is401() throws Exception {
        // e.g. expired, wrong signature, or meant for another application (aud): the decoder rejects it
        when(jwtDecoder.decode("not-a-valid-token")).thenThrow(new BadJwtException("Jwt expired"));

        mvc.perform(get("/students").header("Authorization", "Bearer not-a-valid-token"))
                .andExpect(status().isUnauthorized());
        verify(studentService, never()).findAll();
    }
}
