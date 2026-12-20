package org.stringtecnologia.string_api.ocr.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.server.ResponseStatusException;
import org.stringtecnologia.string_api.ocr.storage.OcrStorage;

import java.io.IOException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

@Service
public class OcrMiniaturaService {
    private static final Logger log = LoggerFactory.getLogger(OcrMiniaturaService.class);
    private final OcrStorage storage;
    private final long maxPixels;
    private final long maxBytes;

    // Somente um cache miss decodificando imagem por instancia.
    // Hits no MinIO nao precisam adquirir o semaforo.
    private final Semaphore geracao = new Semaphore(1, true);

    public OcrMiniaturaService(OcrStorage storage,
                               @Value("${ocr.processing.max-image-size:15MB}") String maxImageSize,
                               @Value("${ocr.processing.max-pixels:30000000}") long maxPixels) {
        this.storage = storage;
        this.maxPixels = maxPixels;
        this.maxBytes = DataSize.parse(maxImageSize).toBytes();
        if (maxPixels <= 0 || maxBytes <= 0) throw new IllegalArgumentException("Limites OCR invalidos");
    }

    // A chave fica no mesmo prefixo dev/prod, sem mudar o formato permitido
    // pelo MinioOcrStorage e sem adicionar coluna no banco.
    static String chave(String originalKey) {
        return "mini-v1-" + originalKey.substring(0, originalKey.lastIndexOf('.')) + ".jpg";
    }

    /**
     * Otimiza novas imagens usando os bytes que o upload ja recebeu.
     * Se o gerador esta ocupado ou a gravacao falhar, a imagem original
     * continua cadastrada normalmente e a galeria pode tentar gerar depois.
     */
    public void preparar(String originalKey, byte[] original) {
        if (!geracao.tryAcquire()) {
            log.debug("Miniatura adiada (gerador ocupado): {}", originalKey);
            return;
        }
        try {
            gerarESalvar(originalKey, original);
        } catch (IOException | RuntimeException e) {
            log.warn("Miniatura OCR adiada: arquivo={}, causa={}", originalKey, e.toString());
        } finally {
            geracao.release();
        }
    }

    /**
     * Imagens antigas sao geradas sob demanda e reaproveitadas no MinIO.
     * Uma falha de rede/ACL nao e tratada como objeto ausente.
     */
    public byte[] obter(String originalKey) throws IOException {
        String miniKey = chave(originalKey);
        long inicio = System.nanoTime();
        var existente = storage.lerSeExistir(miniKey);
        if (existente.isPresent()) {
            log.debug("Miniatura OCR cache hit: arquivo={}, bytes={}, tempoMs={}",
                    originalKey, existente.get().length, (System.nanoTime() - inicio) / 1_000_000);
            return existente.get();
        }

        try {
            if (!geracao.tryAcquire(15, TimeUnit.SECONDS)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Gerador de miniaturas ocupado");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Geracao de miniatura interrompida", e);
        }

        try {
            // Outra requisicao pode ter gerado enquanto esta aguardava.
            existente = storage.lerSeExistir(miniKey);
            if (existente.isPresent()) return existente.get();
            return gerarESalvar(originalKey, storage.ler(originalKey));
        } finally {
            geracao.release();
        }
    }

    private byte[] gerarESalvar(String originalKey, byte[] original) throws IOException {
        if (original == null || original.length == 0 || original.length > maxBytes) {
            throw new IOException("Imagem original excede limite OCR");
        }
        long inicio = System.nanoTime();
        byte[] mini = OcrMiniaturaGerador.gerar(original, maxPixels);
        try {
            storage.salvar(chave(originalKey), mini);
        } catch (IOException e) {
            // A resposta ainda pode ser exibida, embora a miniatura nao tenha sido persistida.
            log.warn("Miniatura OCR gerada mas nao persistida: arquivo={}, causa={}", originalKey, e.toString());
            return mini;
        }
        log.info("Miniatura OCR gerada: arquivo={}, originalBytes={}, miniaturaBytes={}, tempoMs={}",
                originalKey, original.length, mini.length, (System.nanoTime() - inicio) / 1_000_000);
        return mini;
    }
}
