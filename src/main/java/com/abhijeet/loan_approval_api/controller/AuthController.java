package com.abhijeet.loan_approval_api.controller;

import com.abhijeet.loan_approval_api.entity.User;
import com.abhijeet.loan_approval_api.repository.UserRepository;
import com.abhijeet.loan_approval_api.security.JwtUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth Controller", description = "APIs for Authentication")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final String officerUsername;

    public AuthController(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          AuthenticationManager authenticationManager, JwtUtil jwtUtil,
                          @Value("${admin.username:}") String officerUsername) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.officerUsername = officerUsername;
    }

    @Operation(summary = "Register a new user",
               description = "Username of 3-50 characters, password of at least 8")
    @SecurityRequirements
    @PostMapping("/register")
    public Map<String, String> register(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");
        if (username == null || !username.matches("[A-Za-z0-9._@-]{3,50}")) {
            throw new IllegalArgumentException("Username must be 3-50 letters, digits or . _ @ -");
        }
        // BCrypt only uses the first 72 bytes.
        if (password == null || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be 8 to 72 characters");
        }
        if (username.equalsIgnoreCase(officerUsername) || userRepository.findByUsername(username) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already taken");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole("USER");
        userRepository.save(user);
        return Map.of("message", "User registered successfully!");
    }

    @Operation(summary = "Login",
               description = "Login with username and password - returns JWT token")
    @SecurityRequirements
    @PostMapping("/login")
    public Map<String, String> login(@RequestBody Map<String, String> request) {
        String username = request.get("username");
        String password = request.get("password");
        if (username == null || password == null) {
            throw new IllegalArgumentException("Username and password are required");
        }
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, password));
        return Map.of("token", jwtUtil.generateToken(username), "message", "Login successful!",
            "role", userRepository.findByUsername(username).getRole());
    }
}
