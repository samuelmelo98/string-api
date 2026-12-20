package org.stringtecnologia.string_api.ocr.sse;

import jakarta.annotation.PreDestroy;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.stringtecnologia.string_api.ocr.dto.ImagemDto;
import org.stringtecnologia.string_api.ocr.model.OcrStatus;
import org.stringtecnologia.string_api.ocr.service.OcrImagemService;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.*;
import java.io.IOException;

/** Snapshot on subscribe and on committed invalidation only. Heartbeat does not read SQL. */
@Service
public class OcrSseService {
    private final OcrImagemService imagens;
    private final ConcurrentMap<Long, Set<Conexao>> conexoes = new ConcurrentHashMap<>();
    private final Semaphore limite = new Semaphore(128);
    private final ScheduledThreadPoolExecutor heartbeat = new ScheduledThreadPoolExecutor(2, r -> {
        var t = new Thread(r, "ocr-sse-heartbeat"); t.setDaemon(true); return t;
    });
    public OcrSseService(OcrImagemService imagens) {
        this.imagens = imagens;
        heartbeat.setRemoveOnCancelPolicy(true);
    }
    private static final class Conexao {
        final Long id;
        final SseEmitter emitter;
        ScheduledFuture<?> ping;
        boolean fechada;
        ImagemDto ultimo;
        Conexao(Long id, long timeout) { this.id = id; emitter = new SseEmitter(timeout); }
    }
    public SseEmitter abrir(Long id, Instant expiracaoToken) {
        long timeout = 300_000L;
        if (expiracaoToken != null) timeout = Math.min(timeout, expiracaoToken.toEpochMilli() - System.currentTimeMillis());
        if (timeout <= 1000L) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token expirando");
        if (!limite.tryAcquire()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Limite de conexões OCR");
        var c = new Conexao(id, timeout);
        c.emitter.onCompletion(() -> remover(c));
        c.emitter.onError(e -> remover(c));
        c.emitter.onTimeout(() -> encerrar(c));
        synchronized (c) {
            // Register before reading: a concurrent commit cannot be missed between read and registration.
            conexoes.compute(id, (k, set) -> {
                if (set == null) set = ConcurrentHashMap.newKeySet();
                set.add(c); return set;
            });
            try {
                enviar(c, imagens.detalhe(id));
                if (!c.fechada) c.ping = heartbeat.scheduleWithFixedDelay(() -> ping(c), 15, 15, TimeUnit.SECONDS);
            } catch (IOException e) { remover(c); c.emitter.completeWithError(e); }
              catch (RuntimeException e) { remover(c); throw e; }
        }
        return c.emitter;
    }
    public void notificar(Long id) {
        var set = conexoes.get(id);
        if (set == null) return; // no clients, no extra queries
        for (var c : set) synchronized (c) {
            if (c.fechada) continue;
            try { enviar(c, imagens.detalhe(id)); }
            catch (IOException | RuntimeException e) { remover(c); c.emitter.completeWithError(e); }
        }
    }
    private void enviar(Conexao c, ImagemDto dto) throws IOException {
        if (!dto.equals(c.ultimo)) {
            c.emitter.send(SseEmitter.event().name("status").data(dto, MediaType.APPLICATION_JSON));
            c.ultimo = dto;
        }
        if (dto.status() == OcrStatus.PROCESSADO || dto.status() == OcrStatus.ERRO) encerrar(c);
    }
    private void ping(Conexao c) {
        synchronized (c) {
            if (c.fechada) return;
            try { c.emitter.send(SseEmitter.event().comment("heartbeat")); }
            catch (IOException | RuntimeException e) { remover(c); c.emitter.completeWithError(e); }
        }
    }
    private void encerrar(Conexao c) { remover(c); c.emitter.complete(); }
    private void remover(Conexao c) {
        synchronized (c) {
            if (c.fechada) return;
            c.fechada = true;
            if (c.ping != null) c.ping.cancel(false);
            conexoes.computeIfPresent(c.id, (k, set) -> { set.remove(c); return set.isEmpty() ? null : set; });
            limite.release();
        }
    }
    @PreDestroy
    void fechar() {
        conexoes.values().forEach(set -> set.forEach(this::encerrar));
        heartbeat.shutdownNow();
    }
}
