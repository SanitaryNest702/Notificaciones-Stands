package mx.filey.stands.bd;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.datos.Reservacion;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.IntegridadReferencialException;
import mx.filey.stands.excepciones.RegistroDuplicadoException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/**
 * CRUD de la tabla {@code reservaciones}. Al leer una reservación también recupera
 * su historial de pagos desde {@link PagoDAO}.
 */
public class ReservacionDAO extends DAOBase implements Repositorio<Reservacion> {

    private static final String COLUMNAS =
        "id, stand_id, editorial_id, fecha_reserva, fecha_vigencia, activa, "
        + "costo_aplicable, descuento_asegurado";

    private final StandDAO standDAO;
    private final EditorialDAO editorialDAO;
    private final PagoDAO pagoDAO;

    public ReservacionDAO(ConexionBD bd) {
        super(bd);
        this.standDAO = new StandDAO(bd);
        this.editorialDAO = new EditorialDAO(bd);
        this.pagoDAO = new PagoDAO(bd);
    }

    @Override
    public void guardar(Reservacion reservacion) {
        if (existe(reservacion.getId())) {
            throw new RegistroDuplicadoException("una reservacion", reservacion.getId());
        }
        exigirReferencias(reservacion);
        String sql = "INSERT INTO reservaciones (" + COLUMNAS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, reservacion.getId());
            pstmt.setString(2, reservacion.getStand().getId());
            pstmt.setString(3, reservacion.getEditorial().getId());
            pstmt.setObject(4, reservacion.getFechaReserva());
            pstmt.setObject(5, reservacion.getFechaVigencia());
            pstmt.setBoolean(6, reservacion.isActiva());
            pstmt.setBigDecimal(7, reservacion.getCostoAplicable());
            pstmt.setBoolean(8, reservacion.isDescuentoAsegurado());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al insertar la reservacion " + reservacion.getId(), e);
        }
    }

    @Override
    public Optional<Reservacion> buscarPorId(String id) {
        String sql = "SELECT " + COLUMNAS + " FROM reservaciones WHERE id = ?";
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql, id)) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al buscar reservacion por ID: " + id, e);
        }
    }

    @Override
    public List<Reservacion> listar() {
        String sql = "SELECT " + COLUMNAS + " FROM reservaciones ORDER BY id";
        List<Reservacion> reservaciones = new ArrayList<>();
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql)) {
            while (rs.next()) {
                reservaciones.add(leer(rs));
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al obtener todas las reservaciones", e);
        }
        return reservaciones;
    }

    @Override
    public void actualizar(Reservacion reservacion) {
        exigirReferencias(reservacion);
        String sql = "UPDATE reservaciones SET stand_id = ?, editorial_id = ?, fecha_reserva = ?, "
            + "fecha_vigencia = ?, activa = ?, costo_aplicable = ?, descuento_asegurado = ? WHERE id = ?";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, reservacion.getStand().getId());
            pstmt.setString(2, reservacion.getEditorial().getId());
            pstmt.setObject(3, reservacion.getFechaReserva());
            pstmt.setObject(4, reservacion.getFechaVigencia());
            pstmt.setBoolean(5, reservacion.isActiva());
            pstmt.setBigDecimal(6, reservacion.getCostoAplicable());
            pstmt.setBoolean(7, reservacion.isDescuentoAsegurado());
            pstmt.setString(8, reservacion.getId());
            if (pstmt.executeUpdate() == 0) {
                throw new RegistroNoEncontradoException("una reservacion", reservacion.getId());
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al actualizar la reservacion " + reservacion.getId(), e);
        }
    }

    @Override
    public void eliminar(String id) {
        if (!existe(id)) {
            throw new RegistroNoEncontradoException("una reservacion", id);
        }
        int pagos = contar("SELECT COUNT(*) FROM pagos WHERE reservacion_id = ?", id);
        if (pagos > 0) {
            throw new IntegridadReferencialException(
                "No se puede eliminar la reservacion " + id + ": tiene " + pagos + " pago(s) registrado(s)");
        }
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement("DELETE FROM reservaciones WHERE id = ?")) {
            pstmt.setString(1, id);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al eliminar la reservacion " + id, e);
        }
    }

    private boolean existe(String id) {
        return contar("SELECT COUNT(*) FROM reservaciones WHERE id = ?", id) > 0;
    }

    /** Verifica que el stand y la editorial existan, para no depender de la llave foránea del motor. */
    private void exigirReferencias(Reservacion reservacion) {
        String idStand = reservacion.getStand().getId();
        String idEditorial = reservacion.getEditorial().getId();
        if (standDAO.buscarPorId(idStand).isEmpty()) {
            throw new RegistroNoEncontradoException("un stand", idStand);
        }
        if (editorialDAO.buscarPorId(idEditorial).isEmpty()) {
            throw new RegistroNoEncontradoException("una editorial", idEditorial);
        }
    }

    private Reservacion leer(ResultSet rs) throws SQLException {
        Editorial editorial = editorialDAO.buscarPorId(rs.getString("editorial_id"))
            .orElseThrow(() -> new RegistroNoEncontradoException("una editorial", leerSeguro(rs, "editorial_id")));
        Stand stand = standDAO.buscarPorId(rs.getString("stand_id"))
            .orElseThrow(() -> new RegistroNoEncontradoException("un stand", leerSeguro(rs, "stand_id")));
        Reservacion reservacion = new Reservacion(
            rs.getString("id"),
            stand,
            editorial,
            fecha(rs, "fecha_reserva"),
            fecha(rs, "fecha_vigencia"));
        if (!rs.getBoolean("activa")) {
            reservacion.cancelar();
        }
        reservacion.restaurarCostoAplicable(rs.getBigDecimal("costo_aplicable"),
            rs.getBoolean("descuento_asegurado"));
        for (mx.filey.stands.datos.Pago pago : pagoDAO.listarPorReservacion(reservacion.getId())) {
            reservacion.registrarPago(pago);
        }
        return reservacion;
    }

    /**
     * Lee una fecha como texto ISO (AAAA-MM-DD). Así funciona igual en PostgreSQL y en SQLite,
     * que guarda las fechas como texto y no siempre las interpreta con {@code getDate}.
     */
    private static LocalDate fecha(ResultSet rs, String columna) throws SQLException {
        return LocalDate.parse(rs.getString(columna).substring(0, 10));
    }

    private static String leerSeguro(ResultSet rs, String columna) {
        try {
            return rs.getString(columna);
        } catch (SQLException e) {
            return "?";
        }
    }
}
