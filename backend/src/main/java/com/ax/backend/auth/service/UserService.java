package com.ax.backend.auth.service;
import com.ax.backend.auth.model.entity.User;
import com.ax.backend.auth.repository.UserRepository;
import com.ax.backend.auth.model.dto.AuthResponse;
import com.ax.backend.auth.model.dto.AuthRequest;
import com.ax.backend.auth.model.dto.RefreshRequest;
import com.ax.backend.auth.security.JwtService;


import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;


import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;


@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository repo;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthResponse login(AuthRequest request) {
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        User user = repo.findByEmail(request.email()).orElseThrow();

        String access = jwtService.generateAccessToken(user);
        String refresh = jwtService.generateRefreshToken(user);
        user.setRefreshToken(refresh);
        repo.save(user);

        return new AuthResponse(access, refresh);
    }

    public AuthResponse refresh(RefreshRequest request) {
        String refreshToken = request.refreshToken();
        
        String email = jwtService.extractEmail(refreshToken);
        User user = repo.findByEmail(email).orElseThrow();

        if (!refreshToken.equals(user.getRefreshToken())) {
            throw new RuntimeException("Invalid refresh token");
        }

        String newAccess = jwtService.generateAccessToken(user);
        String newRefresh = jwtService.generateRefreshToken(user);

        user.setRefreshToken(newRefresh);
        repo.save(user);

        return new AuthResponse(newAccess, newRefresh);
    }
}