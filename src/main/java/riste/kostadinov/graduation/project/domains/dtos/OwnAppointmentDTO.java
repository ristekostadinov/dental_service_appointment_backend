package riste.kostadinov.graduation.project.domains.dtos;

import riste.kostadinov.graduation.project.domains.enums.AppointmentStatus;

import java.time.OffsetDateTime;

/** An appointment as its own patient sees it. */
public record OwnAppointmentDTO(Long id, String resourceName, String dentalServiceName,
                                OffsetDateTime fromDateTime, OffsetDateTime toDateTime,
                                AppointmentStatus status, boolean cancellable) {
}
