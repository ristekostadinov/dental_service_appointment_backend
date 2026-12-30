package riste.kostadinov.graduation.project.domains.dtos;

import java.util.List;

/** A blank password keeps the current one. A missing clinicId keeps the current clinic. */
public record EditUserRequest(String firstName, String lastName, String username, String email, String password,
                              List<Long> rolesId, Long clinicId) {
}
