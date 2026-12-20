package com.migestor.decomood.backend.repository;

import com.migestor.decomood.backend.entity.Factura;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FacturaRepository extends JpaRepository<Factura, Integer> {

    @Query("SELECT COALESCE(MAX(f.numeroFactura), 0) FROM Factura f")
    int numFacturaMasAlto();
}
