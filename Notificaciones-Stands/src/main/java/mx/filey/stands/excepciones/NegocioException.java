package mx.filey.stands.excepciones;

/**
 * Se lanza cuando una operación viola una regla de negocio
 * (por ejemplo reservar un stand que ya está ocupado).
 */
public class NegocioException extends StandsException {

    public NegocioException(String mensaje) {
        super(mensaje);
    }
}
