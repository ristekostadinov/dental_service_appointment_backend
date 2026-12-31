package riste.kostadinov.graduation.project.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentDetailsDTO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import riste.kostadinov.graduation.project.domains.dtos.AppointmentRequest;
import riste.kostadinov.graduation.project.domains.dtos.PatientAppointmentDTO;
import riste.kostadinov.graduation.project.domains.dtos.projections.AppointmentProjection;
import riste.kostadinov.graduation.project.services.AppointmentService;
import lombok.AllArgsConstructor;

import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@AllArgsConstructor
public class AppointmentController {
    private final AppointmentService service;

    @GetMapping
    public ResponseEntity<List<AppointmentDetailsDTO>> getAppointments(@AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(this.service.findAll(actor));
    }

    @PostMapping("create")
    public ResponseEntity<AppointmentDetailsDTO> createAppointment(@RequestBody AppointmentRequest appointmentRequest,
                                                                   @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(this.service.save(appointmentRequest, actor));
    }

    @GetMapping("all/{email}")
    public ResponseEntity<List<PatientAppointmentDTO>> getAllAppointments(@PathVariable String email,
                                                                          @AuthenticationPrincipal User actor) {
        return new ResponseEntity<>(this.service.getBookedAppointmentsByPatient(email, actor), HttpStatus.OK);
    }

    @PutMapping("{id}/cancel")
    public ResponseEntity<AppointmentDetailsDTO> cancelAppointment(@PathVariable Long id,
                                                                   @AuthenticationPrincipal User actor) {
        return ResponseEntity.ok(this.service.cancel(id, actor));
    }

}
