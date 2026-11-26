package mx.filey.stands.negocio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.datos.RepositorioEnMemoria;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.NegocioException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/** Pruebas de las operaciones de actualizar y eliminar de la capa de negocio. */
class CrudServiciosTest {

    private Repositorio<Stand> stands;
    private Repositorio<Reservacion> reservaciones;
    private ServicioStands servicioStands;
    private ServicioReservaciones servicioReservaciones;

    @BeforeEach
    void preparar() {
        Configuracion configuracion = Configuracion.cargarPorDefecto();
        CalculadoraPrecios calculadora = new CalculadoraPrecios(configuracion);
        stands = new RepositorioEnMemoria<>(Stand::getId);
        Repositorio<Editorial> editoriales = new RepositorioEnMemoria<>(Editorial::getId);
        reservaciones = new RepositorioEnMemoria<>(Reservacion::getId);
        servicioStands = new ServicioStands(stands, calculadora);
        servicioReservaciones = new ServicioReservaciones(servicioStands, editoriales, reservaciones,
            calculadora, configuracion, new RelojSimulado(LocalDate.of(2026, 11, 20)));
        editoriales.guardar(new Editorial("E-1", "Editorial Uno", "uno@example.com"));
    }

    @Test
    void actualizarDimensionesRecalculaElPrecio() {
        servicioStands.crearStand("A-1", 10);

        Stand editado = servicioStands.actualizarDimensiones("A-1", 20);

        assertEquals(20.0, editado.getMetrosCuadrados());
        assertEquals(0, editado.getPrecio().compareTo(
            new CalculadoraPrecios(Configuracion.cargarPorDefecto()).precioDeStand(20)));
        assertEquals(20.0, stands.buscarPorId("A-1").orElseThrow().getMetrosCuadrados());
    }

    @Test
    void noEditaUnStandReservado() {
        servicioStands.crearStand("A-1", 10);
        servicioReservaciones.reservar("A-1", "E-1");

        assertThrows(NegocioException.class, () -> servicioStands.actualizarDimensiones("A-1", 20));
    }

    @Test
    void eliminaUnStandDisponibleYNoUnoReservado() {
        servicioStands.crearStand("A-1", 10);
        servicioStands.crearStand("A-2", 10);
        servicioReservaciones.reservar("A-2", "E-1");

        servicioStands.eliminar("A-1");

        assertTrue(stands.buscarPorId("A-1").isEmpty());
        assertThrows(NegocioException.class, () -> servicioStands.eliminar("A-2"));
    }

    @Test
    void cancelarLiberaElStand() {
        servicioStands.crearStand("A-1", 10);
        Reservacion r = servicioReservaciones.reservar("A-1", "E-1");

        servicioReservaciones.cancelar(r.getId());

        assertFalse(servicioReservaciones.obtener(r.getId()).isActiva());
        assertEquals(EstadoStand.DISPONIBLE, servicioStands.obtener("A-1").getEstado());
    }

    @Test
    void noCancelaDosVeces() {
        servicioStands.crearStand("A-1", 10);
        Reservacion r = servicioReservaciones.reservar("A-1", "E-1");
        servicioReservaciones.cancelar(r.getId());

        assertThrows(NegocioException.class, () -> servicioReservaciones.cancelar(r.getId()));
    }

    @Test
    void soloSeEliminaUnaReservacionCancelada() {
        servicioStands.crearStand("A-1", 10);
        Reservacion r = servicioReservaciones.reservar("A-1", "E-1");

        assertThrows(NegocioException.class, () -> servicioReservaciones.eliminar(r.getId()));

        servicioReservaciones.cancelar(r.getId());
        servicioReservaciones.eliminar(r.getId());
        assertTrue(reservaciones.buscarPorId(r.getId()).isEmpty());
    }

    @Test
    void elRepositorioEnMemoriaTambienValidaActualizarYEliminar() {
        assertThrows(RegistroNoEncontradoException.class, () -> stands.eliminar("Z-9"));
        assertThrows(RegistroNoEncontradoException.class,
            () -> stands.actualizar(new Stand("Z-9", 5, java.math.BigDecimal.TEN)));
    }
}
