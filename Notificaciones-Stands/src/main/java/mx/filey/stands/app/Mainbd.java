package mx.filey.stands.app;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Scanner;

import mx.filey.stands.bd.ConexionBD;
import mx.filey.stands.bd.EditorialDAO;
import mx.filey.stands.bd.InicializadorBD;
import mx.filey.stands.bd.PagoDAO;
import mx.filey.stands.bd.ReservacionDAO;
import mx.filey.stands.bd.StandDAO;
import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Pago;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.StandsException;
import mx.filey.stands.negocio.CalculadoraPrecios;
import mx.filey.stands.negocio.ServicioEditoriales;
import mx.filey.stands.negocio.ServicioReservaciones;
import mx.filey.stands.negocio.ServicioStands;

/**
 * Vista de consola con el CRUD completo sobre la base de datos.
 * Solo habla con la capa de negocio (servicios); los DAOs únicamente se crean aquí, al armar el sistema.
 */
public class Mainbd {

    private final Scanner entrada = new Scanner(System.in);
    private final ServicioStands servicioStands;
    private final ServicioEditoriales servicioEditoriales;
    private final ServicioReservaciones servicioReservaciones;

    /** Arma las capas: conexión -> DAOs (bd) -> servicios (negocio) -> esta vista. */
    private Mainbd(ConexionBD bd) {
        Configuracion configuracion = Configuracion.cargarPorDefecto();
        StandDAO standDAO = new StandDAO(bd);
        EditorialDAO editorialDAO = new EditorialDAO(bd);
        ReservacionDAO reservacionDAO = new ReservacionDAO(bd);
        PagoDAO pagoDAO = new PagoDAO(bd);
        CalculadoraPrecios calculadora = new CalculadoraPrecios(configuracion);
        this.servicioStands = new ServicioStands(standDAO, calculadora);
        this.servicioEditoriales = new ServicioEditoriales(editorialDAO);
        this.servicioReservaciones = new ServicioReservaciones(
            servicioStands, editorialDAO, reservacionDAO, calculadora, configuracion,
            () -> LocalDate.now(), pagoDAO);
    }

    public static void main(String[] args) {
        try {
            ConexionBD bd = ConexionBD.cargar();
            System.out.println("=== Conexion a la base de datos ===");
            System.out.println("Tipo : " + bd.getDescripcion());
            System.out.println("URL  : " + bd.getUrlSegura());
            System.out.println("Config: " + bd.getOrigen());
            if (bd.esRespaldoSinConfiguracion()) {
                System.out.println("*** ATENCION: NO ESTAS CONECTADO A NEON. Se usa SQLite local ("
                    + java.nio.file.Path.of("stands.db").toAbsolutePath() + "). ***");
                System.out.println("*** Crea bd.properties junto al pom.xml (ver bd.properties.ejemplo). ***");
            }
            System.out.println("Estado: " + probarConexion(bd));
            if (InicializadorBD.prepararSiHaceFalta(bd)) {
                System.out.println("Se preparo el esquema (tablas creadas o migradas con la tabla pagos).");
            }
            new Mainbd(bd).menu();
        } catch (ErrorBaseDatos e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
        }
    }

    private static String probarConexion(ConexionBD bd) {
        try (Connection conexion = bd.abrir()) {
            DatabaseMetaData datos = conexion.getMetaData();
            return "conexion exitosa (" + datos.getDatabaseProductName()
                + " " + datos.getDatabaseProductVersion() + ")";
        } catch (SQLException e) {
            throw new ErrorBaseDatos("No se pudo consultar la informacion de la base: "
                + e.getMessage(), e);
        }
    }

    private void menu() {
        boolean salir = false;
        while (!salir) {
            System.out.println();
            System.out.println("=== CRUD FILEY ===");
            System.out.println("1. Stands");
            System.out.println("2. Editoriales");
            System.out.println("3. Reservaciones");
            System.out.println("4. Pagos");
            System.out.println("0. Salir");
            String opcion = pedir("Opcion");
            try {
                switch (opcion) {
                    case "1": menuStands(); break;
                    case "2": menuEditoriales(); break;
                    case "3": menuReservaciones(); break;
                    case "4": menuPagos(); break;
                    case "0": salir = true; break;
                    default: System.out.println("Opcion no valida.");
                }
            } catch (StandsException e) {
                System.out.println("ERROR: " + e.getMessage());
            } catch (IllegalArgumentException | DateTimeException e) {
                System.out.println("ERROR: valor no valido (numero, estado o fecha incorrectos).");
            }
        }
    }

    // ---------- Stands ----------

    private void menuStands() {
        System.out.println("\n-- STANDS --");
        System.out.println("1. Listar  2. Crear  3. Editar metros  4. Cambiar estado  5. Eliminar");
        switch (pedir("Opcion")) {
            case "1": mostrarStands(servicioStands.listar()); break;
            case "2":
                Stand nuevo = servicioStands.crearStand(pedir("Id"), Double.parseDouble(pedir("Metros cuadrados")));
                System.out.println("Creado: " + nuevo);
                break;
            case "3":
                System.out.println("Actualizado: " + servicioStands.actualizarDimensiones(
                    pedir("Id"), Double.parseDouble(pedir("Nuevos metros cuadrados"))));
                break;
            case "4":
                servicioStands.cambiarEstado(pedir("Id"),
                    EstadoStand.valueOf(pedir("Nuevo estado (DISPONIBLE, RESERVADO, OCUPADO, BLOQUEADO)").toUpperCase()));
                System.out.println("Estado actualizado.");
                break;
            case "5":
                servicioStands.eliminar(pedir("Id"));
                System.out.println("Stand eliminado.");
                break;
            default: System.out.println("Opcion no valida.");
        }
    }

    // ---------- Editoriales ----------

    private void menuEditoriales() {
        System.out.println("\n-- EDITORIALES --");
        System.out.println("1. Listar  2. Crear  3. Editar  4. Eliminar");
        switch (pedir("Opcion")) {
            case "1": mostrarEditoriales(servicioEditoriales.listar()); break;
            case "2":
                servicioEditoriales.crear(pedir("Id"), pedir("Nombre"), pedir("Correo"));
                System.out.println("Editorial creada.");
                break;
            case "3":
                servicioEditoriales.actualizar(pedir("Id"), pedir("Nombre"), pedir("Correo"));
                System.out.println("Editorial actualizada.");
                break;
            case "4":
                servicioEditoriales.eliminar(pedir("Id"));
                System.out.println("Editorial eliminada.");
                break;
            default: System.out.println("Opcion no valida.");
        }
    }

    // ---------- Reservaciones ----------

    private void menuReservaciones() {
        System.out.println("\n-- RESERVACIONES --");
        System.out.println("1. Listar  2. Crear  3. Cancelar  4. Eliminar (solo canceladas)  5. Liberar vencidas");
        switch (pedir("Opcion")) {
            case "1": mostrarReservaciones(servicioReservaciones.listar()); break;
            case "2":
                Reservacion r = servicioReservaciones.reservar(pedir("Id del stand"), pedir("Id de la editorial"));
                System.out.println("Creada: " + r.getId() + " (vigente hasta " + r.getFechaVigencia() + ")");
                break;
            case "3":
                servicioReservaciones.cancelar(pedir("Id de la reservacion"));
                System.out.println("Reservacion cancelada.");
                break;
            case "4":
                servicioReservaciones.eliminar(pedir("Id de la reservacion"));
                System.out.println("Reservacion eliminada.");
                break;
            case "5":
                List<Reservacion> liberadas = servicioReservaciones.liberarReservasVencidas();
                System.out.println("Reservaciones vencidas liberadas: " + liberadas.size());
                for (Reservacion v : liberadas) {
                    System.out.println("  " + v.getId() + " (stand " + v.getStand().getId() + " vuelve a Disponible)");
                }
                break;
            default: System.out.println("Opcion no valida.");
        }
    }

    // ---------- Pagos ----------

    private void menuPagos() {
        System.out.println("\n-- PAGOS DE RESERVACIONES --");
        System.out.println("1. Registrar abono");
        System.out.println("2. Consultar pagos por mes");
        System.out.println("3. Consultar pagos por reservacion");
        System.out.println("4. Actualizar pago");
        System.out.println("5. Eliminar pago");
        switch (pedir("Opcion")) {
            case "1": {
                String idReservacion = pedir("Id de la reservacion");
                BigDecimal monto = new BigDecimal(pedir("Monto del abono"));
                Reservacion r = servicioReservaciones.registrarPago(idReservacion, monto);
                List<Pago> pagos = servicioReservaciones.listarPagosPorReservacion(idReservacion);
                mostrarPagos(pagos);
                System.out.println("Total pagado: $" + r.getMontoPagado()
                    + " | Saldo pendiente: $" + r.getSaldoPendiente());
                break;
            }
            case "2": {
                YearMonth mes = YearMonth.parse(pedir("Mes (AAAA-MM)"));
                mostrarPagos(servicioReservaciones.listarPagosPorMes(mes));
                break;
            }
            case "3":
                mostrarPagos(servicioReservaciones.listarPagosPorReservacion(
                    pedir("Id de la reservacion")));
                break;
            case "4": {
                String id = pedir("Id del pago");
                BigDecimal monto = new BigDecimal(pedir("Nuevo monto"));
                LocalDate fecha = LocalDate.parse(pedir("Nueva fecha (AAAA-MM-DD)"));
                System.out.println("Actualizado: " + servicioReservaciones.actualizarPago(id, monto, fecha));
                break;
            }
            case "5":
                servicioReservaciones.eliminarPago(pedir("Id del pago"));
                System.out.println("Pago eliminado.");
                break;
            default: System.out.println("Opcion no valida.");
        }
    }

    private static void mostrarPagos(List<Pago> pagos) {
        encabezado("PAGOS", pagos.size());
        System.out.printf("%-10s %-10s %-12s %12s%n", "ID", "RESERVA", "FECHA", "MONTO");
        BigDecimal total = BigDecimal.ZERO;
        for (Pago pago : pagos) {
            System.out.printf("%-10s %-10s %-12s %12s%n", pago.getId(),
                pago.getIdReservacion(), pago.getFecha(),
                "$" + pago.getMonto().setScale(2, RoundingMode.HALF_UP));
            total = total.add(pago.getMonto());
        }
        System.out.println("Total de pagos: $" + total);
    }

    // ---------- Vista ----------

    private String pedir(String etiqueta) {
        System.out.print(etiqueta + ": ");
        return entrada.hasNextLine() ? entrada.nextLine().trim() : "0";
    }

    private static void mostrarStands(List<Stand> stands) {
        encabezado("STANDS", stands.size());
        System.out.printf("%-6s %8s %12s  %-10s%n", "ID", "M2", "PRECIO", "ESTADO");
        for (Stand s : stands) {
            System.out.printf("%-6s %8.1f %12s  %-10s%n", s.getId(), s.getMetrosCuadrados(),
                "$" + s.getPrecio().setScale(2, RoundingMode.HALF_UP), s.getEstado());
        }
    }

    private static void mostrarEditoriales(List<Editorial> editoriales) {
        encabezado("EDITORIALES", editoriales.size());
        System.out.printf("%-6s %-24s %s%n", "ID", "NOMBRE", "CORREO");
        for (Editorial e : editoriales) {
            System.out.printf("%-6s %-24s %s%n", e.getId(), e.getNombre(), e.getCorreo());
        }
    }

    private static void mostrarReservaciones(List<Reservacion> reservaciones) {
        encabezado("RESERVACIONES", reservaciones.size());
        System.out.printf("%-6s %-6s %-24s %-12s %-12s %s%n",
            "ID", "STAND", "EDITORIAL", "RESERVADA", "VIGENCIA", "ACTIVA");
        for (Reservacion r : reservaciones) {
            System.out.printf("%-6s %-6s %-24s %-12s %-12s %s%n", r.getId(), r.getStand().getId(),
                r.getEditorial().getNombre(), r.getFechaReserva(), r.getFechaVigencia(),
                r.isActiva() ? "si" : "no");
        }
    }

    private static void encabezado(String tabla, int total) {
        System.out.println();
        System.out.println("--- " + tabla + " (" + total + ") ---");
    }
}