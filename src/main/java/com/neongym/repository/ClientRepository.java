package com.neongym.repository;

import com.neongym.entity.Client;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, Long> {

    boolean existsByDocumentNumber(String documentNumber);

    boolean existsByDocumentNumberAndIdNot(String documentNumber, Long id);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Búsqueda por nombre, apellido, nombre completo (en ambos órdenes) o documento.
     *
     * @param pattern patrón LIKE en minúsculas, con los comodines del usuario ya escapados con '\'
     * @param active  filtro de estado; {@code null} = todos
     */
    @Query("""
            SELECT c FROM Client c
            WHERE (:active IS NULL OR c.active = :active)
              AND (LOWER(c.firstName) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.lastName) LIKE :pattern ESCAPE '\\'
                OR LOWER(CONCAT(c.firstName, ' ', c.lastName)) LIKE :pattern ESCAPE '\\'
                OR LOWER(CONCAT(c.lastName, ' ', c.firstName)) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.documentNumber) LIKE :pattern ESCAPE '\\')
            """)
    Page<Client> search(@Param("pattern") String pattern, @Param("active") Boolean active, Pageable pageable);

    long countByActiveTrue();
}
