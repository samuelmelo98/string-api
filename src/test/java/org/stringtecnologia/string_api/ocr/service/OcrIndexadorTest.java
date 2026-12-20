package org.stringtecnologia.string_api.ocr.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.stringtecnologia.string_api.ocr.config.OcrPolitica;
import org.stringtecnologia.string_api.ocr.model.*;
import org.stringtecnologia.string_api.ocr.repository.*;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class OcrIndexadorTest {
    private OcrImagem imagem;
    private OcrEventos eventos;
    private OcrCodigoRepository codigos;
    private OcrIndexador indexador;
    @BeforeEach
    void preparar() {
        var imagens = mock(OcrImagemRepository.class);
        codigos = mock(OcrCodigoRepository.class);
        eventos = mock(OcrEventos.class);
        imagem = new OcrImagem();
        imagem.id = 10L;
        imagem.storageKey = "teste.png";
        when(imagens.buscarParaAtualizacao(10L)).thenReturn(Optional.of(imagem));
        indexador = new OcrIndexador(imagens, codigos, eventos, new OcrPolitica(3, 60000L, 3, 60000L));
    }
    private OcrOutbox evento(int tentativa) {
        return new OcrOutbox(10L, 1, tentativa, "ocr.imagens.dev", Instant.now());
    }
    @Test
    void terminaEmErroNaTerceiraFalha() {
        for (int n = 1; n <= 3; n++) {
            var trabalho = indexador.iniciar(evento(n)).orElseThrow();
            assertEquals(n, imagem.tentativa);
            assertEquals(OcrStatus.PROCESSANDO, imagem.status);
            indexador.falha(trabalho, new IllegalStateException("teste"));
            assertEquals(n < 3 ? OcrStatus.PENDENTE : OcrStatus.ERRO, imagem.status);
        }
        assertTrue(indexador.iniciar(evento(3)).isEmpty());
        assertTrue(indexador.iniciar(evento(4)).isEmpty());
        verify(eventos, times(2)).criar(eq(imagem), anyInt(), any(Instant.class));
    }
    @Test
    void aguardaSessentaSegundosAposFalha() {
        var trabalho = indexador.iniciar(evento(1)).orElseThrow();
        Instant antes = Instant.now();
        indexador.falha(trabalho, new IllegalStateException("teste"));
        verify(eventos).criar(eq(imagem), eq(2), argThat(t ->
                !t.isBefore(antes.plusSeconds(60)) && !t.isAfter(Instant.now().plusSeconds(60))));
    }
    @Test
    void sucessoNaoGeraNovaTentativa() {
        var trabalho = indexador.iniciar(evento(1)).orElseThrow();
        indexador.sucesso(trabalho, List.of(new OcrExtractor.Achado("REF123", "OCR")));
        assertEquals(OcrStatus.PROCESSADO, imagem.status);
        assertTrue(indexador.iniciar(evento(1)).isEmpty());
        verify(eventos, never()).criar(any(), anyInt(), any());
        verify(eventos, times(2)).statusAlterado(10L);
        verify(codigos).save(any(OcrCodigo.class));
    }
    @Test
    void mensagensAntigasNaoIniciamNovoCiclo() {
        imagem.ciclo = 2;
        assertTrue(indexador.iniciar(evento(1)).isEmpty());
        assertEquals(0, imagem.tentativa);
        verifyNoInteractions(eventos);
    }
    @Test
    void redeliveryInterrompidoConsomeTentativaSemReexecutar() {
        var trabalho = indexador.iniciar(evento(1)).orElseThrow();
        assertTrue(indexador.iniciar(evento(1)).isEmpty());
        assertEquals(OcrStatus.PENDENTE, imagem.status);
        verify(eventos).criar(eq(imagem), eq(2), any(Instant.class));
        // Uma execução anterior que termina tarde não pode alterar o estado.
        indexador.sucesso(trabalho, List.of());
        assertEquals(OcrStatus.PENDENTE, imagem.status);
        verifyNoInteractions(codigos);
    }
}
