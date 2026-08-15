package com.ax.backend.auth.controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.ax.backend.auth.service.UserService;
import com.ax.backend.auth.model.dto.AuthRequest;
import com.ax.backend.auth.model.dto.AuthResponse;
import com.ax.backend.auth.model.dto.RefreshRequest;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class UserController {

    private final UserService service;

    // @PostMapping("/register")
    // public AuthResponse register(@RequestBody RegisterRequest request) {
    //     return service.register(request);
    // }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody AuthRequest request) {
        return service.login(request);
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@RequestBody RefreshRequest request) {
        // Access the token using the record's accessor method: request.refreshToken()
        return service.refresh(request);
    }
}