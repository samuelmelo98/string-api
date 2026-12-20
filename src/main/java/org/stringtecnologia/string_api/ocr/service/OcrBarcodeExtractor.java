package org.stringtecnologia.string_api.ocr.service;

import com.google.zxing.*;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.multi.GenericMultipleBarcodeReader;
import org.springframework.stereotype.Component;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;

@Component
public class OcrBarcodeExtractor {
    public List<OcrExtractor.Achado> extrair(byte[] bytes) throws IOException {
        var imagem = ImageIO.read(new ByteArrayInputStream(bytes));
        if (imagem == null) throw new IllegalArgumentException("Imagem inválida");
        try {
            var bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(imagem)));
            var hints = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER, true);
            var reader = new MultiFormatReader();
            try {
                var resultados = new GenericMultipleBarcodeReader(reader).decodeMultiple(bitmap, hints);
                return Arrays.stream(resultados).map(r -> new OcrExtractor.Achado(r.getText(), "BARCODE")).toList();
            } catch (NotFoundException e) {
                return List.of();
            } finally { reader.reset(); }
        } finally { imagem.flush(); }
    }
}
