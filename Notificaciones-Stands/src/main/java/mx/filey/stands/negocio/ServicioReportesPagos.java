package mx.filey.stands.negocio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.Reservacion;

/**
 * Reportes de cumplimiento de pagos. Solo consulta: no modifica reservaciones ni pagos.
 *
 * <p>Camino de objetos de cada reporte:
 * {@code ServicioReservaciones.listarActivas()} -> {@link Reservacion} (costo, pagos, fecha limite)
 * -> {@link Reservacion#getEditorial()} para agrupar por editorial,
 * y {@link Reservacion#estaPagadaCompleta()} / {@link Reservacion#getSaldoPendiente()}
 * para decidir si la reservacion esta saldada o cuanto falta.
 * Una reservacion cancelada (por vencer sin cubrir el minimo) ya no cuenta: se liberó el stand.
 */
public class ServicioReportesPagos {

    /** Editorial con al menos una reservacion saldada; separa cuales de sus reservaciones lo estan. */
    public record EditorialSaldada(Editorial editorial,
                                   List<Reservacion> saldadas,
                                   List<Reservacion> conSaldoPendiente) {
    }

    /** Renglon del reporte de saldos: cuanto costo, cuanto pago y cuanto falta. */
    public record SaldoPendiente(Reservacion reservacion,
                                 BigDecimal costo,
                                 BigDecimal pagado,
                                 BigDecimal saldo,
                                 LocalDate fechaLimite,
                                 boolean enMora) {
    }

    private final ServicioReservaciones servicioReservaciones;
    private final Configuracion configuracion;
    private final Reloj reloj;

    public ServicioReportesPagos(ServicioReservaciones servicioReservaciones,
                                 Configuracion configuracion,
                                 Reloj reloj) {
        this.servicioReservaciones = servicioReservaciones;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    /**
     * Tarea 1: editoriales que ya cumplieron (tienen al menos una reservacion activa pagada al 100%).
     * Si la editorial tiene varias reservaciones, indica cual salio saldada y cual aun debe.
     */
    public List<EditorialSaldada> listarEditorialesSaldadas() {
        Map<String, List<Reservacion>> porEditorial = new LinkedHashMap<>();
        for (Reservacion r : servicioReservaciones.listarActivas()) {
            porEditorial.computeIfAbsent(r.getEditorial().getId(), k -> new ArrayList<>()).add(r);
        }
        List<EditorialSaldada> resultado = new ArrayList<>();
        for (List<Reservacion> reservaciones : porEditorial.values()) {
            List<Reservacion> saldadas = new ArrayList<>();
            List<Reservacion> pendientes = new ArrayList<>();
            for (Reservacion r : reservaciones) {
                (r.estaPagadaCompleta() ? saldadas : pendientes).add(r);
            }
            if (!saldadas.isEmpty()) {
                resultado.add(new EditorialSaldada(
                    reservaciones.get(0).getEditorial(), saldadas, pendientes));
            }
        }
        return resultado;
    }

    /**
     * Tarea 2: reservaciones activas con saldo por pagar (lo pagado y lo que falta).
     * La fecha limite es la vigencia de la reserva mientras el stand sigue Reservado;
     * una vez Ocupado, el plazo es la fecha maxima de pago del costo total.
     */
    public List<SaldoPendiente> listarSaldosPendientes() {
        LocalDate hoy = reloj.hoy();
        List<SaldoPendiente> resultado = new ArrayList<>();
        for (Reservacion r : servicioReservaciones.listarActivas()) {
            if (r.estaPagadaCompleta()) {
                continue;
            }
            boolean ocupado = r.getStand().getEstado() == mx.filey.stands.datos.EstadoStand.OCUPADO;
            LocalDate limite = ocupado ? configuracion.getFechaMaximaPago() : r.getFechaVigencia();
            resultado.add(new SaldoPendiente(r, r.getCostoAplicable(), r.getMontoPagado(),
                r.getSaldoPendiente(), limite, hoy.isAfter(limite)));
        }
        return resultado;
    }
}
