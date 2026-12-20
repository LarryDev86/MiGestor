package com.migestor.decomood.frontend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class Formatos {
    static final int IVA = 21;
    static final int MAX_LINEAS = 6;
    private static final Locale ES = Locale.forLanguageTag("es-ES");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", ES);

    private Formatos() {}

    static BigDecimal importe(String texto) {
        String valor = texto == null ? "" : texto.trim();
        // Admite coma o punto decimal, pero no separadores de miles ambiguos.
        if (!valor.matches("[0-9]+([.,][0-9]{1,2})?")) {
            throw new IllegalArgumentException("Introduce un importe válido con hasta dos decimales (por ejemplo, 250,50).");
        }
        BigDecimal importe = new BigDecimal(valor.replace(',', '.')).setScale(2, RoundingMode.UNNECESSARY);
        if (importe.signum() <= 0) throw new IllegalArgumentException("El importe debe ser mayor que cero.");
        return importe;
    }

    static int unidades(String texto) {
        try {
            int n = Integer.parseInt(texto == null ? "" : texto.trim());
            if (n <= 0) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("La cantidad debe ser un número entero mayor que cero.");
        }
    }

    static BigDecimal total(BigDecimal base) {
        return base.multiply(new BigDecimal("1.21")).setScale(2, RoundingMode.HALF_UP);
    }

    static String moneda(BigDecimal valor) {
        if (valor == null) return "—";
        return NumberFormat.getCurrencyInstance(ES).format(valor);
    }

    static String fecha(Object valor) {
        if (valor == null) return "—";
        if (valor instanceof LocalDate fecha) return fecha.format(FECHA);
        return valor.toString();
    }

    static int compararFechas(String a, String b) {
        try {
            return LocalDate.parse(a, FECHA).compareTo(LocalDate.parse(b, FECHA));
        } catch (java.time.format.DateTimeParseException ex) {
            if ("—".equals(a)) return "—".equals(b) ? 0 : -1;
            if ("—".equals(b)) return 1;
            return a.compareTo(b);
        }
    }

    static String texto(String valor) {
        return valor == null ? "" : valor;
    }

    static String clave(String valor) {
        String texto = Normalizer.normalize(texto(valor), Normalizer.Form.NFD);
        return texto.replaceAll("\\p{M}+", "").toLowerCase(ES).trim();
    }

    static String requerido(String valor, String nombre) {
        if (valor == null || valor.isBlank()) throw new IllegalArgumentException("Completa el campo " + nombre + ".");
        return valor.trim();
    }

    static String nombreArchivo(String valor) {
        String nombre = requerido(valor, "nombre de presupuesto");
        if (nombre.length() > 120 || nombre.endsWith(".")) {
            throw new IllegalArgumentException("El nombre no es válido (máximo 120 caracteres; sin punto final).");
        }
        String prohibidos = "<>:\"/\\|?*";
        for (char c : nombre.toCharArray()) {
            if (Character.isISOControl(c) || prohibidos.indexOf(c) >= 0) {
                throw new IllegalArgumentException("El nombre del archivo contiene caracteres no permitidos.");
            }
        }
        return nombre;
    }

    static Path ruta(String valor) {
        try {
            return valor == null || valor.isBlank() ? null : Path.of(valor);
        } catch (InvalidPathException ex) {
            return null;
        }
    }

    static String archivo(Path ruta) {
        return ruta == null || ruta.getFileName() == null ? "Sin archivo" : ruta.getFileName().toString();
    }

    static String mensajeError(Throwable error) {
        Throwable causa = error;
        // La excepción de archivo existente puede venir envuelta en una excepción de Spring.
        for (Throwable actual = error; actual != null; actual = actual.getCause()) {
            if (actual instanceof java.nio.file.FileAlreadyExistsException)
                return "Ya existe un documento con ese nombre. No se ha sobrescrito.";
            if (actual instanceof java.nio.file.AccessDeniedException)
                return "No hay permisos para acceder a la ruta de documentos.";
            if (actual instanceof jakarta.validation.ConstraintViolationException v) {
                return v.getConstraintViolations().stream()
                        .map(x -> x.getPropertyPath() + ": " + x.getMessage())
                        .distinct().reduce((a, b) -> a + "\n" + b).orElse("Revisa los datos del formulario.");
            }
            causa = actual;
            if (actual.getCause() == actual) break;
        }
        if (causa instanceof IllegalArgumentException) return texto(causa.getMessage());
        if (causa instanceof java.io.IOException) return "No se pudo acceder al documento: " + texto(causa.getMessage());
        if (causa instanceof org.hibernate.exception.ConstraintViolationException
                || causa instanceof org.springframework.dao.DataIntegrityViolationException)
            return "No se pudieron guardar los datos. Comprueba los campos obligatorios y que no estén duplicados.";
        return "No se pudo completar la operación. Revisa el registro de la aplicación.";
    }
}
