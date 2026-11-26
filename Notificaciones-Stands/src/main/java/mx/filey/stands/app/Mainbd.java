package mx.filey.stands.app;

import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

import mx.filey.stands.bd.ConexionBD;
import mx.filey.stands.bd.EditorialDAO;
import mx.filey.stands.bd.InicializadorBD;
import mx.filey.stands.bd.ReservacionDAO;
import mx.filey.stands.bd.StandDAO;
import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.StandsException;
import mx.filey.stands.negocio.CalculadoraPrecios;
import mx.filey.stands.negocio.ServicioReservaciones;
import mx.filey.stands.negocio.ServicioStands;

/**
 * Vista de consola con el CRUD completo sobre la base de datos.
 * Los stands y las reservaciones pasan por la capa de negocio; las editoriales usan su DAO.
 */
public class Mainbd {

    private final Scanner entrada = new Scanner(System.in);
    private final EditorialDAO editorialDAO;
    private final ServicioStands servicioStands;
    private final ServicioReservaciones servicioReservaciones;
    private final StandDAO standDAO;
    private final ReservacionDAO reservacionDAO;

    private Mainbd(ConexionBD bd) {
        Configuracion configuracion = Configuracion.cargarPorDefecto();
        this.standDAO = new StandDAO(bd);
        this.editorialDAO = new EditorialDAO(bd);
        this.reservacionDAO = new ReservacionDAO(bd);
        CalculadoraPrecios calculadora = new CalculadoraPrecios(configuracion);
        this.servicioStands = new ServicioStands(standDAO, calculadora);
        this.servicioReservaciones = new ServicioReservaciones(
            servicioStands, editorialDAO, reservacionDAO, calculadora, configuracion, () -> LocalDate.now());
    }

    public static void main(String[] args) {
        try {
            ConexionBD bd = ConexionBD.cargar();
            System.out.println("=== Conexion a la base de datos ===");
            System.out.println("Tipo : " + bd.getDescripcion());
            System.out.println("URL  : " + bd.getUrlSegura());
            System.out.println("Estado: " + probarConexion(bd));
            if (InicializadorBD.prepararSiHaceFalta(bd)) {
                System.out.println("Las tablas no existian: se crearon y se cargaron los datos de ejemplo.");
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
            System.out.println("0. Salir");
            String opcion = pedir("Opcion");
            try {
                switch (opcion) {
                    case "1": menuStands(); break;
                    case "2": menuEditoriales(); break;
                    case "3": menuReservaciones(); break;
                    case "0": salir = true; break;
                    default: System.out.println("Opcion no valida.");
                }
            } catch (StandsException e) {
                System.out.println("ERROR: " + e.getMessage());
            } catch (IllegalArgumentException e) {
                System.out.println("ERROR: valor no valido (numero o estado incorrecto).");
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
            case "1": mostrarEditoriales(editorialDAO.listar()); break;
            case "2":
                editorialDAO.guardar(new Editorial(pedir("Id"), pedir("Nombre"), pedir("Correo")));
                System.out.println("Editorial creada.");
                break;
            case "3":
                editorialDAO.actualizar(new Editorial(pedir("Id"), pedir("Nombre"), pedir("Correo")));
                System.out.println("Editorial actualizada.");
                break;
            case "4":
                editorialDAO.eliminar(pedir("Id"));
                System.out.println("Editorial eliminada.");
                break;
            default: System.out.println("Opcion no valida.");
        }
    }

    // ---------- Reservaciones ----------

    private void menuReservaciones() {
        System.out.println("\n-- RESERVACIONES --");
        System.out.println("1. Listar  2. Crear  3. Cancelar  4. Eliminar (solo canceladas)");
        switch (pedir("Opcion")) {
            case "1": mostrarReservaciones(reservacionDAO.listar()); break;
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
            default: System.out.println("Opcion no valida.");
        }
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
