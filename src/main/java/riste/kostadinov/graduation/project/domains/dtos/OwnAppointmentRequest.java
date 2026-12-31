package riste.kostadinov.graduation.project.domains.dtos;

import java.time.OffsetDateTime;

/** The patient is the signed-in user, and the end is always 30 minutes after the start. */
public record OwnAppointmentRequest(Long resourceId, Long dentalServiceId, OffsetDateTime fromDateTime) {
}
