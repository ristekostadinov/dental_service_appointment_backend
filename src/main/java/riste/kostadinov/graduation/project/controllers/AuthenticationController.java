package riste.kostadinov.graduation.project.controllers;

import riste.kostadinov.graduation.project.domains.dtos.*;
import riste.kostadinov.graduation.project.services.AuthenticationService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = "/api/v1/auth")
@AllArgsConstructor
public class AuthenticationController {
    private final AuthenticationService authenticationService;

    // The _patient URLs are kept until the patient app switches to the shared ones.
    @PostMapping({"/sign_in", "/sign_in_patient"})
    public ResponseEntity<JwtAuthenticationResponse> signIn(@RequestBody SignInRequest signInRequest) {
        return ResponseEntity.ok(authenticationService.signIn(signInRequest));
    }

    @PostMapping({"/sign_up", "/sign_up_patient"})
    public ResponseEntity<JwtAuthenticationResponse> signUp(@RequestBody PatientRequest request) {
        return ResponseEntity.ok(authenticationService.signUp(request));
    }
}
