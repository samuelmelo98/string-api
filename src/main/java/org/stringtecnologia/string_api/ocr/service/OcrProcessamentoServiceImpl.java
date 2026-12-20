package org.stringtecnologia.string_api.ocr.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.stringtecnologia.string_api.ocr.repository.OcrOutboxRepository;
import org.stringtecnologia.string_api.ocr.storage.OcrStorage;
import java.util.List;

@Service
public class OcrProcessamentoServiceImpl implements OcrProcessamentoService {
    private static final Logger log = LoggerFactory.getLogger(OcrProcessamentoServiceImpl.class);
    private final OcrOutboxRepository outbox;
    private final OcrIndexador indexador;
    private final OcrExtractor extractor;
    private final OcrStorage storage;
    public OcrProcessamentoServiceImpl(OcrOutboxRepository outbox, OcrIndexador indexador,
                                       OcrExtractor extractor, OcrStorage storage) {
        this.outbox = outbox;
        this.indexador = indexador;
        this.extractor = extractor;
        this.storage = storage;
    }
    // Deliberadamente sem @Transactional: MinIO e PaddleOCR fora do JDBC.
    @Override
    public void processarEvento(Long outboxId) {
        var evento = outbox.findById(outboxId).orElse(null);
        if (evento == null) throw new IllegalStateException("Outbox inexistente: " + outboxId);
        var trabalhoOpt = indexador.iniciar(evento);
        if (trabalhoOpt.isEmpty()) return;
        var trabalho = trabalhoOpt.get();
        log.info("OCR iniciado: imagem={} ciclo={} tentativa={}", trabalho.id(), trabalho.ciclo(), trabalho.tentativa());
        List<OcrExtractor.Achado> achados;
        try {
            achados = extractor.extrair(storage.ler(trabalho.storageKey()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            // Não confirmar offset. Redelivery recupera o estado persistido.
            throw new IllegalStateException("OCR interrompido", e);
        } catch (Exception e) {
            log.warn("OCR falhou: imagem={} ciclo={} tentativa={}", trabalho.id(), trabalho.ciclo(), trabalho.tentativa(), e);
            indexador.falha(trabalho, e);
            return;
        }
        // Falhas de banco não são confundidas com falhas do motor.
        indexador.sucesso(trabalho, achados);
        log.info("OCR finalizado: imagem={} ciclo={} tentativa={}", trabalho.id(), trabalho.ciclo(), trabalho.tentativa());
    }
}
