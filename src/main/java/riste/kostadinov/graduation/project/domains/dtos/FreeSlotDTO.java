package riste.kostadinov.graduation.project.domains.dtos;

import java.time.OffsetDateTime;

/** cancellable: whether a patient who books this slot now can still cancel it online. */
public record FreeSlotDTO(OffsetDateTime fromDateTime, OffsetDateTime toDateTime, boolean cancellable) {
}
