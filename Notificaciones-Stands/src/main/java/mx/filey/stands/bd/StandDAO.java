package mx.filey.stands.bd;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import mx.filey.stands.datos.EstadoStand;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.datos.Stand;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.IntegridadReferencialException;
import mx.filey.stands.excepciones.RegistroDuplicadoException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/** CRUD de la tabla {@code stands}. */
public class StandDAO extends DAOBase implements Repositorio<Stand> {

    private static final String COLUMNAS = "id, metros_cuadrados, precio, estado";

    public StandDAO(ConexionBD bd) {
        super(bd);
    }

    @Override
    public void guardar(Stand stand) {
        if (existe(stand.getId())) {
            throw new RegistroDuplicadoException("un stand", stand.getId());
        }
        String sql = "INSERT INTO stands (" + COLUMNAS + ") VALUES (?, ?, ?, ?)";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, stand.getId());
            pstmt.setDouble(2, stand.getMetrosCuadrados());
            pstmt.setBigDecimal(3, stand.getPrecio());
            pstmt.setString(4, stand.getEstado().name());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al insertar el stand " + stand.getId(), e);
        }
    }

    @Override
    public Optional<Stand> buscarPorId(String id) {
        String sql = "SELECT " + COLUMNAS + " FROM stands WHERE id = ?";
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql, id)) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al buscar stand por ID: " + id, e);
        }
    }

    @Override
    public List<Stand> listar() {
        String sql = "SELECT " + COLUMNAS + " FROM stands ORDER BY id";
        List<Stand> stands = new ArrayList<>();
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql)) {
            while (rs.next()) {
                stands.add(leer(rs));
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al obtener todos los stands", e);
        }
        return stands;
    }

    @Override
    public void actualizar(Stand stand) {
        String sql = "UPDATE stands SET metros_cuadrados = ?, precio = ?, estado = ? WHERE id = ?";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setDouble(1, stand.getMetrosCuadrados());
            pstmt.setBigDecimal(2, stand.getPrecio());
            pstmt.setString(3, stand.getEstado().name());
            pstmt.setString(4, stand.getId());
            if (pstmt.executeUpdate() == 0) {
                throw new RegistroNoEncontradoException("un stand", stand.getId());
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al actualizar el stand " + stand.getId(), e);
        }
    }

    @Override
    public void eliminar(String id) {
        if (!existe(id)) {
            throw new RegistroNoEncontradoException("un stand", id);
        }
        int reservaciones = contar("SELECT COUNT(*) FROM reservaciones WHERE stand_id = ?", id);
        if (reservaciones > 0) {
            throw new IntegridadReferencialException(
                "No se puede eliminar el stand " + id + ": tiene " + reservaciones + " reservacion(es)");
        }
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement("DELETE FROM stands WHERE id = ?")) {
            pstmt.setString(1, id);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al eliminar el stand " + id, e);
        }
    }

    private boolean existe(String id) {
        return contar("SELECT COUNT(*) FROM stands WHERE id = ?", id) > 0;
    }

    /** Reconstruye el stand con el estado guardado, sin validar transiciones. */
    private Stand leer(ResultSet rs) throws SQLException {
        return new Stand(
            rs.getString("id"),
            rs.getDouble("metros_cuadrados"),
            rs.getBigDecimal("precio"),
            EstadoStand.valueOf(rs.getString("estado")));
    }
}
