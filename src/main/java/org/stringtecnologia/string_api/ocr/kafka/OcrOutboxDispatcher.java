package org.stringtecnologia.string_api.ocr.kafka;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.stringtecnologia.string_api.ocr.repository.OcrOutboxRepository;
import org.stringtecnologia.string_api.ocr.service.OcrOutboxPublicacaoService;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Agenda apenas IDs concretos. Não utiliza tarefas recorrentes nem varreduras SQL em loop. */
@Component
public class OcrOutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OcrOutboxDispatcher.class);
    private final OcrOutboxPublicacaoService service;
    private final OcrOutboxRepository repository;
    private final OcrKafkaProducer producer;
    private final ScheduledThreadPoolExecutor executor;

    public OcrOutboxDispatcher(OcrOutboxPublicacaoService service, OcrOutboxRepository repository,
                              OcrKafkaProducer producer) {
        this.service = service;
        this.repository = repository;
        this.producer = producer;
        var contador = new AtomicInteger();
        executor = new ScheduledThreadPoolExecutor(2, tarefa -> {
            Thread thread = new Thread(tarefa, "ocr-outbox-" + contador.incrementAndGet());
            thread.setDaemon(false);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }
    public void agendar(Long id, Instant quando) {
        agendar(id, quando, 0);
    }
    private void agendar(Long id, Instant quando, int falhasInfra) {
        long delay = Math.max(0, Duration.between(Instant.now(), quando).toMillis());
        try {
            executor.schedule(() -> executar(id, falhasInfra), delay, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException e) {
            log.error("OCR outbox {} não agendado; recuperação na próxima inicialização", id, e);
        }
    }
    private void executar(Long id, int falhasInfra) {
        try {
            var decisao = service.reservar(id);
            if (decisao.aguardarAte() != null) {
                agendar(id, decisao.aguardarAte().plusMillis(50));
                return;
            }
            var envio = decisao.envio();
            if (envio == null) return;
            try {
                producer.publicar(envio);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                // Reserva persistida será recuperada após reinicialização.
                return;
            } catch (Exception e) {
                String erro = e.getClass().getSimpleName() + ": " + e.getMessage();
                log.warn("Falha publicação OCR outbox={} tentativa={}", id, envio.tentativa(), e);
                Instant proxima = service.falhar(envio, erro);
                if (proxima != null) agendar(id, proxima);
                return;
            }
            service.confirmar(envio);
            log.info("OCR publicado: outbox={} imagem={} tentativaPublicacao={}",
                     id, envio.imagemId(), envio.tentativa());
        } catch (RuntimeException e) {
            // Falha de persistência não é uma tentativa de OCR.
            log.error("Falha de infraestrutura no outbox {}", id, e);
            if (falhasInfra < 2) agendar(id, Instant.now().plusSeconds(60), falhasInfra + 1);
            else log.error("Outbox {} requer recuperação por reinicialização/operador", id);
        }
    }
    /** Uma recuperação pontual ao subir o serviço. */
    public void recuperarNaInicializacao() {
        try {
            executor.execute(() -> {
                try {
                    var ids = repository.buscarIdsParaRecuperacao();
                    log.info("Recuperação inicial OCR: {} evento(s) de publicação", ids.size());
                    ids.forEach(id -> agendar(id, Instant.now()));
                } catch (RuntimeException e) {
                    log.error("Falha na recuperação inicial OCR; reinicialize após restabelecer o banco", e);
                }
            });
        } catch (RejectedExecutionException e) {
            log.error("Recuperação OCR não iniciada", e);
        }
    }
    @PreDestroy
    public void fechar() {
        executor.shutdownNow();
    }
}
