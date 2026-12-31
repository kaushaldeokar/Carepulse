package com.carepulse.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    private final JwtService jwt;
    private final String staffUser;
    private final String staffPassword;

    public AuthController(JwtService jwt,
                          @Value("${carepulse.auth.staff-username}") String staffUser,
                          @Value("${carepulse.auth.staff-password}") String staffPassword) {
        this.jwt = jwt;
        this.staffUser = staffUser;
        this.staffPassword = staffPassword;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        boolean ok = constantTimeEquals(req.username(), staffUser) & constantTimeEquals(req.password(), staffPassword);
        if (!ok) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid credentials"));
        }
        return ResponseEntity.ok(Map.of("token", jwt.issue(req.username()), "expiresInMinutes", jwt.ttlMinutes()));
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
