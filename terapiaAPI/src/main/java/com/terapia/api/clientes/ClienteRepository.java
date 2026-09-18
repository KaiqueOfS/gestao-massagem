package com.terapia.api.clientes;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClienteRepository extends JpaRepository<Cliente, UUID> {

    List<Cliente> findAllByOrderByNomeAsc();

    List<Cliente> findAllByAtivoOrderByNomeAsc(boolean ativo);

    /**
     * Busca por nome. O filtro de situacao e opcional: quando 'ativo' e null a
     * consulta devolve ativos e inativos.
     */
    @Query("""
            SELECT c FROM Cliente c
             WHERE lower(c.nome) LIKE lower(concat('%', :nome, '%'))
               AND (cast(:ativo as Boolean) IS NULL OR c.ativo = :ativo)
             ORDER BY c.nome
            """)
    List<Cliente> buscarPorNome(@Param("nome") String nome, @Param("ativo") Boolean ativo);

    long countByAtivoTrue();
}
