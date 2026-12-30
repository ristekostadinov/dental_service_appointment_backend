package riste.kostadinov.graduation.project.services.impl;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import riste.kostadinov.graduation.project.domains.Role;
import riste.kostadinov.graduation.project.domains.RoleName;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.CreateUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.DoctorDTO;
import riste.kostadinov.graduation.project.domains.dtos.EditUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.UserDTO;
import riste.kostadinov.graduation.project.domains.dtos.projections.DoctorProjection;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.UserAlreadyExistException;
import riste.kostadinov.graduation.project.exceptions.UserNotFoundException;
import riste.kostadinov.graduation.project.repositories.UserRepository;
import riste.kostadinov.graduation.project.services.ResourceService;
import riste.kostadinov.graduation.project.services.RoleService;
import riste.kostadinov.graduation.project.services.UserService;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {
    private static final String SUPER_ADMIN_EMAIL = "super@admin.com";
    private static final Set<String> ADMIN_ROLES = Set.of(RoleName.SUPER_ADMIN, RoleName.ADMIN);

    private final RoleService roleService;
    private final ResourceService resourceService;
    private final UserRepository repository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public User create(CreateUserRequest request, User actor) {
        String email = User.normalizeEmail(request.email());
        if (StringUtils.isAnyBlank(email, request.username(), request.password(), request.firstName(), request.lastName())) {
            throw new InvalidRequestException("First name, last name, username, email and password are required");
        }
        if (repository.findByEmail(email).isPresent()) {
            throw new UserAlreadyExistException("User with email " + email + " already exists");
        }
        Set<Role> roles = findRoles(request.rolesId());
        requireSuperAdminToChangeAdminRoles(Set.of(), roles, actor);

        var user = new User();
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setUsername(request.username());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRoles(roles);
        assignClinic(user, request.clinicId());
        User saved = repository.save(user);
        log.info("User {} created user {}", actor.getId(), saved.getId());
        return saved;
    }

    @Override
    public User findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User with id " + id + " not found"));
    }

    @Override
    public User findByEmail(String email) {
        return repository.findByEmail(User.normalizeEmail(email))
                .orElseThrow(() -> new UserNotFoundException("User with email " + email + " not found"));
    }

    @Override
    public List<UserDTO> listAll() {
        return repository.findAllNonPatients(SUPER_ADMIN_EMAIL)
                .stream()
                .map(user -> new UserDTO(user.getId(), user.getUsername(), user.getRoles()))
                .toList();
    }

    @Override
    @Transactional
    public User editUser(Long id, EditUserRequest request, User actor) {
        User user = findById(id);
        boolean self = user.getId().equals(actor.getId());
        if (!self) {
            requireSuperAdminForAdminAccount(user, actor);
        }
        String email = User.normalizeEmail(request.email());
        if (StringUtils.isAnyBlank(email, request.username(), request.firstName(), request.lastName())) {
            throw new InvalidRequestException("First name, last name, username and email are required");
        }
        if (repository.existsByEmailAndIdNot(email, id)) {
            throw new UserAlreadyExistException("User with email " + email + " already exists");
        }
        Set<Role> roles = findRoles(request.rolesId());
        requireSuperAdminToChangeAdminRoles(user.getRoles(), roles, actor);
        if (self && user.hasRole(RoleName.SUPER_ADMIN) && !names(roles).contains(RoleName.SUPER_ADMIN)) {
            throw new AccessDeniedException("You cannot remove your own super admin role");
        }

        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setUsername(request.username());
        user.setEmail(email);
        if (StringUtils.isNotBlank(request.password())) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }
        user.setRoles(roles);
        assignClinic(user, request.clinicId());
        log.info("User {} edited user {}", actor.getId(), id);
        return repository.save(user);
    }

    @Override
    @Transactional
    public void delete(Long id, User actor) {
        User user = findById(id);
        if (user.getId().equals(actor.getId())) {
            throw new AccessDeniedException("You cannot delete your own account");
        }
        requireSuperAdminForAdminAccount(user, actor);
        repository.delete(user);
        log.info("User {} deleted user {}", actor.getId(), id);
    }

    @Override
    public List<DoctorDTO> findAllDoctors() {
        return repository.findAllDoctors()
                .stream()
                .map(DoctorProjection::toDTO)
                .toList();
    }

    private Set<Role> findRoles(List<Long> ids) {
        Set<Long> wanted = ids == null ? Set.of() : new HashSet<>(ids);
        Set<Role> roles = new HashSet<>(roleService.findAllByIdIn(List.copyOf(wanted)));
        if (roles.size() != wanted.size()) {
            throw new InvalidRequestException("Unknown role id");
        }
        return roles;
    }

    private void assignClinic(User user, Long clinicId) {
        if (!user.hasRole(RoleName.CLINIC_STAFF)) {
            user.setClinic(null);
            return;
        }
        if (clinicId != null) {
            user.setClinic(resourceService.findById(clinicId));
        }
        if (user.getClinic() == null) {
            throw new InvalidRequestException("Clinic staff need a clinicId");
        }
    }

    private static void requireSuperAdminForAdminAccount(User target, User actor) {
        if (target.isPlatformAdmin() && !actor.hasRole(RoleName.SUPER_ADMIN)) {
            throw new AccessDeniedException("Only the super admin can manage admin accounts");
        }
    }

    private static void requireSuperAdminToChangeAdminRoles(Set<Role> before, Set<Role> after, User actor) {
        if (!adminNames(before).equals(adminNames(after)) && !actor.hasRole(RoleName.SUPER_ADMIN)) {
            throw new AccessDeniedException("Only the super admin can add or remove admins");
        }
    }

    private static Set<String> adminNames(Set<Role> roles) {
        return names(roles).stream().filter(ADMIN_ROLES::contains).collect(Collectors.toSet());
    }

    private static Set<String> names(Set<Role> roles) {
        return roles.stream().map(Role::getName).collect(Collectors.toSet());
    }
}
