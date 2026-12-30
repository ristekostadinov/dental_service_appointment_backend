package riste.kostadinov.graduation.project.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Runs V25 against a database that already holds patients and appointments. */
class MergePatientsMigrationTest {
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:latest");

    private JdbcTemplate db;

    @BeforeAll
    static void startDatabase() {
        POSTGRES.start();
    }

    @AfterAll
    static void stopDatabase() {
        POSTGRES.stop();
    }

    @BeforeEach
    void migrateToTheOldSchema() {
        db = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        flyway("24").clean();
        flyway("24").migrate();
    }

    @Test
    void patientsKeepTheirPasswordsAndAppointments() {
        patient(1, "Ana@Mail.com", "old-hash");
        patient(2, "ana@mail.com", "new-hash");
        patient(3, "super@admin.com", "patient-hash");
        appointment(10, 1);
        appointment(11, 2);
        appointment(12, 3);

        flyway("25").migrate();

        long ana = id("ana@mail.com");
        assertEquals("new-hash", password("ana@mail.com"));
        assertEquals("PATIENT", rolesOf(ana));
        assertEquals(ana, patientOf(10));
        assertEquals(ana, patientOf(11));

        // A staff account wins over a patient with the same email and gains the PATIENT role
        assertEquals(1, id("super@admin.com"));
        assertEquals(1, patientOf(12));
        assertEquals("PATIENT,SUPER_ADMIN", rolesOf(1));
        assertEquals(false, "patient-hash".equals(password("super@admin.com")));
    }

    @Test
    void assistantsBecomeClinicStaffAndIdCountersCatchUp() {
        flyway("25").migrate();
        assertEquals(1, db.queryForObject("select count(*) from roles where name = 'CLINIC_STAFF'", Integer.class));
        assertEquals(0, db.queryForObject("select count(*) from roles where name = 'ASSISTANT'", Integer.class));
        db.update("insert into users(username, first_name, last_name, email, password) values ('n','n','n','n@n.com','x')");
        db.update("insert into resources(name) values ('new clinic')");
    }

    @Test
    void stopsWithoutChangesIfAPatientHasNoEmail() {
        patient(1, null, "hash");
        assertThrows(FlywayException.class, () -> flyway("25").migrate());
        assertEquals(1, db.queryForObject("select count(*) from patients", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from users", Integer.class));
    }

    private static Flyway flyway(String target) {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .cleanDisabled(false)
                .target(target)
                .load();
    }

    private void patient(long id, String email, String password) {
        db.update("insert into patients(id, first_name, last_name, email, password) values (?, 'A', 'B', ?, ?)",
                id, email, password);
    }

    private void appointment(long id, long patientId) {
        db.update("insert into appointments(id, patient_id, resource_id, status) values (?, ?, 2, 'BOOKED')", id, patientId);
    }

    private long id(String email) {
        return db.queryForObject("select id from users where email = ?", Long.class, email);
    }

    private String password(String email) {
        return db.queryForObject("select password from users where email = ?", String.class, email);
    }

    private long patientOf(long appointmentId) {
        return db.queryForObject("select patient_id from appointments where id = ?", Long.class, appointmentId);
    }

    private String rolesOf(long userId) {
        return db.queryForObject("select string_agg(r.name, ',' order by r.name) from user_role ur "
                + "join roles r on r.id = ur.role_id where ur.user_id = ?", String.class, userId);
    }
}
