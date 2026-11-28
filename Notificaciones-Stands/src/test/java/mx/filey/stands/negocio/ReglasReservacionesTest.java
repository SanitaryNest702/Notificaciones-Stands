package mx.filey.stands.negocio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

/** Identificadores de reservación y consistencia al reservar. */
class ReglasReservacionesTest {

    private Repositorio<Reservacion> reservaciones;
    private ServicioStands servicioStands;
    private ServicioReservaciones servicio;

    @BeforeEach
    void preparar() {
        Configuracion configuracion = Configuracion.cargarPorDefecto();
        CalculadoraPrecios calculadora = new CalculadoraPrecios(configuracion);
        Repositorio<Editorial> editoriales = new RepositorioEnMemoria<>(Editorial::getId);
        editoriales.guardar(new Editorial("E-1", "Editorial Uno", "uno@example.com"));
        reservaciones = new RepositorioEnMemoria<>(Reservacion::getId);
        servicioStands = new ServicioStands(new RepositorioEnMemoria<Stand>(Stand::getId), calculadora);
        servicio = new ServicioReservaciones(servicioStands, editoriales, reservaciones, calculadora,
            configuracion, new RelojSimulado(LocalDate.of(2026, 11, 20)));
    }

    @Test
    void elIdNuevoNoSeRepiteDespuesDeEliminarUnaReservacion() {
        for (String id : new String[] {"A-1", "A-2", "A-3", "A-4"}) {
            servicioStands.crearStand(id, 10);
        }
        servicio.reservar("A-1", "E-1");
        servicio.reservar("A-2", "E-1");
        servicio.reservar("A-3", "E-1");
        servicio.cancelar("R-1");
        servicio.eliminar("R-1");

        Reservacion nueva = servicio.reservar("A-4", "E-1");

        assertEquals("R-4", nueva.getId());
        assertEquals(3, servicio.listar().size());
    }

    @Test
    void siElStandNoPuedeReservarseNoQuedaUnaReservacionHuerfana() {
        servicioStands.crearStand("A-1", 10);
        servicioStands.cambiarEstado("A-1", EstadoStand.RESERVADO);
        servicioStands.cambiarEstado("A-1", EstadoStand.OCUPADO);

        assertThrows(NegocioException.class, () -> servicio.crearReservacion("A-1", "E-1"));

        assertEquals(0, servicio.listar().size());
        assertEquals(EstadoStand.OCUPADO, servicioStands.obtener("A-1").getEstado());
    }
}
