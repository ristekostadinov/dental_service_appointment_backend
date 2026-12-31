package riste.kostadinov.graduation.project.domains.dtos;

import riste.kostadinov.graduation.project.domains.User;

public record PatientDetailsDTO(Long id, String firstName, String lastName, String email, String phoneNumber,
                                boolean insurance) {
    public static PatientDetailsDTO from(User user) {
        return new PatientDetailsDTO(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail(),
                user.getPhoneNumber(), user.isInsurance());
    }
}
