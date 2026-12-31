package riste.kostadinov.graduation.project.services.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import riste.kostadinov.graduation.project.configuration.AppointmentProperties;
import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.DentalService;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.FreeSlotDTO;
import riste.kostadinov.graduation.project.domains.dtos.projections.AppointmentProjection;
import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;
import riste.kostadinov.graduation.project.exceptions.AppointmentNotFoundException;
import riste.kostadinov.graduation.project.exceptions.ConflictException;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.ResourceNotFoundException;
import riste.kostadinov.graduation.project.repositories.AppointmentRepository;
import riste.kostadinov.graduation.project.repositories.ResourceRepository;
import riste.kostadinov.graduation.project.services.DentalServiceManager;
import riste.kostadinov.graduation.project.services.PatientService;
import riste.kostadinov.graduation.project.services.UserService;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static riste.kostadinov.graduation.project.TestAccounts.*;
import static riste.kostadinov.graduation.project.domains.enums.RoleName.PATIENT;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OwnAppointmentServiceTest {
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 11);
    /** Ten in the morning in Skopje. */
    private static final OffsetDateTime NOW = today("10:00");

    @Mock AppointmentRepository appointments;
    @Mock ResourceRepository clinics;
    @Mock DentalServiceManager dentalServiceManager;
    @Mock UserService userService;
    @Mock PatientService patientService;

    private final AppointmentProperties properties = new AppointmentProperties();
    private final User patient = user(5, PATIENT);

    @BeforeEach
    void setUp() {
        when(clinics.existsById(3L)).thenReturn(true);
        when(clinics.findByIdForUpdate(3L)).thenReturn(Optional.of(clinic(3)));
        when(clinics.offersService(3L, 1L)).thenReturn(true);
        when(dentalServiceManager.findById(1L)).thenReturn(new DentalService());
        when(appointments.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void aFreeDayHasASlotEveryHalfHourFromNineToEight() {
        var slots = serviceAt(NOW).findFreeSlots(3L, TODAY.plusDays(1));
        assertEquals(23, slots.size());
        assertEquals(OffsetDateTime.parse("2027-01-12T09:00:00+01:00"), slots.getFirst().fromDateTime());
        assertEquals(OffsetDateTime.parse("2027-01-12T09:30:00+01:00"), slots.getFirst().toDateTime());
        assertEquals(OffsetDateTime.parse("2027-01-12T20:00:00+01:00"), slots.getLast().fromDateTime());
        assertTrue(slots.stream().allMatch(FreeSlotDTO::cancellable));
    }

    @Test
    void slotsFollowLocalTimeInSummer() {
        var slots = serviceAt(NOW).findFreeSlots(3L, LocalDate.of(2027, 7, 1));
        assertEquals(OffsetDateTime.parse("2027-07-01T09:00:00+02:00"), slots.getFirst().fromDateTime());
    }

    @Test
    void takenSlotsAreNotFree() {
        // An appointment from 12:00 to 13:15 also takes the slot that starts at 13:00
        bookedAlready("12:00", "13:15");
        var starts = startsToday();
        for (String taken : List.of("12:00", "12:30", "13:00")) {
            assertFalse(starts.contains(today(taken)), taken);
        }
        assertTrue(starts.contains(today("11:30")));
        assertTrue(starts.contains(today("13:30")));
    }

    @Test
    void todayShowsOnlyLaterSlotsAndWhichCanBeCancelled() {
        var slots = serviceAt(NOW).findFreeSlots(3L, TODAY);
        assertEquals(today("10:30"), slots.getFirst().fromDateTime());
        for (FreeSlotDTO slot : slots) {
            assertEquals(!slot.fromDateTime().isBefore(today("12:00")), slot.cancellable(), slot.toString());
        }
    }

    @Test
    void aPastDayAndAnUnknownClinicHaveNoSlots() {
        assertTrue(serviceAt(NOW).findFreeSlots(3L, TODAY.minusDays(1)).isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> serviceAt(NOW).findFreeSlots(404L, TODAY));
    }

    @Test
    void bookingTakesThirtyMinutesForTheSignedInPatient() {
        var booked = serviceAt(NOW).bookOwn(request("15:00"), patient);
        assertEquals(today("15:30"), booked.toDateTime());
        assertEquals(AppointmentStatus.BOOKED, booked.status());
        assertTrue(booked.cancellable());
        verify(appointments).save(argThat(saved -> saved.getPatient() == patient));
    }

    @Test
    void theSameMomentInAnotherTimeZoneIsTheSameSlot() {
        var utc = new OwnAppointmentRequest(3L, 1L, today("15:00").withOffsetSameInstant(ZoneOffset.UTC));
        assertEquals(today("15:00"), serviceAt(NOW).bookOwn(utc, patient).fromDateTime());
    }

    @Test
    void sameDayBookingInsideTheNoticeIsAllowedButNotCancellable() {
        assertFalse(serviceAt(NOW).bookOwn(request("11:00"), patient).cancellable());
    }

    @Test
    void otherTimesAreRefused() {
        for (String time : List.of("15:10", "08:30", "20:30", "09:30", "10:00")) {
            assertThrows(InvalidRequestException.class, () -> serviceAt(NOW).bookOwn(request(time), patient), time);
        }
        assertThrows(InvalidRequestException.class,
                () -> serviceAt(NOW).bookOwn(new OwnAppointmentRequest(3L, 1L, null), patient));
        verify(appointments, never()).save(any());
    }

    @Test
    void aTakenSlotIsRefused() {
        bookedAlready("15:00", "15:30");
        assertThrows(ConflictException.class, () -> serviceAt(NOW).bookOwn(request("15:00"), patient));
        verify(appointments, never()).save(any());
    }

    @Test
    void unknownClinicOrServiceIsRefused() {
        assertThrows(ResourceNotFoundException.class,
                () -> serviceAt(NOW).bookOwn(new OwnAppointmentRequest(404L, 1L, today("15:00")), patient));
        assertThrows(InvalidRequestException.class,
                () -> serviceAt(NOW).bookOwn(new OwnAppointmentRequest(3L, 99L, today("15:00")), patient));
    }

    @Test
    void patientsCancelUntilTwoHoursBefore() {
        appointment();
        assertThrows(ConflictException.class, () -> serviceAt(today("13:01")).cancelOwn(10L, patient));
        assertEquals(AppointmentStatus.CANCELLED, serviceAt(today("13:00")).cancelOwn(10L, patient).status());
    }

    @Test
    void theCancelNoticeIsASetting() {
        appointment();
        properties.setCancelNotice(Duration.ofHours(24));
        assertThrows(ConflictException.class, () -> serviceAt(NOW).cancelOwn(10L, patient));
    }

    @Test
    void someoneElsesAppointmentIsNotFound() {
        appointment();
        assertThrows(AppointmentNotFoundException.class, () -> serviceAt(NOW).cancelOwn(10L, user(6, PATIENT)));
        assertThrows(AppointmentNotFoundException.class, () -> serviceAt(NOW).cancelOwn(404L, patient));
        verify(appointments, never()).save(any());
    }

    @Test
    void aCancelledAppointmentCannotBeCancelledAgain() {
        appointment().setStatus(AppointmentStatus.CANCELLED);
        assertThrows(ConflictException.class, () -> serviceAt(NOW).cancelOwn(10L, patient));
    }

    @Test
    void theOwnListSaysWhatCanBeCancelled() {
        Appointment later = appointment();
        Appointment soon = appointment();
        soon.setFromDateTime(today("11:00"));
        when(appointments.findBookedByPatient(5L)).thenReturn(List.of(later, soon));
        var own = serviceAt(NOW).findOwn(patient);
        assertTrue(own.get(0).cancellable());
        assertFalse(own.get(1).cancellable());
    }

    private AppointmentServiceImpl serviceAt(OffsetDateTime now) {
        return new AppointmentServiceImpl(appointments, userService, dentalServiceManager, patientService, clinics, properties,
                Clock.fixed(now.toInstant(), ZoneOffset.UTC));
    }

    private List<OffsetDateTime> startsToday() {
        return serviceAt(NOW).findFreeSlots(3L, TODAY).stream().map(FreeSlotDTO::fromDateTime).toList();
    }

    private void bookedAlready(String from, String to) {
        AppointmentProjection booked = mock(AppointmentProjection.class);
        when(booked.getFromDateTime()).thenReturn(today(from));
        when(booked.getToDateTime()).thenReturn(today(to));
        when(appointments.findBookedOverlapping(eq(3L), any(), any())).thenReturn(List.of(booked));
    }

    /** The patient's appointment today at 15:00, stored under id 10. */
    private Appointment appointment() {
        Appointment appointment = new Appointment();
        appointment.setId(10L);
        appointment.setPatient(patient);
        appointment.setStatus(AppointmentStatus.BOOKED);
        appointment.setFromDateTime(today("15:00"));
        appointment.setToDateTime(today("15:30"));
        when(appointments.findById(10L)).thenReturn(Optional.of(appointment));
        return appointment;
    }

    private static OwnAppointmentRequest request(String time) {
        return new OwnAppointmentRequest(3L, 1L, today(time));
    }

    private static OffsetDateTime today(String time) {
        return OffsetDateTime.parse(TODAY + "T" + time + ":00+01:00");
    }
}
