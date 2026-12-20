package org.stringtecnologia.string_api.ocr.service;

import org.junit.jupiter.api.Test;
import org.stringtecnologia.string_api.ocr.storage.OcrStorage;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OcrMiniaturaServiceTest {
    private static final String ORIGINAL = "teste-original.png";
    private static final String MINI = "mini-v1-teste-original.jpg";

    @Test
    void geraUmaVezEReusaMiniaturaPersistida() throws Exception {
        var storage = new StorageFake();
        storage.objetos.put(ORIGINAL, OcrMiniaturaGeradorTest.png(1500, 1050));
        var service = new OcrMiniaturaService(storage, "15MB", 30_000_000);
        byte[] primeira = service.obter(ORIGINAL);
        assertTrue(storage.objetos.containsKey(MINI));
        assertEquals(1, storage.leiturasOriginal);
        assertEquals(1, storage.gravacoes);
        assertArrayEquals(primeira, service.obter(ORIGINAL));
        assertEquals(1, storage.leiturasOriginal);
        assertEquals(1, storage.gravacoes);
    }

    @Test
    void preparaMiniaturaUsandoBytesDoUpload() throws Exception {
        var storage = new StorageFake();
        var service = new OcrMiniaturaService(storage, "15MB", 30_000_000);
        service.preparar(ORIGINAL, OcrMiniaturaGeradorTest.png(100, 60));
        assertTrue(storage.objetos.containsKey(MINI));
        service.obter(ORIGINAL);
        assertEquals(0, storage.leiturasOriginal);
    }

    @Test
    void timeoutDeStorageNaoPodeSerInterpretadoComoAusencia() {
        var storage = new StorageFake();
        storage.falhaLeitura = true;
        var service = new OcrMiniaturaService(storage, "15MB", 30_000_000);
        assertThrows(IOException.class, () -> service.obter(ORIGINAL));
        assertEquals(0, storage.gravacoes);
    }

    @Test
    void falhaDeUploadDaMiniaturaNaoBloqueiaCadastroOriginal() throws Exception {
        var storage = new StorageFake();
        storage.falhaGravacao = true;
        var service = new OcrMiniaturaService(storage, "15MB", 30_000_000);
        assertDoesNotThrow(() -> service.preparar(ORIGINAL, OcrMiniaturaGeradorTest.png(100, 60)));
        assertFalse(storage.objetos.containsKey(MINI));
    }

    static class StorageFake implements OcrStorage {
        final Map<String, byte[]> objetos = new HashMap<>();
        int leiturasOriginal;
        int gravacoes;
        boolean falhaLeitura;
        boolean falhaGravacao;

        @Override public void salvar(String key, byte[] content) throws IOException {
            if (falhaGravacao) throw new IOException("timeout");
            gravacoes++;
            objetos.put(key, content);
        }

        @Override public byte[] ler(String key) throws IOException {
            if (falhaLeitura) throw new IOException("timeout");
            if (key.equals(ORIGINAL)) leiturasOriginal++;
            var bytes = objetos.get(key);
            if (bytes == null) throw new FileNotFoundException(key);
            return bytes;
        }
    }
}
