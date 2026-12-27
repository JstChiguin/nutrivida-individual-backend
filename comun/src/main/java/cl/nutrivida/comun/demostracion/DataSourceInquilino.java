package cl.nutrivida.comun.demostracion;

import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public class DataSourceInquilino extends DelegatingDataSource {

    private final boolean ignorarInquilino;

    public DataSourceInquilino(DataSource destino) {
        this(destino, false);
    }

    private DataSourceInquilino(DataSource destino, boolean ignorarInquilino) {
        super(destino);
        this.ignorarInquilino = ignorarInquilino;
    }

    public DataSourceInquilino sinInquilino() {
        return new DataSourceInquilino(getTargetDataSource(), true);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return configurar(super.getConnection());
    }

    @Override
    public Connection getConnection(String usuario, String contrasena) throws SQLException {
        return configurar(super.getConnection(usuario, contrasena));
    }

    private Connection configurar(Connection conexion) throws SQLException {
        String esquema = ignorarInquilino ? "public" : ContextoInquilino.actual().orElse(ContextoInquilino.PLANTILLA);
        if (!ignorarInquilino && !ContextoInquilino.PLANTILLA.equals(esquema) && !ContextoInquilino.esValido(esquema)) {
            conexion.close();
            throw new SQLException("Esquema de entorno no válido");
        }
        try (Statement sentencia = conexion.createStatement()) {
            sentencia.execute("SET search_path TO " + esquema);
        } catch (SQLException excepcion) {
            conexion.close();
            throw excepcion;
        }
        return conexion;
    }
}
