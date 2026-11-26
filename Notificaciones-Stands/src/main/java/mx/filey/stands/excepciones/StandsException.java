package mx.filey.stands.excepciones;

/**
 * Raíz de las excepciones propias del sistema. Es una excepción sin chequeo para que
 * las interfaces como {@code Repositorio} no tengan que declarar {@code SQLException}:
 * el resto del sistema no debe saber que existe JDBC.
 */
public class StandsException extends RuntimeException {

    public StandsException(String mensaje) {
        super(mensaje);
    }

    public StandsException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
