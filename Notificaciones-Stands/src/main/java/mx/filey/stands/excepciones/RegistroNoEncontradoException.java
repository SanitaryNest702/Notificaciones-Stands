package mx.filey.stands.excepciones;

/** Se intentó actualizar o eliminar un registro que no existe. */
public class RegistroNoEncontradoException extends StandsException {

    public RegistroNoEncontradoException(String entidad, String id) {
        super("No existe " + entidad + " con identificador " + id);
    }
}
