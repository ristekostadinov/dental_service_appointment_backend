package riste.kostadinov.graduation.project.domains.dtos;

import riste.kostadinov.graduation.project.domains.Role;
import riste.kostadinov.graduation.project.domains.User;

import java.util.Set;

public record UserDetailsDTO(Long id, String firstName, String lastName, String username, String email,
                             Set<Role> roles, Long clinicId) {
    public static UserDetailsDTO from(User user) {
        return new UserDetailsDTO(user.getId(), user.getFirstName(), user.getLastName(), user.getUsername(),
                user.getEmail(), user.getRoles(), user.getClinic() == null ? null : user.getClinic().getId());
    }
}
