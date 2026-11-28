package mx.filey.stands.negocio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import mx.filey.stands.configuracion.Configuracion;
import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Pago;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.datos.RepositorioPagos;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.NegocioException;

/**
 * Flujo de venta: reservar un stand, registrar pagos, pasar a Ocupado
 * y liberar las reservas que vencen.
 */
public class ServicioReservaciones {
    private final ServicioStands servicioStands;
    private final Repositorio<Editorial> editoriales;
    private final Repositorio<Reservacion> reservaciones;
    private final CalculadoraPrecios calculadora;
    private final Configuracion configuracion;
    private final Reloj reloj;
    private final RepositorioPagos pagos;

    public ServicioReservaciones(ServicioStands servicioStands,
                                 Repositorio<Editorial> editoriales,
                                 Repositorio<Reservacion> reservaciones,
                                 CalculadoraPrecios calculadora,
                                 Configuracion configuracion,
                                 Reloj reloj) {
        this(servicioStands, editoriales, reservaciones, calculadora, configuracion, reloj, null);
    }

    /** Constructor con pagos persistentes (base de datos); el de seis parámetros conserva el modo en memoria. */
    public ServicioReservaciones(ServicioStands servicioStands,
                                 Repositorio<Editorial> editoriales,
                                 Repositorio<Reservacion> reservaciones,
                                 CalculadoraPrecios calculadora,
                                 Configuracion configuracion,
                                 Reloj reloj,
                                 RepositorioPagos pagos) {
        this.servicioStands = servicioStands;
        this.editoriales = editoriales;
        this.reservaciones = reservaciones;
        this.calculadora = calculadora;
        this.configuracion = configuracion;
        this.reloj = reloj;
        this.pagos = pagos;
    }

    /** Una editorial aparta un stand disponible para pagar después. */
    public Reservacion reservar(String idStand, String idEditorial) {
        Stand stand = servicioStands.obtener(idStand);
        if (stand.getEstado() != EstadoStand.DISPONIBLE) {
            throw new NegocioException(
                "El stand " + idStand + " no esta disponible (estado: " + stand.getEstado() + ")");
        }
        return crearReservacion(idStand, idEditorial);
    }

    /**
     * Pasa el stand a Reservado (desde Disponible o Bloqueado) y crea la reservación.
     * Es de paquete porque también la usa {@link ServicioTransferencias}.
     */
    Reservacion crearReservacion(String idStand, String idEditorial) {
        Editorial editorial = editoriales.buscarPorId(idEditorial)
            .orElseThrow(() -> new NegocioException("No existe la editorial " + idEditorial));
        Stand stand = servicioStands.obtener(idStand);

        LocalDate hoy = reloj.hoy();
        Reservacion reservacion = new Reservacion(
            siguienteIdReservacion(), stand, editorial, hoy,
            hoy.plusDays(configuracion.getDiasVigenciaReserva()));
        reservaciones.guardar(reservacion);
        try {
            servicioStands.cambiarEstado(idStand, EstadoStand.RESERVADO);
        } catch (RuntimeException e) {
            // No dejar una reservación huérfana si el stand no pudo pasar a Reservado.
            reservaciones.eliminar(reservacion.getId());
            throw e;
        }
        return reservacion;
    }

    /**
     * Calcula el siguiente identificador (R-n) a partir del mayor que existe.
     * Contar las reservaciones repetiría ids después de eliminar alguna.
     */
    private String siguienteIdReservacion() {
        int mayor = 0;
        for (Reservacion r : reservaciones.listar()) {
            String id = r.getId();
            if (id.startsWith("R-")) {
                try {
                    mayor = Math.max(mayor, Integer.parseInt(id.substring(2)));
                } catch (NumberFormatException ignorado) {
                    // Un id con otro formato no afecta la numeración.
                }
            }
        }
        return "R-" + (mayor + 1);
    }

    /**
     * Registra un pago. El primer pago define si hay descuento por pronto pago.
     * Si los pagos cubren el porcentaje mínimo, el stand pasa a Ocupado.
     */
    public Reservacion registrarPago(String idReservacion, BigDecimal monto) {
        if (monto == null || monto.signum() <= 0) {
            throw new NegocioException("El pago debe ser mayor a cero");
        }
        Reservacion reservacion = obtener(idReservacion);
        Stand stand = reservacion.getStand();
        LocalDate hoy = reloj.hoy();

        if (!reservacion.isActiva()) {
            throw new NegocioException("La reservacion " + idReservacion + " ya no esta activa");
        }
        if (stand.getEstado() == EstadoStand.RESERVADO && hoy.isAfter(reservacion.getFechaVigencia())) {
            throw new NegocioException("La reserva vencio el " + reservacion.getFechaVigencia());
        }
        // El primer pago define el costo: con descuento si llega a tiempo.
        boolean aplicaDescuento = reservacion.getMontoPagado().signum() == 0
            && calculadora.tieneDescuento(hoy);
        BigDecimal costo = aplicaDescuento
            ? calculadora.costoAplicable(stand.getPrecio(), hoy)
            : reservacion.getCostoAplicable();
        BigDecimal saldo = costo.subtract(reservacion.getMontoPagado());

        if (monto.compareTo(saldo) > 0) {
            throw new NegocioException("El pago excede el saldo pendiente ($" + saldo + ")");
        }

        if (aplicaDescuento) {
            reservacion.asegurarDescuento(costo);
        }
        Pago pago = new Pago(siguienteIdPago(), idReservacion, monto, hoy);
        reservacion.registrarPago(pago);
        if (pagos != null) {
            if (aplicaDescuento) {
                reservaciones.actualizar(reservacion);
            }
            pagos.guardar(pago);
        }

        if (stand.getEstado() == EstadoStand.RESERVADO
                && reservacion.haCubiertoAlMenos(configuracion.getPorcentajeMinimoOcupacion())) {
            servicioStands.cambiarEstado(stand.getId(), EstadoStand.OCUPADO);
        }
        return reservacion;
    }

    /** Consulta todos los abonos registrados durante un mes calendario. */
    public List<Pago> listarPagosPorMes(YearMonth mes) {
        exigirPagos();
        return pagos.listarPorMes(mes);
    }

    /** Consulta el historial de pagos de una reservación. */
    public List<Pago> listarPagosPorReservacion(String idReservacion) {
        exigirPagos();
        obtener(idReservacion);
        return pagos.listarPorReservacion(idReservacion);
    }

    /** Modifica monto y fecha de un pago sin permitir que el total exceda el costo acordado. */
    public Pago actualizarPago(String idPago, BigDecimal nuevoMonto, LocalDate nuevaFecha) {
        exigirPagos();
        if (nuevoMonto == null || nuevoMonto.signum() <= 0 || nuevaFecha == null) {
            throw new NegocioException("El monto debe ser mayor a cero y la fecha es obligatoria");
        }
        Pago anterior = pagos.buscarPorId(idPago)
            .orElseThrow(() -> new NegocioException("No existe el pago " + idPago));
        Reservacion reservacion = obtener(anterior.getIdReservacion());
        if (!reservacion.isActiva()) {
            throw new NegocioException("La reservacion " + reservacion.getId()
                + " esta cancelada: sus pagos ya no se pueden modificar");
        }
        BigDecimal totalNuevo = reservacion.getMontoPagado()
            .subtract(anterior.getMonto()).add(nuevoMonto);
        if (totalNuevo.compareTo(reservacion.getCostoAplicable()) > 0) {
            throw new NegocioException("El pago excede el saldo disponible de la reservacion");
        }
        Pago actualizado = new Pago(idPago, anterior.getIdReservacion(), nuevoMonto, nuevaFecha);
        exigirMinimoSiOcupado(reservacion, totalNuevo);
        reservacion.reemplazarPago(actualizado);
        pagos.actualizar(actualizado);
        ocuparSiCubreMinimo(reservacion);
        return actualizado;
    }

    /**
     * Elimina un abono. Si el stand ya está Ocupado (estado final) no se permite dejar
     * la reservación por debajo del porcentaje mínimo pagado.
     */
    public void eliminarPago(String idPago) {
        exigirPagos();
        Pago pago = pagos.buscarPorId(idPago)
            .orElseThrow(() -> new NegocioException("No existe el pago " + idPago));
        Reservacion reservacion = obtener(pago.getIdReservacion());
        if (reservacion.isActiva()) {
            exigirMinimoSiOcupado(reservacion, reservacion.getMontoPagado().subtract(pago.getMonto()));
        }
        reservacion.eliminarPago(idPago);
        pagos.eliminar(idPago);
        ocuparSiCubreMinimo(reservacion);
    }

    /** Ocupado es un estado final: un cambio de pagos no puede dejarlo sin el mínimo pagado. */
    private void exigirMinimoSiOcupado(Reservacion reservacion, BigDecimal totalResultante) {
        if (reservacion.getStand().getEstado() != EstadoStand.OCUPADO) {
            return;
        }
        BigDecimal minimo = reservacion.getCostoAplicable()
            .multiply(BigDecimal.valueOf(configuracion.getPorcentajeMinimoOcupacion()))
            .divide(BigDecimal.valueOf(100));
        if (totalResultante.compareTo(minimo) < 0) {
            throw new NegocioException("El stand " + reservacion.getStand().getId()
                + " ya esta ocupado: los pagos no pueden quedar por debajo del minimo ($" + minimo + ")");
        }
    }

    /** Pasa el stand a Ocupado cuando los pagos alcanzan el porcentaje mínimo (nunca lo regresa). */
    private void ocuparSiCubreMinimo(Reservacion reservacion) {
        Stand stand = reservacion.getStand();
        if (reservacion.isActiva() && stand.getEstado() == EstadoStand.RESERVADO
                && reservacion.haCubiertoAlMenos(configuracion.getPorcentajeMinimoOcupacion())) {
            servicioStands.cambiarEstado(stand.getId(), EstadoStand.OCUPADO);
        }
    }

    /** Folio corto y legible: PAG-0001, PAG-0002... Toma el mayor existente y suma uno (no se repite al borrar). */
    private String siguienteIdPago() {
        List<Pago> existentes = new ArrayList<>();
        if (pagos != null) {
            existentes.addAll(pagos.listar());
        } else {
            for (Reservacion r : reservaciones.listar()) {
                existentes.addAll(r.getPagos());
            }
        }
        int mayor = 0;
        for (Pago p : existentes) {
            String id = p.getId();
            if (id != null && id.matches("PAG-\\d+")) {
                mayor = Math.max(mayor, Integer.parseInt(id.substring(4)));
            }
        }
        return String.format("PAG-%04d", mayor + 1);
    }

    private void exigirPagos() {
        if (pagos == null) {
            throw new NegocioException("La gestion de pagos persistentes requiere la conexion JDBC");
        }
    }

    /**
     * Cancela las reservas vencidas que no alcanzaron el porcentaje mínimo
     * y devuelve sus stands a Disponible.
     */
    public List<Reservacion> liberarReservasVencidas() {
        LocalDate hoy = reloj.hoy();
        List<Reservacion> liberadas = new ArrayList<>();
        for (Reservacion r : reservaciones.listar()) {
            boolean vencida = r.isActiva()
                && r.getStand().getEstado() == EstadoStand.RESERVADO
                && hoy.isAfter(r.getFechaVigencia());
            if (vencida) {
                r.cancelar();
                reservaciones.actualizar(r);
                servicioStands.cambiarEstado(r.getStand().getId(), EstadoStand.DISPONIBLE);
                liberadas.add(r);
            }
        }
        return liberadas;
    }

    /** Update: cancela una reservación activa y devuelve su stand a Disponible si estaba Reservado. */
    public Reservacion cancelar(String id) {
        Reservacion r = obtener(id);
        if (!r.isActiva()) {
            throw new NegocioException("La reservacion " + id + " ya esta cancelada");
        }
        if (r.getStand().getEstado() == EstadoStand.OCUPADO) {
            throw new NegocioException(
                "No se puede cancelar la reservacion " + id + ": su stand ya esta ocupado");
        }
        r.cancelar();
        reservaciones.actualizar(r);
        if (r.getStand().getEstado() == EstadoStand.RESERVADO) {
            servicioStands.cambiarEstado(r.getStand().getId(), EstadoStand.DISPONIBLE);
        }
        return r;
    }

    /** Delete: elimina una reservación que ya está cancelada. */
    public void eliminar(String id) {
        if (obtener(id).isActiva()) {
            throw new NegocioException("Cancela la reservacion " + id + " antes de eliminarla");
        }
        reservaciones.eliminar(id);
    }

    public Reservacion obtener(String id) {
        return reservaciones.buscarPorId(id)
            .orElseThrow(() -> new NegocioException("No existe la reservacion " + id));
    }

    /** Read: todas las reservaciones, activas o canceladas. */
    public List<Reservacion> listar() {
        return reservaciones.listar();
    }

    public List<Reservacion> listarActivas() {
        List<Reservacion> activas = new ArrayList<>();
        for (Reservacion r : reservaciones.listar()) {
            if (r.isActiva()) {
                activas.add(r);
            }
        }
        return activas;
    }
}
