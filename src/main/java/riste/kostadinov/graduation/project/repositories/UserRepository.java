package riste.kostadinov.graduation.project.repositories;

import riste.kostadinov.graduation.project.domains.User;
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
                                           where u2.id = u.id and r.name <> riste.kostadinov.graduation.project.domains.enums.RoleName.PATIENT))
        order by u.id
    """)
    List<User> findAllNonPatients(String superAdminEmail);

    @Query("select u from User u join u.roles r where r.name = riste.kostadinov.graduation.project.domains.enums.RoleName.PATIENT order by u.id")
    List<User> findAllPatients();
}
