package riste.kostadinov.graduation.project.services;

import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.PatientDTO;
import riste.kostadinov.graduation.project.domains.dtos.PatientRequest;

import java.util.List;

/** Patients are users with the PATIENT role. */
public interface PatientService {
    User save(PatientRequest patientRequest);
    List<PatientDTO> listAll();
    User findById(Long id);
    User edit(Long id, PatientRequest patient);
    void delete(Long id);
    User findByEmail(String email);
}
