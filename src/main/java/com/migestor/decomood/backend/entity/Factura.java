package com.migestor.decomood.backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Entity
public class Factura {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    @Positive
    @Column(unique=true , nullable=false)
    private int numeroFactura;
    @NotBlank
    private String nombre;
    @NotBlank
    private String nif;
    @NotBlank
    private String direccion;
    @NotNull
    @ManyToOne
    private Cliente cliente;
    @NotNull
    private String fechaFactura;
    @Transient
    private List<LineaDocumento> lineaDocumento;
    @NotNull
    @Positive
    private BigDecimal baseImponible;
    private int iva;
    @Positive
    @NotNull
    private BigDecimal total;
    private boolean pendiente = true;
    @NotBlank
    private String rutaFactura;

    public Factura() {
    }

    public Factura(int numeroFactura, String nombre, String nif, String direccion, Cliente cliente,
                   String fechaFactura, List<LineaDocumento> lineaDocumento, BigDecimal baseImponible,
                   int iva, BigDecimal total, boolean pendiente, String rutaFactura) {
        this.numeroFactura = numeroFactura;
        this.nombre = nombre;
        this.nif = nif;
        this.direccion = direccion;
        this.cliente = cliente;
        this.fechaFactura = fechaFactura;
        this.lineaDocumento = lineaDocumento;
        this.baseImponible = baseImponible;
        this.iva = iva;
        this.total = total;
        this.pendiente = pendiente;
        this.rutaFactura = rutaFactura;
    }

    public String getRutaFactura() {
        return rutaFactura;
    }

    public void setRutaFactura(String rutaFactura) {
        this.rutaFactura = rutaFactura;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion;
    }

    public String getFechaFactura() {
        return fechaFactura;
    }

    public void setFechaFactura(String fechaFactura) {
        this.fechaFactura = fechaFactura;
    }

    public int getId() {
        return id;
    }

    public boolean isPendiente() {
        return pendiente;
    }

    public void setPendiente(boolean pendiente) {
        this.pendiente = pendiente;
    }

    public int getNumeroFactura() {
        return numeroFactura;
    }

    public void setNumeroFactura(int numeroFactura) {
        this.numeroFactura = numeroFactura;
    }

    public String getNif() {
        return nif;
    }

    public void setNif(String nif) {
        this.nif = nif;
    }

    public String getNombre() {
        return nombre;
    }


    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public List<LineaDocumento> getLineaDocumento() {
        return lineaDocumento;
    }

    public void setLineaDocumento(List<LineaDocumento> lineaDocumento) {
        this.lineaDocumento = lineaDocumento;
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
}
