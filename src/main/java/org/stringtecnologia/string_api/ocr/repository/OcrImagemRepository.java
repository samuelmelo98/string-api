package org.stringtecnologia.string_api.ocr.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.stringtecnologia.string_api.ocr.model.OcrImagem;

import java.util.Optional;

public interface OcrImagemRepository
        extends JpaRepository<OcrImagem, Long> {

    Optional<OcrImagem> findBySha256(String sha256);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from OcrImagem i where i.id = :id")
    Optional<OcrImagem> buscarParaAtualizacao(@Param("id") Long id);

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