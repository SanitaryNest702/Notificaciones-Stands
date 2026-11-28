package mx.filey.stands.bd;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import mx.filey.stands.datos.Pago;
import mx.filey.stands.datos.RepositorioPagos;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.NegocioException;
import mx.filey.stands.excepciones.RegistroDuplicadoException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/** CRUD y consultas de la tabla {@code pagos}. */
public class PagoDAO extends DAOBase implements RepositorioPagos {

    private static final String COLUMNAS = "id, reservacion_id, monto, fecha";

    public PagoDAO(ConexionBD bd) {
        super(bd);
    }

    @Override
    public void guardar(Pago pago) {
        if (pago.getIdReservacion() == null || pago.getIdReservacion().isBlank()) {
            throw new NegocioException("El pago debe estar asociado a una reservacion");
        }
        exigirReservacion(pago.getIdReservacion());
        if (existe(pago.getId())) {
            throw new RegistroDuplicadoException("un pago", pago.getId());
        }
        String sql = "INSERT INTO pagos (" + COLUMNAS + ") VALUES (?, ?, ?, ?)";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, pago.getId());
            pstmt.setString(2, pago.getIdReservacion());
            pstmt.setBigDecimal(3, pago.getMonto());
            pstmt.setObject(4, pago.getFecha());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al registrar el pago " + pago.getId(), e);
        }
    }

    @Override
    public Optional<Pago> buscarPorId(String id) {
        String sql = "SELECT " + COLUMNAS + " FROM pagos WHERE id = ?";
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql, id)) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al buscar el pago " + id, e);
        }
    }

    @Override
    public List<Pago> listar() {
        String sql = "SELECT " + COLUMNAS + " FROM pagos ORDER BY fecha, id";
        return consultar(sql);
    }

    @Override
    public List<Pago> listarPorReservacion(String idReservacion) {
        String sql = "SELECT " + COLUMNAS + " FROM pagos WHERE reservacion_id = ? ORDER BY fecha, id";
        return consultar(sql, idReservacion);
    }

    /** Devuelve los pagos cuyo día pertenece al mes indicado. */
    @Override
    public List<Pago> listarPorMes(YearMonth mes) {
        if (mes == null) {
            throw new NegocioException("Debe indicar el mes que desea consultar");
        }
        LocalDate inicio = mes.atDay(1);
        LocalDate fin = mes.plusMonths(1).atDay(1);
        String sql = "SELECT " + COLUMNAS + " FROM pagos WHERE fecha >= ? AND fecha < ? ORDER BY fecha, id";
        List<Pago> pagos = new ArrayList<>();
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setObject(1, inicio);
            pstmt.setObject(2, fin);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) pagos.add(leer(rs));
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al consultar los pagos del mes " + mes, e);
        }
        return pagos;
    }

    @Override
    public void actualizar(Pago pago) {
        if (pago.getIdReservacion() == null || pago.getIdReservacion().isBlank()) {
            throw new NegocioException("El pago debe estar asociado a una reservacion");
        }
        exigirReservacion(pago.getIdReservacion());
        String sql = "UPDATE pagos SET reservacion_id = ?, monto = ?, fecha = ? WHERE id = ?";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, pago.getIdReservacion());
            pstmt.setBigDecimal(2, pago.getMonto());
            pstmt.setObject(3, pago.getFecha());
            pstmt.setString(4, pago.getId());
            if (pstmt.executeUpdate() == 0) {
                throw new RegistroNoEncontradoException("un pago", pago.getId());
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al actualizar el pago " + pago.getId(), e);
        }
    }

    @Override
    public void eliminar(String id) {
        if (!existe(id)) {
            throw new RegistroNoEncontradoException("un pago", id);
        }
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement("DELETE FROM pagos WHERE id = ?")) {
            pstmt.setString(1, id);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al eliminar el pago " + id, e);
        }
    }

    private List<Pago> consultar(String sql, String... parametros) {
        List<Pago> pagos = new ArrayList<>();
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) pstmt.setString(i + 1, parametros[i]);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) pagos.add(leer(rs));
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al consultar los pagos", e);
        }
        return pagos;
    }

    /** Verifica que la reservación exista, para no depender de la llave foránea del motor. */
    private void exigirReservacion(String idReservacion) {
        if (contar("SELECT COUNT(*) FROM reservaciones WHERE id = ?", idReservacion) == 0) {
            throw new RegistroNoEncontradoException("una reservacion", idReservacion);
        }
    }

    private boolean existe(String id) {
        return contar("SELECT COUNT(*) FROM pagos WHERE id = ?", id) > 0;
    }

    private Pago leer(ResultSet rs) throws SQLException {
        return new Pago(rs.getString("id"), rs.getString("reservacion_id"),
            rs.getBigDecimal("monto"), LocalDate.parse(rs.getString("fecha").substring(0, 10)));
    }
}

