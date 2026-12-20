package org.stringtecnologia.string_api.ocr.service;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Gera JPEG pequeno sem alterar os bytes ou o tamanho do original.
 * A subamostragem limita o raster intermediario; maxPixels continua
 * protegendo o decoder contra imagens excessivamente grandes.
 */
final class OcrMiniaturaGerador {
    static final int MAX_LADO = 480;
    private static final float QUALIDADE = 0.80f;

    private OcrMiniaturaGerador() {}

    static byte[] gerar(byte[] bytes, long maxPixels) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Formato de imagem invalido");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!Set.of("png", "jpg", "jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT))) {
                    throw new IOException("Formato de imagem nao suportado");
                }
                int largura = reader.getWidth(0);
                int altura = reader.getHeight(0);
                if (largura <= 0 || altura <= 0 || (long) largura * altura > maxPixels) {
                    throw new IOException("Dimensoes da imagem excedem limite OCR");
                }
                int maior = Math.max(largura, altura);
                var params = reader.getDefaultReadParam();
                int amostra = Math.max(1, maior / MAX_LADO);
                params.setSourceSubsampling(amostra, amostra, 0, 0);
                BufferedImage fonte = reader.read(0, params);
                if (fonte == null) throw new IOException("Imagem nao decodificada");
                try {
                    double escala = Math.min(1.0, (double) MAX_LADO / maior);
                    int w = Math.max(1, (int) Math.round(largura * escala));
                    int h = Math.max(1, (int) Math.round(altura * escala));
                    BufferedImage destino = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                    try {
                        Graphics2D g = destino.createGraphics();
                        try {
                            g.setColor(Color.WHITE);
                            g.fillRect(0, 0, w, h);
                            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                            g.drawImage(fonte, 0, 0, w, h, null);
                        } finally {
                            g.dispose();
                        }
                        return escreverJpeg(destino);
                    } finally {
                        destino.flush();
                    }
                } finally {
                    fonte.flush();
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] escreverJpeg(BufferedImage imagem) throws IOException {
        var writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IOException("Encoder JPEG indisponivel");
        var writer = writers.next();
        var buffer = new ByteArrayOutputStream(64 * 1024);
        try (var out = new MemoryCacheImageOutputStream(buffer)) {
            writer.setOutput(out);
            var params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(QUALIDADE);
            writer.write(null, new IIOImage(imagem, null, null), params);
            out.flush();
        } finally {
            writer.dispose();
        }
        return buffer.toByteArray();
    }
}
