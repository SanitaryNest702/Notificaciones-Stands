package mx.filey.stands.excepciones;

/** Se intentó insertar un registro cuyo identificador ya existe. */
public class RegistroDuplicadoException extends StandsException {

    public RegistroDuplicadoException(String entidad, String id) {
        super("Ya existe " + entidad + " con identificador " + id);
    }
}
