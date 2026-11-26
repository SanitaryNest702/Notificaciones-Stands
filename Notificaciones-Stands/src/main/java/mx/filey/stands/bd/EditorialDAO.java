package mx.filey.stands.bd;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import mx.filey.stands.datos.Editorial;
import mx.filey.stands.datos.Repositorio;
import mx.filey.stands.excepciones.ErrorBaseDatos;
import mx.filey.stands.excepciones.IntegridadReferencialException;
import mx.filey.stands.excepciones.RegistroDuplicadoException;
import mx.filey.stands.excepciones.RegistroNoEncontradoException;

/** CRUD de la tabla {@code editoriales}. */
public class EditorialDAO extends DAOBase implements Repositorio<Editorial> {

    public EditorialDAO(ConexionBD bd) {
        super(bd);
    }

    @Override
    public void guardar(Editorial editorial) {
        if (existe(editorial.getId())) {
            throw new RegistroDuplicadoException("una editorial", editorial.getId());
        }
        String sql = "INSERT INTO editoriales (id, nombre, correo) VALUES (?, ?, ?)";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, editorial.getId());
            pstmt.setString(2, editorial.getNombre());
            pstmt.setString(3, editorial.getCorreo());
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al insertar la editorial " + editorial.getId(), e);
        }
    }

    @Override
    public Optional<Editorial> buscarPorId(String id) {
        String sql = "SELECT id, nombre, correo FROM editoriales WHERE id = ?";
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql, id)) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al buscar editorial por ID: " + id, e);
        }
    }

    @Override
    public List<Editorial> listar() {
        String sql = "SELECT id, nombre, correo FROM editoriales ORDER BY id";
        List<Editorial> editoriales = new ArrayList<>();
        try (Connection conexion = bd.abrir();
             ReadQuery lector = new ReadQuery(conexion);
             ResultSet rs = lector.ejecutarConsulta(sql)) {
            while (rs.next()) {
                editoriales.add(leer(rs));
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al obtener todas las editoriales", e);
        }
        return editoriales;
    }

    @Override
    public void actualizar(Editorial editorial) {
        String sql = "UPDATE editoriales SET nombre = ?, correo = ? WHERE id = ?";
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement(sql)) {
            pstmt.setString(1, editorial.getNombre());
            pstmt.setString(2, editorial.getCorreo());
            pstmt.setString(3, editorial.getId());
            if (pstmt.executeUpdate() == 0) {
                throw new RegistroNoEncontradoException("una editorial", editorial.getId());
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al actualizar la editorial " + editorial.getId(), e);
        }
    }

    @Override
    public void eliminar(String id) {
        if (!existe(id)) {
            throw new RegistroNoEncontradoException("una editorial", id);
        }
        int reservaciones = contar("SELECT COUNT(*) FROM reservaciones WHERE editorial_id = ?", id);
        if (reservaciones > 0) {
            throw new IntegridadReferencialException(
                "No se puede eliminar la editorial " + id + ": tiene " + reservaciones + " reservacion(es)");
        }
        try (Connection conexion = bd.abrir();
             PreparedStatement pstmt = conexion.prepareStatement("DELETE FROM editoriales WHERE id = ?")) {
            pstmt.setString(1, id);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al eliminar la editorial " + id, e);
        }
    }

    private boolean existe(String id) {
        return contar("SELECT COUNT(*) FROM editoriales WHERE id = ?", id) > 0;
    }

    private Editorial leer(ResultSet rs) throws SQLException {
        return new Editorial(rs.getString("id"), rs.getString("nombre"), rs.getString("correo"));
    }
}
