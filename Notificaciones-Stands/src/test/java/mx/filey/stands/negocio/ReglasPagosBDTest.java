package mx.filey.stands.negocio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mx.filey.stands.bd.ConexionBD;
import mx.filey.stands.bd.EditorialDAO;
import mx.filey.stands.bd.InicializadorBD;
import mx.filey.stands.bd.PagoDAO;
import mx.filey.stands.bd.ReservacionDAO;
import mx.filey.stands.bd.StandDAO;
import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Pago;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.excepciones.IntegridadReferencialException;
import mx.filey.stands.excepciones.NegocioException;

/**
 * Reglas de pagos y reservaciones sobre la base de datos (SQLite temporal con los datos de ejemplo).
 * Con la configuración por defecto, A-04 ($18,000) con pronto pago cuesta $16,200 y el mínimo para
 * pasar a Ocupado es el 30 % ($4,860).
 */
class ReglasPagosBDTest {

    @TempDir
    Path carpeta;

    private ServicioStands servicioStands;
    private ServicioReservaciones servicio;
    private ReservacionDAO reservacionDAO;

    @BeforeEach
    void preparar() {
        ConexionBD bd = ConexionBD.desdeValores("jdbc:sqlite:" + carpeta.resolve("reglas.db"), null, null);
        InicializadorBD.prepararSiHaceFalta(bd);
        Configuracion configuracion = Configuracion.cargarPorDefecto();
        CalculadoraPrecios calculadora = new CalculadoraPrecios(configuracion);
        servicioStands = new ServicioStands(new StandDAO(bd), calculadora);
        reservacionDAO = new ReservacionDAO(bd);
        servicio = new ServicioReservaciones(servicioStands, new EditorialDAO(bd), reservacionDAO,
            calculadora, configuracion, new RelojSimulado(LocalDate.of(2026, 11, 20)), new PagoDAO(bd));
    }

    private String idDelPrimerPago(String idReservacion) {
        return servicio.listarPagosPorReservacion(idReservacion).get(0).getId();
    }

    @Test
    void elIdNuevoNoChocaConUnaReservacionExistenteTrasEliminarOtra() {
        servicio.cancelar("R-2");
        servicio.eliminar("R-2");

        Reservacion nueva = servicio.reservar("A-04", "E-1");

        assertEquals("R-7", nueva.getId());
        assertEquals(6, servicio.listar().size());
    }

    @Test
    void noSeEliminaUnaReservacionQueTienePagos() {
        servicio.reservar("A-04", "E-1");
        servicio.registrarPago("R-7", new BigDecimal("1000.00"));
        servicio.cancelar("R-7");

        assertThrows(IntegridadReferencialException.class, () -> servicio.eliminar("R-7"));

        servicio.eliminarPago(idDelPrimerPago("R-7"));
        servicio.eliminar("R-7");
        assertTrue(reservacionDAO.buscarPorId("R-7").isEmpty());
    }

    @Test
    void alCubrirElMinimoElStandPasaAOcupadoYYaNoSePuedeBajarDeEl() {
        servicio.reservar("A-04", "E-1");
        servicio.registrarPago("R-7", new BigDecimal("5000.00"));
        assertEquals(EstadoStand.OCUPADO, servicioStands.obtener("A-04").getEstado());
        String idPago = idDelPrimerPago("R-7");

        assertThrows(NegocioException.class, () -> servicio.eliminarPago(idPago));
        assertThrows(NegocioException.class,
            () -> servicio.actualizarPago(idPago, new BigDecimal("1000.00"), LocalDate.of(2026, 11, 21)));

        Pago mayor = servicio.actualizarPago(idPago, new BigDecimal("6000.00"), LocalDate.of(2026, 11, 21));
        assertEquals(0, new BigDecimal("6000.00").compareTo(mayor.getMonto()));
    }

    @Test
    void sinLlegarAlMinimoSePuedeCorregirOEliminarUnPago() {
        servicio.reservar("A-04", "E-1");
        servicio.registrarPago("R-7", new BigDecimal("1000.00"));
        String idPago = idDelPrimerPago("R-7");

        servicio.actualizarPago(idPago, new BigDecimal("2000.00"), LocalDate.of(2026, 11, 21));
        assertEquals(0, new BigDecimal("2000.00").compareTo(servicio.obtener("R-7").getMontoPagado()));

        servicio.eliminarPago(idPago);
        assertEquals(0, servicio.listarPagosPorReservacion("R-7").size());
        assertEquals(EstadoStand.RESERVADO, servicioStands.obtener("A-04").getEstado());
    }

    @Test
    void noSeModificanLosPagosDeUnaReservacionCancelada() {
        servicio.reservar("A-04", "E-1");
        servicio.registrarPago("R-7", new BigDecimal("1000.00"));
        String idPago = idDelPrimerPago("R-7");
        servicio.cancelar("R-7");

        assertThrows(NegocioException.class,
            () -> servicio.actualizarPago(idPago, new BigDecimal("1500.00"), LocalDate.of(2026, 11, 21)));
    }
}