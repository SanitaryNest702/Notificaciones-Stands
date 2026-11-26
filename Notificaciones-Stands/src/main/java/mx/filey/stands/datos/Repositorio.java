package mx.filey.stands.datos;

import java.util.List;
import java.util.Optional;

/**
 * Contrato CRUD para guardar y consultar objetos de tipo {@code T}.
 * Se implementa en memoria ({@link RepositorioEnMemoria}) y con la base de datos (paquete {@code bd}).
 */
public interface Repositorio<T> {

    /** Create: guarda un elemento nuevo. */
    void guardar(T elemento);

    /** Read: busca un elemento por su identificador. */
    Optional<T> buscarPorId(String id);

    /** Read: devuelve todos los elementos. */
    List<T> listar();

    /**
     * Update: reemplaza los datos de un elemento que ya existe.
     *
     * @throws mx.filey.stands.excepciones.RegistroNoEncontradoException si no existe
     */
    void actualizar(T elemento);

    /**
     * Delete: elimina el elemento con ese identificador.
     *
     * @throws mx.filey.stands.excepciones.RegistroNoEncontradoException si no existe
     * @throws mx.filey.stands.excepciones.IntegridadReferencialException si otros registros dependen de él
     */
    void eliminar(String id);
}
