package riste.kostadinov.graduation.project;

import riste.kostadinov.graduation.project.domains.Resource;
import riste.kostadinov.graduation.project.domains.Role;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.enums.RoleName;

import java.util.HashSet;
import java.util.Map;

import static riste.kostadinov.graduation.project.domains.enums.RoleName.*;

/** Builds accounts for unit tests. */
public final class TestAccounts {
    private static final Map<RoleName, Long> ROLE_IDS = Map.of(SUPER_ADMIN, 1L, ADMIN, 2L, CLINIC_STAFF, 4L, PATIENT, 5L);

    private TestAccounts() {
    }

    public static Role role(RoleName name) {
        Role role = new Role();
        role.setId(ROLE_IDS.get(name));
        role.setName(name);
        return role;
    }

    public static User user(long id, RoleName... roles) {
        User user = new User();
        user.setId(id);
        user.setFirstName("First");
        user.setLastName("Last");
        user.setUsername("user" + id);
        user.setEmail("user" + id + "@test.com");
        user.setPassword("old-hash");
        user.setRoles(new HashSet<>());
        for (RoleName role : roles) {
            user.getRoles().add(role(role));
        }
        return user;
    }

    public static Resource clinic(long id) {
        Resource clinic = new Resource();
        clinic.setId(id);
        clinic.setName("Clinic " + id);
        return clinic;
    }

    public static User staffOf(long id, long clinicId) {
        User user = user(id, CLINIC_STAFF);
        user.setClinic(clinic(clinicId));
        return user;
    }
}
