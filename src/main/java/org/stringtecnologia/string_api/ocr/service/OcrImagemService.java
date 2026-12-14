package org.stringtecnologia.string_api.ocr.service;

import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.stringtecnologia.string_api.ocr.dto.ImagemDto;
import org.stringtecnologia.string_api.ocr.model.OcrImagem;
import org.stringtecnologia.string_api.ocr.repository.OcrImagemRepository;
import org.stringtecnologia.string_api.ocr.storage.OcrStorage;

import javax.imageio.ImageIO;
import java.io.*;
import java.security.*;
import java.util.*;

@Service
public class OcrImagemService {

    private final OcrImagemRepository imagens;
    private final OcrStorage storage;
    private final OcrIndexador indexador;
    private final OcrCadastroPersistenciaService cadastroPersistencia;

    public OcrImagemService(
            OcrImagemRepository imagens,
            OcrStorage storage,
            OcrIndexador indexador,
            OcrCadastroPersistenciaService cadastroPersistencia
    ) {
        this.imagens = imagens;
        this.storage = storage;
        this.indexador = indexador;
        this.cadastroPersistencia = cadastroPersistencia;
    }

    /*
     * Upload e cadastro da imagem.
     */
    public ImagemDto upload(MultipartFile file) throws Exception {

        if (file.isEmpty() || file.getSize() > 15_000_000) {
            throw new IllegalArgumentException(
                    "Imagem vazia ou maior que 15MB"
            );
        }

        byte[] bytes = file.getBytes();

        var img = ImageIO.read(
                new ByteArrayInputStream(bytes)
        );

        if (img == null ||
                ((long) img.getWidth() * img.getHeight()) > 40_000_000L) {

            throw new IllegalArgumentException(
                    "Imagem invalida ou dimensoes excessivas"
            );
        }

        // Calcula o SHA-256 para evitar imagens duplicadas.
        String hash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256")
                        .digest(bytes)
        );

        var existente = imagens.findBySha256(hash);

        if (existente.isPresent()) {
            return ImagemDto.from(existente.get());
        }

        OcrImagem i = new OcrImagem();

        i.sha256 = hash;

        i.nomeArquivo = Optional
                .ofNullable(file.getOriginalFilename())
                .orElse("imagem");

        /*
         * Identifica o formato real da imagem pela assinatura
         * binária, sem depender da extensão do arquivo.
         */
        try (var in = ImageIO.createImageInputStream(
                new ByteArrayInputStream(bytes))) {

            var readers = ImageIO.getImageReaders(in);

            if (!readers.hasNext()) {
                throw new IllegalArgumentException(
                        "Formato nao suportado"
                );
            }

            var reader = readers.next();

            try {
                String fmt = reader.getFormatName()
                        .toLowerCase(Locale.ROOT);

                if (!Set.of("png", "jpeg", "jpg").contains(fmt)) {
                    throw new IllegalArgumentException(
                            "Somente PNG/JPEG"
                    );
                }

                i.contentType = fmt.equals("png")
                        ? "image/png"
                        : "image/jpeg";

            } finally {
                reader.dispose();
            }
        }

        /*
         * Gera uma chave única para armazenamento.
         */
        i.storageKey = UUID.randomUUID()
                + (i.contentType.equals("image/png")
                ? ".png"
                : ".jpg");

        /*
         * Armazena o arquivo original no MinIO.
         */
        storage.salvar(i.storageKey, bytes);

        /*
         * Persiste a imagem e o evento Transactional Outbox.
         */
        OcrImagem salva =
                cadastroPersistencia.salvarComEvento(i);

        return ImagemDto.from(salva);
    }

    /*
     * Consulta os dados de uma imagem.
     */
    @Transactional(readOnly = true)
    public ImagemDto detalhe(Long id) {

        return ImagemDto.from(
                imagens.findById(id).orElseThrow()
        );
    }

    /*
     * Recupera o arquivo original do armazenamento.
     */
    public byte[] arquivo(Long id) throws IOException {

        OcrImagem imagem = imagens.findById(id)
                .orElseThrow();

        return storage.ler(imagem.storageKey);
    }

    /*
     * Retorna o Content-Type da imagem.
     */
    @Transactional(readOnly = true)
    public String contentType(Long id) {

        return imagens.findById(id)
                .orElseThrow()
                .contentType;
    }

    /*
     * Pesquisa parcial de códigos reconhecidos pelo OCR.
     */
    @Transactional(readOnly = true)
    public Page<ImagemDto> buscar(
            String codigo,
            Pageable pageable
    ) {

        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException(
                    "Informe um codigo para pesquisa"
            );
        }

        /*
         * Utiliza a mesma normalização aplicada
         * durante a indexação do OCR.
         */
        String normalizado =
                OcrNormalizer.normalizar(codigo);

        if (normalizado == null || normalizado.length() < 3) {
            throw new IllegalArgumentException(
                    "Codigo muito curto"
            );
        }

        /*
         * Protege caracteres especiais utilizados
         * pelo operador LIKE.
         */
        String escapado = normalizado
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");

        /*
         * Permite encontrar o código em qualquer posição
         * do texto reconhecido.
         */
        String padrao = "%" + escapado + "%";

        return imagens.buscarPorCodigo(padrao, pageable)
                .map(ImagemDto::from);
    }

    /*
     * Solicita o reprocessamento de uma imagem.
     */
    public ImagemDto reprocessar(Long id) {

        indexador.reprocessar(id);

        return detalhe(id);
    }
}