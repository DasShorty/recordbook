package de.dasshorty.recordbook.authentication;

import de.dasshorty.recordbook.authentication.dto.AuthenticationBody;
import de.dasshorty.recordbook.http.result.ErrorResult;
import de.dasshorty.recordbook.user.User;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.util.Pair;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

import javax.security.auth.login.AccountNotFoundException;
import java.time.Duration;
import java.util.Optional;

@RestController
@RequestMapping("/authentication")
public class AuthenticationController {

    private final AuthenticationService authenticationService;

    @Value("${http.cookie.secure}")
    boolean secureHttpCookies;
    @Value("${jwt.access-token.expiration}")
    private long accessTokenLifespan;
    @Value("${jwt.refresh-token.expiration}")
    private long refreshTokenLifespan;
    @Value("${http.cookie.domain}")
    private String cookieDomain;

    @Autowired
    public AuthenticationController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthenticationBody body, HttpServletResponse response) {

        try {

            Pair<String, String> tokenPair = this.authenticationService.authenticate(body.email(), body.password());
            this.setTokenCookies(response, tokenPair.getFirst(), tokenPair.getSecond());

            return ResponseEntity.ok().build();
        } catch (BadCredentialsException | AccountNotFoundException e) {
            // same answer for both, so the endpoint does not reveal which emails exist
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResult("invalid email or password", "req-body"));
        }

    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshAccessToken(@CookieValue(name = "refresh_token", required = false) String refreshToken,
                                                HttpServletResponse response) {

        if (!this.authenticationService.isRefreshTokenValid(refreshToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResult("invalid refresh token", "refresh_token cookie"));
        }

        Optional<User> optionalUserDto = this.authenticationService.obtainUserByToken(refreshToken);

        if (optionalUserDto.isEmpty() || !optionalUserDto.get().isAccountNonLocked() || !optionalUserDto.get().isAccountNonExpired()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResult("account not available", "refresh_token cookie"));
        }

        User user = optionalUserDto.get();
        String accessToken = this.authenticationService.obtainAccessToken(user);

        this.setTokenCookies(response, accessToken, refreshToken);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(@CookieValue(name = "access_token") String accessToken) {

        Optional<User> optional = this.authenticationService.obtainUserByToken(accessToken);

        if (optional.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResult("account not found", "access_token cookie"));
        }

        return ResponseEntity.ok(optional.get().toDto());
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletResponse response) {
        this.expireTokenCookies(response);
        return ResponseEntity.ok().build();
    }

    private void setTokenCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        this.setTokenCookies(response, accessToken, this.accessTokenLifespan, refreshToken, this.refreshTokenLifespan);
    }

    private void expireTokenCookies(HttpServletResponse response) {
        this.setTokenCookies(response, "", 0L, "", 0L);
    }

    private void setTokenCookies(HttpServletResponse response, String accessToken, long accessTime, String refreshToken, long refreshTime) {

        ResponseCookie accessCookie = this.createResponseCookie("access_token", accessToken, Duration.ofSeconds(accessTime));
        ResponseCookie refreshCookie = this.createResponseCookie("refresh_token", refreshToken, Duration.ofSeconds(refreshTime));


        this.setCookies(response, accessCookie, refreshCookie);

    }

    private ResponseCookie createResponseCookie(String name, String value, Duration duration) {
        String SAME_SITE = "Lax";
        return ResponseCookie.from(name, value).httpOnly(true).secure(this.secureHttpCookies).sameSite(SAME_SITE).domain(this.cookieDomain)
                .path("/").maxAge(duration).build();
    }

    private void setCookies(HttpServletResponse response, ResponseCookie accessCookie, ResponseCookie refreshCookie) {
        response.addHeader("Set-Cookie", accessCookie.toString());
        response.addHeader("Set-Cookie", refreshCookie.toString());
    }

}
