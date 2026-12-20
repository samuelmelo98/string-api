package org.stringtecnologia.string_api.ocr.service;

import org.junit.jupiter.api.Test;
import org.stringtecnologia.string_api.ocr.config.OcrPolitica;
import org.stringtecnologia.string_api.ocr.model.*;
import org.stringtecnologia.string_api.ocr.repository.*;
import java.time.Instant;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OcrOutboxPublicacaoServiceTest {
    @Test
    void tresFalhasDePublicacaoEncerramSemConsumirTentativaOcr() {
        var outbox = mock(OcrOutboxRepository.class);
        var imagens = mock(OcrImagemRepository.class);
        var imagem = new OcrImagem();
        imagem.id = 10L;
        var evento = new OcrOutbox(10L, 1, 1, "ocr.imagens.dev", Instant.now().minusSeconds(1));
        when(outbox.buscarParaAtualizacao(100L)).thenReturn(Optional.of(evento));
        when(imagens.buscarParaAtualizacao(10L)).thenReturn(Optional.of(imagem));
        var service = new OcrOutboxPublicacaoService(outbox, imagens, new OcrPolitica(3, 60000L, 3, 60000L), mock(OcrEventos.class));
        for (int n = 1; n <= 3; n++) {
            var envio = service.reservar(100L).envio();
            assertNotNull(envio);
            assertEquals(n, envio.tentativa());
            var proxima = service.falhar(envio, "Kafka indisponível");
            if (n < 3) {
                assertNotNull(proxima);
                assertNull(service.reservar(100L).envio());
                // Avança o instante da próxima publicação sem esperar no teste.
                evento.registrarFalha("Kafka indisponível", Instant.now().minusSeconds(1));
            } else assertNull(proxima);
        }
        assertEquals(OcrStatus.ERRO, imagem.status);
        assertEquals(0, imagem.tentativa);
        assertNotNull(evento.getEncerradoEm());
        assertNull(service.reservar(100L).envio());
    }
    @Test
    void falhaTardiaNaoSobrescreveImagemJaProcessada() {
        var outbox = mock(OcrOutboxRepository.class);
        var imagens = mock(OcrImagemRepository.class);
        var imagem = new OcrImagem();
        imagem.id = 10L;
        var evento = new OcrOutbox(10L, 1, 1, "ocr.imagens.dev", Instant.now().minusSeconds(1));
        when(outbox.buscarParaAtualizacao(100L)).thenReturn(Optional.of(evento));
        when(imagens.buscarParaAtualizacao(10L)).thenReturn(Optional.of(imagem));
        var service = new OcrOutboxPublicacaoService(outbox, imagens, new OcrPolitica(3, 60000L, 3, 60000L), mock(OcrEventos.class));
        var envio = service.reservar(100L).envio();
        imagem.status = OcrStatus.PROCESSADO;
        imagem.tentativa = 1;
        assertNull(service.falhar(envio, "timeout"));
        assertEquals(OcrStatus.PROCESSADO, imagem.status);
    }
}
