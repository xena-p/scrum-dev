package com.ax.backend.auth.service;
import com.ax.backend.auth.model.entity.User;
import com.ax.backend.auth.repository.UserRepository;
import com.ax.backend.auth.model.dto.AuthResponse;
import com.ax.backend.auth.model.dto.AuthRequest;
import com.ax.backend.auth.model.dto.RefreshRequest;
import com.ax.backend.auth.security.TokenService;
import com.ax.backend.auth.security.JwtService;


import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;


import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import jakarta.transaction.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository repo;
    private final JwtService jwtService;
    private final TokenService tokenService;
    private final AuthenticationManager authenticationManager;

    @Value("${application.security.jwt.refresh-token.expiration:604800000}") // Default: 7 days in ms
    private long refreshExpirationMs;
    
    @Transactional
    public AuthResponse login(AuthRequest request) {
        authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        User user = repo.findByEmail(request.email())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        String access = jwtService.generateAccessToken(user);
        String rawRefresh = tokenService.generateOpaqueToken();

        user.setRefreshTokenHash(tokenService.hashToken(rawRefresh));
        user.setRefreshTokenExpiry(Instant.now().plusMillis(refreshExpirationMs));
        repo.save(user);

        return new AuthResponse(access, rawRefresh);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String rawRefreshToken = request.refreshToken();
        String hashedToken = tokenService.hashToken(rawRefreshToken);
        
        User user = repo.findByRefreshTokenHash(hashedToken)
                .orElseThrow(() -> new RuntimeException("Invalid refresh token"));

        if (user.getRefreshTokenExpiry() == null || user.getRefreshTokenExpiry().isBefore(Instant.now())) {
            throw new RuntimeException("Refresh token has expired");
        }
        
        String newAccess = jwtService.generateAccessToken(user);
        String newRawRefresh = tokenService.generateOpaqueToken();

        user.setRefreshTokenHash(tokenService.hashToken(newRawRefresh));
        user.setRefreshTokenExpiry(Instant.now().plusMillis(refreshExpirationMs));
        repo.save(user);

        return new AuthResponse(newAccess, newRawRefresh);
    }
}