package riste.kostadinov.graduation.project.controllers;

import riste.kostadinov.graduation.project.domains.dtos.PatientDetailsDTO;
import riste.kostadinov.graduation.project.domains.dtos.PatientDTO;
import riste.kostadinov.graduation.project.domains.dtos.PatientRequest;
import riste.kostadinov.graduation.project.services.PatientService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/patients")
@AllArgsConstructor
public class PatientController {
    private final PatientService patientService;

    @PostMapping()
    public ResponseEntity<PatientDetailsDTO> createPatient(@RequestBody PatientRequest request) {
        return ResponseEntity.ok(PatientDetailsDTO.from(patientService.save(request)));
    }
    @GetMapping()
    public ResponseEntity<List<PatientDTO>> getAllPatients() {
        try {
            List<PatientDTO> patients = patientService.listAll();
            return new ResponseEntity<>(patients, HttpStatus.CREATED);
        }catch (NoSuchElementException e){
            return new ResponseEntity<>(HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<PatientDetailsDTO> getPatient(@PathVariable Long id) {
        return ResponseEntity.ok(PatientDetailsDTO.from(patientService.findById(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PatientDetailsDTO> updatePatient(@PathVariable Long id, @RequestBody PatientRequest patientRequest) {
        return ResponseEntity.ok(PatientDetailsDTO.from(patientService.edit(id, patientRequest)));
    }

    @DeleteMapping("/{id}")
    public void deletePatient(@PathVariable Long id) {
        patientService.delete(id);
    }
}
