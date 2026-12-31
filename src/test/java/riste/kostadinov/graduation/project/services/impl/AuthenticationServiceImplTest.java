package riste.kostadinov.graduation.project.services.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.PatientRequest;
import riste.kostadinov.graduation.project.domains.dtos.SignInRequest;
import riste.kostadinov.graduation.project.services.JwtService;
import riste.kostadinov.graduation.project.services.PatientService;
import riste.kostadinov.graduation.project.services.UserService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.user;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.PATIENT;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {
    @Mock JwtService jwtService;
    @Mock AuthenticationManager authenticationManager;
    @Mock UserService userService;
    @Mock PatientService patientService;
    @InjectMocks AuthenticationServiceImpl service;

    private final User patient = user(5, PATIENT);

    @Test
    void signUpCreatesAPatientAndReturnsAToken() {
        var request = new PatientRequest("A", "B", "user5@test.com", null, false, "secret123");
        when(patientService.save(request)).thenReturn(patient);
        when(jwtService.generateToken(patient)).thenReturn("token");

        var response = service.signUp(request);

        assertEquals("token", response.token());
        assertEquals(patient.getRoles(), response.roles());
    }

    @Test
    void signInReturnsAToken() {
        when(userService.findByEmail("user5@test.com")).thenReturn(patient);
        when(jwtService.generateToken(patient)).thenReturn("token");
        assertEquals("token", service.signIn(new SignInRequest("user5@test.com", "secret123")).token());
    }

    @Test
    void wrongPasswordGetsNoToken() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        var request = new SignInRequest("user5@test.com", "wrong");
        assertThrows(BadCredentialsException.class, () -> service.signIn(request));
        verifyNoInteractions(jwtService);
    }
}
