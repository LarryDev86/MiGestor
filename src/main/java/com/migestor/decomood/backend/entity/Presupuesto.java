package com.migestor.decomood.backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;


@Entity
public class Presupuesto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    @NotBlank
    @Column(length = 4000)
    private String descripcion;
    @NotNull
    @Positive
    private BigDecimal baseImponible;
    private int iva;
    @NotNull
    @Positive
    private BigDecimal total;
    @NotBlank
    private String rutaPresupuesto;

    public Presupuesto() {
    }

    public Presupuesto(String descripcion, BigDecimal baseImponible, int iva, BigDecimal total, String rutaPresupuesto) {
        this.descripcion = descripcion;
        this.baseImponible = baseImponible;
        this.iva = iva;
        this.total = total;
        this.rutaPresupuesto = rutaPresupuesto;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public BigDecimal getBaseImponible() {
        return baseImponible;
    }

    public void setBaseImponible(BigDecimal baseImponible) {
        this.baseImponible = baseImponible;
    }

    public int getIva() {
        return iva;
    }

    public void setIva(int iva) {
        this.iva = iva;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public String getRutaPresupuesto() {
        return rutaPresupuesto;
    }

    public void setRutaPresupuesto(String rutaPresupuesto) {
        this.rutaPresupuesto = rutaPresupuesto;
    }

    @Override
    public String toString() {
        return "Presupuesto{" +
                "id=" + id +
                ", descripcion='" + descripcion + '\'' +
                ", baseImponible=" + baseImponible +
                ", iva=" + iva +
                ", total=" + total +
                ", rutaPresupuesto='" + rutaPresupuesto + '\'' +
                '}';
    }
}
