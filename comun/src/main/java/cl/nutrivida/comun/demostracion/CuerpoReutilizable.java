package cl.nutrivida.comun.demostracion;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class CuerpoReutilizable extends HttpServletRequestWrapper {

    private final byte[] contenido;

    CuerpoReutilizable(HttpServletRequest peticion, byte[] contenido) {
        super(peticion);
        this.contenido = contenido;
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream origen = new ByteArrayInputStream(contenido);
        return new ServletInputStream() {
            @Override
            public boolean isFinished() {
                return origen.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener oyente) {
                throw new UnsupportedOperationException();
            }

            @Override
            public int read() {
                return origen.read();
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
    }

    @Override
    public int getContentLength() {
        return contenido.length;
    }

    @Override
    public long getContentLengthLong() {
        return contenido.length;
    }
}
