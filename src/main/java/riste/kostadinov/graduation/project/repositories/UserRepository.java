package riste.kostadinov.graduation.project.repositories;

import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.domains.dtos.projections.DoctorProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;


@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    /** Emails are stored lowercase: pass the result of User.normalizeEmail. */
    Optional<User> findByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    /** Everyone except the seeded super admin and accounts that are only patients. */
    @Query("""
        select u from User u
        where u.email <> :superAdminEmail
          and (u.roles is empty or exists (select r.id from User u2 join u2.roles r
                                           where u2.id = u.id and r.name <> 'PATIENT'))
        order by u.id
    """)
    List<User> findAllNonPatients(String superAdminEmail);

    @Query("select u from User u join u.roles r where r.name = 'PATIENT' order by u.id")
    List<User> findAllPatients();

    @Query("select u.id as id, u.firstName as firstName, u.lastName as lastName from User u join u.roles as r where r.name LIKE 'DOCTOR' ")
    List<DoctorProjection> findAllDoctors();
}
