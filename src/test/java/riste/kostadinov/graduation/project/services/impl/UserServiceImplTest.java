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
import riste.kostadinov.graduation.project.domains.Role;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.CreateUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.EditUserRequest;
import riste.kostadinov.graduation.project.domains.enums.RoleName;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.UserAlreadyExistException;
import riste.kostadinov.graduation.project.exceptions.UserNotFoundException;
import riste.kostadinov.graduation.project.repositories.UserRepository;
import riste.kostadinov.graduation.project.services.ResourceService;
import riste.kostadinov.graduation.project.services.RoleService;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.*;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceImplTest {
    @Mock RoleService roleService;
    @Mock ResourceService resourceService;
    @Mock UserRepository repository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks UserServiceImpl service;

    private final User superAdmin = user(1, SUPER_ADMIN);
    private final User admin = user(2, ADMIN);

    @BeforeEach
    void setUp() {
        when(roleService.findAllByIdIn(anyList())).thenAnswer(call -> {
            List<Long> ids = call.getArgument(0);
            return Stream.of(SUPER_ADMIN, ADMIN, CLINIC_STAFF, PATIENT)
                    .map(name -> role(name)).filter(role -> ids.contains(role.getId())).toList();
        });
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(passwordEncoder.encode(any())).thenAnswer(call -> "hash:" + call.getArgument(0));
        when(resourceService.findById(3L)).thenReturn(clinic(3));
    }

    @Test
    void adminCreatesClinicStaff() {
        User created = service.create(create(" New@Test.com ", CLINIC_STAFF, 3L), admin);

        assertEquals("new@test.com", created.getEmail());
        assertEquals("hash:secret123", created.getPassword());
        assertEquals(3L, created.getClinic().getId());
    }

    @Test
    void clinicStaffNeedAClinic() {
        assertThrows(InvalidRequestException.class, () -> service.create(create("n@test.com", CLINIC_STAFF, null), admin));
        verify(repository, never()).save(any());
    }

    @Test
    void onlyStaffKeepAClinic() {
        assertNull(service.create(create("n@test.com", ADMIN, 3L), superAdmin).getClinic());
    }

    @Test
    void onlySuperAdminCreatesAdmins() {
        assertThrows(AccessDeniedException.class, () -> service.create(create("n@test.com", ADMIN, null), admin));
        assertThrows(AccessDeniedException.class, () -> service.create(create("n@test.com", SUPER_ADMIN, null), admin));
        assertTrue(service.create(create("n@test.com", ADMIN, null), superAdmin).hasRole(ADMIN));
    }

    @Test
    void rejectsTakenEmailMissingFieldsAndUnknownRoles() {
        when(repository.findByEmail("taken@test.com")).thenReturn(Optional.of(user(9)));
        assertThrows(UserAlreadyExistException.class, () -> service.create(create("TAKEN@test.com", PATIENT, null), admin));
        assertThrows(InvalidRequestException.class, () -> service.create(create(" ", PATIENT, null), admin));
        var unknownRole = new CreateUserRequest("F", "L", "u", "n@test.com", "secret123", List.of(99L), null);
        assertThrows(InvalidRequestException.class, () -> service.create(unknownRole, admin));
    }

    @Test
    void adminCannotTouchAdminAccounts() {
        existing(superAdmin);
        User otherAdmin = existing(user(7, ADMIN));

        assertThrows(AccessDeniedException.class, () -> service.editUser(1L, edit(superAdmin, null, SUPER_ADMIN), admin));
        assertThrows(AccessDeniedException.class, () -> service.editUser(7L, edit(otherAdmin, null, ADMIN), admin));
        assertThrows(AccessDeniedException.class, () -> service.delete(7L, admin));
        verify(repository, never()).save(any());
        verify(repository, never()).delete(any());
    }

    @Test
    void adminCannotPromoteAnyoneIncludingThemselves() {
        existing(admin);
        User staff = existing(staffOf(8, 3));

        assertThrows(AccessDeniedException.class, () -> service.editUser(2L, edit(admin, null, ADMIN, SUPER_ADMIN), admin));
        assertThrows(AccessDeniedException.class, () -> service.editUser(8L, edit(staff, null, ADMIN), admin));
    }

    @Test
    void adminEditsTheirOwnDetails() {
        existing(admin);
        assertTrue(service.editUser(2L, edit(admin, "changed123", ADMIN), admin).hasRole(ADMIN));
        assertEquals("hash:changed123", admin.getPassword());
    }

    @Test
    void superAdminCannotLockThemselvesOut() {
        existing(superAdmin);
        assertThrows(AccessDeniedException.class, () -> service.editUser(1L, edit(superAdmin, null, ADMIN), superAdmin));
        assertThrows(AccessDeniedException.class, () -> service.delete(1L, superAdmin));
    }

    @Test
    void superAdminRemovesAnAdmin() {
        User target = existing(user(7, ADMIN));
        service.delete(7L, superAdmin);
        verify(repository).delete(target);
    }

    @Test
    void blankPasswordAndMissingClinicKeepCurrentValues() {
        User staff = existing(staffOf(8, 3));
        service.editUser(8L, edit(staff, " ", CLINIC_STAFF), admin);
        assertEquals("old-hash", staff.getPassword());
        assertEquals(3L, staff.getClinic().getId());
    }

    @Test
    void editRejectsAnotherAccountsEmail() {
        User staff = existing(staffOf(8, 3));
        when(repository.existsByEmailAndIdNot(staff.getEmail(), 8L)).thenReturn(true);
        assertThrows(UserAlreadyExistException.class, () -> service.editUser(8L, edit(staff, null, CLINIC_STAFF), admin));
    }

    @Test
    void unknownUserIsNotFound() {
        assertThrows(UserNotFoundException.class, () -> service.findById(404L));
        assertThrows(UserNotFoundException.class, () -> service.findByEmail("nobody@test.com"));
    }

    private User existing(User user) {
        when(repository.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    private static CreateUserRequest create(String email, RoleName role, Long clinicId) {
        return new CreateUserRequest("F", "L", "name", email, "secret123", List.of(role(role).getId()), clinicId);
    }

    private static EditUserRequest edit(User user, String password, RoleName... roles) {
        return new EditUserRequest("F", "L", user.getUsername(), user.getEmail(), password,
                Stream.of(roles).map(name -> role(name).getId()).toList(), null);
    }
}
