package org.stringtecnologia.string_api.ocr.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.stringtecnologia.string_api.ocr.model.OcrImagem;
import org.stringtecnologia.string_api.ocr.model.OcrStatus;

import java.util.List;
import java.util.Optional;

public interface OcrImagemRepository
        extends JpaRepository<OcrImagem, Long> {

    Optional<OcrImagem> findBySha256(String sha256);

    List<OcrImagem> findTop20ByStatusOrderByCriadoEmAsc(
            OcrStatus status
    );

    @Modifying(
            clearAutomatically = true,
            flushAutomatically = true
    )
    @Query("""
        UPDATE OcrImagem i
           SET i.status = :processando,
               i.tentativa = i.tentativa + 1
         WHERE i.id = :id
           AND i.status = :pendente
        """)
    int iniciarProcessamento(
            @Param("id") Long id,
            @Param("pendente") OcrStatus pendente,
            @Param("processando") OcrStatus processando
    );

    /*
     * Pesquisa imagens que possuem pelo menos um código
     * correspondente ao padrão informado.
     *
     * EXISTS evita duplicidade de imagens quando vários
     * códigos correspondem ao mesmo termo pesquisado.
     */
    @Query(
            value = """
            SELECT i
            FROM OcrImagem i
            WHERE EXISTS (
                SELECT c.id
                FROM OcrCodigo c
                WHERE c.imagem.id = i.id
                  AND c.normalizado LIKE :padrao ESCAPE '!'
            )
            ORDER BY i.id DESC
            """,
            countQuery = """
            SELECT COUNT(i)
            FROM OcrImagem i
            WHERE EXISTS (
                SELECT c.id
                FROM OcrCodigo c
                WHERE c.imagem.id = i.id
                  AND c.normalizado LIKE :padrao ESCAPE '!'
            )
            """
    )
    Page<OcrImagem> buscarPorCodigo(
            @Param("padrao") String padrao,
            Pageable pageable
    );
}