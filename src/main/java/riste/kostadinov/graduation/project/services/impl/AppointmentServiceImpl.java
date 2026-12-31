package riste.kostadinov.graduation.project.services.impl;

import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;
import riste.kostadinov.graduation.project.configuration.AppointmentProperties;
import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.enums.RoleName;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDetailsDTO;
import org.springframework.security.access.AccessDeniedException;
import riste.kostadinov.graduation.project.domains.Resource;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.FreeSlotDTO;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.PatientAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.projections.AppointmentProjection;
import riste.kostadinov.graduation.project.domains.dtos.projections.PatientAppointmentProjection;
import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;
import riste.kostadinov.graduation.project.exceptions.AppointmentNotFoundException;
import riste.kostadinov.graduation.project.exceptions.ConflictException;
import riste.kostadinov.graduation.project.exceptions.InvalidRequestException;
import riste.kostadinov.graduation.project.exceptions.ResourceNotFoundException;
import riste.kostadinov.graduation.project.repositories.AppointmentRepository;
import riste.kostadinov.graduation.project.repositories.ResourceRepository;
import riste.kostadinov.graduation.project.services.*;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@AllArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {
    private static final Duration SLOT_LENGTH = Duration.ofMinutes(30);

    private final AppointmentRepository repository;
    private final UserService userService;
    private final DentalServiceManager dentalServiceManager;
    private final PatientService patientService;
    private final ResourceRepository clinics;
    private final AppointmentProperties properties;
    private final Clock clock;

    @Override
    @Transactional
    public AppointmentDetailsDTO save(AppointmentRequest request, User actor) {
        requireAccessToClinic(request.resourceId(), actor);
        if (request.resourceId() == null || request.dentalServiceId() == null
                || request.fromDateTime() == null || request.toDateTime() == null) {
            throw new InvalidRequestException("Clinic, service, start and end time are required");
        }
        if (!request.fromDateTime().isBefore(request.toDateTime())) {
            throw new InvalidRequestException("The end must be after the start");
        }
        User patient = this.patientService.findByEmail(request.patientEmail());
        Resource clinic = lockClinic(request.resourceId());
        return AppointmentDetailsDTO.from(
                book(clinic, request.dentalServiceId(), patient, request.fromDateTime(), request.toDateTime()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentDetailsDTO> findAll(User actor) {
        return this.repository.findAllByClinic(clinicLimit(actor)).stream()
                .map(AppointmentDetailsDTO::from)
                .toList();
    }

    @Override
    public Appointment findById(Long id) {
        return this.repository
                .findById(id)
                .orElseThrow(() ->  new AppointmentNotFoundException("Appointment with id " + id + " not found"));
    }


    @Override
    public void delete(Long id) {
        this.repository.deleteById(id);
    }

    @Override
    public List<AppointmentDTO> getBookedAppointments(OffsetDateTime from, OffsetDateTime to, Long resourceId) {
        return this.repository.getBookedAppointments(from, to, resourceId)
                .stream()
                .map(AppointmentProjection::toDTO)
                .toList();
    }

    @Override
    @Transactional
    public AppointmentDetailsDTO cancel(Long id, User actor) {
        Appointment appointment = this.findById(id);
        requireAccessToClinic(appointment.getResource() == null ? null : appointment.getResource().getId(), actor);
        appointment.setStatus(AppointmentStatus.CANCELLED);
        return AppointmentDetailsDTO.from(this.repository.save(appointment));
    }

    @Override
    public List<PatientAppointmentDTO> getBookedAppointmentsByPatient(String email, User actor) {
        return this.repository.getBookedAppointmentsByPatient(User.normalizeEmail(email), clinicLimit(actor))
                .stream()
                .map(PatientAppointmentProjection::toDTO)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FreeSlotDTO> findFreeSlots(Long clinicId, LocalDate date) {
        if (!clinics.existsById(clinicId)) {
            throw clinicNotFound(clinicId);
        }
        List<OffsetDateTime> starts = slotStarts(date);
        List<AppointmentProjection> booked = repository.findBookedOverlapping(
                clinicId, starts.getFirst(), starts.getLast().plus(SLOT_LENGTH));
        OffsetDateTime now = now();
        return starts.stream()
                .filter(start -> start.isAfter(now))
                .filter(start -> booked.stream().noneMatch(other -> overlaps(start, other)))
                .map(start -> new FreeSlotDTO(start, start.plus(SLOT_LENGTH), isBeforeCancelLimit(start)))
                .toList();
    }

    @Override
    @Transactional
    public OwnAppointmentDTO bookOwn(OwnAppointmentRequest request, User patient) {
        if (request.resourceId() == null || request.dentalServiceId() == null || request.fromDateTime() == null) {
            throw new InvalidRequestException("Clinic, service and start time are required");
        }
        OffsetDateTime start = requireFutureSlot(request.fromDateTime());
        Resource clinic = lockClinic(request.resourceId());
        if (!clinics.offersService(clinic.getId(), request.dentalServiceId())) {
            throw new InvalidRequestException("This clinic does not offer the chosen service");
        }
        return toOwnDTO(book(clinic, request.dentalServiceId(), patient, start, start.plus(SLOT_LENGTH)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnAppointmentDTO> findOwn(User patient) {
        return repository.findBookedByPatient(patient.getId()).stream()
                .map(this::toOwnDTO)
                .toList();
    }

    @Override
    @Transactional
    public OwnAppointmentDTO cancelOwn(Long id, User patient) {
        // Someone else's appointment looks the same as one that does not exist
        Appointment appointment = repository.findById(id)
                .filter(found -> found.getPatient() != null && found.getPatient().getId().equals(patient.getId()))
                .orElseThrow(() -> new AppointmentNotFoundException("Appointment with id " + id + " not found"));
        if (appointment.getStatus() != AppointmentStatus.BOOKED) {
            throw new ConflictException("This appointment is not booked anymore");
        }
        if (!isCancellable(appointment)) {
            throw new ConflictException("This appointment can't be cancelled online. Please call the clinic");
        }
        appointment.setStatus(AppointmentStatus.CANCELLED);
        log.info("Patient {} cancelled appointment {}", patient.getId(), id);
        return toOwnDTO(repository.save(appointment));
    }

    /** Every booking goes through here, so a clinic's time can only be taken once. Lock the clinic first. */
    private Appointment book(Resource clinic, Long dentalServiceId, User patient, OffsetDateTime from, OffsetDateTime to) {
        if (!repository.findBookedOverlapping(clinic.getId(), from, to).isEmpty()) {
            throw new ConflictException("This time is already taken");
        }
        var appointment = new Appointment();
        appointment.setStatus(AppointmentStatus.BOOKED);
        appointment.setPatient(patient);
        appointment.setResource(clinic);
        appointment.setDentalService(dentalServiceManager.findById(dentalServiceId));
        appointment.setFromDateTime(from);
        appointment.setToDateTime(to);
        Appointment saved = repository.save(appointment);
        log.info("Booked appointment {} for patient {}", saved.getId(), patient.getId());
        return saved;
    }

    /** Two bookings made at the same moment are handled one after the other. */
    private Resource lockClinic(Long clinicId) {
        return clinics.findByIdForUpdate(clinicId).orElseThrow(() -> clinicNotFound(clinicId));
    }

    private OffsetDateTime requireFutureSlot(OffsetDateTime requested) {
        LocalDate date = requested.atZoneSameInstant(properties.getTimeZone()).toLocalDate();
        OffsetDateTime start = slotStarts(date).stream()
                .filter(slot -> slot.isEqual(requested))
                .findFirst()
                .orElseThrow(() -> new InvalidRequestException("Appointments start every 30 minutes from "
                        + properties.getFirstSlot() + " to " + properties.getLastSlot()));
        if (!start.isAfter(now())) {
            throw new InvalidRequestException("This time has already passed");
        }
        return start;
    }

    private List<OffsetDateTime> slotStarts(LocalDate date) {
        List<OffsetDateTime> starts = new ArrayList<>();
        OffsetDateTime last = at(date, properties.getLastSlot());
        for (var start = at(date, properties.getFirstSlot()); !start.isAfter(last); start = start.plus(SLOT_LENGTH)) {
            starts.add(start);
        }
        return starts;
    }

    private OffsetDateTime at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(properties.getTimeZone()).toOffsetDateTime();
    }

    private static boolean overlaps(OffsetDateTime start, AppointmentProjection other) {
        return other.getFromDateTime().isBefore(start.plus(SLOT_LENGTH)) && other.getToDateTime().isAfter(start);
    }

    private boolean isCancellable(Appointment appointment) {
        return appointment.getStatus() == AppointmentStatus.BOOKED
                && appointment.getFromDateTime() != null
                && isBeforeCancelLimit(appointment.getFromDateTime());
    }

    private boolean isBeforeCancelLimit(OffsetDateTime start) {
        return !now().isAfter(start.minus(properties.getCancelNotice()));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private OwnAppointmentDTO toOwnDTO(Appointment a) {
        return new OwnAppointmentDTO(a.getId(),
                a.getResource() == null ? null : a.getResource().getName(),
                a.getDentalService() == null ? null : a.getDentalService().getName(),
                a.getFromDateTime(), a.getToDateTime(), a.getStatus(), isCancellable(a));
    }

    private static ResourceNotFoundException clinicNotFound(Long id) {
        return new ResourceNotFoundException("Clinic with id " + id + " not found");
    }

    /** The only clinic the actor may see, or null if they may see all of them. */
    private static Long clinicLimit(User actor) {
        if (actor.isPlatformAdmin()) {
            return null;
        }
        if (!actor.hasRole(RoleName.CLINIC_STAFF) || actor.getClinic() == null) {
            throw new AccessDeniedException("Your account is not linked to a clinic");
        }
        return actor.getClinic().getId();
    }

    private static void requireAccessToClinic(Long clinicId, User actor) {
        Long limit = clinicLimit(actor);
        if (limit != null && !limit.equals(clinicId)) {
            throw new AccessDeniedException("This appointment belongs to another clinic");
        }
    }
}
