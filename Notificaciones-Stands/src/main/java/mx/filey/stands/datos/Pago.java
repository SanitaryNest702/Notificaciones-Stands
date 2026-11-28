package mx.filey.stands.datos;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Abono hecho por una editorial sobre su reservación. Es inmutable.
 * Los identificadores son nulos únicamente en el modo de demostración en memoria,
 * donde los pagos no se persisten en una base de datos.
 */
public final class Pago {
    private final String id;
    private final String idReservacion;
    private final BigDecimal monto;
    private final LocalDate fecha;

    /**
     * Constructor para pagos persistentes: cada pago tiene identidad y pertenece
     * a una reservación concreta.
     */
    public Pago(String id, String idReservacion, BigDecimal monto, LocalDate fecha) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("El pago necesita un identificador");
        }
        if (idReservacion == null || idReservacion.isBlank()) {
            throw new IllegalArgumentException("El pago necesita el identificador de su reservacion");
        }
        validarMontoYFecha(monto, fecha);
        this.id = id;
        this.idReservacion = idReservacion;
        this.monto = monto;
        this.fecha = fecha;
    }

    /**
     * Constructor compatible con el modo anterior en memoria, donde no se
     * almacenaban identificadores de pago ni de reservación en cada abono.
     */
    public Pago(BigDecimal monto, LocalDate fecha) {
        validarMontoYFecha(monto, fecha);
        this.id = null;
        this.idReservacion = null;
        this.monto = monto;
        this.fecha = fecha;
    }

    private static void validarMontoYFecha(BigDecimal monto, LocalDate fecha) {
        if (monto == null || monto.signum() <= 0) {
            throw new IllegalArgumentException("El pago debe ser mayor a cero");
        }
        if (fecha == null) {
            throw new IllegalArgumentException("El pago necesita una fecha");
        }
    }

    public String getId() {
        return id;
    }

    public String getIdReservacion() {
        return idReservacion;
    }

    public BigDecimal getMonto() {
        return monto;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    @Override
    public String toString() {
        return (id == null ? "" : id + ": ") + "$" + monto + " (" + fecha + ")";
    }
}

