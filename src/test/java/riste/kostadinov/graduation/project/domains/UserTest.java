package riste.kostadinov.graduation.project.domains;

import org.junit.jupiter.api.Test;

import riste.kostadinov.graduation.project.domains.enums.RoleName;

import static org.junit.jupiter.api.Assertions.*;
import static riste.kostadinov.graduation.project.TestAccounts.user;

class UserTest {
    @Test
    void normalizesEmails() {
        assertEquals("ana@mail.com", User.normalizeEmail("  Ana@Mail.COM "));
        assertNull(User.normalizeEmail(null));
    }

    @Test
    void onlyAdminRolesArePlatformAdmins() {
        assertTrue(user(1, RoleName.SUPER_ADMIN).isPlatformAdmin());
        assertTrue(user(1, RoleName.ADMIN).isPlatformAdmin());
        assertFalse(user(1, RoleName.CLINIC_STAFF).isPlatformAdmin());
        assertFalse(user(1, RoleName.PATIENT).isPlatformAdmin());
        assertFalse(user(1).isPlatformAdmin());
    }

    @Test
    void toStringHidesThePassword() {
        assertFalse(user(1).toString().contains("old-hash"));
    }
}
