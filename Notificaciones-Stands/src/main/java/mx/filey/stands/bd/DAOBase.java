package mx.filey.stands.bd;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import mx.filey.stands.excepciones.ErrorBaseDatos;

/**
 * Utilidades comunes de los DAOs: guardan la conexión configurada y resuelven
 * consultas de conteo (existencia y dependencias) para validar antes de escribir.
 */
abstract class DAOBase {

    protected final ConexionBD bd;

    protected DAOBase(ConexionBD bd) {
        if (bd == null) {
            throw new IllegalArgumentException("El DAO necesita una conexion a la base de datos");
        }
        this.bd = bd;
    }

    /** Cuenta las filas que devuelve una consulta {@code SELECT COUNT(*) ... WHERE x = ?}. */
    protected int contar(String sql, String parametro) {
        try (Connection conexion = bd.abrir();
             PreparedStatement consulta = conexion.prepareStatement(sql)) {
            consulta.setString(1, parametro);
            try (ResultSet rs = consulta.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            throw new ErrorBaseDatos("Error al consultar la base de datos: " + e.getMessage(), e);
        }
    }
}
