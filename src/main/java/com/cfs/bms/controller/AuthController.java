package com.cfs.bms.controller;

import com.cfs.bms.dto.AuthResponse;
import com.cfs.bms.dto.LoginRequest;
import com.cfs.bms.dto.SignUpRequest;
import com.cfs.bms.model.User;
import com.cfs.bms.model.Role;
import com.cfs.bms.repository.UserRepository;
import com.cfs.bms.security.JwtUtil;
import com.cfs.bms.security.MyUserDetailsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final MyUserDetailsService userDetailsService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthController(AuthenticationManager authenticationManager, JwtUtil jwtUtil,
                         MyUserDetailsService userDetailsService, UserRepository userRepository,
                         PasswordEncoder passwordEncoder) {
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        log.info("POST /api/auth/login - Login attempt for email: {}", request.getEmail());
        try {
            authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword()));
            
            final UserDetails userDetails = userDetailsService.loadUserByUsername(request.getEmail());
            final User user = userRepository.findByEmail(request.getEmail())
                    .orElseThrow(() -> new RuntimeException("User not found after authentication"));
            final String jwt = jwtUtil.generateToken(userDetails.getUsername(), user.getRole().name());
            
            log.info("Login successful for user: {}", request.getEmail());
            return ResponseEntity.ok(new AuthResponse(jwt, user.getRole().name(), user.getName(), user.getEmail()));
        } catch (Exception e) {
            log.error("Login failed for email: {} - {}", request.getEmail(), e.getMessage());
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid credentials"));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody SignUpRequest request) {
        log.info("POST /api/auth/register - Registration attempt for email: {}", request.getEmail());
        
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            log.warn("Registration failed - Email already exists: {}", request.getEmail());
            return ResponseEntity.badRequest().body(Map.of("error", "Email already registered"));
        }
        
        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhoneNumber(request.getPhoneNumber());
        user.setRole(Role.ROLE_USER);
        
        userRepository.save(user);
        log.info("User registered successfully with email: {}", request.getEmail());
        return ResponseEntity.ok(Map.of("message", "User registered successfully"));
    }
}