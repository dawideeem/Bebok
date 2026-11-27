package com.socialapp.auth;

import com.socialapp.user.PublicProfile;
import com.socialapp.user.UserAccount;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final JwtTokenProvider tokens;
    private final boolean secureCookie;

    public AuthController(AuthService auth, JwtTokenProvider tokens,
                          @Value("${app.cookie.secure}") boolean secureCookie) {
        this.auth = auth;
        this.tokens = tokens;
        this.secureCookie = secureCookie;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/register")
    public PublicProfile register(@Valid @RequestBody RegisterRequest request, HttpServletResponse response) {
        return authenticate(auth.register(request), response);
    }

    @PostMapping("/login")
    public PublicProfile login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        return authenticate(auth.login(request), response);
    }

    @GetMapping("/me")
    public PublicProfile me(@AuthenticationPrincipal UserAccount user) {
        return PublicProfile.fromOwn(user);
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
        refreshSession(auth.changePassword(user, request), response);
    }

    @PostMapping("/logout")
    public void logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString());
    }

    private PublicProfile authenticate(UserAccount user, HttpServletResponse response) {
        refreshSession(user, response);
        return PublicProfile.fromOwn(user);
    }

    private void refreshSession(UserAccount user, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(tokens.issue(user), Duration.ofMillis(tokens.getExpirationMs())).toString());
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(JwtAuthenticationFilter.COOKIE_NAME, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
