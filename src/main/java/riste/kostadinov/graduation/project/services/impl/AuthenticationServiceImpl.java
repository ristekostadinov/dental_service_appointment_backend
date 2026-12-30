package riste.kostadinov.graduation.project.services.impl;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.*;
import riste.kostadinov.graduation.project.services.AuthenticationService;
import riste.kostadinov.graduation.project.services.JwtService;
import riste.kostadinov.graduation.project.services.PatientService;
import riste.kostadinov.graduation.project.services.UserService;
import lombok.AllArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;


@Service
@AllArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserService userService;
    private final PatientService patientService;

    @Override
    public JwtAuthenticationResponse signUp(PatientRequest request) {
        return toResponse(patientService.save(request));
    }

    @Override
    public JwtAuthenticationResponse signIn(SignInRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        return toResponse(userService.findByEmail(request.email()));
    }

    private JwtAuthenticationResponse toResponse(User user) {
        return new JwtAuthenticationResponse(jwtService.generateToken(user),
                user.getUsername(),
                user.getEmail(),
                user.getRoles());
    }

    @Override
    public Boolean forgot(ForgotRequest request) {
        return null;
    }

    @Override
    public UserDTO changePassword(ChangePasswordRequest request) {
        return null;
    }

    @Override
    public Boolean activate(String code, SetUpPasswordRequest request) {
        return null;
    }

    @Override
    public void reset(Long id) {

    }

    @Override
    public UserDTO changeStatus(Long id) {
        return null;
    }

    @Override
    public void resendActivationEmail(String email) {
    }
}
