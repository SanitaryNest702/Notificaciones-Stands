package mx.filey.stands.excepciones;

/** Se intentó eliminar un registro del que dependen otros (por ejemplo, un stand con reservaciones). */
public class IntegridadReferencialException extends StandsException {

    public IntegridadReferencialException(String mensaje) {
        super(mensaje);
    }

    public IntegridadReferencialException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
