package com.migestor.decomood.frontend;

import com.migestor.decomood.backend.entity.Cliente;
import com.migestor.decomood.backend.entity.Factura;
import com.migestor.decomood.backend.entity.LineaDocumento;
import com.migestor.decomood.backend.entity.Presupuesto;
import com.migestor.decomood.backend.service.ClienteService;
import com.migestor.decomood.backend.service.FacturaService;
import com.migestor.decomood.backend.service.PresupuestoService;
import org.springframework.context.ConfigurableApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/**
 * Adaptador entre JavaFX y los servicios que ya existen.
 * No usa repositorios directamente ni escribe en la base de datos.
 * Si cambia alguna firma del backend, actualizar únicamente esta clase.
 */
final class BackendGateway {

    private final ClienteService clientes;
    private final FacturaService facturas;
    private final PresupuestoService presupuestos;

    BackendGateway(ConfigurableApplicationContext contexto) {
        clientes = contexto.getBean(ClienteService.class);
        facturas = contexto.getBean(FacturaService.class);
        presupuestos = contexto.getBean(PresupuestoService.class);
    }

    List<Cliente> clientes() {
        return clientes.listarClientes().stream()
                .sorted(Comparator.comparing(c -> Formatos.clave(c.getNombre())))
                .toList();
    }

    void crearCliente(String nombre, String direccion, String dni) throws Exception {
        clientes.nuevoCliente(nombre, direccion, dni);
    }

    void crearPresupuesto(String descripcion, BigDecimal base, String nombre) throws Exception {
        presupuestos.crearPresupuesto(descripcion, base, nombre);
    }

    void crearFactura(Cliente cliente, List<LineaDocumento> lineas) throws Exception {
        facturas.crearFactura(cliente, lineas);
    }

    List<FacturaFila> facturas() {
        return facturas.listarFacturas().stream().map(BackendGateway::toFila)
                .sorted(Comparator.comparingInt(FacturaFila::numero).reversed()).toList();
    }

    List<PresupuestoFila> presupuestos() {
        return presupuestos.listarPresupuesto().stream().map(BackendGateway::toFila)
                .sorted(Comparator.comparing(PresupuestoFila::fechaArchivo).reversed()).toList();
    }

    Resumen resumen() {
        List<FacturaFila> lista = facturas();
        return new Resumen(clientes().size(), lista.size(), presupuestos().size(),
                lista.stream().filter(FacturaFila::pendiente).count());
    }

    // Mantener desactivado mientras no exista EmailService funcional.
    // Una vez implementado, este es el único punto de conexión:
    // invocar tu servicio de envío con las facturas y adjuntos seleccionados.
    // El backend debe marcar pendiente=false SOLAMENTE si el envío tiene éxito.
    boolean envioDisponible() {
        return false;
    }

    void enviarGestoria(List<FacturaFila> seleccionadas, List<Path> adjuntos) throws Exception {
        throw new UnsupportedOperationException("El envío a gestoría está pendiente de implementar en EmailService.");
    }

    private static FacturaFila toFila(Factura f) {
        Cliente c = f.getCliente();
        return new FacturaFila(f.getNumeroFactura(),
                Formatos.fecha(f.getFechaFactura()),
                c == null ? "Sin cliente" : Formatos.texto(c.getNombre()),
                c == null ? "" : Formatos.texto(c.getDni()),
                f.getBaseImponible(), f.getTotal(), f.isPendiente(),
                Formatos.ruta(f.getRutaFactura()), f);
    }

    private static PresupuestoFila toFila(Presupuesto p) {
        Path ruta = Formatos.ruta(p.getRutaPresupuesto());
        Instant fecha = Instant.EPOCH;
        if (ruta != null) {
            try {
                fecha = Files.readAttributes(ruta, BasicFileAttributes.class).creationTime().toInstant();
            } catch (Exception ignored) {
                // El historial sigue siendo visible si el PDF se ha movido o eliminado.
            }
        }
        return new PresupuestoFila(Formatos.archivo(ruta), Formatos.texto(p.getDescripcion()),
                p.getBaseImponible(), p.getTotal(), ruta, fecha);
    }

    record FacturaFila(int numero, String fecha, String cliente, String dni, BigDecimal base,
                       BigDecimal total, boolean pendiente, Path ruta, Factura entidad) {}
    record PresupuestoFila(String nombre, String descripcion, BigDecimal base, BigDecimal total,
                           Path ruta, Instant fechaArchivo) {}
    record Resumen(int clientes, int facturas, int presupuestos, long pendientes) {}
}
