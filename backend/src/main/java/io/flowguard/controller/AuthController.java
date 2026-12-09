package io.flowguard.controller;

import io.flowguard.dto.AuthDtos.*;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpReq) {
        return authService.login(request, ClientIpResolver.resolve(httpReq));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.register(request, ClientIpResolver.resolve(httpReq)));
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request);
    }

    @PostMapping("/logout")
    public Map<String, String> logout(
            @RequestBody(required = false) LogoutRequest request,
            Authentication authentication,
            HttpServletRequest httpReq) {
        String email = authentication != null ? authentication.getName() : null;
        String refresh = request != null ? request.refreshToken() : null;
        authService.logout(email, refresh, ClientIpResolver.resolve(httpReq));
        return Map.of("status", "logged_out");
    }

    @GetMapping("/me")
    public UserSummaryDto me(Authentication authentication) {
        return authService.currentUser(authentication.getName());
    }

    @GetMapping("/demo-config")
    public Map<String, Object> demoConfig() {
        return authService.demoConfig();
    }
}
