package com.migestor.decomood.backend.service;

import com.migestor.decomood.backend.entity.Presupuesto;
import com.migestor.decomood.backend.repository.PresupuestoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PresupuestoService {

    @Autowired
    private PresupuestoRepository presupuestoRepository;
    @Autowired
    private PDFService pdfService;

    public void crearPresupuesto(String descripcion, BigDecimal baseImponible,
                                 String nombrePresupuesto) throws IOException {
        BigDecimal total = baseImponible.multiply(new BigDecimal("1.21"))
                .setScale(2, RoundingMode.HALF_UP); //Con esto redondeamos a 2 decimales.
        String rutaPresupuesto = pdfService.crearPresupuesto(descripcion,baseImponible,21,total,nombrePresupuesto);
        presupuestoRepository.save(new Presupuesto(descripcion,baseImponible,21,total, rutaPresupuesto));
    }
    public List<Presupuesto> listarPresupuesto(){
        return presupuestoRepository.findAll();
    }
}
