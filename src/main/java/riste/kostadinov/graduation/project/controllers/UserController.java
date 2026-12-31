package riste.kostadinov.graduation.project.controllers;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.CreateUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.EditUserRequest;
import riste.kostadinov.graduation.project.domains.dtos.UserDetailsDTO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import riste.kostadinov.graduation.project.domains.dtos.UserDTO;
import riste.kostadinov.graduation.project.services.UserService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@AllArgsConstructor
public class UserController {
    private final UserService userService;

    @PostMapping
    public ResponseEntity<UserDetailsDTO> createUser(@RequestBody CreateUserRequest request,
                                                     @AuthenticationPrincipal User actor) {
        return new ResponseEntity<>(UserDetailsDTO.from(this.userService.create(request, actor)), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserDetailsDTO> editUser(@PathVariable Long id, @RequestBody EditUserRequest userRequest,
                                                   @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(UserDetailsDTO.from(this.userService.editUser(id, userRequest, actor)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserDetailsDTO> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(UserDetailsDTO.from(this.userService.findById(id)));
    }

    @GetMapping
    public ResponseEntity<List<UserDTO>> listUsers() {
        return new ResponseEntity<>(this.userService.listAll(), HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    public void deleteUser(@PathVariable Long id, @AuthenticationPrincipal User actor) {
        this.userService.delete(id, actor);
    }
}
