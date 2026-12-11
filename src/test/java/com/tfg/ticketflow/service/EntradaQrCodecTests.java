package com.tfg.ticketflow.service;

import static org.assertj.core.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntradaQrCodecTests {
    private final EntradaQrCodec codec = new EntradaQrCodec();

    @Test void mismoCodigoSiempreProduceMismoQr() {
        UUID codigo = UUID.randomUUID();
        String token = codec.emitir(codigo.toString());
        assertThat(codec.leer(token)).isEqualTo(codigo);
        assertThat(new EntradaQrCodec().emitir(codigo.toString())).isEqualTo(token);
        assertThat(codec.emitir(UUID.randomUUID().toString())).isNotEqualTo(token);
    }

    @Test void rechazaFormatosAjenos() {
        assertThatThrownBy(() -> codec.leer("https://example.com")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.leer("TF1:" + "A".repeat(80))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.leer("TF2:" + "A".repeat(10000))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.leer("TF2:00000000-0000-0000-0000-000000000000")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.leer(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
