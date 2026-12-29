package com.example.jpa.auth.server;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The student API's revocation check, against a fake auth-server (/oauth2/introspect):
 * an active token passes, a revoked one ({"active": false}) is refused, answers are cached,
 * and an unreachable auth-server means "refused" (fail closed).
 */
class ActiveTokenValidatorTest {

    private static final String URI = "http://auth-server:9000/oauth2/introspect";
    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    private MockRestServiceServer authServer;
    private ActiveTokenValidator validator;
    private final MutableClock clock = new MutableClock(NOW);

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        authServer = MockRestServiceServer.bindTo(builder).build();
        validator = new ActiveTokenValidator(builder.build(), URI, Duration.ofSeconds(30), clock);
    }

    @Test
    void activeTokenIsAccepted() {
        expectIntrospection("{\"active\":true,\"sub\":\"student1\"}");

        assertThat(validator.validate(token("t1")).hasErrors()).isFalse();
        authServer.verify();
    }

    @Test
    void revokedTokenIsRejected() {
        expectIntrospection("{\"active\":false}");

        assertThat(validator.validate(token("t1")).hasErrors()).isTrue();
    }

    @Test
    void answerIsCachedForTheCachePeriodThenAskedAgain() {
        expectIntrospection("{\"active\":true}");
        assertThat(validator.validate(token("t1")).hasErrors()).isFalse();
        assertThat(validator.validate(token("t1")).hasErrors()).isFalse();   // from cache: no second call
        authServer.verify();

        // 31 s later the user has been revoked: the next request asks again and is refused
        authServer.reset();
        clock.set(NOW.plusSeconds(31));
        expectIntrospection("{\"active\":false}");
        assertThat(validator.validate(token("t1")).hasErrors()).isTrue();
        authServer.verify();
    }

    @Test
    void unreachableAuthServerMeansRefused() {
        authServer.expect(once(), requestTo(URI)).andRespond(withServerError());

        assertThat(validator.validate(token("t1")).hasErrors()).isTrue();
    }

    private void expectIntrospection(String answer) {
        authServer.expect(once(), requestTo(URI))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andRespond(withSuccess(answer, MediaType.APPLICATION_JSON));
    }

    private static Jwt token(String id) {
        return Jwt.withTokenValue("token-" + id).header("alg", "RS256").jti(id).subject("student1")
                .issuedAt(NOW).expiresAt(NOW.plusSeconds(300)).build();
    }

    /** A clock the test can move forward. */
    static class MutableClock extends Clock {
        private final AtomicReference<Instant> now;
        MutableClock(Instant start) { this.now = new AtomicReference<>(start); }
        void set(Instant instant) { now.set(instant); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    }
}
