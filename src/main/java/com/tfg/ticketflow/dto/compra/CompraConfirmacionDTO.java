package com.tfg.ticketflow.dto.compra;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class CompraConfirmacionDTO {

    @NotNull(message = "La reserva es obligatoria")
    @Positive(message = "El identificador de la reserva debe ser positivo")
    private Long reservaId;

    public CompraConfirmacionDTO() {
    }

    public Long getReservaId() { return reservaId; }
    public void setReservaId(Long reservaId) { this.reservaId = reservaId; }
}
