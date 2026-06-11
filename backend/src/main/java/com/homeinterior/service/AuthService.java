package com.homeinterior.service;

import com.homeinterior.dto.AuthDtos.AuthResponse;
import com.homeinterior.dto.AuthDtos.ChangePasswordRequest;
import com.homeinterior.dto.AuthDtos.LoginRequest;
import com.homeinterior.dto.AuthDtos.ProfileResponse;
import com.homeinterior.dto.AuthDtos.RegisterRequest;
import com.homeinterior.dto.AuthDtos.UpdateProfileRequest;
import com.homeinterior.exception.ApiConflictException;
import com.homeinterior.exception.ApiValidationException;
import com.homeinterior.model.User;
import com.homeinterior.repository.UserRepository;
import com.homeinterior.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ApiConflictException("Email is already registered");
        }
        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        return response(user);
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        User user = userRepository.findByEmail(email).orElseThrow();
        return response(user);
    }

    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email).orElseThrow();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ApiValidationException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new ApiValidationException("New password must be different from the current password");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    public ProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setName(request.name().trim());
        userRepository.save(user);
        return new ProfileResponse(user.getId(), user.getName(), user.getEmail());
    }

    private AuthResponse response(User user) {
        return new AuthResponse(jwtService.generateToken(user), user.getId(), user.getName(), user.getEmail());
    }
}
