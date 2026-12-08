package com.neongym.repository;

import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByUsername(String username);

    boolean existsByUsername(String username);

    long countByRoleAndActiveTrue(Role role);

    /** Busca por usuario o nombre (sin distinguir mayúsculas). Con texto vacío devuelve todos. */
    @Query("""
            SELECT u FROM UserAccount u
            WHERE LOWER(u.username) LIKE LOWER(CONCAT('%', :q, '%'))
               OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
            ORDER BY u.username
            """)
    List<UserAccount> search(@Param("q") String query);
}
