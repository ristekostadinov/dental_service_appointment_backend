package riste.kostadinov.graduation.project.services;

import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.CreateUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.DoctorDTO;
import riste.kostadinov.graduation.project.domains.dtos.EditUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.UserDTO;

import java.util.List;


/** Manages staff and admin accounts. "actor" is the signed-in admin making the change. */
public interface UserService {
    User create(CreateUserRequest request, User actor);
    User findById(Long id);
    List<UserDTO> listAll();
    User editUser(Long id, EditUserRequest editUserRequest, User actor);
    User findByEmail(String email);
    void delete(Long id, User actor);
    List<DoctorDTO> findAllDoctors();
}
