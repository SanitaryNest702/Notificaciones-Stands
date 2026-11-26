package mx.filey.stands.bd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.IntegridadReferencialException;
import mx.filey.stands.excepciones.RegistroDuplicadoException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/**
 * Pruebas del CRUD de los DAOs sobre una base SQLite temporal con los datos de ejemplo
 * (8 stands, 4 editoriales y 6 reservaciones).
 */
class CrudDAOTest {

    @TempDir
    Path carpeta;

    private StandDAO stands;
    private EditorialDAO editoriales;
    private ReservacionDAO reservaciones;

    @BeforeEach
    void prepararBase() {
        ConexionBD bd = ConexionBD.desdeValores("jdbc:sqlite:" + carpeta.resolve("prueba.db"), null, null);
        InicializadorBD.prepararSiHaceFalta(bd);
        stands = new StandDAO(bd);
        editoriales = new EditorialDAO(bd);
        reservaciones = new ReservacionDAO(bd);
    }

    // ----- Stands -----

    @Test
    void listaLosStandsDeEjemploConSuEstado() {
        assertEquals(8, stands.listar().size());
        assertEquals(EstadoStand.OCUPADO, stands.buscarPorId("A-01").orElseThrow().getEstado());
    }

    @Test
    void creaUnStandNuevo() {
        stands.guardar(new Stand("C-01", 10, new BigDecimal("15000.00")));

        Stand guardado = stands.buscarPorId("C-01").orElseThrow();
        assertEquals(10.0, guardado.getMetrosCuadrados());
        assertEquals(EstadoStand.DISPONIBLE, guardado.getEstado());
    }

    @Test
    void noPermiteCrearUnStandConIdRepetido() {
        assertThrows(RegistroDuplicadoException.class,
            () -> stands.guardar(new Stand("A-01", 9, new BigDecimal("13500.00"))));
    }

    @Test
    void actualizaLasDimensionesYElEstadoDeUnStand() {
        stands.actualizar(new Stand("A-04", 20, new BigDecimal("30000.00"), EstadoStand.BLOQUEADO));

        Stand editado = stands.buscarPorId("A-04").orElseThrow();
        assertEquals(20.0, editado.getMetrosCuadrados());
        assertEquals(0, new BigDecimal("30000.00").compareTo(editado.getPrecio()));
        assertEquals(EstadoStand.BLOQUEADO, editado.getEstado());
    }

    @Test
    void noActualizaUnStandInexistente() {
        assertThrows(RegistroNoEncontradoException.class,
            () -> stands.actualizar(new Stand("Z-99", 5, BigDecimal.TEN)));
    }

    @Test
    void eliminaUnStandSinReservaciones() {
        stands.eliminar("A-04");

        assertTrue(stands.buscarPorId("A-04").isEmpty());
        assertEquals(7, stands.listar().size());
    }

    @Test
    void noEliminaUnStandConReservaciones() {
        assertThrows(IntegridadReferencialException.class, () -> stands.eliminar("A-01"));
        assertTrue(stands.buscarPorId("A-01").isPresent());
    }

    @Test
    void noEliminaUnStandInexistente() {
        assertThrows(RegistroNoEncontradoException.class, () -> stands.eliminar("Z-99"));
    }

    // ----- Editoriales -----

    @Test
    void creaActualizaYEliminaUnaEditorial() {
        editoriales.guardar(new Editorial("E-9", "Nueva", "nueva@example.com"));
        assertEquals("Nueva", editoriales.buscarPorId("E-9").orElseThrow().getNombre());

        editoriales.actualizar(new Editorial("E-9", "Renombrada", "otra@example.com"));
        assertEquals("otra@example.com", editoriales.buscarPorId("E-9").orElseThrow().getCorreo());

        editoriales.eliminar("E-9");
        assertTrue(editoriales.buscarPorId("E-9").isEmpty());
    }

    @Test
    void noPermiteEditorialesDuplicadas() {
        assertThrows(RegistroDuplicadoException.class,
            () -> editoriales.guardar(new Editorial("E-1", "Repetida", "x@example.com")));
    }

    @Test
    void noEliminaUnaEditorialConReservaciones() {
        assertThrows(IntegridadReferencialException.class, () -> editoriales.eliminar("E-1"));
    }

    @Test
    void noActualizaUnaEditorialInexistente() {
        assertThrows(RegistroNoEncontradoException.class,
            () -> editoriales.actualizar(new Editorial("E-99", "Nadie", "n@example.com")));
    }

    // ----- Reservaciones -----

    @Test
    void leeLasReservacionesConSuStandYEditorial() {
        assertEquals(6, reservaciones.listar().size());

        Reservacion r = reservaciones.buscarPorId("R-1").orElseThrow();
        assertEquals("A-01", r.getStand().getId());
        assertEquals("E-1", r.getEditorial().getId());
        assertEquals(LocalDate.of(2026, 11, 15), r.getFechaVigencia());
        assertTrue(r.isActiva());
    }

    @Test
    void creaUnaReservacionNueva() {
        Stand stand = stands.buscarPorId("A-04").orElseThrow();
        Editorial editorial = editoriales.buscarPorId("E-3").orElseThrow();

        reservaciones.guardar(new Reservacion("R-7", stand, editorial,
            LocalDate.of(2026, 11, 20), LocalDate.of(2026, 12, 5)));

        assertEquals("E-3", reservaciones.buscarPorId("R-7").orElseThrow().getEditorial().getId());
    }

    @Test
    void noCreaUnaReservacionConStandInexistente() {
        Stand fantasma = new Stand("Z-99", 5, BigDecimal.TEN);
        Editorial editorial = editoriales.buscarPorId("E-1").orElseThrow();

        assertThrows(RegistroNoEncontradoException.class,
            () -> reservaciones.guardar(new Reservacion("R-8", fantasma, editorial,
                LocalDate.of(2026, 11, 20), LocalDate.of(2026, 12, 5))));
    }

    @Test
    void noPermiteReservacionesDuplicadas() {
        Reservacion existente = reservaciones.buscarPorId("R-1").orElseThrow();

        assertThrows(RegistroDuplicadoException.class, () -> reservaciones.guardar(existente));
    }

    @Test
    void cancelarSeGuardaComoInactiva() {
        Reservacion r = reservaciones.buscarPorId("R-2").orElseThrow();
        r.cancelar();
        reservaciones.actualizar(r);

        assertFalse(reservaciones.buscarPorId("R-2").orElseThrow().isActiva());
    }

    @Test
    void eliminaUnaReservacion() {
        reservaciones.eliminar("R-6");

        assertTrue(reservaciones.buscarPorId("R-6").isEmpty());
        assertEquals(5, reservaciones.listar().size());
    }

    @Test
    void noEliminaUnaReservacionInexistente() {
        assertThrows(RegistroNoEncontradoException.class, () -> reservaciones.eliminar("R-99"));
    }
}
