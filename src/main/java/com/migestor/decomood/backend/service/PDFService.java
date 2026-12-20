package com.migestor.decomood.backend.service;

import com.migestor.decomood.backend.entity.Cliente;
import com.migestor.decomood.backend.entity.LineaDocumento;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class PDFService {

    @Value("${migestor.ruta.presupuestos}")
    private String directorioPresupuestos;

    @Value("${migestor.ruta.facturas}")
    private String directorioFacturas;

    // PRESUPUESTOS

    public String crearPresupuesto(
            String descripcion,
            BigDecimal baseImponible,
            int iva,
            BigDecimal total,
            String nombrePresupuesto) throws IOException {

        validarTexto(descripcion, "La descripción es obligatoria");
        validarImportes(baseImponible, total, iva);

        String nombreSeguro = validarNombrePresupuesto(nombrePresupuesto);

        Path directorio = Path.of(directorioPresupuestos)
                .toAbsolutePath().normalize();
        Files.createDirectories(directorio);

        Path ruta = directorio.resolve("Presupuesto-" + nombreSeguro + ".pdf");
        comprobarArchivoInexistente(ruta);

        ClassPathResource plantilla = new ClassPathResource(
                "static/presupuesto.pdf"
        );

        ClassPathResource archivoFuente = new ClassPathResource(
                "fonts/PathwayGothicOne-Regular.ttf"
        );

        try (InputStream entrada = plantilla.getInputStream();
             PDDocument documento = Loader.loadPDF(entrada.readAllBytes());
             InputStream fuenteStream = archivoFuente.getInputStream()) {

            if (documento.getNumberOfPages() < 2) {
                throw new IOException("La plantilla del presupuesto debe tener dos páginas");
            }

            PDPage pagina = documento.getPage(1);
            PDFont fuente = PDType0Font.load(documento, fuenteStream);

            try (PDPageContentStream contenido = new PDPageContentStream(
                    documento, pagina,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {

                contenido.setNonStrokingColor(Color.BLACK);

                // Descripción centrada y ajustada al espacio de la plantilla.
                escribirDescripcionPresupuesto(contenido, pagina, fuente, descripcion);

                escribirImporteConPuntos(contenido, fuente, 412, 298,
                        formatearImporte(baseImponible));

                escribirImporteConPuntos(contenido, fuente, 407, 279,
                        formatearImporte(total.subtract(baseImponible)));

                escribirImporteConPuntos(contenido, fuente, 399, 260,
                        formatearImporte(total));
            }

            guardarSinSobrescribir(documento, ruta);
        }

        return ruta.toString();
    }
    // Añadir puntos suspensibos al total
    private void escribirImporteConPuntos(
            PDPageContentStream contenido,
            PDFont fuente,
            float inicioPuntos,
            float y,
            String importe) throws IOException {

        float tamano = 15;
        float derecha = 529;

        float anchoImporte = Math.min(
                anchoTexto(fuente, tamano, importe), 61f
        );

        float espacioDisponible =
                derecha - anchoImporte - inicioPuntos - 5;

        float anchoPunto = anchoTexto(fuente, tamano, ". ");

        int cantidadPuntos = Math.max(0,
                (int) (espacioDisponible / anchoPunto));

        escribirTexto(contenido, fuente, tamano,
                inicioPuntos, y, ". ".repeat(cantidadPuntos));

        escribirCelda(contenido, fuente, tamano,
                468, derecha, y, importe, true);
    }

    // FACTURAS

    public String crearFactura(
            int numeroFactura,
            Cliente cliente,
            String fechaFactura,
            List<LineaDocumento> lineaDocumento,
            BigDecimal baseImponible,
            int iva,
            BigDecimal total) throws IOException {

        if (numeroFactura <= 0) {
            throw new IllegalArgumentException("El número de factura debe ser positivo");
        }

        if (cliente == null) {
            throw new IllegalArgumentException("Debes seleccionar un cliente");
        }

        validarTexto(cliente.getNombre(), "El nombre del cliente es obligatorio");
        validarTexto(cliente.getDni(), "El DNI del cliente es obligatorio");
        validarTexto(cliente.getDireccion(), "La dirección del cliente es obligatoria");
        validarTexto(fechaFactura, "La fecha de factura es obligatoria");
        validarImportes(baseImponible, total, iva);

        if (lineaDocumento == null || lineaDocumento.isEmpty()) {
            throw new IllegalArgumentException("La factura debe contener al menos un concepto");
        }

        if (lineaDocumento.size() > 6) {
            throw new IllegalArgumentException("La plantilla admite un máximo de 6 conceptos");
        }

        for (LineaDocumento linea : lineaDocumento) {
            if (linea == null || linea.getUnidades() <= 0
                    || linea.getPrecioUnitario() == null
                    || linea.getPrecioUnitario().signum() <= 0) {
                throw new IllegalArgumentException("Hay un concepto con unidades o precio inválidos");
            }
            validarTexto(linea.getDescripcion(), "La descripción del concepto es obligatoria");
        }

        Path directorio = Path.of(directorioFacturas)
                .toAbsolutePath().normalize();
        Files.createDirectories(directorio);

        Path ruta = directorio.resolve("Factura-" + numeroFactura + ".pdf");
        comprobarArchivoInexistente(ruta);

        ClassPathResource plantilla =
                new ClassPathResource("static/factura.pdf");

        try (InputStream entrada = plantilla.getInputStream();
             PDDocument documento = Loader.loadPDF(entrada.readAllBytes())) {

            PDPage pagina = documento.getPage(0);

            PDFont fuente = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDFont fuenteTotales = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            try (PDPageContentStream contenido = new PDPageContentStream(
                    documento, pagina,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {

                contenido.setNonStrokingColor(Color.BLACK);

                // Datos del cliente.
                escribirCelda(contenido, fuente, 11, 434, 528, 695,
                        cliente.getNombre(), false);
                escribirCelda(contenido, fuente, 11, 434, 528, 680,
                        cliente.getDni(), false);
                escribirDireccion(contenido, fuente, cliente.getDireccion());

                // Número y fecha.
                escribirCelda(contenido, fuente, 11, 222, 328, 615,
                        String.valueOf(numeroFactura), false);
                escribirCelda(contenido, fuente, 11, 434, 528, 615,
                        fechaFactura, false);

                // Conceptos de la factura.
                float y = 540;

                for (LineaDocumento linea : lineaDocumento) {

                    BigDecimal importe = linea.getPrecioUnitario()
                            .multiply(BigDecimal.valueOf(linea.getUnidades()));

                    escribirCelda(contenido, fuente, 10, 56, 217, y,
                            linea.getDescripcion(), false);
                    escribirCelda(contenido, fuente, 10, 223, 328, y,
                            String.valueOf(linea.getUnidades()), true);
                    escribirCelda(contenido, fuente, 10, 334, 428, y,
                            formatearImporte(linea.getPrecioUnitario()), true);
                    escribirCelda(contenido, fuente, 10, 434, 528, y,
                            formatearImporte(importe), true);

                    y -= 15;
                }

                // Totales. El color coincide con los rótulos de la plantilla.
                contenido.setNonStrokingColor(new Color(36, 71, 107));

                escribirCelda(contenido, fuenteTotales, 11, 434, 528, 434,
                        formatearImporte(baseImponible), true);
                escribirCelda(contenido, fuenteTotales, 11, 434, 528, 419,
                        formatearImporte(total.subtract(baseImponible)), true);
                escribirCelda(contenido, fuenteTotales, 11, 434, 528, 404,
                        formatearImporte(total), true);
            }

            guardarSinSobrescribir(documento, ruta);
        }

        return ruta.toString();
    }

    // MÉTODOS AUXILIARES DE ESCRITURA

    private void escribirTexto(
            PDPageContentStream contenido, PDFont fuente,
            float tamano, float x, float y, String texto) throws IOException {

        contenido.beginText();
        contenido.setFont(fuente, tamano);
        contenido.newLineAtOffset(x, y);
        contenido.showText(texto);
        contenido.endText();
    }

    private float anchoTexto(PDFont fuente, float tamano, String texto)
            throws IOException {
        return fuente.getStringWidth(texto) / 1000f * tamano;
    }

    private void escribirCelda(
            PDPageContentStream contenido, PDFont fuente,
            float tamano, float izquierda, float derecha, float y,
            String texto, boolean alinearDerecha) throws IOException {

        texto = texto.replaceAll("\\s+", " ").trim();

        float anchoDisponible = derecha - izquierda;
        float ancho = anchoTexto(fuente, tamano, texto);

        if (ancho > anchoDisponible) {
            tamano *= anchoDisponible / ancho;

            if (tamano < 7) {
                throw new IllegalArgumentException("El texto es demasiado largo: " + texto);
            }

            ancho = anchoTexto(fuente, tamano, texto);
        }

        float x = alinearDerecha ? derecha - ancho : izquierda;
        escribirTexto(contenido, fuente, tamano, x, y, texto);
    }

    // Divide el texto según el ancho real de la fuente y conserva
    // los saltos de línea escritos por el usuario.
    private List<String> ajustarLineas(
            String texto, PDFont fuente, float tamano,
            float anchoMaximo) throws IOException {

        List<String> lineas = new ArrayList<>();

        for (String parrafo : texto.split("\\R", -1)) {

            if (parrafo.isBlank()) {
                lineas.add("");
                continue;
            }

            String linea = "";

            for (String palabra : parrafo.trim().split("\\s+")) {

                if (anchoTexto(fuente, tamano, palabra) > anchoMaximo) {
                    throw new IllegalArgumentException(
                            "Hay una palabra demasiado larga para el documento: " + palabra
                    );
                }

                String prueba = linea.isEmpty() ? palabra : linea + " " + palabra;

                if (!linea.isEmpty() && anchoTexto(fuente, tamano, prueba) > anchoMaximo) {
                    lineas.add(linea);
                    linea = palabra;
                } else {
                    linea = prueba;
                }
            }

            if (!linea.isEmpty()) {
                lineas.add(linea);
            }
        }

        return lineas;
    }

    private void escribirDescripcionPresupuesto(
            PDPageContentStream contenido, PDPage pagina,
            PDFont fuente, String descripcion) throws IOException {

        float tamano = 15;
        float y = 622;
        float separacion = 21;

        List<String> lineas = ajustarLineas(descripcion, fuente, tamano, 455);

        // Corta la generación antes de que el texto pueda invadir los totales.
        if (y - (lineas.size() - 1) * separacion < 320) {
            throw new IllegalArgumentException(
                    "La descripción es demasiado larga para la plantilla del presupuesto"
            );
        }

        float centro = pagina.getMediaBox().getWidth() / 2f;

        for (String linea : lineas) {

            if (!linea.isEmpty()) {
                float x = centro - anchoTexto(fuente, tamano, linea) / 2f;
                escribirTexto(contenido, fuente, tamano, x, y, linea);
            }

            y -= separacion;
        }
    }

    private void escribirDireccion(
            PDPageContentStream contenido, PDFont fuente,
            String direccion) throws IOException {

        List<String> lineas = ajustarLineas(direccion, fuente, 10, 94);

        if (lineas.size() > 3) {
            throw new IllegalArgumentException(
                    "La dirección del cliente es demasiado larga para la plantilla"
            );
        }

        float y = 667;

        for (String linea : lineas) {

            if (!linea.isEmpty()) {
                escribirCelda(contenido, fuente, 10, 434, 528, y, linea, false);
            }

            y -= 11;
        }
    }

    private String formatearImporte(BigDecimal importe) {
        return String.format(Locale.forLanguageTag("es-ES"), "%,.2f €", importe);
    }

    // VALIDACIONES Y ARCHIVOS

    private void validarTexto(String texto, String mensaje) {

        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    private void validarImportes(BigDecimal baseImponible, BigDecimal total, int iva) {

        if (iva != 21) {
            throw new IllegalArgumentException(
                    "Las plantillas están configuradas para un IVA del 21 %"
            );
        }

        if (baseImponible == null || total == null || baseImponible.signum() <= 0
                || total.signum() <= 0 || total.compareTo(baseImponible) < 0) {
            throw new IllegalArgumentException("Los importes del documento no son válidos");
        }
    }

    private String validarNombrePresupuesto(String nombre) {

        validarTexto(nombre, "El nombre del presupuesto es obligatorio");

        nombre = nombre.trim();

        if (nombre.length() > 120 || nombre.endsWith(".")) {
            throw new IllegalArgumentException("El nombre del presupuesto no es válido");
        }

        // Rechazamos separadores de rutas y caracteres prohibidos en Windows.
        String prohibidos = "<>:\"/\\|?*";

        for (char caracter : nombre.toCharArray()) {
            if (Character.isISOControl(caracter) || prohibidos.indexOf(caracter) >= 0) {
                throw new IllegalArgumentException(
                        "El nombre del presupuesto contiene caracteres no permitidos"
                );
            }
        }

        return nombre;
    }

    private void comprobarArchivoInexistente(Path ruta) throws FileAlreadyExistsException {

        if (Files.exists(ruta)) {
            throw new FileAlreadyExistsException(ruta.toString());
        }
    }

    // El PDF se termina de escribir en un archivo temporal antes de darle
    // su nombre definitivo. Files.move, sin REPLACE_EXISTING, evita reemplazos.
    private void guardarSinSobrescribir(PDDocument documento, Path ruta)
            throws IOException {

        Path temporal = Files.createTempFile(ruta.getParent(), "migestor-", ".tmp");

        try {
            documento.save(temporal.toFile());
            Files.move(temporal, ruta);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }
}