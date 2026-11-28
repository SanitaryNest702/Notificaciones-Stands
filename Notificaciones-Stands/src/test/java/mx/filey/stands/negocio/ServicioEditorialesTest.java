package mx.filey.stands.negocio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.RepositorioEnMemoria;
import mx.filey.stands.excepciones.NegocioException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/** Altas, consultas, cambios y bajas de editoriales con sus validaciones. */
class ServicioEditorialesTest {

    private ServicioEditoriales servicio;

    @BeforeEach
    void preparar() {
        servicio = new ServicioEditoriales(new RepositorioEnMemoria<Editorial>(Editorial::getId));
    }

    @Test
    void creaYConsultaUnaEditorial() {
        servicio.crear("E-1", "Editorial Uno", "uno@example.com");

        assertEquals("Editorial Uno", servicio.obtener("E-1").getNombre());
        assertEquals(1, servicio.listar().size());
    }

    @Test
    void rechazaDatosInvalidos() {
        assertThrows(NegocioException.class, () -> servicio.crear(" ", "Nombre", "a@b.com"));
        assertThrows(NegocioException.class, () -> servicio.crear("E-1", "", "a@b.com"));
        assertThrows(NegocioException.class, () -> servicio.crear("E-1", "Nombre", "sin-arroba"));
        assertTrue(servicio.listar().isEmpty());
    }

    @Test
    void actualizaNombreYCorreo() {
        servicio.crear("E-1", "Editorial Uno", "uno@example.com");

        servicio.actualizar("E-1", "Editorial Renovada", "nuevo@example.com");

        assertEquals("nuevo@example.com", servicio.obtener("E-1").getCorreo());
    }

    @Test
    void noActualizaNiConsultaUnaEditorialInexistente() {
        assertThrows(NegocioException.class, () -> servicio.actualizar("E-9", "Nadie", "n@example.com"));
        assertThrows(NegocioException.class, () -> servicio.obtener("E-9"));
    }

    @Test
    void eliminaUnaEditorialYNoUnaInexistente() {
        servicio.crear("E-1", "Editorial Uno", "uno@example.com");

        servicio.eliminar("E-1");

        assertTrue(servicio.listar().isEmpty());
        assertThrows(RegistroNoEncontradoException.class, () -> servicio.eliminar("E-1"));
    }
}
