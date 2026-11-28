package mx.filey.stands.bd;

import mx.filey.stands.excepciones.ErrorBaseDatos;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class ConexionBD {

    public static final String URL_RESPALDO = "jdbc:sqlite:stands.db";
    private static final String ARCHIVO_PROPIEDADES = "bd.properties";

    private final String url;
    private final String usuario;
    private final String password;
    /** De dónde salió la configuración (variables de entorno, un archivo o el respaldo local). */
    private final String origen;
    private final boolean respaldoSinConfiguracion;

    public ConexionBD(String url, String usuario, String password) {
        this(url, usuario, password, "valores indicados en el codigo", false);
    }

    private ConexionBD(String url, String usuario, String password,
                       String origen, boolean respaldoSinConfiguracion) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("La URL de la base de datos no puede estar vacia");
        }
        this.url = url;
        this.usuario = usuario;
        this.password = password;
        this.origen = origen;
        this.respaldoSinConfiguracion = respaldoSinConfiguracion;
    }

    public static ConexionBD cargar() {
        String url = limpio(System.getenv("DB_URL"));
        String usuario = limpio(System.getenv("DB_USUARIO"));
        String password = limpio(System.getenv("DB_PASSWORD"));
        String origen = "variables de entorno (DB_URL)";

        if (url == null) {
            Path archivoEncontrado = buscarArchivoPropiedades();
            if (archivoEncontrado != null) {
                Properties archivo = leerArchivo(archivoEncontrado);
                url = limpio(archivo.getProperty("url"));
                usuario = limpio(archivo.getProperty("usuario"));
                password = limpio(archivo.getProperty("password"));
                origen = "archivo " + archivoEncontrado;
                if (url == null) {
                    throw new ErrorBaseDatos("El archivo " + archivoEncontrado
                        + " existe pero no tiene la linea 'url=...'");
                }
            }
        }
        if (url == null) {
            String carpeta = Path.of("").toAbsolutePath().toString();
            return new ConexionBD(URL_RESPALDO, null, null,
                "NO SE ENCONTRO bd.properties (se busco en " + carpeta + " y en su carpeta superior)", true);
        }
        ConexionBD conexion = desdeValores(url, usuario, password);
        return new ConexionBD(conexion.url, conexion.usuario, conexion.password, origen, false);
    }

    /** Busca bd.properties en la carpeta de trabajo y, si no está, en la carpeta de arriba. */
    private static Path buscarArchivoPropiedades() {
        Path carpeta = Path.of("").toAbsolutePath();
        for (int nivel = 0; nivel < 2 && carpeta != null; nivel++) {
            Path candidato = carpeta.resolve(ARCHIVO_PROPIEDADES);
            if (Files.isRegularFile(candidato)) {
                return candidato;
            }
            carpeta = carpeta.getParent();
        }
        return null;
    }

    public static ConexionBD desdeValores(String url, String usuario, String password) {
        if (url.startsWith("postgresql://") || url.startsWith("postgres://")) {
            return convertirUrlPostgres(url, usuario, password);
        }
        return new ConexionBD(url, usuario, password);
    }

    private static ConexionBD convertirUrlPostgres(String original, String usuario, String password) {
        URI uri;
        try {
            uri = new URI(original);
        } catch (URISyntaxException e) {
            throw new ErrorBaseDatos("La URL de la base de datos no es valida", e);
        }
        String user = usuario;
        String clave = password;
        if (uri.getUserInfo() != null) {
            String[] partes = uri.getUserInfo().split(":", 2);
            if (user == null) {
                user = partes[0];
            }
            if (clave == null && partes.length > 1) {
                clave = partes[1];
            }
        }
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) {
            jdbc.append(':').append(uri.getPort());
        }
        jdbc.append(uri.getPath() == null ? "" : uri.getPath());
        String consulta = quitarParametro(uri.getRawQuery(), "channel_binding");
        if (consulta != null && !consulta.isEmpty()) {
            jdbc.append('?').append(consulta);
        }
        return new ConexionBD(jdbc.toString(), user, clave);
    }

    private static String quitarParametro(String consulta, String nombre) {
        if (consulta == null) {
            return null;
        }
        StringBuilder resultado = new StringBuilder();
        for (String parametro : consulta.split("&")) {
            if (parametro.startsWith(nombre + "=")) {
                continue;
            }
            if (resultado.length() > 0) {
                resultado.append('&');
            }
            resultado.append(parametro);
        }
        return resultado.toString();
    }

    private static Properties leerArchivo(Path ruta) {
        Properties propiedades = new Properties();
        if (Files.exists(ruta)) {
            try (InputStream entrada = Files.newInputStream(ruta)) {
                propiedades.load(entrada);
            } catch (IOException e) {
                throw new ErrorBaseDatos("No se pudo leer " + ARCHIVO_PROPIEDADES, e);
            }
        }
        return propiedades;
    }

    private static String limpio(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }

    public Connection abrir() {
        try {
            if (usuario == null) {
                return DriverManager.getConnection(url);
            }
            return DriverManager.getConnection(url, usuario, password);
        } catch (SQLException e) {
            throw new ErrorBaseDatos("No se pudo conectar a " + getUrlSegura() + ": " + e.getMessage(), e);
        }
    }

    String getUsuario() { return usuario; }
    String getPassword() { return password; }

    /** Texto que explica de dónde se tomó la configuración de la conexión. */
    public String getOrigen() {
        return origen;
    }

    /** {@code true} si no había configuración y se usa el SQLite local por omisión. */
    public boolean esRespaldoSinConfiguracion() {
        return respaldoSinConfiguracion;
    }

    public boolean esSQLite() {
        return url.startsWith("jdbc:sqlite:");
    }

    public String getDescripcion() {
        if (esSQLite()) {
            return "SQLite (archivo local)";
        }
        if (url.startsWith("jdbc:postgresql:")) {
            return "PostgreSQL";
        }
        return "Base de datos JDBC";
    }

    public String getUrlSegura() {
        return url.replaceAll("(?i)(password=)[^&]*", "$1***");
    }
}