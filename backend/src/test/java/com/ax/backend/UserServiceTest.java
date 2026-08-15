package com.ax.backend;
import com.ax.backend.auth.model.dto.AuthRequest;
import com.ax.backend.auth.model.dto.AuthResponse;
import com.ax.backend.auth.model.dto.RefreshRequest;
//import com.ax.backend.auth.model.entity.Role;
import com.ax.backend.auth.model.entity.User;
import com.ax.backend.auth.repository.UserRepository;
import com.ax.backend.auth.security.JwtService;
import com.ax.backend.auth.service.UserService;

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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    private JwtService jwtService;

    @Mock
    private AuthenticationManager authenticationManager;

    @InjectMocks
    private UserService userService;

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
        when(jwtService.generateRefreshToken(mockUser)).thenReturn("refresh-token-" + email);

        // Act
        AuthResponse response = userService.login(request);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isEqualTo("access-token-" + email);
        assertThat(response.refreshToken()).isEqualTo("refresh-token-" + email);
        assertThat(mockUser.getRefreshToken()).isEqualTo("refresh-token-" + email);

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
        verify(userRepository, never()).save(any(User.class));
    }

    // ==========================================
    // REFRESH TOKEN TESTS
    // ==========================================

    @Test
    @DisplayName("refresh: should rotate tokens and save new refresh token when valid")
    void refresh_ValidToken_Success() {
        // Arrange
        String oldRefreshToken = "valid-refresh-token";
        RefreshRequest request = new RefreshRequest(oldRefreshToken);

        User mockUser = new User();
        mockUser.setEmail("dev@example.com");
        mockUser.setRefreshToken(oldRefreshToken);

        when(jwtService.extractEmail(oldRefreshToken)).thenReturn("dev@example.com");
        when(userRepository.findByEmail("dev@example.com")).thenReturn(Optional.of(mockUser));
        when(jwtService.generateAccessToken(mockUser)).thenReturn("new-access-token");
        when(jwtService.generateRefreshToken(mockUser)).thenReturn("new-refresh-token");

        // Act
        AuthResponse response = userService.refresh(request);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.accessToken()).isEqualTo("new-access-token");
        assertThat(response.refreshToken()).isEqualTo("new-refresh-token");
        assertThat(mockUser.getRefreshToken()).isEqualTo("new-refresh-token");

        verify(jwtService).extractEmail(oldRefreshToken);
        verify(userRepository).save(mockUser);
    }

    @Test
    @DisplayName("refresh: should throw RuntimeException when token does not match database")
    void refresh_TokenMismatch_ThrowsRuntimeException() {
        // Arrange
        String passedToken = "tampered-token";
        RefreshRequest request = new RefreshRequest(passedToken);

        User mockUser = new User();
        mockUser.setEmail("dev@example.com");
        mockUser.setRefreshToken("actual-database-token");

        when(jwtService.extractEmail(passedToken)).thenReturn("dev@example.com");
        when(userRepository.findByEmail("dev@example.com")).thenReturn(Optional.of(mockUser));

        // Act & Assert
        assertThatThrownBy(() -> userService.refresh(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Invalid refresh token");

        verify(jwtService, never()).generateAccessToken(any(User.class));
        verify(jwtService, never()).generateRefreshToken(any(User.class));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("refresh: should throw NoSuchElementException when email from token does not exist in database")
    void refresh_UserNotFound_ThrowsNoSuchElementException() {
        // Arrange
        String refreshToken = "token-for-deleted-user";
        RefreshRequest request = new RefreshRequest(refreshToken);

        when(jwtService.extractEmail(refreshToken)).thenReturn("deleted@example.com");
        when(userRepository.findByEmail("deleted@example.com")).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> userService.refresh(request))
                .isInstanceOf(NoSuchElementException.class);

        verify(userRepository, never()).save(any(User.class));
    }
}
