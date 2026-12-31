package riste.kostadinov.graduation.project.services.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.PatientRequest;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.PatientNotFoundException;
import riste.kostadinov.graduation.project.exceptions.UserAlreadyExistException;
import riste.kostadinov.graduation.project.repositories.RoleRepository;
import riste.kostadinov.graduation.project.repositories.UserRepository;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.*;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatientServiceImplTest {
    @Mock UserRepository repository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks PatientServiceImpl service;

    @BeforeEach
    void setUp() {
        when(roleRepository.findByName(PATIENT)).thenReturn(Optional.of(role(PATIENT)));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(passwordEncoder.encode(any())).thenAnswer(call -> "hash:" + call.getArgument(0));
    }

    @Test
    void savesAnAccountWithOnlyThePatientRole() {
        User saved = service.save(request("Ana@Mail.com", "secret123"));

        assertEquals(Set.of(role(PATIENT)), saved.getRoles());
        assertEquals("ana@mail.com", saved.getEmail());
        assertEquals("ana@mail.com", saved.getUsername());
        assertEquals("hash:secret123", saved.getPassword());
        assertEquals("070123456", saved.getPhoneNumber());
        assertTrue(saved.isInsurance());
    }

    @Test
    void rejectsTakenEmailAndMissingFields() {
        when(repository.findByEmail("ana@mail.com")).thenReturn(Optional.of(user(9)));
        assertThrows(UserAlreadyExistException.class, () -> service.save(request("ANA@mail.com", "secret123")));
        assertThrows(InvalidRequestException.class, () -> service.save(request(null, "secret123")));
        assertThrows(InvalidRequestException.class, () -> service.save(request("b@mail.com", " ")));
        assertThrows(InvalidRequestException.class, () -> service.save(request("b@mail.com", "7-chars")));
        verify(repository, never()).save(any());
    }

    @Test
    void staffAreNotFoundAsPatients() {
        existing(staffOf(8, 3));
        assertThrows(PatientNotFoundException.class, () -> service.findById(8L));
        assertThrows(PatientNotFoundException.class, () -> service.findByEmail("user8@test.com"));
    }

    @Test
    void editKeepsThePassword() {
        User patient = existing(user(5, PATIENT));
        service.edit(5L, request("new@mail.com", null));
        assertEquals("new@mail.com", patient.getEmail());
        assertEquals("old-hash", patient.getPassword());
    }

    @Test
    void editRejectsAnotherAccountsEmail() {
        existing(user(5, PATIENT));
        when(repository.existsByEmailAndIdNot("taken@mail.com", 5L)).thenReturn(true);
        assertThrows(UserAlreadyExistException.class, () -> service.edit(5L, request("taken@mail.com", null)));
    }

    @Test
    void accountsWithOtherRolesAreProtected() {
        existing(user(1, SUPER_ADMIN, PATIENT));
        assertThrows(AccessDeniedException.class, () -> service.edit(1L, request("x@mail.com", null)));
        assertThrows(AccessDeniedException.class, () -> service.delete(1L));
        verify(repository, never()).delete(any());
    }

    @Test
    void deletesAPatient() {
        User patient = existing(user(5, PATIENT));
        service.delete(5L);
        verify(repository).delete(patient);
    }

    private User existing(User user) {
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        when(repository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return user;
    }

    private static PatientRequest request(String email, String password) {
        return new PatientRequest("Ana", "Test", email, "070123456", true, password);
    }
}
