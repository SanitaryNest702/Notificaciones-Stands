package mx.filey.stands.negocio;

import java.util.List;

import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.excepciones.NegocioException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/**
 * CRUD de editoriales con sus validaciones. La vista no habla con el repositorio:
 * pasa por este servicio, igual que con stands y reservaciones.
 */
public class ServicioEditoriales {
    private final Repositorio<Editorial> repositorio;

    public ServicioEditoriales(Repositorio<Editorial> repositorio) {
        this.repositorio = repositorio;
    }

    /** Create: da de alta una editorial nueva. */
    public Editorial crear(String id, String nombre, String correo) {
        Editorial editorial = validar(id, nombre, correo);
        repositorio.guardar(editorial);
        return editorial;
    }

    /** Read: devuelve la editorial o lanza {@link NegocioException} si no existe. */
    public Editorial obtener(String id) {
        return repositorio.buscarPorId(id)
            .orElseThrow(() -> new NegocioException("No existe la editorial " + id));
    }

    /** Read: todas las editoriales. */
    public List<Editorial> listar() {
        return repositorio.listar();
    }

    /** Update: cambia el nombre y el correo de una editorial existente. */
    public Editorial actualizar(String id, String nombre, String correo) {
        Editorial editorial = validar(id, nombre, correo);
        obtener(id);
        repositorio.actualizar(editorial);
        return editorial;
    }

    /**
     * Delete: elimina la editorial.
     *
     * @throws mx.filey.stands.excepciones.IntegridadReferencialException si aún tiene reservaciones
     * @throws RegistroNoEncontradoException si no existe
     */
    public void eliminar(String id) {
        repositorio.eliminar(id);
    }

    private static Editorial validar(String id, String nombre, String correo) {
        if (id == null || id.isBlank()) {
            throw new NegocioException("La editorial necesita un identificador");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new NegocioException("La editorial necesita un nombre");
        }
        if (correo == null || !correo.contains("@") || correo.startsWith("@") || correo.endsWith("@")) {
            throw new NegocioException("El correo de la editorial no es valido: " + correo);
        }
        return new Editorial(id.trim(), nombre.trim(), correo.trim());
    }
}
