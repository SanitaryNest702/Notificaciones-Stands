package mx.filey.stands.bd;

import mx.filey.stands.excepciones.ErrorBaseDatos;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Prepara el esquema de la base de datos y carga los datos de ejemplo cuando
 * todavía no existen las tablas principales. También migra bases anteriores
 * agregando los campos de costo y descuento, además de la tabla pagos.
 */
public final class InicializadorBD {

    private static final String[] TABLAS_BASE = {"stands", "editoriales", "reservaciones"};

    private InicializadorBD() {
    }

    /**
     * Ejecuta el esquema de forma idempotente, aplica las migraciones necesarias
     * y carga los datos de demostración únicamente cuando faltaban tablas base.
     *
     * @return {@code true} si fue necesario crear tablas base o migrar el esquema.
     */
    public static boolean prepararSiHaceFalta(ConexionBD bd) {
        try (Connection conexion = bd.abrir()) {
            boolean faltabanTablasBase = !existenLasTablasBase(conexion);
            boolean faltabanColumnas = !tieneColumnasDePagos(conexion);
            ejecutarScript(conexion, "/bd/schema.sql");
            asegurarColumna(conexion, "costo_aplicable",
                "ALTER TABLE reservaciones ADD COLUMN costo_aplicable NUMERIC(10,2) NOT NULL DEFAULT 0");
            asegurarColumna(conexion, "descuento_asegurado",
                "ALTER TABLE reservaciones ADD COLUMN descuento_asegurado BOOLEAN NOT NULL DEFAULT FALSE");
            if (faltabanTablasBase) {
                ejecutarScript(conexion, "/bd/datos.sql");
            }
            actualizarCostosAnteriores(conexion);
            return faltabanTablasBase || faltabanColumnas;
        } catch (SQLException e) {
            throw new ErrorBaseDatos("No se pudieron preparar las tablas: " + e.getMessage(), e);
        }
    }

    private static boolean existenLasTablasBase(Connection conexion) {
        for (String tabla : TABLAS_BASE) {
            try (Statement consulta = conexion.createStatement();
                 ResultSet resultado = consulta.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
                resultado.next();
            } catch (SQLException e) {
                return false;
            }
        }
        return true;
    }

    private static boolean tieneColumnasDePagos(Connection conexion) {
        return existeColumna(conexion, "reservaciones", "costo_aplicable")
            && existeColumna(conexion, "reservaciones", "descuento_asegurado");
    }

    private static boolean existeColumna(Connection conexion, String tabla, String columna) {
        try (Statement consulta = conexion.createStatement();
             ResultSet resultado = consulta.executeQuery(
                 "SELECT " + columna + " FROM " + tabla + " WHERE 1 = 0")) {
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    private static void asegurarColumna(Connection conexion, String columna, String sql) throws SQLException {
        if (!existeColumna(conexion, "reservaciones", columna)) {
            try (Statement sentencia = conexion.createStatement()) {
                sentencia.execute(sql);
            }
        }
    }

    /** Asigna a las reservaciones antiguas el precio actual de su stand. */
    private static void actualizarCostosAnteriores(Connection conexion) throws SQLException {
        String sql = "UPDATE reservaciones SET costo_aplicable = "
            + "(SELECT precio FROM stands WHERE stands.id = reservaciones.stand_id) "
            + "WHERE costo_aplicable IS NULL OR costo_aplicable <= 0";
        try (Statement sentencia = conexion.createStatement()) {
            sentencia.executeUpdate(sql);
        }
    }

    private static void ejecutarScript(Connection conexion, String ruta) throws SQLException {
        boolean autoCommitOriginal = conexion.getAutoCommit();
        conexion.setAutoCommit(false);
        try (Statement sentencia = conexion.createStatement()) {
            for (String sql : separarSentencias(leerRecurso(ruta))) {
                sentencia.execute(sql);
            }
            conexion.commit();
        } catch (SQLException | RuntimeException e) {
            conexion.rollback();
            throw e;
        } finally {
            conexion.setAutoCommit(autoCommitOriginal);
        }
    }

    private static String leerRecurso(String ruta) {
        try (InputStream entrada = InicializadorBD.class.getResourceAsStream(ruta)) {
            if (entrada == null) {
                throw new ErrorBaseDatos("No se encontro el script " + ruta);
            }
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ErrorBaseDatos("No se pudo leer el script " + ruta, e);
        }
    }

    /** Quita los comentarios ("-- ...") y separa el script en sentencias por el punto y coma. */
    static List<String> separarSentencias(String script) {
        StringBuilder sinComentarios = new StringBuilder();
        for (String linea : script.split("\\R")) {
            if (!linea.trim().startsWith("--")) {
                sinComentarios.append(linea).append((char) 10);
            }
        }
        List<String> sentencias = new ArrayList<>();
        for (String parte : sinComentarios.toString().split(";")) {
            if (!parte.isBlank()) {
                sentencias.add(parte.trim());
            }
        }
        return sentencias;
    }
}

