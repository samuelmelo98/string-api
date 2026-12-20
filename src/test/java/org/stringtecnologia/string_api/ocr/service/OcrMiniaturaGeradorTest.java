package org.stringtecnologia.string_api.ocr.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;

class OcrMiniaturaGeradorTest {
    @Test
    void redimensionaSemDistorcerEEntregaJpeg() throws Exception {
        byte[] png = png(1500, 1050);
        byte[] jpeg = OcrMiniaturaGerador.gerar(png, 30_000_000);
        assertEquals(0xff, jpeg[0] & 0xff);
        assertEquals(0xd8, jpeg[1] & 0xff);
        var imagem = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertEquals(480, imagem.getWidth());
        assertEquals(336, imagem.getHeight());
    }

    @Test
    void naoAmpliaImagemPequenaEPreservaFundoBranco() throws Exception {
        var imagem = ImageIO.read(new ByteArrayInputStream(
                OcrMiniaturaGerador.gerar(png(100, 60), 30_000_000)));
        assertEquals(100, imagem.getWidth());
        assertEquals(60, imagem.getHeight());
        Color fundo = new Color(imagem.getRGB(0, 0));
        assertTrue(fundo.getRed() > 240 && fundo.getGreen() > 240 && fundo.getBlue() > 240);
    }

    @Test
    void respeitaLimiteDePixelsAntesDaDecodificacao() throws Exception {
        byte[] png = png(100, 100);
        assertThrows(IOException.class, () -> OcrMiniaturaGerador.gerar(png, 9_999));
    }

    @Test
    void rejeitaArquivoCorrompido() {
        assertThrows(IOException.class, () -> OcrMiniaturaGerador.gerar(new byte[]{1,2,3}, 30_000_000));
    }

    static byte[] png(int largura, int altura) throws IOException {
        var imagem = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_ARGB);
        var bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(imagem, "png", bytes);
            return bytes.toByteArray();
        } finally {
            imagem.flush();
        }
    }
}
