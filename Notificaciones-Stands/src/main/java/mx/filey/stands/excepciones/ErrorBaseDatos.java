package mx.filey.stands.excepciones;

/**
 * Error al hablar con la base de datos (conexión caída, tabla inexistente, etc.).
 */
public class ErrorBaseDatos extends StandsException {

    public ErrorBaseDatos(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }

    public ErrorBaseDatos(String mensaje) {
        super(mensaje);
    }
}
