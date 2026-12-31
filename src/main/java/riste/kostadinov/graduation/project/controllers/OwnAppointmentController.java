package riste.kostadinov.graduation.project.controllers;

import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.OwnAppointmentRequest;
import riste.kostadinov.graduation.project.services.AppointmentService;

import java.util.List;

/** The signed-in patient's own appointments. */
@RestController
@RequestMapping("/api/my-appointments")
@AllArgsConstructor
public class OwnAppointmentController {
    private final AppointmentService service;

    @GetMapping
    public ResponseEntity<List<OwnAppointmentDTO>> findOwn(@AuthenticationPrincipal User patient) {
        return ResponseEntity.ok(service.findOwn(patient));
    }

    @PostMapping
    public ResponseEntity<OwnAppointmentDTO> book(@RequestBody OwnAppointmentRequest request,
                                                  @AuthenticationPrincipal User patient) {
        return new ResponseEntity<>(service.bookOwn(request, patient), HttpStatus.CREATED);
    }

    @PutMapping("{id}/cancel")
    public ResponseEntity<OwnAppointmentDTO> cancel(@PathVariable Long id, @AuthenticationPrincipal User patient) {
        return ResponseEntity.ok(service.cancelOwn(id, patient));
    }
}
