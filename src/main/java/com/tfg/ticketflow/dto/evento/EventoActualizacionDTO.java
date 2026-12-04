
package com.tfg.ticketflow.dto.evento;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import com.tfg.ticketflow.entity.Evento.PoliticaPrecioReventa;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class EventoActualizacionDTO {

    @NotBlank(message = "El título es obligatorio")
    @Size(max = 150, message = "El título no puede superar los 150 caracteres")
    private String titulo;

    @NotBlank(message = "La descripción es obligatoria")
    private String descripcion;

    @NotNull(message = "La fecha de inicio es obligatoria")
    private LocalDateTime fechaInicio;

    private LocalDateTime fechaFin;

    @NotBlank(message = "La ubicación es obligatoria")
    @Size(max = 255, message = "La ubicación no puede superar los 255 caracteres")
    private String ubicacion;

    @NotBlank(message = "La dirección es obligatoria")
    @Size(max = 255, message = "La dirección no puede superar los 255 caracteres")
    private String direccion;

    @NotNull(message = "El aforo máximo es obligatorio")
    @Min(value = 1, message = "El aforo debe ser mayor que cero")
    private Integer aforoMaximo;
    private LocalDateTime fechaInicioVentaGeneral;
    private PoliticaPrecioReventa politicaPrecioReventa;
    private BigDecimal porcentajeMaximoReventa;
    private LocalDateTime fechaLimiteReventa;
    private boolean fechaLimiteReventaIncluida;
    private boolean fechaInicioVentaGeneralIncluida;

    public PoliticaPrecioReventa getPoliticaPrecioReventa() { return politicaPrecioReventa; }
    public void setPoliticaPrecioReventa(PoliticaPrecioReventa politicaPrecioReventa) { this.politicaPrecioReventa = politicaPrecioReventa; }
    public BigDecimal getPorcentajeMaximoReventa() { return porcentajeMaximoReventa; }
    public void setPorcentajeMaximoReventa(BigDecimal porcentajeMaximoReventa) { this.porcentajeMaximoReventa = porcentajeMaximoReventa; }
    public LocalDateTime getFechaLimiteReventa() { return fechaLimiteReventa; }
    public void setFechaLimiteReventa(LocalDateTime fechaLimiteReventa) { this.fechaLimiteReventa = fechaLimiteReventa; this.fechaLimiteReventaIncluida = true; }
    public boolean incluyeFechaLimiteReventa() { return fechaLimiteReventaIncluida; }

    public EventoActualizacionDTO() {
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public LocalDateTime getFechaInicio() {
        return fechaInicio;
    }

    public void setFechaInicio(LocalDateTime fechaInicio) {
        this.fechaInicio = fechaInicio;
    }

    public LocalDateTime getFechaFin() {
        return fechaFin;
    }

    public void setFechaFin(LocalDateTime fechaFin) {
        this.fechaFin = fechaFin;
    }

    public String getUbicacion() {
        return ubicacion;
    }

    public void setUbicacion(String ubicacion) {
        this.ubicacion = ubicacion;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public Integer getAforoMaximo() {
        return aforoMaximo;
    }

    public void setAforoMaximo(Integer aforoMaximo) {
        this.aforoMaximo = aforoMaximo;
    }

    public LocalDateTime getFechaInicioVentaGeneral() {
        return fechaInicioVentaGeneral;
    }

    public void setFechaInicioVentaGeneral(LocalDateTime fechaInicioVentaGeneral) {
        this.fechaInicioVentaGeneral = fechaInicioVentaGeneral;
        this.fechaInicioVentaGeneralIncluida = true;
    }

    public boolean incluyeFechaInicioVentaGeneral() {
        return fechaInicioVentaGeneralIncluida;
    }
}
