package mx.filey.stands.datos;

import java.time.YearMonth;
import java.util.List;

/**
 * Repositorio de pagos: el CRUD común más las consultas propias de los abonos.
 * La capa de negocio depende de esta interfaz y no de la base de datos concreta.
 */
public interface RepositorioPagos extends Repositorio<Pago> {

    /** Pagos de una reservación, del más antiguo al más reciente. */
    List<Pago> listarPorReservacion(String idReservacion);

    /** Pagos hechos durante un mes calendario. */
    List<Pago> listarPorMes(YearMonth mes);
}
