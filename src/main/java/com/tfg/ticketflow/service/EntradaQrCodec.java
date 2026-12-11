package com.tfg.ticketflow.service;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** Código opaco persistido en la entrada; solo cambia al cambiar el titular. */
@Component
public class EntradaQrCodec {
    private static final String PREFIX = "TF2:";

    public String emitir(String codigo) {
        return PREFIX + leer(PREFIX + codigo).toString();
    }

    /** Solo acepta el formato TicketFlow; no interpreta enlaces ni ejecuta contenido. */
    public UUID leer(String token) {
        if (token == null || token.length() != 40 ||
                !token.matches("TF2:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Código QR no válido.");
        }
        return UUID.fromString(token.substring(PREFIX.length()));
    }
}
