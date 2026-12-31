package riste.kostadinov.graduation.project.services.impl;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import riste.kostadinov.graduation.project.domains.Role;
import riste.kostadinov.graduation.project.domains.enums.RoleName;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.PatientDTO;
import riste.kostadinov.graduation.project.domains.dtos.PatientRequest;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.PatientNotFoundException;
import riste.kostadinov.graduation.project.exceptions.UserAlreadyExistException;
import riste.kostadinov.graduation.project.repositories.RoleRepository;
import riste.kostadinov.graduation.project.repositories.UserRepository;
import riste.kostadinov.graduation.project.services.PatientService;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@AllArgsConstructor
@Slf4j
public class PatientServiceImpl implements PatientService {
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository repository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public List<PatientDTO> listAll() {
        return repository.findAllPatients().stream()
                .map(user -> new PatientDTO(user.getId(), user.getFirstName(), user.getLastName(), user.isInsurance()))
                .toList();
    }

    @Override
    public User findById(Long id) {
        return repository.findById(id)
                .filter(user -> user.hasRole(RoleName.PATIENT))
                .orElseThrow(() -> new PatientNotFoundException("Patient with id " + id + " not found"));
    }

    @Override
    public User findByEmail(String email) {
        return repository.findByEmail(User.normalizeEmail(email))
                .filter(user -> user.hasRole(RoleName.PATIENT))
                .orElseThrow(() -> new PatientNotFoundException("Patient with email " + email + " not found"));
    }

    @Override
    @Transactional
    public User save(PatientRequest request) {
        String email = User.normalizeEmail(request.email());
        if (StringUtils.isAnyBlank(email, request.password(), request.firstName(), request.lastName())) {
            throw new InvalidRequestException("First name, last name, email and password are required");
        }
        if (request.password().length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidRequestException("The password must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (repository.findByEmail(email).isPresent()) {
            throw new UserAlreadyExistException("User with email " + email + " already exists");
        }
        Role patientRole = roleRepository.findByName(RoleName.PATIENT)
                .orElseThrow(() -> new IllegalStateException("The PATIENT role is missing"));
        var patient = new User();
        patient.setRoles(new HashSet<>(Set.of(patientRole)));
        patient.setPassword(passwordEncoder.encode(request.password()));
        copyDetails(request, email, patient);
        User saved = repository.save(patient);
        log.info("Created patient {}", saved.getId());
        return saved;
    }

    @Override
    @Transactional
    public User edit(Long id, PatientRequest request) {
        User patient = findPatientOnlyAccount(id);
        String email = User.normalizeEmail(request.email());
        if (StringUtils.isAnyBlank(email, request.firstName(), request.lastName())) {
            throw new InvalidRequestException("First name, last name and email are required");
        }
        if (repository.existsByEmailAndIdNot(email, id)) {
            throw new UserAlreadyExistException("User with email " + email + " already exists");
        }
        copyDetails(request, email, patient);
        return repository.save(patient);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        repository.delete(findPatientOnlyAccount(id));
    }

    /** Staff and admins who are also patients are managed as users, where the stricter rules apply. */
    private User findPatientOnlyAccount(Long id) {
        User patient = findById(id);
        if (patient.getRoles().size() > 1) {
            throw new AccessDeniedException("This account has other roles; manage it under users");
        }
        return patient;
    }

    private static void copyDetails(PatientRequest request, String email, User patient) {
        patient.setFirstName(request.firstName());
        patient.setLastName(request.lastName());
        patient.setEmail(email);
        // Patients have no separate username; the column is only a display name.
        patient.setUsername(email);
        patient.setPhoneNumber(request.phoneNumber());
        patient.setInsurance(request.insurance());
    }
}
