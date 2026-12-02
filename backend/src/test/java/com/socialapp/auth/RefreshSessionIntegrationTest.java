package com.socialapp.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.socialapp.user.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:refresh-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=update",
        "app.push.vapid.public-key=",
        "app.push.vapid.private-key=",
        "app.push.vapid.subject="
})
@Transactional
class RefreshSessionIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private RefreshSessionRepository sessions;
    @Autowired private UserRepository users;
    @Autowired private EntityManager entityManager;

    @Test
    void refreshesWithoutAnAccessCookieAndRevokesOnLogout() throws Exception {
        var registration = register();
        var refresh = cookie(registration, "BEBOK_REFRESH");
        assertTrue(registration.getResponse().getHeaders("Set-Cookie").stream()
                .anyMatch(value -> value.startsWith("BEBOK_REFRESH=") && value.contains("HttpOnly")
                        && value.contains("SameSite=Strict") && value.contains("Max-Age=2592000")
                        && value.contains("Path=/api/auth")));
        assertTrue(sessions.findById(refresh.getValue()).isEmpty());

        var renewed = mutation("/api/auth/refresh", "{}", refresh).andExpect(status().isOk()).andReturn();
        var access = cookie(renewed, JwtAuthenticationFilter.COOKIE_NAME);
        mvc.perform(get("/api/auth/me").cookie(access)).andExpect(status().isOk());
        mutation("/api/auth/refresh", "{}", refresh).andExpect(status().isOk());
        var logout = mutation("/api/auth/logout", "{}", refresh).andExpect(status().isOk()).andReturn();
        assertTrue(logout.getResponse().getHeaders("Set-Cookie").stream()
                .anyMatch(value -> value.startsWith("BEBOK_REFRESH=") && value.contains("Max-Age=0")
                        && value.contains("Path=/api/auth")));
        mutation("/api/auth/refresh", "{}", refresh).andExpect(status().isUnauthorized());
        mutation("/api/auth/refresh", "{}", new Cookie("BEBOK_REFRESH", "invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredRefreshSessionIsRejected() throws Exception {
        var refresh = cookie(register(), "BEBOK_REFRESH");
        var session = sessions.findAll().get(0);
        ReflectionTestUtils.setField(session, "expiresAt", Instant.now().minusSeconds(1));
        sessions.saveAndFlush(session);
        mutation("/api/auth/refresh", "{}", refresh).andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void refreshLoadsTheAccountAfterTheLoginTransactionHasEnded() throws Exception {
        var username = "refresh_detached";
        var registration = mutation("/api/auth/register",
                "{\"username\":\"" + username + "\",\"email\":\"detached@example.test\","
                        + "\"password\":\"password123\",\"displayName\":\"Refresh\"}")
                .andExpect(status().isOk()).andReturn();
        try {
            var refreshed = mutation("/api/auth/refresh", "{}", cookie(registration, "BEBOK_REFRESH"))
                    .andExpect(status().isOk()).andReturn();
            mvc.perform(get("/api/auth/me").cookie(cookie(refreshed, JwtAuthenticationFilter.COOKIE_NAME)))
                    .andExpect(status().isOk());
        } finally {
            users.delete(users.findByUsernameIgnoreCase(username).orElseThrow());
        }
    }

    @Test
    void passwordChangeRevokesOldRefreshSessionsAndIssuesANewOne() throws Exception {
        var registration = register();
        var oldRefresh = cookie(registration, "BEBOK_REFRESH");
        var access = cookie(registration, JwtAuthenticationFilter.COOKIE_NAME);
        var csrf = csrf();
        var changed = mvc.perform(put("/api/auth/password")
                        .cookie(access, new Cookie("XSRF-TOKEN", csrf))
                        .header("X-XSRF-TOKEN", csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"password123\",\"newPassword\":\"newpassword123\"}"))
                .andExpect(status().isOk()).andReturn();
        var newRefresh = cookie(changed, "BEBOK_REFRESH");
        assertNotEquals(oldRefresh.getValue(), newRefresh.getValue());
        mutation("/api/auth/refresh", "{}", oldRefresh).andExpect(status().isUnauthorized());
        mutation("/api/auth/refresh", "{}", newRefresh).andExpect(status().isOk());
    }

    @Test
    void requiresCsrfForRefreshAndCascadesWhenAccountIsDeleted() throws Exception {
        var registration = register();
        var refresh = cookie(registration, "BEBOK_REFRESH");
        mvc.perform(post("/api/auth/refresh").cookie(refresh)).andExpect(status().isForbidden());
        var user = users.findByUsernameIgnoreCase("refresh_user").orElseThrow();
        users.delete(user);
        users.flush();
        entityManager.clear();
        mutation("/api/auth/refresh", "{}", refresh).andExpect(status().isUnauthorized());
    }

    private MvcResult register() throws Exception {
        return mutation("/api/auth/register",
                "{\"username\":\"refresh_user\",\"email\":\"refresh@example.test\","
                        + "\"password\":\"password123\",\"displayName\":\"Refresh\"}")
                .andExpect(status().isOk()).andReturn();
    }

    private org.springframework.test.web.servlet.ResultActions mutation(String path, String body, Cookie... cookies)
            throws Exception {
        var csrf = csrf();
        var request = post(path).cookie(new Cookie("XSRF-TOKEN", csrf))
                .header("X-XSRF-TOKEN", csrf).contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mvc.perform(request);
    }

    private String csrf() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private Cookie cookie(MvcResult result, String name) {
        var cookie = result.getResponse().getCookie(name);
        assertNotNull(cookie);
        return cookie;
    }
}
