package riste.kostadinov.graduation.project.configuration;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.repositories.UserRepository;
import riste.kostadinov.graduation.project.services.JwtService;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.user;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.ADMIN;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {
    @Mock JwtService jwtService;
    @Mock UserRepository userRepository;
    @Mock FilterChain chain;
    @InjectMocks JwtAuthenticationFilter filter;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validTokenSignsTheUserInWithTheirRoles() throws Exception {
        User admin = user(2, ADMIN);
        when(jwtService.extractUserId("good")).thenReturn(2L);
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));

        Authentication authentication = run("/api/users", "Bearer good");

        assertSame(admin, authentication.getPrincipal());
        assertEquals("ADMIN", authentication.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void badTokenAndDeletedUserStayAnonymous() throws Exception {
        when(jwtService.extractUserId("bad")).thenThrow(new JwtException("bad"));
        assertNull(run("/api/users", "Bearer bad"));

        when(jwtService.extractUserId("deleted")).thenReturn(9L);
        when(userRepository.findById(9L)).thenReturn(Optional.empty());
        assertNull(run("/api/users", "Bearer deleted"));
    }

    @Test
    void ignoresTokensOnPublicUrlsAndMissingHeaders() throws Exception {
        assertNull(run("/api/public/locations", "Bearer good"));
        assertNull(run("/api/v1/auth/sign_in", "Bearer good"));
        assertNull(run("/api/users", null));
        assertNull(run("/api/users", "Basic abc"));
        verifyNoInteractions(jwtService);
    }

    /** Runs the filter, checks the request always continues, and returns who is signed in. */
    private Authentication run(String url, String header) throws Exception {
        clearInvocations(chain);
        var request = new MockHttpServletRequest("GET", url);
        if (header != null) {
            request.addHeader("Authorization", header);
        }
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(), any());
        return SecurityContextHolder.getContext().getAuthentication();
    }
}
