package riste.kostadinov.graduation.project.services;

import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDetailsDTO;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.FreeSlotDTO;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.PatientAppointmentDTO;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;


public interface AppointmentService {
    /** Clinic staff see and change only their own clinic's appointments; admins see every clinic. */
    List<AppointmentDetailsDTO> findAll(User actor);
    AppointmentDetailsDTO save(AppointmentRequest request, User actor);
    Appointment findById(Long id);
    void delete(Long id);
    List<AppointmentDTO> getBookedAppointments(OffsetDateTime from, OffsetDateTime to, Long resourceId);
    AppointmentDetailsDTO cancel(Long id, User actor);
    List<PatientAppointmentDTO> getBookedAppointmentsByPatient(String email, User actor);

    /** The times a patient can still book at the clinic on that day. */
    List<FreeSlotDTO> findFreeSlots(Long clinicId, LocalDate date);
    /** What patients do with their own appointments, whoever booked them. */
    List<OwnAppointmentDTO> findOwn(User patient);
    OwnAppointmentDTO bookOwn(OwnAppointmentRequest request, User patient);
    OwnAppointmentDTO cancelOwn(Long id, User patient);
}
