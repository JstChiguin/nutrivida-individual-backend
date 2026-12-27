ALTER TABLE servicios
    ADD COLUMN dirigido_a  varchar(600),
    ADD COLUMN desarrollo  varchar(1000),
    ADD COLUMN preparacion varchar(600);

CREATE TABLE servicio_incluye (
    servicio_id varchar(24)  NOT NULL REFERENCES servicios (id) ON DELETE CASCADE,
    posicion    integer      NOT NULL CHECK (posicion >= 0),
    elemento    varchar(160) NOT NULL CHECK (char_length(btrim(elemento)) > 0),
    PRIMARY KEY (servicio_id, posicion)
);
