package riste.kostadinov.graduation.project.domains.dtos;

import riste.kostadinov.graduation.project.domains.Appointment;
import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;

import java.time.OffsetDateTime;

public record AppointmentDetailsDTO(Long id, OffsetDateTime fromDateTime, OffsetDateTime toDateTime,
                                    AppointmentStatus status, Long clinicId, String clinicName,
                                    String dentalServiceName, Long patientId, String patientName,
                                    String patientEmail) {
    public static AppointmentDetailsDTO from(Appointment a) {
        var clinic = a.getResource();
        var service = a.getDentalService();
        var patient = a.getPatient();
        return new AppointmentDetailsDTO(a.getId(), a.getFromDateTime(), a.getToDateTime(), a.getStatus(),
                clinic == null ? null : clinic.getId(),
                clinic == null ? null : clinic.getName(),
                service == null ? null : service.getName(),
                patient == null ? null : patient.getId(),
                patient == null ? null : patient.getFirstName() + " " + patient.getLastName(),
                patient == null ? null : patient.getEmail());
    }
}
