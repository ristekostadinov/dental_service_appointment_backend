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
import riste.kostadinov.graduation.project.configuration.AppointmentProperties;
import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.DentalService;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.projections.AppointmentProjection;
import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;
import riste.kostadinov.graduation.project.exceptions.AppointmentNotFoundException;
import riste.kostadinov.graduation.project.exceptions.ConflictException;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.repositories.AppointmentRepository;
import riste.kostadinov.graduation.project.repositories.ResourceRepository;
import riste.kostadinov.graduation.project.services.DentalServiceManager;
import riste.kostadinov.graduation.project.services.PatientService;
import riste.kostadinov.graduation.project.services.UserService;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.*;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AppointmentServiceImplTest {
    private static final OffsetDateTime NINE = OffsetDateTime.parse("2027-01-11T09:00:00+01:00");

    @Mock AppointmentRepository repository;
    @Mock UserService userService;
    @Mock DentalServiceManager dentalServiceManager;
    @Mock PatientService patientService;
    @Mock ResourceRepository clinics;
    @Mock AppointmentProperties properties;
    @Mock Clock clock;
    @InjectMocks AppointmentServiceImpl service;

    private final User staff = staffOf(8, 3);
    private final User admin = user(2, ADMIN);

    @BeforeEach
    void setUp() {
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(dentalServiceManager.findById(1L)).thenReturn(new DentalService());
        when(patientService.findByEmail("p@test.com")).thenReturn(user(5, PATIENT));
        when(clinics.findByIdForUpdate(any())).thenAnswer(call -> Optional.of(clinic(call.getArgument(0))));
        when(repository.findById(10L)).thenReturn(Optional.of(appointmentAt(3)));
    }

    @Test
    void staffBookAtTheirOwnClinic() {
        var booked = service.save(request(3), staff);
        assertEquals(3L, booked.clinicId());
        assertEquals(5L, booked.patientId());
        assertEquals(AppointmentStatus.BOOKED, booked.status());
        assertEquals(NINE, booked.fromDateTime());
    }

    @Test
    void staffCannotBookATimeThatIsTaken() {
        when(repository.findBookedOverlapping(3L, NINE, NINE.plusMinutes(30)))
                .thenReturn(List.of(mock(AppointmentProjection.class)));
        assertThrows(ConflictException.class, () -> service.save(request(3), staff));
        verify(repository, never()).save(any());
    }

    @Test
    void theEndMustBeAfterTheStart() {
        for (OffsetDateTime end : new OffsetDateTime[]{null, NINE, NINE.minusMinutes(30)}) {
            var request = new AppointmentRequest(NINE, end, "p@test.com", 3L, 1L);
            assertThrows(InvalidRequestException.class, () -> service.save(request, staff));
        }
    }

    @Test
    void staffCannotBookOrCancelAtAnotherClinic() {
        assertThrows(AccessDeniedException.class, () -> service.save(request(4), staff));
        assertThrows(AccessDeniedException.class, () -> service.cancel(10L, staffOf(9, 4)));
        verify(repository, never()).save(any());
    }

    @Test
    void staffCancelAtTheirOwnClinic() {
        assertEquals(AppointmentStatus.CANCELLED, service.cancel(10L, staff).status());
    }

    @Test
    void adminsWorkWithEveryClinic() {
        assertEquals(4L, service.save(request(4), admin).clinicId());
        assertEquals(AppointmentStatus.CANCELLED, service.cancel(10L, admin).status());
    }

    @Test
    void listsAreLimitedToTheStaffMembersClinic() {
        when(repository.findAllByClinic(3L)).thenReturn(List.of(appointmentAt(3)));
        assertEquals(1, service.findAll(staff).size());

        service.getBookedAppointmentsByPatient("P@Test.com", staff);
        verify(repository).getBookedAppointmentsByPatient("p@test.com", 3L);

        service.findAll(admin);
        verify(repository).findAllByClinic(null);
    }

    @Test
    void accountsWithoutAClinicAreRefused() {
        for (User actor : List.of(user(5, PATIENT), user(6, CLINIC_STAFF), user(7))) {
            assertThrows(AccessDeniedException.class, () -> service.findAll(actor));
            assertThrows(AccessDeniedException.class, () -> service.save(request(3), actor));
            assertThrows(AccessDeniedException.class, () -> service.cancel(10L, actor));
        }
    }

    @Test
    void unknownAppointmentIsNotFound() {
        assertThrows(AppointmentNotFoundException.class, () -> service.cancel(404L, admin));
    }

    private static AppointmentRequest request(long clinicId) {
        return new AppointmentRequest(NINE, NINE.plusMinutes(30), "p@test.com", clinicId, 1L);
    }

    private static Appointment appointmentAt(long clinicId) {
        Appointment appointment = new Appointment();
        appointment.setId(10L);
        appointment.setResource(clinic(clinicId));
        appointment.setStatus(AppointmentStatus.BOOKED);
        return appointment;
    }
}
