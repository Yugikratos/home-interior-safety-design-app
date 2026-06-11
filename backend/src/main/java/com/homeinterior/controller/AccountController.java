package com.homeinterior.controller;

import com.homeinterior.dto.AuthDtos.ChangePasswordRequest;
import com.homeinterior.dto.AuthDtos.ProfileResponse;
import com.homeinterior.dto.AuthDtos.UpdateProfileRequest;
import com.homeinterior.service.AuthService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/account")
public class AccountController {
    private final AuthService authService;

    public AccountController(AuthService authService) {
        this.authService = authService;
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request, Principal principal) {
        authService.changePassword(principal.getName(), request);
    }

    @PutMapping("/profile")
    public ProfileResponse updateProfile(@Valid @RequestBody UpdateProfileRequest request, Principal principal) {
        return authService.updateProfile(principal.getName(), request);
    }
}
