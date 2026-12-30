package riste.kostadinov.graduation.project.services.impl;

import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;
import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.RoleName;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDetailsDTO;
import org.springframework.security.access.AccessDeniedException;
import riste.kostadinov.graduation.project.domains.DentalService;
import riste.kostadinov.graduation.project.domains.Resource;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.PatientAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.projections.AppointmentProjection;
import riste.kostadinov.graduation.project.domains.dtos.projections.PatientAppointmentProjection;
import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;
import riste.kostadinov.graduation.project.exceptions.AppointmentNotFoundException;
import riste.kostadinov.graduation.project.repositories.AppointmentRepository;
import riste.kostadinov.graduation.project.services.*;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

@Slf4j
@Service
@AllArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {
    private final AppointmentRepository repository;
    private final UserService userService;
    private final DentalServiceManager dentalServiceManager;
    private final PatientService patientService;
    private final ResourceService resourceService;

    @Override
    @Transactional
    public AppointmentDetailsDTO save(AppointmentRequest request, User actor) {
        requireAccessToClinic(request.resourceId(), actor);
        Appointment appointment = new Appointment();
        DentalService dentalService = this.dentalServiceManager.findById(request.dentalServiceId());
        User patient = this.patientService.findByEmail(request.patientEmail());
        Resource resource = this.resourceService.findById(request.resourceId());


        appointment.setDentalService(dentalService);
        appointment.setPatient(patient);
        appointment.setResource(resource);
        appointment.setStatus(AppointmentStatus.BOOKED);
        appointment.setFromDateTime(request.fromDateTime());
        appointment.setToDateTime(request.toDateTime());

        return AppointmentDetailsDTO.from(this.repository.save(appointment));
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
