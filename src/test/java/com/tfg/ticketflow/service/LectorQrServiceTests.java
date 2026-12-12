package com.tfg.ticketflow.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class LectorQrServiceTests {
    @Test
    void leePixelesDeUnQrSinInterpretarSuContenido() throws Exception {
        var lector = new LectorQrService();
        String texto = "TF2:" + java.util.UUID.randomUUID();
        int lado = LectorQrService.LADO;
        var matrix = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado);
        byte[] pixeles = new byte[LectorQrService.BYTES];
        for (int y=0; y<lado; y++) for (int x=0; x<lado; x++)
            pixeles[y*lado+x] = (byte)(matrix.get(x,y) ? 0 : 255);
        assertThat(lector.leer(pixeles)).isEqualTo(texto);
    }

    @Test
    void rechazaCapturasInvalidas() {
        var lector = new LectorQrService();
        assertThatThrownBy(() -> lector.leer(new byte[1])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> lector.leer(new byte[LectorQrService.BYTES])).isInstanceOf(IllegalArgumentException.class);
    }
}
