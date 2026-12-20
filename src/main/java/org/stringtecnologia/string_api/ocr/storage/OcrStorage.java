package org.stringtecnologia.string_api.ocr.storage;

import java.io.*;
import java.nio.file.NoSuchFileException;
import java.util.Optional;


public interface OcrStorage {
    void salvar(String key, byte[] content) throws IOException;

    byte[] ler(String key) throws IOException;

    /** Ausencia e diferente de timeout, erro de rede ou permissao. */
    default Optional<byte[]> lerSeExistir(String key) throws IOException {
        try {
            return Optional.of(ler(key));
        } catch (FileNotFoundException | NoSuchFileException e) {
            return Optional.empty();
        }
    }
}
