package com.socialapp.auth;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "BEBOK_REFRESH";
    private final AuthService auth;
    private final JwtTokenProvider tokens;
    private final RefreshSessionService refreshSessions;
    private final boolean secureCookie;

    public AuthController(AuthService auth, JwtTokenProvider tokens, RefreshSessionService refreshSessions,
                          @Value("${app.cookie.secure}") boolean secureCookie) {
        this.auth = auth;
        this.tokens = tokens;
        this.refreshSessions = refreshSessions;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/register")
    public PublicProfile register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response,
                                  @CookieValue(name = REFRESH_COOKIE, required = false) String previousToken) {
        return authenticate(auth.register(request), response, previousToken);
    }

    @PostMapping("/login")
    public PublicProfile login(@Valid @RequestBody LoginRequest request, HttpServletResponse response,
                               @CookieValue(name = REFRESH_COOKIE, required = false) String previousToken) {
        return authenticate(auth.login(request), response, previousToken);
    }

    @GetMapping("/me")
    public PublicProfile me(@AuthenticationPrincipal UserAccount user) {
        return PublicProfile.fromOwn(user);
    }

    @PostMapping("/refresh")
    public void refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
                        HttpServletResponse response) {
        var user = refreshSessions.findUser(token)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesja wygasła"));
        refreshSession(user, response);
    }

    @GetMapping("/account")
    public AccountSettingsResponse account(@AuthenticationPrincipal UserAccount user) {
        return AccountSettingsResponse.from(user);
    }

    @PutMapping("/account")
    public AccountSettingsResponse updateAccount(
            @AuthenticationPrincipal UserAccount user,
            @Valid @RequestBody UpdateAccountRequest request,
            HttpServletResponse response) {
        var updatedUser = auth.updateAccount(user, request);
        refreshSession(updatedUser, response);
        return AccountSettingsResponse.from(updatedUser);
    }

    @PutMapping("/password")
    public void changePassword(
            @AuthenticationPrincipal UserAccount user,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse response) {
        var updatedUser = auth.changePassword(user, request);
        refreshSessions.revokeAll(updatedUser);
        authenticate(updatedUser, response, null);
    }

    @PostMapping("/logout")
    public void logout(HttpServletResponse response,
                       @CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        refreshSessions.revoke(token);
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(JwtAuthenticationFilter.COOKIE_NAME, "", Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(REFRESH_COOKIE, "", Duration.ZERO).toString());
    }

    private PublicProfile authenticate(UserAccount user, HttpServletResponse response, String previousToken) {
        var refreshToken = refreshSessions.create(user, previousToken);
        refreshSession(user, response);
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(REFRESH_COOKIE, refreshToken, RefreshSessionService.LIFETIME).toString());
        return PublicProfile.fromOwn(user);
    }

    private void refreshSession(UserAccount user, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(JwtAuthenticationFilter.COOKIE_NAME, tokens.issue(user),
                        Duration.ofMillis(tokens.getExpirationMs())).toString());
    }

    private ResponseCookie cookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path(REFRESH_COOKIE.equals(name) ? "/api/auth" : "/")
                .maxAge(maxAge)
                .build();
    }
}
