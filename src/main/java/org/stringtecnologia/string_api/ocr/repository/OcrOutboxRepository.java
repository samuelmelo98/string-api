package org.stringtecnologia.string_api.ocr.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.stringtecnologia.string_api.ocr.model.OcrOutbox;
import java.util.List;
import java.util.Optional;

public interface OcrOutboxRepository extends JpaRepository<OcrOutbox, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OcrOutbox o where o.id = :id")
    Optional<OcrOutbox> buscarParaAtualizacao(@Param("id") Long id);

    // Exclusivamente na inicialização; não é uma consulta periódica.
    @Query("""
        select o.id from OcrOutbox o
        where o.publicadoEm is null and o.encerradoEm is null
          and o.numeroTentativa > 0
        order by o.id
        """)
    List<Long> buscarIdsParaRecuperacao();
}
