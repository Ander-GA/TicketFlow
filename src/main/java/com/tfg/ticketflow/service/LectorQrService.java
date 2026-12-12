package com.tfg.ticketflow.service;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.springframework.stereotype.Service;

@Service
public class LectorQrService {
    public static final int LADO = 480;
    public static final int BYTES = LADO * LADO;

    // Solo píxeles de luminancia de tamaño fijo. No se aceptan archivos, URLs ni formatos ejecutables.
    public String leer(byte[] pixeles) {
        if (pixeles.length != BYTES) throw new IllegalArgumentException("Captura no válida.");
        var fuente = new PlanarYUVLuminanceSource(pixeles, LADO, LADO, 0, 0, LADO, LADO, false);
        try {
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(fuente))).getText();
        } catch (ReaderException e) {
            throw new IllegalArgumentException("No se reconoce un QR. Acércalo al recuadro y vuelve a escanear.");
        }
    }
}
