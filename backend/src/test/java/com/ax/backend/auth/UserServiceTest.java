package com.ax.backend.auth;
import com.ax.backend.auth.model.dto.AuthRequest;
import com.ax.backend.auth.model.dto.AuthResponse;
import com.ax.backend.auth.model.dto.RefreshRequest;
//import com.ax.backend.auth.model.entity.Role;
import com.ax.backend.auth.model.entity.User;
import com.ax.backend.auth.repository.UserRepository;
import com.ax.backend.auth.security.JwtService;
import com.ax.backend.auth.service.UserService;
import com.ax.backend.auth.security.TokenService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private TokenService tokenService;

    @Mock
    private JwtService jwtService;

    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private UserService userService;

    private static final long REFRESH_EXPIRATION_MS = 604800000L; // 7 days

    @BeforeEach
    void setUp() {
        // Sets the private @Value field on the mocked instance
        ReflectionTestUtils.setField(userService, "refreshExpirationMs", REFRESH_EXPIRATION_MS);
    }

    @ParameterizedTest(name = "login: should authenticate and generate tokens for user {0}")
    @CsvSource({
        "dev@example.com, dev123",
        "client@example.com, client123",
        "rep@example.com, rep123"
    })

    @DisplayName("login: should return tokens and persist refresh token for all users")
    void login_ConfiguredRoles_Success(String email, String password) {
        // Arrange
        AuthRequest request = new AuthRequest(email, password);
        User mockUser = new User();
        mockUser.setEmail(email);

        when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));
        when(jwtService.generateAccessToken(mockUser)).thenReturn("access-token-" + email);
        when(tokenService.generateOpaqueToken()).thenReturn("raw-refresh-token-" + email);
        when(tokenService.hashToken("raw-refresh-token-" + email)).thenReturn("hashed-refresh-token-" + email);

        // Act
        AuthResponse response = userService.login(request);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isEqualTo("access-token-" + email);
        assertThat(response.refreshToken()).isEqualTo("raw-refresh-token-" + email);
        assertThat(mockUser.getRefreshTokenHash()).isEqualTo("hashed-refresh-token-" + email);
        assertThat(mockUser.getRefreshTokenExpiry()).isNotNull();
        assertThat(mockUser.getRefreshTokenExpiry()).isAfter(Instant.now());

        verify(authenticationManager).authenticate(
            new UsernamePasswordAuthenticationToken(email, password)
        );
        verify(userRepository).save(mockUser);
    }

    @Test
    @DisplayName("login: should propagate exception when credentials are invalid")
    void login_InvalidCredentials_ThrowsBadCredentialsException() {
        // Arrange
        AuthRequest request = new AuthRequest("dev@example.com", "wrong-password");

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        // Act & Assert
        assertThatThrownBy(() -> userService.login(request))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Bad credentials");

        verify(userRepository, never()).findByEmail(anyString());
        verify(jwtService, never()).generateAccessToken(any(User.class));
        verify(tokenService, never()).generateOpaqueToken();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("login: should throw NoSuchElementException when user is authenticated but not in database")
    void login_UserNotFoundInDatabase_ThrowsNoSuchElementException() {
        // Arrange
        AuthRequest request = new AuthRequest("missing@example.com", "password123");

        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> userService.login(request))
                .isInstanceOf(NoSuchElementException.class);

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        verify(jwtService, never()).generateAccessToken(any(User.class));
        verify(tokenService, never()).generateOpaqueToken();
        verify(userRepository, never()).save(any(User.class));
    }

    // ==========================================
    // REFRESH TOKEN TESTS
    // ==========================================

    @Test
    @DisplayName("refresh: should rotate tokens and save new refresh token when valid")
    void refresh_ValidToken_Success() {
        // Arrange
    String rawOldToken = "valid-raw-refresh-token";
        String hashedOldToken = "hashed-old-token";
        RefreshRequest request = new RefreshRequest(rawOldToken);

        User mockUser = new User();
        mockUser.setEmail("dev@example.com");
        mockUser.setRefreshTokenHash(hashedOldToken);
        mockUser.setRefreshTokenExpiry(Instant.now().plus(7, ChronoUnit.DAYS));

        when(tokenService.hashToken(rawOldToken)).thenReturn(hashedOldToken);
        when(userRepository.findByRefreshTokenHash(hashedOldToken)).thenReturn(Optional.of(mockUser));
        when(jwtService.generateAccessToken(mockUser)).thenReturn("new-access-token");
        when(tokenService.generateOpaqueToken()).thenReturn("new-raw-refresh-token");
        when(tokenService.hashToken("new-raw-refresh-token")).thenReturn("new-hashed-refresh-token");

        // Act
        AuthResponse response = userService.refresh(request);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isEqualTo("new-access-token");
        assertThat(response.refreshToken()).isEqualTo("new-raw-refresh-token");
        assertThat(mockUser.getRefreshTokenHash()).isEqualTo("new-hashed-refresh-token");
        assertThat(mockUser.getRefreshTokenExpiry()).isAfter(Instant.now());

        verify(userRepository).save(mockUser);
    }

    @Test
    @DisplayName("refresh: should throw RuntimeException when token does not match database")
    void refresh_TokenMismatch_ThrowsRuntimeException() {
        // Arrange
        String rawToken = "expired-raw-token";
        String hashedToken = "hashed-expired-token";
        RefreshRequest request = new RefreshRequest(rawToken);

        User mockUser = new User();
        mockUser.setRefreshTokenHash(hashedToken);
        mockUser.setRefreshTokenExpiry(Instant.now().minus(1, ChronoUnit.DAYS)); // Expired yesterday

        when(tokenService.hashToken(rawToken)).thenReturn(hashedToken);
        when(userRepository.findByRefreshTokenHash(hashedToken)).thenReturn(Optional.of(mockUser));

        // Act & Assert
        assertThatThrownBy(() -> userService.refresh(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Refresh token has expired");

        verify(jwtService, never()).generateAccessToken(any(User.class));
        verify(tokenService, never()).generateOpaqueToken();
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("refresh: should throw NoSuchElementException when email from token does not exist in database")
    void refresh_UserNotFound_ThrowsNoSuchElementException() {
        // Arrange
        String rawToken = "unknown-raw-token";
        String hashedToken = "unknown-hash";
        RefreshRequest request = new RefreshRequest(rawToken);

        when(tokenService.hashToken(rawToken)).thenReturn(hashedToken);
        when(userRepository.findByRefreshTokenHash(hashedToken)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> userService.refresh(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Invalid refresh token");

        verify(jwtService, never()).generateAccessToken(any(User.class));
        verify(tokenService, never()).generateOpaqueToken();
        verify(userRepository, never()).save(any(User.class));
    }
}
