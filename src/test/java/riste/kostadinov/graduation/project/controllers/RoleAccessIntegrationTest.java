package riste.kostadinov.graduation.project.controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import riste.kostadinov.graduation.project.AbstractIntegrationTest;
import riste.kostadinov.graduation.project.domains.enums.RoleName;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.repositories.AppointmentRepository;
import riste.kostadinov.graduation.project.repositories.ResourceRepository;
import riste.kostadinov.graduation.project.repositories.RoleRepository;
import riste.kostadinov.graduation.project.repositories.UserRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoleAccessIntegrationTest extends AbstractIntegrationTest {
    private static final String PASSWORD = "password123";
    // Seeded by the V20 and V22 migrations
    private static final long CLINIC_A = 2;
    private static final long CLINIC_B = 3;
    private static final ZoneId SKOPJE = ZoneId.of("Europe/Skopje");
    // Two days ahead, so that every slot is still free and cancellable
    private static final LocalDate DAY = LocalDate.now(SKOPJE).plusDays(2);

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired ResourceRepository clinics;
    @Autowired AppointmentRepository appointments;
    @Autowired JdbcTemplate jdbc;

    private String superAdmin;
    private String admin;
    private String staffA;
    private String staffB;

    @BeforeEach
    void setUp() throws Exception {
        superAdmin = tokenFor(account("boss@test.com", RoleName.SUPER_ADMIN, null));
        admin = tokenFor(account("admin@test.com", RoleName.ADMIN, null));
        staffA = tokenFor(account("a@test.com", RoleName.CLINIC_STAFF, CLINIC_A));
        staffB = tokenFor(account("b@test.com", RoleName.CLINIC_STAFF, CLINIC_B));
    }

    @AfterEach
    void cleanUp() {
        appointments.deleteAll();
        jdbc.update("delete from users where email like '%@test.com'");
    }

    @Test
    void patientSignsUpAndInButReachesOnlyPublicData() throws Exception {
        signUpPatient("Pat@Test.com");
        String patient = signIn("pat@test.com");

        call(HttpMethod.GET, "/api/public/locations", patient, null).andExpect(status().isOk());
        for (String url : List.of("/api/users", "/api/roles", "/api/patients", "/api/appointments",
                "/api/bookings", "/api/appointments/all/pat@test.com", "/api/resources?page=0&size=5", "/api/categories?page=0&size=5", "/api/unknown")) {
            call(HttpMethod.GET, url, patient, null).andExpect(status().isForbidden());
        }
    }

    @Test
    void oldPatientUrlsStillWork() throws Exception {
        call(HttpMethod.POST, "/api/v1/auth/sign_up_patient", null, patientBody("old@test.com"))
                .andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/auth/sign_in_patient", null, Map.of("email", "old@test.com", "password", PASSWORD))
                .andExpect(status().isOk());
    }

    @Test
    void publicSignUpIgnoresRequestedRoles() throws Exception {
        var body = new java.util.HashMap<>(patientBody("sneaky@test.com"));
        body.put("rolesId", List.of(1, 2));
        body.put("roles", List.of("SUPER_ADMIN"));
        call(HttpMethod.POST, "/api/v1/auth/sign_up", null, body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", hasSize(1)))
                .andExpect(jsonPath("$.roles[0].name").value("PATIENT"));
    }

    @Test
    void missingOrBadCredentialsAnswer401() throws Exception {
        call(HttpMethod.GET, "/api/users", null, null).andExpect(status().isUnauthorized());
        call(HttpMethod.GET, "/api/users", "not.a.token", null).andExpect(status().isUnauthorized());
        call(HttpMethod.POST, "/api/v1/auth/sign_in", null, Map.of("email", "admin@test.com", "password", "wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aUsernameCannotLockOutAnotherAccount() throws Exception {
        call(HttpMethod.POST, "/api/users", admin, userBody("other@test.com", "admin@test.com", RoleName.CLINIC_STAFF, CLINIC_A))
                .andExpect(status().isCreated());
        signIn("admin@test.com");
    }

    @Test
    void onlySuperAdminManagesAdmins() throws Exception {
        long target = users.findByEmail("boss@test.com").orElseThrow().getId();
        var newAdmin = userBody("new@test.com", "new", RoleName.ADMIN, null);

        call(HttpMethod.POST, "/api/users", admin, newAdmin).andExpect(status().isForbidden());
        call(HttpMethod.POST, "/api/users", staffA, newAdmin).andExpect(status().isForbidden());
        call(HttpMethod.DELETE, "/api/users/" + target, admin, null).andExpect(status().isForbidden());
        call(HttpMethod.PUT, "/api/users/" + target, admin, userBody("boss@test.com", "x", RoleName.ADMIN, null))
                .andExpect(status().isForbidden());
        long self = users.findByEmail("admin@test.com").orElseThrow().getId();
        call(HttpMethod.PUT, "/api/users/" + self, admin, userBody("admin@test.com", "x", RoleName.SUPER_ADMIN, null))
                .andExpect(status().isForbidden());

        call(HttpMethod.POST, "/api/users", superAdmin, newAdmin).andExpect(status().isCreated());
    }

    @Test
    void adminCreatesClinicStaffWhoNeedAClinic() throws Exception {
        call(HttpMethod.POST, "/api/users", admin, userBody("s@test.com", "s", RoleName.CLINIC_STAFF, null))
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/users", admin, userBody("s@test.com", "s", RoleName.CLINIC_STAFF, CLINIC_B))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clinicId").value(CLINIC_B));
    }

    @Test
    void adminAccountsCannotBeEditedThroughPatients() throws Exception {
        User both = users.findByEmail("boss@test.com").orElseThrow();
        both.getRoles().add(roles.findByName(RoleName.PATIENT).orElseThrow());
        users.save(both);
        call(HttpMethod.PUT, "/api/patients/" + both.getId(), admin, patientBody("taken@test.com"))
                .andExpect(status().isForbidden());
        call(HttpMethod.DELETE, "/api/patients/" + both.getId(), admin, null).andExpect(status().isForbidden());
    }

    @Test
    void responsesNeverContainPasswords() throws Exception {
        long id = users.findByEmail("a@test.com").orElseThrow().getId();
        String body = call(HttpMethod.GET, "/api/users/" + id, admin, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("password") || body.contains("argon2"), body);
    }

    @Test
    void editingWithoutAPasswordKeepsTheOldOne() throws Exception {
        long id = users.findByEmail("a@test.com").orElseThrow().getId();
        var body = userBody("a@test.com", "renamed", RoleName.CLINIC_STAFF, null);
        body.remove("password");
        call(HttpMethod.PUT, "/api/users/" + id, admin, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.clinicId").value(CLINIC_A));
        signIn("a@test.com");
    }

    @Test
    void staffListShowsNoPatients() throws Exception {
        signUpPatient("p@test.com");
        String body = call(HttpMethod.GET, "/api/users", admin, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("p@test.com"), body);
        call(HttpMethod.GET, "/api/patients", admin, null).andExpect(jsonPath("$[?(@.firstName=='Pat')]", hasSize(1)));
    }

    @Test
    void clinicStaffWorkOnlyWithTheirOwnClinic() throws Exception {
        signUpPatient("p@test.com");
        call(HttpMethod.POST, "/api/appointments/create", staffA, appointmentBody(CLINIC_B))
                .andExpect(status().isForbidden());
        String created = call(HttpMethod.POST, "/api/appointments/create", staffA, appointmentBody(CLINIC_A))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();

        call(HttpMethod.GET, "/api/appointments", staffA, null).andExpect(jsonPath("$", hasSize(1)));
        call(HttpMethod.GET, "/api/appointments", staffB, null).andExpect(jsonPath("$", hasSize(0)));
        call(HttpMethod.GET, "/api/appointments", admin, null).andExpect(jsonPath("$", hasSize(1)));
        call(HttpMethod.GET, "/api/appointments/all/p@test.com", staffA, null).andExpect(jsonPath("$", hasSize(1)));
        call(HttpMethod.GET, "/api/appointments/all/p@test.com", staffB, null).andExpect(jsonPath("$", hasSize(0)));

        call(HttpMethod.PUT, "/api/appointments/" + id + "/cancel", staffB, null).andExpect(status().isForbidden());
        call(HttpMethod.PUT, "/api/appointments/" + id + "/cancel", staffA, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void patientsBookListAndCancelOnlyTheirOwnAppointments() throws Exception {
        signUpPatient("p@test.com");
        signUpPatient("q@test.com");
        String patient = signIn("p@test.com");
        String other = signIn("q@test.com");
        var body = ownAppointmentBody();

        call(HttpMethod.GET, freeSlots(), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(23)))
                .andExpect(jsonPath("$[0].fromDateTime").value(DAY + "T09:00:00" + offset()));
        String created = call(HttpMethod.POST, "/api/my-appointments", patient, body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String cancel = "/api/my-appointments/" + json.readTree(created).get("id").asLong() + "/cancel";
        call(HttpMethod.POST, "/api/my-appointments", other, body).andExpect(status().isConflict());
        call(HttpMethod.GET, freeSlots(), null, null).andExpect(jsonPath("$", hasSize(22)));
        // Staff can't take the patient's time either
        var sameTime = Map.of("fromDateTime", DAY + "T12:00:00" + offset(), "toDateTime", DAY + "T13:00:00" + offset(),
                "patientEmail", "q@test.com", "resourceId", CLINIC_A, "dentalServiceId", 1);
        call(HttpMethod.POST, "/api/appointments/create", staffA, sameTime).andExpect(status().isConflict());

        call(HttpMethod.GET, "/api/my-appointments", patient, null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].cancellable").value(true));
        call(HttpMethod.GET, "/api/my-appointments", other, null).andExpect(jsonPath("$", hasSize(0)));
        call(HttpMethod.GET, "/api/appointments", staffA, null).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].patientEmail").value("p@test.com"));

        call(HttpMethod.PUT, cancel, other, null).andExpect(status().isNotFound());
        call(HttpMethod.PUT, cancel, patient, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        call(HttpMethod.GET, "/api/my-appointments", patient, null).andExpect(jsonPath("$", hasSize(0)));
        call(HttpMethod.GET, freeSlots(), null, null).andExpect(jsonPath("$", hasSize(23)));
    }

    @Test
    void onlyPatientsBookForThemselves() throws Exception {
        call(HttpMethod.POST, "/api/my-appointments", null, ownAppointmentBody()).andExpect(status().isUnauthorized());
        for (String token : List.of(staffA, admin, superAdmin)) {
            call(HttpMethod.POST, "/api/my-appointments", token, ownAppointmentBody()).andExpect(status().isForbidden());
        }
    }

    @Test
    void onlyOneOfManyPatientsGetsASlotTheyBookAtTheSameMoment() throws Exception {
        List<String> tokens = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            signUpPatient("race" + i + "@test.com");
            tokens.add(signIn("race" + i + "@test.com"));
        }
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(tokens.size())) {
            var start = new java.util.concurrent.CountDownLatch(1);
            var answers = tokens.stream().map(token -> pool.submit(() -> {
                start.await();
                return call(HttpMethod.POST, "/api/my-appointments", token, ownAppointmentBody())
                        .andReturn().getResponse().getStatus();
            })).toList();
            start.countDown();
            List<Integer> statuses = new java.util.ArrayList<>();
            for (var answer : answers) {
                statuses.add(answer.get());
            }
            statuses.sort(null);
            assertEquals(List.of(201, 409, 409, 409, 409), statuses);
        }
    }

    @Test
    void staffReadTheCatalogButOnlyAdminsChangeIt() throws Exception {
        var clinic = Map.of("name", "Test clinic", "address", "x", "description", "x");
        call(HttpMethod.GET, "/api/resources?page=0&size=5", staffA, null).andExpect(status().is2xxSuccessful());
        call(HttpMethod.POST, "/api/resources", staffA, clinic).andExpect(status().isForbidden());
        String created = call(HttpMethod.POST, "/api/resources", admin, clinic)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        clinics.deleteById(json.readTree(created).get("id").asLong());
    }

    private String account(String email, RoleName role, Long clinicId) {
        User user = new User();
        user.setFirstName("First");
        user.setLastName("Last");
        user.setUsername(email);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRoles(new HashSet<>(Set.of(roles.findByName(role).orElseThrow())));
        user.setClinic(clinicId == null ? null : clinics.findById(clinicId).orElseThrow());
        users.save(user);
        return email;
    }

    private String tokenFor(String email) throws Exception {
        return signIn(email);
    }

    private String signIn(String email) throws Exception {
        String body = call(HttpMethod.POST, "/api/v1/auth/sign_in", null, Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode response = json.readTree(body);
        assertEquals(email, response.get("email").asText());
        return response.get("token").asText();
    }

    private void signUpPatient(String email) throws Exception {
        call(HttpMethod.POST, "/api/v1/auth/sign_up", null, patientBody(email)).andExpect(status().isOk());
    }

    private static Map<String, Object> patientBody(String email) {
        return Map.of("firstName", "Pat", "lastName", "Ient", "email", email,
                "phoneNumber", "070123456", "insurance", true, "password", PASSWORD);
    }

    private Map<String, Object> userBody(String email, String username, RoleName role, Long clinicId) {
        var body = new java.util.HashMap<String, Object>(Map.of("firstName", "F", "lastName", "L",
                "username", username, "email", email, "password", PASSWORD,
                "rolesId", List.of(roles.findByName(role).orElseThrow().getId())));
        body.put("clinicId", clinicId);
        return body;
    }

    private static Map<String, Object> appointmentBody(long clinicId) {
        return Map.of("fromDateTime", "2027-01-11T09:00:00+01:00", "toDateTime", "2027-01-11T09:30:00+01:00",
                "patientEmail", "p@test.com", "resourceId", clinicId, "dentalServiceId", 1);
    }

    private static Map<String, Object> ownAppointmentBody() {
        return Map.of("resourceId", CLINIC_A, "dentalServiceId", 1, "fromDateTime", DAY + "T12:00:00" + offset());
    }

    private static String freeSlots() {
        return "/api/public/resources/" + CLINIC_A + "/free-slots?date=" + DAY;
    }

    /** Skopje's offset from UTC on that day: +01:00 in winter, +02:00 in summer. */
    private static String offset() {
        return DAY.atTime(12, 0).atZone(SKOPJE).getOffset().getId();
    }

    private ResultActions call(HttpMethod method, String url, String token, Object body) throws Exception {
        var call = request(method, url).contentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            call.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            call.content(json.writeValueAsString(body));
        }
        return mockMvc.perform(call);
    }
}
