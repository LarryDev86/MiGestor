package com.migestor.decomood.backend.entity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public class LineaDocumento {

    @NotBlank
    String descripcion;
    @Positive
    int unidades;
    @Positive
    @NotNull
    BigDecimal precioUnitario;

    public LineaDocumento() {
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public int getUnidades() {
        return unidades;
    }

    public void setUnidades(int unidades) {
        this.unidades = unidades;
    }

    public BigDecimal getPrecioUnitario() {
        return precioUnitario;
    }

    public void setPrecioUnitario(BigDecimal precioUnitario) {
        this.precioUnitario = precioUnitario;
    }

    @Override
    public String toString() {
        return "LineaDocumento{" +
                ", descripcion='" + descripcion + '\'' +
                ", unidades=" + unidades +
                ", precioUnitario=" + precioUnitario +
                '}';
    }
}
