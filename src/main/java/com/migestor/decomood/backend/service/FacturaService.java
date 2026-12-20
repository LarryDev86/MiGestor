package com.migestor.decomood.backend.service;

import com.migestor.decomood.backend.entity.Cliente;
import com.migestor.decomood.backend.entity.Factura;
import com.migestor.decomood.backend.entity.LineaDocumento;
import com.migestor.decomood.backend.repository.FacturaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class FacturaService {

    @Autowired
    private FacturaRepository facturaRepository;
    @Autowired
    private PDFService pdfService;

    public List<Factura> listarFacturas(){
        return facturaRepository.findAll();
    }

    public void crearFactura(Cliente cliente, List<LineaDocumento> lineaDocumento) throws IOException {
        int numeroFactura = buscarUlitmoNumFactura();
        String fecha =  parsearFecha();
        if(numeroFactura == 0){
            numeroFactura = 1001;
        }else{
            numeroFactura++;
        }
        BigDecimal baseImponible = calcularBaseImponible(lineaDocumento);
        BigDecimal total = baseImponible.multiply(new BigDecimal("1.21"));
        String rutaFactura = pdfService.crearFactura(
                numeroFactura,
                cliente,
                fecha,
                lineaDocumento,
                baseImponible,
                21,
                total
        );
        facturaRepository.save(new Factura(numeroFactura,"Luciano Bustos" , "Y9217451P",
                "Carrer de Pompeu Fabra 39, 08922"
        , cliente, fecha, lineaDocumento, baseImponible,21, total,true, rutaFactura));

    }

    private int buscarUlitmoNumFactura(){
        return facturaRepository.numFacturaMasAlto();
    }

    private String parsearFecha(){
        LocalDate hoy = LocalDate.now();
        String texto = hoy.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        return texto;
    }

    private BigDecimal calcularBaseImponible(List<LineaDocumento> lineaDocumento){
        //Con esto inicializamos bigdecimal a cero como hariamos con un primitivo.
        BigDecimal total = BigDecimal.ZERO;
        for (LineaDocumento docu : lineaDocumento) {
            total = total.add(docu.getPrecioUnitario().multiply(BigDecimal.valueOf(docu.getUnidades())));
        }
        return total;
    }
}
