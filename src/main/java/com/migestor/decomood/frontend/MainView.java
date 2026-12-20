package com.migestor.decomood.frontend;

import com.migestor.decomood.backend.entity.Cliente;
import com.migestor.decomood.backend.entity.LineaDocumento;

import javafx.application.HostServices;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.event.ActionEvent;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.awt.Desktop;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Interfaz JavaFX de MiGestor.
 * La persistencia, la numeración, los cálculos definitivos y el PDF
 * siguen siendo responsabilidad de los servicios del backend.
 */
final class MainView implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(MainView.class.getName());

    private enum Pantalla {
        INICIO, NUEVO_CLIENTE, PRESUPUESTO, FACTURA,
        FACTURAS, PRESUPUESTOS, GESTORIA
    }

    private final Stage stage;
    private final BackendGateway backend;
    private final HostServices host;
    private final BorderPane root = new BorderPane();
    private final ScrollPane scroll = new ScrollPane();
    private final Label estado = label("Listo", "status-text");
    private final EnumMap<Pantalla, Button> nav = new EnumMap<>(Pantalla.class);

    // Un único ejecutor: las operaciones de persistencia del usuario no se pisan.
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread hilo = new Thread(r, "migestor-backend");
        hilo.setDaemon(true);
        return hilo;
    });

    private Pantalla actual;
    private int tareasActivas;

    MainView(Stage stage, BackendGateway backend, HostServices host) {
        this.stage = stage;
        this.backend = backend;
        this.host = host;

        root.getStyleClass().add("app");
        root.setLeft(barraLateral());

        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("content-scroll");

        HBox pie = new HBox(8, estado, espacio(), label("MiGestor  ·  DECOMOOD", "muted"));
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.getStyleClass().add("status-bar");

        BorderPane centro = new BorderPane();
        centro.setCenter(scroll);
        centro.setBottom(pie);
        root.setCenter(centro);

        stage.setOnCloseRequest(event -> {
            if (tareasActivas > 0) {
                event.consume();
                avisar("Operación en curso", "Espera a que termine la operación antes de cerrar MiGestor.");
            }
        });
    }

    Parent root() {
        return root;
    }

    // -------------------------------------------------------------------------
    // Navegación y componentes comunes
    // -------------------------------------------------------------------------

    private VBox barraLateral() {
        VBox sidebar = new VBox(4);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(224);
        sidebar.setMinWidth(224);

        Label marca = label("M", "brand-mark");
        VBox textoMarca = new VBox(1, label("MiGestor", "brand-title"),
                label("DECOMOOD", "brand-subtitle"));
        HBox branding = new HBox(12, marca, textoMarca);
        branding.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(branding, new Insets(3, 0, 25, 0));

        sidebar.getChildren().addAll(branding,
                botonNav("Inicio", "⌂", Pantalla.INICIO, this::mostrarInicio),
                grupo("CREAR"),
                botonNav("Nuevo presupuesto", "+", Pantalla.PRESUPUESTO, this::mostrarNuevoPresupuesto),
                botonNav("Nueva factura", "+", Pantalla.FACTURA, this::mostrarNuevaFactura),
                botonNav("Alta de cliente", "+", Pantalla.NUEVO_CLIENTE, this::mostrarNuevoCliente),
                grupo("DOCUMENTOS"),
                botonNav("Facturas", "▤", Pantalla.FACTURAS, this::mostrarFacturas),
                botonNav("Presupuestos", "▤", Pantalla.PRESUPUESTOS, this::mostrarPresupuestos),
                grupo("GESTIÓN"),
                botonNav("Enviar a gestoría", "✉", Pantalla.GESTORIA, this::mostrarGestoria));

        Region espacio = new Region();
        VBox.setVgrow(espacio, Priority.ALWAYS);
        VBox cuenta = new VBox(4, label("ENTORNO LOCAL", "section-label"),
                label("Documentos en tu equipo", "muted"));
        cuenta.getStyleClass().add("sidebar-footer");
        sidebar.getChildren().addAll(espacio, cuenta);
        return sidebar;
    }

    private Label grupo(String texto) {
        Label l = label(texto, "nav-group");
        VBox.setMargin(l, new Insets(18, 0, 3, 10));
        return l;
    }

    private Button botonNav(String texto, String icono, Pantalla destino, Runnable accion) {
        Button b = new Button(texto);
        Label marca = label(icono, "nav-icon");
        marca.setMinWidth(20);
        b.setGraphic(marca);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.getStyleClass().add("nav-button");
        b.setOnAction(e -> accion.run());
        nav.put(destino, b);
        return b;
    }

    private VBox pagina(Pantalla pantalla, String titulo, String subtitulo) {
        actual = pantalla;
        for (var entry : nav.entrySet()) {
            entry.getValue().getStyleClass().remove("nav-selected");
            if (entry.getKey() == pantalla) entry.getValue().getStyleClass().add("nav-selected");
        }

        VBox page = new VBox(22);
        page.getStyleClass().add("page");
        page.setFillWidth(true);

        if (pantalla != Pantalla.INICIO) {
            Button volver = button("←  Volver al inicio", "back-button", this::mostrarInicio);
            page.getChildren().add(volver);
        }

        VBox cabecera = new VBox(7, label(titulo, "page-title"));
        if (!subtitulo.isBlank()) {
            Label sub = label(subtitulo, "page-subtitle");
            sub.setWrapText(true);
            cabecera.getChildren().add(sub);
        }
        page.getChildren().add(cabecera);
        scroll.setContent(page);
        scroll.setVvalue(0);
        return page;
    }

    private static Label label(String texto, String estilo) {
        Label l = new Label(texto);
        l.getStyleClass().add(estilo);
        return l;
    }

    private static Button button(String texto, String estilo, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().add(estilo);
        b.setOnAction(e -> accion.run());
        return b;
    }

    private static Region espacio() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static VBox card(String titulo, Node... nodos) {
        VBox tarjeta = new VBox(14);
        tarjeta.getStyleClass().add("panel");
        if (!titulo.isBlank()) tarjeta.getChildren().add(label(titulo, "panel-title"));
        tarjeta.getChildren().addAll(nodos);
        return tarjeta;
    }

    private static VBox campo(String titulo, Control control) {
        control.setMaxWidth(Double.MAX_VALUE);
        return new VBox(7, label(titulo, "field-label"), control);
    }

    private static TextField texto(String placeholder) {
        TextField campo = new TextField();
        campo.setPromptText(placeholder);
        return campo;
    }

    private static HBox fila(Node a, Node b) {
        HBox caja = new HBox(16, a, b);
        HBox.setHgrow(a, Priority.ALWAYS);
        HBox.setHgrow(b, Priority.ALWAYS);
        if (a instanceof Region region) region.setMaxWidth(Double.MAX_VALUE);
        if (b instanceof Region region) region.setMaxWidth(Double.MAX_VALUE);
        return caja;
    }

    private static void estiloDialogo(Dialog<?> dialogo) {
        String css = MainView.class.getResource("/frontend/dark.css").toExternalForm();
        dialogo.getDialogPane().getStylesheets().add(css);
        dialogo.getDialogPane().getStyleClass().add("app-dialog");
    }

    private void avisar(String titulo, String mensaje) {
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.initOwner(stage);
        a.setTitle("MiGestor");
        a.setHeaderText(titulo);
        a.setContentText(mensaje);
        estiloDialogo(a);
        a.showAndWait();
    }

    private boolean confirmar(String titulo, VBox detalle, String aceptar) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage);
        d.setTitle(titulo);
        d.setHeaderText(titulo);
        estiloDialogo(d);

        ButtonType ok = new ButtonType(aceptar, ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);

        ScrollPane visor = new ScrollPane(detalle);
        visor.setFitToWidth(true);
        visor.setPrefViewportWidth(535);
        visor.setPrefViewportHeight(300);
        visor.getStyleClass().add("dialog-scroll");
        detalle.setPadding(new Insets(10));
        d.getDialogPane().setContent(visor);
        Node btn = d.getDialogPane().lookupButton(ok);
        if (btn != null) btn.getStyleClass().add("primary-button");

        return d.showAndWait().filter(ok::equals).isPresent();
    }

    private void completado(String titulo, String mensaje, Pantalla origen, Runnable historial) {
        Alert alerta = new Alert(Alert.AlertType.INFORMATION);
        alerta.initOwner(stage);
        alerta.setTitle("MiGestor");
        alerta.setHeaderText(titulo);
        alerta.setContentText(mensaje);
        estiloDialogo(alerta);

        if (historial != null) {
            ButtonType ver = new ButtonType("Ver historial", ButtonBar.ButtonData.OK_DONE);
            alerta.getButtonTypes().setAll(ver, new ButtonType("Crear otro", ButtonBar.ButtonData.CANCEL_CLOSE));
            if (alerta.showAndWait().filter(ver::equals).isPresent()) historial.run();
            else if (actual == origen) {
                if (origen == Pantalla.FACTURA) mostrarNuevaFactura();
                else if (origen == Pantalla.PRESUPUESTO) mostrarNuevoPresupuesto();
            }
        } else {
            alerta.showAndWait();
            if (actual == origen) mostrarInicio();
        }
    }

    private void validar(Runnable accion) {
        try {
            accion.run();
        } catch (IllegalArgumentException ex) {
            avisar("Revisa los datos", ex.getMessage());
        }
    }

    private <T> void ejecutar(String mensaje, Callable<T> trabajo,
                              Consumer<T> alTerminar, Node bloquear) {
        if (bloquear != null) bloquear.setDisable(true);
        tareasActivas++;
        estado.setText(mensaje);

        Task<T> tarea = new Task<>() {
            @Override
            protected T call() throws Exception {
                return trabajo.call();
            }
        };

        tarea.setOnSucceeded(event -> {
            terminarTarea(bloquear);
            alTerminar.accept(tarea.getValue());
        });

        tarea.setOnFailed(event -> {
            terminarTarea(bloquear);
            LOG.log(Level.WARNING, mensaje, tarea.getException());
            avisar("No se pudo completar la operación", Formatos.mensajeError(tarea.getException()));
        });

        tarea.setOnCancelled(event -> terminarTarea(bloquear));
        worker.submit(tarea);
    }

    private void terminarTarea(Node bloqueado) {
        tareasActivas = Math.max(0, tareasActivas - 1);
        if (bloqueado != null) bloqueado.setDisable(false);
        estado.setText(tareasActivas == 0 ? "Listo" : "Procesando…");
    }

    @Override
    public void close() {
        worker.shutdownNow();
    }

    // -------------------------------------------------------------------------
    // Inicio
    // -------------------------------------------------------------------------

    void mostrarInicio() {
        VBox page = pagina(Pantalla.INICIO, "Panel de control",
                "Crea y consulta tus documentos desde un único lugar.");

        Label clientes = label("—", "metric-number");
        Label facturas = label("—", "metric-number");
        Label presupuestos = label("—", "metric-number");
        Label pendientes = label("—", "metric-number");

        TilePane metricas = new TilePane();
        metricas.setHgap(12);
        metricas.setVgap(12);
        metricas.setPrefColumns(4);
        metricas.setPrefTileWidth(166);
        metricas.setTileAlignment(Pos.CENTER_LEFT);
        metricas.getChildren().addAll(
                metrica(clientes, "Clientes"),
                metrica(facturas, "Facturas"),
                metrica(presupuestos, "Presupuestos"),
                metrica(pendientes, "Pendientes de gestoría"));

        VBox a = acceso("Nuevo presupuesto", "Describe un trabajo y genera su PDF.",
                "Crear presupuesto", this::mostrarNuevoPresupuesto, true);
        VBox b = acceso("Nueva factura", "Selecciona un cliente y añade conceptos.",
                "Crear factura", this::mostrarNuevaFactura, false);
        VBox c = acceso("Alta de cliente", "Registra los datos necesarios para facturar.",
                "Añadir cliente", this::mostrarNuevoCliente, false);
        VBox d = acceso("Enviar a gestoría", "Reúne las facturas pendientes y los adjuntos.",
                "Preparar envío", this::mostrarGestoria, false);

        page.getChildren().addAll(metricas,
                label("Accesos rápidos", "section-heading"),
                fila(a, b), fila(c, d));

        ejecutar("Consultando documentos…", backend::resumen, resumen -> {
            clientes.setText(String.valueOf(resumen.clientes()));
            facturas.setText(String.valueOf(resumen.facturas()));
            presupuestos.setText(String.valueOf(resumen.presupuestos()));
            pendientes.setText(String.valueOf(resumen.pendientes()));
        }, null);
    }

    private VBox metrica(Label numero, String titulo) {
        Label l = label(titulo, "muted");
        l.setWrapText(true);
        VBox card = new VBox(10, l, numero);
        card.getStyleClass().add("metric");
        card.setPrefWidth(166);
        card.setMinHeight(96);
        return card;
    }

    private VBox acceso(String titulo, String desc, String boton, Runnable accion, boolean primaria) {
        Label detalle = label(desc, "muted");
        detalle.setWrapText(true);
        Button b = button(boton + "  →", primaria ? "primary-button" : "secondary-button", accion);
        VBox card = card(titulo, detalle, b);
        card.setMinHeight(143);
        if (primaria) card.getStyleClass().add("accent-panel");
        return card;
    }

    // -------------------------------------------------------------------------
    // Alta cliente
    // -------------------------------------------------------------------------

    private void mostrarNuevoCliente() {
        VBox page = pagina(Pantalla.NUEVO_CLIENTE, "Alta de cliente",
                "Registra los datos del cliente que utilizarás al emitir facturas.");

        TextField nombre = texto("Nombre y apellidos / razón social");
        TextField dni = texto("NIF o DNI");
        TextArea direccion = new TextArea();
        direccion.setPromptText("Calle, número, código postal y localidad");
        direccion.setWrapText(true);
        direccion.setPrefRowCount(3);

        Button guardar = new Button("Guardar cliente");
        guardar.getStyleClass().add("primary-button");

        guardar.setOnAction(e -> validar(() -> {
            String n = Formatos.requerido(nombre.getText(), "nombre");
            String d = Formatos.requerido(dni.getText(), "DNI/NIF");
            String dir = Formatos.requerido(direccion.getText(), "dirección");
            ejecutar("Guardando cliente…", () -> {
                backend.crearCliente(n, dir, d);
                return null;
            }, resultado -> completado("Cliente guardado", "El cliente ya está disponible para generar facturas.",
                    Pantalla.NUEVO_CLIENTE, null), guardar);
        }));

        VBox panel = card("Datos del cliente", fila(campo("Nombre *", nombre), campo("DNI / NIF *", dni)),
                campo("Dirección *", direccion), guardar);
        panel.setMaxWidth(780);
        page.getChildren().add(panel);
        nombre.requestFocus();
    }

    // -------------------------------------------------------------------------
    // Presupuestos
    // -------------------------------------------------------------------------

    private void mostrarNuevoPresupuesto() {
        VBox page = pagina(Pantalla.PRESUPUESTO, "Nuevo presupuesto",
                "La plantilla DECOMOOD conserva su diseño; solo se modifican la descripción y los importes.");

        TextField nombre = texto("Ej. Armario Alfonso");
        TextArea descripcion = new TextArea();
        descripcion.setPromptText("Describe el trabajo, los materiales y las medidas…");
        descripcion.setWrapText(true);
        descripcion.setPrefRowCount(8);
        TextField base = texto("0,00");

        Label baseVista = label("—", "summary-value");
        Label ivaVista = label("—", "summary-value");
        Label totalVista = label("—", "summary-total");

        base.textProperty().addListener((o, anterior, nuevo) -> {
            try {
                BigDecimal b = Formatos.importe(nuevo);
                actualizarResumen(b, baseVista, ivaVista, totalVista);
            } catch (IllegalArgumentException ex) {
                limpiarResumen(baseVista, ivaVista, totalVista);
            }
        });

        VBox datos = card("Detalles del trabajo", campo("Nombre del presupuesto *", nombre),
                campo("Descripción *", descripcion), campo("Base imponible (€) *", base));

        VBox resumen = panelImportes(baseVista, ivaVista, totalVista);
        resumen.setMinWidth(230);
        resumen.setPrefWidth(250);
        HBox bloque = new HBox(18, datos, resumen);
        bloque.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(datos, Priority.ALWAYS);

        Button crear = new Button("Revisar y generar presupuesto");
        crear.getStyleClass().add("primary-button");
        crear.setOnAction(e -> validar(() -> {
            String n = Formatos.nombreArchivo(nombre.getText());
            String desc = Formatos.requerido(descripcion.getText(), "descripción");
            BigDecimal b = Formatos.importe(base.getText());
            BigDecimal total = Formatos.total(b);

            Label textoDescripcion = label(desc, "preview-description");
            textoDescripcion.setWrapText(true);
            VBox detalle = new VBox(10,
                    label("Presupuesto-" + n + ".pdf", "panel-title"),
                    label("Descripción", "field-label"), textoDescripcion,
                    new Separator(), resumenEstatico(b, total));

            if (!confirmar("Vista previa de los datos", detalle, "Generar PDF")) return;

            ejecutar("Generando presupuesto…", () -> {
                backend.crearPresupuesto(desc, b, n);
                return null;
            }, r -> completado("Presupuesto generado", "El documento se ha guardado correctamente.",
                    Pantalla.PRESUPUESTO, this::mostrarPresupuestos), crear);
        }));

        page.getChildren().addAll(bloque, crear);
    }

    // -------------------------------------------------------------------------
    // Facturas
    // -------------------------------------------------------------------------

    private void mostrarNuevaFactura() {
        VBox page = pagina(Pantalla.FACTURA, "Nueva factura",
                "El número de factura y la fecha se asignarán al confirmar la creación.");

        TextField buscar = texto("Buscar por nombre o DNI");
        ComboBox<Cliente> selector = new ComboBox<>();
        selector.setPromptText("Selecciona un cliente");
        selector.setMaxWidth(Double.MAX_VALUE);
        selector.setConverter(new StringConverter<>() {
            @Override public String toString(Cliente c) {
                if (c == null) return "";
                return Formatos.texto(c.getNombre()) + " · " + Formatos.texto(c.getDni());
            }
            @Override public Cliente fromString(String s) { return selector.getValue(); }
        });

        ObservableList<Cliente> listaClientes = FXCollections.observableArrayList();
        FilteredList<Cliente> filtrados = new FilteredList<>(listaClientes, c -> true);
        selector.setItems(filtrados);
        buscar.textProperty().addListener((o, a, s) -> {
            String filtro = Formatos.clave(s);
            filtrados.setPredicate(c -> Formatos.clave(c.getNombre() + " " + c.getDni()).contains(filtro));
        });

        Label datosCliente = label("Selecciona un cliente registrado.", "muted");
        datosCliente.setWrapText(true);
        selector.valueProperty().addListener((o, a, c) -> datosCliente.setText(c == null
                ? "Selecciona un cliente registrado."
                : Formatos.texto(c.getDni()) + "  ·  " + Formatos.texto(c.getDireccion())));

        Button alta = new Button("+  Nuevo cliente");
        alta.getStyleClass().add("secondary-button");
        alta.setOnAction(e -> altaDesdeFactura(listaClientes, selector, buscar, alta));

        HBox filaCliente = new HBox(12, selector, alta);
        HBox.setHgrow(selector, Priority.ALWAYS);
        page.getChildren().add(card("Cliente", buscar, filaCliente, datosCliente));

        ejecutar("Cargando clientes…", backend::clientes, listaClientes::setAll, selector);

        VBox lineBox = new VBox(8);
        List<LineaEntrada> entradas = new ArrayList<>();
        Label base = label("—", "summary-value");
        Label iva = label("—", "summary-value");
        Label total = label("—", "summary-total");
        Label contador = label("0 de 6 conceptos", "muted");

        Button agregar = new Button("+  Añadir concepto");
        agregar.getStyleClass().add("secondary-button");

        Runnable recalcular = () -> {
            BigDecimal subtotal = BigDecimal.ZERO;
            boolean valido = !entradas.isEmpty();
            for (LineaEntrada entrada : entradas) {
                try {
                    BigDecimal importe = Formatos.importe(entrada.precio.getText())
                            .multiply(BigDecimal.valueOf(Formatos.unidades(entrada.cantidad.getText())));
                    entrada.importe.setText(Formatos.moneda(importe));
                    subtotal = subtotal.add(importe);
                } catch (IllegalArgumentException ex) {
                    entrada.importe.setText("—");
                    valido = false;
                }
            }
            if (valido) actualizarResumen(subtotal, base, iva, total);
            else limpiarResumen(base, iva, total);
        };

        Runnable actualizarFilas = () -> {
            contador.setText(entradas.size() + " de " + Formatos.MAX_LINEAS + " conceptos");
            agregar.setDisable(entradas.size() >= Formatos.MAX_LINEAS);
            entradas.forEach(x -> x.quitar.setDisable(entradas.size() == 1));
            recalcular.run();
        };

        Runnable nuevaFila = () -> {
            if (entradas.size() >= Formatos.MAX_LINEAS) return;

            LineaEntrada entrada = new LineaEntrada();
            entradas.add(entrada);
            lineBox.getChildren().add(entrada.root);
            entrada.precio.textProperty().addListener((o, a, b) -> recalcular.run());
            entrada.cantidad.textProperty().addListener((o, a, b) -> recalcular.run());
            entrada.quitar.setOnAction(e -> {
                entradas.remove(entrada);
                lineBox.getChildren().remove(entrada.root);
                actualizarFilas.run();
            });
            actualizarFilas.run();
        };

        agregar.setOnAction(e -> {
            nuevaFila.run();
            entradas.get(entradas.size() - 1).descripcion.requestFocus();
        });

        nuevaFila.run();

        HBox herramientas = new HBox(12, agregar, espacio(), contador);
        herramientas.setAlignment(Pos.CENTER_LEFT);
        VBox conceptos = card("Conceptos de la factura", cabeceraLineas(), lineBox, herramientas);
        page.getChildren().add(conceptos);

        Button crear = new Button("Revisar y generar factura");
        crear.getStyleClass().add("primary-button");

        VBox resumen = panelImportes(base, iva, total);
        HBox pie = new HBox(16, crear, espacio(), resumen);
        pie.setAlignment(Pos.TOP_LEFT);
        resumen.setPrefWidth(285);
        page.getChildren().add(pie);

        crear.setOnAction(e -> validar(() -> {
            Cliente cliente = selector.getValue();
            if (cliente == null) throw new IllegalArgumentException("Selecciona un cliente.");

            List<LineaDocumento> lineas = new ArrayList<>();
            BigDecimal subtotal = BigDecimal.ZERO;
            for (LineaEntrada entrada : entradas) {
                LineaDocumento linea = entrada.modelo();
                lineas.add(linea);
                subtotal = subtotal.add(linea.getPrecioUnitario().multiply(
                        BigDecimal.valueOf(linea.getUnidades())));
            }

            VBox detalle = new VBox(10,
                    label("Cliente: " + cliente.getNombre(), "panel-title"),
                    label(Formatos.fecha(LocalDate.now()), "muted"));

            for (LineaDocumento l : lineas) {
                BigDecimal importe = l.getPrecioUnitario().multiply(BigDecimal.valueOf(l.getUnidades()));
                detalle.getChildren().add(resumenFila(l.getDescripcion() + " × " + l.getUnidades(),
                        label(Formatos.moneda(importe), "summary-value")));
            }
            detalle.getChildren().addAll(new Separator(), resumenEstatico(subtotal, Formatos.total(subtotal)));

            if (!confirmar("Vista previa de los datos", detalle, "Generar factura")) return;

            ejecutar("Generando factura…", () -> {
                backend.crearFactura(cliente, lineas);
                return null;
            }, r -> completado("Factura generada", "El PDF se ha guardado y la factura está pendiente de enviar a la gestoría.",
                    Pantalla.FACTURA, this::mostrarFacturas), crear);
        }));
    }

    private void altaDesdeFactura(ObservableList<Cliente> clientes, ComboBox<Cliente> selector,
                                  TextField buscar, Button alta) {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage);
        d.setTitle("Alta de cliente");
        d.setHeaderText("Nuevo cliente");
        estiloDialogo(d);
        TextField nombre = texto("Nombre y apellidos / razón social");
        TextField dni = texto("DNI / NIF");
        TextArea direccion = new TextArea();
        direccion.setPromptText("Dirección completa");
        direccion.setPrefRowCount(3);
        direccion.setWrapText(true);
        Label error = label("", "notice");
        error.setWrapText(true);
        VBox formulario = new VBox(12, campo("Nombre *", nombre), campo("DNI/NIF *", dni),
                campo("Dirección *", direccion), error);
        formulario.setPrefWidth(420);
        d.getDialogPane().setContent(formulario);
        ButtonType guardar = new ButtonType("Guardar cliente", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        Node boton = d.getDialogPane().lookupButton(guardar);
        boton.getStyleClass().add("primary-button");
        boton.addEventFilter(ActionEvent.ACTION, e -> {
            try {
                Formatos.requerido(nombre.getText(), "nombre");
                Formatos.requerido(dni.getText(), "DNI/NIF");
                Formatos.requerido(direccion.getText(), "dirección");
            } catch (IllegalArgumentException ex) {
                error.setText(ex.getMessage());
                e.consume();
            }
        });
        if (d.showAndWait().filter(guardar::equals).isEmpty()) return;
        String n = nombre.getText().trim();
        String id = dni.getText().trim();
        String dir = direccion.getText().trim();
        ejecutar("Guardando cliente…", () -> {
            backend.crearCliente(n, dir, id);
            return backend.clientes();
        }, lista -> {
            buscar.clear();
            clientes.setAll(lista);
            selector.setValue(lista.stream().filter(c -> id.equalsIgnoreCase(c.getDni()))
                    .findFirst().orElse(null));
        }, alta);
    }

    private static HBox cabeceraLineas() {
        Label desc = label("Descripción", "field-label");
        desc.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(desc, Priority.ALWAYS);
        Label cantidad = label("Unidades", "field-label");
        cantidad.setPrefWidth(80);
        Label precio = label("Precio (€)", "field-label");
        precio.setPrefWidth(110);
        Label total = label("Importe", "field-label");
        total.setPrefWidth(116);
        Label accion = label("", "field-label");
        accion.setPrefWidth(38);

        HBox header = new HBox(8, desc, cantidad, precio, total, accion);
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    private static final class LineaEntrada {
        final TextField descripcion = texto("Ej. Armario a medida");
        final TextField cantidad = texto("1");
        final TextField precio = texto("0,00");
        final Label importe = label("—", "line-total");
        final Button quitar = new Button("×");
        final HBox root;

        LineaEntrada() {
            cantidad.setText("1");
            descripcion.setMinWidth(150);
            HBox.setHgrow(descripcion, Priority.ALWAYS);
            cantidad.setPrefWidth(80);
            cantidad.setMaxWidth(80);
            precio.setPrefWidth(110);
            precio.setMaxWidth(110);
            importe.setPrefWidth(116);
            importe.setAlignment(Pos.CENTER_RIGHT);
            quitar.setPrefWidth(38);
            quitar.setMinWidth(38);
            quitar.getStyleClass().add("remove-button");
            quitar.setTooltip(new Tooltip("Quitar concepto"));
            quitar.setAccessibleText("Quitar concepto");
            root = new HBox(8, descripcion, cantidad, precio, importe, quitar);
            root.setAlignment(Pos.CENTER_LEFT);
        }

        LineaDocumento modelo() {
            LineaDocumento l = new LineaDocumento();
            l.setDescripcion(Formatos.requerido(descripcion.getText(), "descripción"));
            l.setUnidades(Formatos.unidades(cantidad.getText()));
            l.setPrecioUnitario(Formatos.importe(precio.getText()));
            return l;
        }
    }

    // -------------------------------------------------------------------------
    // Resúmenes monetarios
    // -------------------------------------------------------------------------

    private static VBox panelImportes(Label base, Label iva, Label total) {
        VBox box = card("Resumen",
                resumenFila("Base imponible", base),
                resumenFila("IVA (21 %)", iva),
                new Separator(),
                resumenFila("Total", total));
        box.getStyleClass().add("totals-panel");
        return box;
    }

    private static HBox resumenFila(String titulo, Label valor) {
        Label l = label(titulo, "muted");
        l.setWrapText(true);
        HBox row = new HBox(12, l, espacio(), valor);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static VBox resumenEstatico(BigDecimal base, BigDecimal total) {
        return new VBox(10,
                resumenFila("Base imponible", label(Formatos.moneda(base), "summary-value")),
                resumenFila("IVA (21 %)", label(Formatos.moneda(total.subtract(base)), "summary-value")),
                resumenFila("Total", label(Formatos.moneda(total), "summary-total")));
    }

    private static void actualizarResumen(BigDecimal b, Label base, Label iva, Label total) {
        BigDecimal resultado = Formatos.total(b);
        base.setText(Formatos.moneda(b));
        iva.setText(Formatos.moneda(resultado.subtract(b)));
        total.setText(Formatos.moneda(resultado));
    }

    private static void limpiarResumen(Label base, Label iva, Label total) {
        base.setText("—");
        iva.setText("—");
        total.setText("—");
    }

    // -------------------------------------------------------------------------
    // Historial de documentos
    // -------------------------------------------------------------------------

    private <T> TableView<T> tabla() {
        TableView<T> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(435);
        table.setMinHeight(260);
        table.setPlaceholder(label("No hay documentos para mostrar", "muted"));
        return table;
    }

    private static <T> TableColumn<T, String> columna(String titulo, double ancho,
                                                      Function<T, String> extractor) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(ancho);
        c.setCellValueFactory(value -> new ReadOnlyStringWrapper(extractor.apply(value.getValue())));
        return c;
    }

    private static <T> TableColumn<T, BigDecimal> columnaImporte(String titulo, double ancho,
                                                               Function<T, BigDecimal> extractor) {
        TableColumn<T, BigDecimal> c = new TableColumn<>(titulo);
        c.setPrefWidth(ancho);
        c.setCellValueFactory(value -> new ReadOnlyObjectWrapper<>(extractor.apply(value.getValue())));
        c.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : Formatos.moneda(item));
                setAlignment(Pos.CENTER_RIGHT);
            }
        });
        return c;
    }

    private void mostrarFacturas() {
        VBox page = pagina(Pantalla.FACTURAS, "Facturas", "Consulta las facturas emitidas y su estado de envío.");

        TextField buscar = texto("Buscar por cliente, DNI o número de factura");
        ComboBox<String> filtroEstado = new ComboBox<>(FXCollections.observableArrayList(
                "Todas", "Pendientes", "Enviadas"));
        filtroEstado.setValue("Todas");
        Button recargar = new Button("Actualizar");
        recargar.getStyleClass().add("secondary-button");

        ObservableList<BackendGateway.FacturaFila> datos = FXCollections.observableArrayList();
        FilteredList<BackendGateway.FacturaFila> filtrados = new FilteredList<>(datos);
        SortedList<BackendGateway.FacturaFila> orden = new SortedList<>(filtrados);
        TableView<BackendGateway.FacturaFila> tabla = tabla();
        orden.comparatorProperty().bind(tabla.comparatorProperty());
        tabla.setItems(orden);

        TableColumn<BackendGateway.FacturaFila, String> est = columna("Estado", 135,
                f -> f.pendiente() ? "Pendiente" : "Enviada");
        est.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                if (empty || item == null) setGraphic(null);
                else setGraphic(label(item, item.equals("Pendiente") ? "badge-pending" : "badge-sent"));
            }
        });

        TableColumn<BackendGateway.FacturaFila, String> num = columna("Factura", 78,
                f -> String.valueOf(f.numero()));
        num.setComparator((a, b) -> Integer.compare(Integer.parseInt(a), Integer.parseInt(b)));

        tabla.getColumns().add(num);
        TableColumn<BackendGateway.FacturaFila, String> fecha = columna("Fecha", 105, BackendGateway.FacturaFila::fecha);
        fecha.setComparator(Formatos::compararFechas);
        tabla.getColumns().add(fecha);
        tabla.getColumns().add(columna("Cliente", 205, BackendGateway.FacturaFila::cliente));
        tabla.getColumns().add(columna("DNI / NIF", 90, BackendGateway.FacturaFila::dni));
        tabla.getColumns().add(columnaImporte("Total", 105, BackendGateway.FacturaFila::total));
        tabla.getColumns().add(est);

        Label contador = label("0 documentos", "muted");
        Runnable filtrar = () -> {
            String clave = Formatos.clave(buscar.getText());
            String estadoFiltro = filtroEstado.getValue();
            filtrados.setPredicate(f -> {
                boolean coincide = Formatos.clave(f.cliente() + " " + f.dni() + " " + f.numero()).contains(clave);
                boolean estadoCoincide = "Todas".equals(estadoFiltro)
                        || ("Pendientes".equals(estadoFiltro) && f.pendiente())
                        || ("Enviadas".equals(estadoFiltro) && !f.pendiente());
                return coincide && estadoCoincide;
            });
            contador.setText(filtrados.size() + " documentos");
        };

        buscar.textProperty().addListener((o, a, b) -> filtrar.run());
        filtroEstado.valueProperty().addListener((o, a, b) -> filtrar.run());

        Runnable cargar = () -> ejecutar("Cargando facturas…", backend::facturas, lista -> {
            datos.setAll(lista);
            filtrar.run();
        }, recargar);
        recargar.setOnAction(e -> cargar.run());

        Button abrir = new Button("Abrir PDF");
        abrir.getStyleClass().add("primary-button");
        abrir.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        abrir.setOnAction(e -> abrirPdf(tabla.getSelectionModel().getSelectedItem().ruta()));
        tabla.setRowFactory(t -> {
            TableRow<BackendGateway.FacturaFila> r = new TableRow<>();
            r.setOnMouseClicked(e -> { if (!r.isEmpty() && e.getClickCount() == 2) abrirPdf(r.getItem().ruta()); });
            return r;
        });

        HBox filtros = new HBox(10, buscar, filtroEstado, recargar);
        HBox.setHgrow(buscar, Priority.ALWAYS);
        HBox herramientas = new HBox(12, contador, espacio(), abrir);
        herramientas.setAlignment(Pos.CENTER_LEFT);
        page.getChildren().add(card("", filtros, tabla, herramientas));
        cargar.run();
    }

    private void mostrarPresupuestos() {
        VBox page = pagina(Pantalla.PRESUPUESTOS, "Presupuestos",
                "Busca por el nombre del archivo o por la descripción del trabajo.");

        TextField buscar = texto("Buscar presupuesto");
        Button recargar = new Button("Actualizar");
        recargar.getStyleClass().add("secondary-button");
        ObservableList<BackendGateway.PresupuestoFila> datos = FXCollections.observableArrayList();
        FilteredList<BackendGateway.PresupuestoFila> filtrados = new FilteredList<>(datos);
        SortedList<BackendGateway.PresupuestoFila> orden = new SortedList<>(filtrados);
        TableView<BackendGateway.PresupuestoFila> tabla = tabla();
        orden.comparatorProperty().bind(tabla.comparatorProperty());
        tabla.setItems(orden);

        tabla.getColumns().add(columna("Archivo", 220, BackendGateway.PresupuestoFila::nombre));
        tabla.getColumns().add(columna("Descripción", 245,
                p -> p.descripcion().replaceAll("\\s+", " ")));
        TableColumn<BackendGateway.PresupuestoFila, String> fecha = columna("Fecha de archivo", 110, p -> {
            if (Instant.EPOCH.equals(p.fechaArchivo())) return "—";
            return Formatos.fecha(p.fechaArchivo().atZone(ZoneId.systemDefault()).toLocalDate());
        });
        fecha.setComparator(Formatos::compararFechas);
        tabla.getColumns().add(fecha);
        tabla.getColumns().add(columnaImporte("Total", 100, BackendGateway.PresupuestoFila::total));

        Label contador = label("0 documentos", "muted");
        Runnable filtrar = () -> {
            String clave = Formatos.clave(buscar.getText());
            filtrados.setPredicate(p -> Formatos.clave(p.nombre() + " " + p.descripcion()).contains(clave));
            contador.setText(filtrados.size() + " documentos");
        };
        buscar.textProperty().addListener((o, a, b) -> filtrar.run());

        Runnable cargar = () -> ejecutar("Cargando presupuestos…", backend::presupuestos, lista -> {
            datos.setAll(lista);
            filtrar.run();
        }, recargar);
        recargar.setOnAction(e -> cargar.run());

        Button abrir = new Button("Abrir PDF");
        abrir.getStyleClass().add("primary-button");
        abrir.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        abrir.setOnAction(e -> abrirPdf(tabla.getSelectionModel().getSelectedItem().ruta()));
        tabla.setRowFactory(t -> {
            TableRow<BackendGateway.PresupuestoFila> r = new TableRow<>();
            r.setOnMouseClicked(e -> { if (!r.isEmpty() && e.getClickCount() == 2) abrirPdf(r.getItem().ruta()); });
            return r;
        });

        HBox filtros = new HBox(10, buscar, recargar);
        HBox.setHgrow(buscar, Priority.ALWAYS);
        HBox herramientas = new HBox(12, contador, espacio(), abrir);
        herramientas.setAlignment(Pos.CENTER_LEFT);
        page.getChildren().add(card("", filtros, tabla, herramientas));
        cargar.run();
    }

    private void abrirPdf(Path ruta) {
        if (ruta == null || !Files.isRegularFile(ruta)) {
            avisar("Documento no encontrado", "El archivo PDF no está en la ruta registrada. Comprueba si se ha movido o eliminado.");
            return;
        }

        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN))
                Desktop.getDesktop().open(ruta.toFile());
            else host.showDocument(ruta.toAbsolutePath().toUri().toASCIIString());
        } catch (Exception ex) {
            LOG.log(Level.WARNING, "No se pudo abrir un PDF", ex);
            avisar("No se pudo abrir el documento", "Comprueba que tienes instalada una aplicación para abrir archivos PDF.");
        }
    }

    // -------------------------------------------------------------------------
    // Gestoría: selección y preparación, sin simular el envío
    // -------------------------------------------------------------------------

    private static final class Pendiente {
        final BackendGateway.FacturaFila factura;
        final BooleanProperty seleccionado = new SimpleBooleanProperty(false);
        Pendiente(BackendGateway.FacturaFila factura) { this.factura = factura; }
    }

    private void mostrarGestoria() {
        VBox page = pagina(Pantalla.GESTORIA, "Enviar a gestoría",
                "Selecciona las facturas pendientes y, si lo necesitas, adjunta otros PDF de compras o materiales.");

        ObservableList<Pendiente> pendientes = FXCollections.observableArrayList();
        ObservableList<Path> adjuntos = FXCollections.observableArrayList();

        TableView<Pendiente> tabla = tabla();
        tabla.setPrefHeight(280);
        tabla.setEditable(true);
        tabla.setItems(pendientes);

        TableColumn<Pendiente, Boolean> check = new TableColumn<>("Incluir");
        check.setPrefWidth(60);
        check.setEditable(true);
        check.setCellValueFactory(v -> v.getValue().seleccionado);
        check.setCellFactory(CheckBoxTableCell.forTableColumn(check));
        tabla.getColumns().add(check);
        tabla.getColumns().add(columna("Factura", 84, p -> String.valueOf(p.factura.numero())));
        tabla.getColumns().add(columna("Fecha", 100, p -> p.factura.fecha()));
        tabla.getColumns().add(columna("Cliente", 205, p -> p.factura.cliente()));
        tabla.getColumns().add(columnaImporte("Total", 105, p -> p.factura.total()));

        Label cuenta = label("0 facturas seleccionadas", "muted");
        Label cuentaAdjuntos = label("0 PDF adicionales", "muted");

        Button enviar = new Button("Enviar a gestoría");
        enviar.getStyleClass().add("primary-button");

        Runnable actualizar = () -> {
            long n = pendientes.stream().filter(p -> p.seleccionado.get()).count();
            cuenta.setText(n + " facturas seleccionadas");
            cuentaAdjuntos.setText(adjuntos.size() + " PDF adicionales");
            enviar.setDisable(!backend.envioDisponible() || n + adjuntos.size() == 0);
        };

        Button todas = button("Seleccionar todas", "secondary-button",
                () -> pendientes.forEach(p -> p.seleccionado.set(true)));
        Button ninguna = button("Quitar selección", "secondary-button",
                () -> pendientes.forEach(p -> p.seleccionado.set(false)));

        Button actualizarTabla = new Button("Actualizar");
        actualizarTabla.getStyleClass().add("secondary-button");
        Runnable cargar = () -> ejecutar("Consultando facturas pendientes…", backend::facturas, lista -> {
            pendientes.clear();
            lista.stream().filter(BackendGateway.FacturaFila::pendiente)
                    .sorted(java.util.Comparator.comparingInt(BackendGateway.FacturaFila::numero))
                    .forEach(f -> {
                        Pendiente p = new Pendiente(f);
                        p.seleccionado.addListener((o, a, b) -> actualizar.run());
                        pendientes.add(p);
                    });
            actualizar.run();
        }, actualizarTabla);
        actualizarTabla.setOnAction(e -> cargar.run());

        HBox acciones = new HBox(10, todas, ninguna, espacio(), actualizarTabla);
        page.getChildren().add(card("Facturas pendientes", acciones, tabla, cuenta));

        ListView<Path> lista = new ListView<>(adjuntos);
        lista.setPrefHeight(110);
        lista.setPlaceholder(label("Arrastra archivos PDF aquí o pulsa Añadir PDF", "muted"));
        lista.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Path p, boolean empty) {
                super.updateItem(p, empty);
                setText(empty || p == null ? null : Formatos.archivo(p));
            }
        });

        Consumer<List<File>> agregar = archivos -> {
            if (archivos == null) return;
            boolean invalido = false;
            for (File archivo : archivos) {
                Path p = archivo.toPath().toAbsolutePath().normalize();
                if (!archivo.isFile() || !archivo.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                    invalido = true;
                    continue;
                }
                if (!adjuntos.contains(p)) adjuntos.add(p);
            }
            if (invalido) avisar("Archivo omitido", "Solo se admiten archivos PDF.");
            actualizar.run();
        };

        lista.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        lista.setOnDragDropped(e -> {
            boolean ok = e.getDragboard().hasFiles();
            if (ok) agregar.accept(e.getDragboard().getFiles());
            e.setDropCompleted(ok);
            e.consume();
        });

        Button adjuntar = button("+  Añadir PDF", "secondary-button", () -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Adjuntar facturas o justificantes");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documentos PDF", "*.pdf", "*.PDF"));
            agregar.accept(chooser.showOpenMultipleDialog(stage));
        });

        Button quitar = new Button("Quitar");
        quitar.getStyleClass().add("secondary-button");
        quitar.disableProperty().bind(lista.getSelectionModel().selectedItemProperty().isNull());
        quitar.setOnAction(e -> {
            adjuntos.remove(lista.getSelectionModel().getSelectedItem());
            actualizar.run();
        });
        page.getChildren().add(card("Otros archivos PDF", new HBox(10, adjuntar, quitar), lista, cuentaAdjuntos));

        Label aviso = label(backend.envioDisponible()
                ? "Comprueba los documentos antes de enviarlos."
                : "El envío estará disponible cuando se conecte EmailService. No se realizará ningún envío ni se cambiarán estados todavía.",
                "notice");
        aviso.setWrapText(true);
        VBox caja = card("", aviso, enviar);
        page.getChildren().add(caja);

        enviar.setOnAction(e -> {
            if (!backend.envioDisponible()) return;
            List<BackendGateway.FacturaFila> seleccion = pendientes.stream()
                    .filter(p -> p.seleccionado.get()).map(p -> p.factura).toList();
            List<Path> archivos = List.copyOf(adjuntos);

            if (!confirmar("Confirmar envío",
                    new VBox(8, label(seleccion.size() + " facturas y " + archivos.size() + " PDF adicionales.", "panel-title")),
                    "Enviar correo")) return;

            ejecutar("Preparando y enviando el correo…", () -> {
                backend.enviarGestoria(seleccion, archivos);
                return null;
            }, r -> {
                completado("Envío completado", "El servicio de correo ha completado la operación.", Pantalla.GESTORIA, null);
                mostrarGestoria();
            }, enviar);
        });

        actualizar.run();
        cargar.run();
    }
}
