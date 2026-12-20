-- Montos en pesos enteros (BIGINT): nunca decimales binarios para dinero.
-- Instantes en TIMESTAMPTZ (UTC); apertura y vencimiento son fechas de Colombia (DATE).

CREATE TABLE cuenta (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    cliente_id       VARCHAR(32)  NOT NULL,
    numero           VARCHAR(20)  NOT NULL UNIQUE,
    tipo             VARCHAR(10)  NOT NULL CHECK (tipo IN ('AHORROS', 'CORRIENTE')),
    estado           VARCHAR(10)  NOT NULL CHECK (estado IN ('ACTIVA', 'INACTIVA', 'EMBARGADA')),
    saldo_disponible BIGINT       NOT NULL,
    creado_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Última línea de defensa: aunque falle la lógica, la base nunca acepta saldo negativo
    CONSTRAINT ck_cuenta_saldo_no_negativo CHECK (saldo_disponible >= 0)
);

CREATE INDEX ix_cuenta_cliente ON cuenta (cliente_id);

CREATE TABLE cdt (
    id                  UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    cliente_id          VARCHAR(32)   NOT NULL,
    cuenta_id           UUID          NOT NULL REFERENCES cuenta (id),
    monto               BIGINT        NOT NULL CHECK (monto > 0),
    plazo_dias          INTEGER       NOT NULL CHECK (plazo_dias > 0),
    tasa_ea             NUMERIC(5, 2) NOT NULL CHECK (tasa_ea > 0),
    apertura            DATE          NOT NULL,
    vencimiento         DATE          NOT NULL,
    dias_reales         INTEGER       NOT NULL CHECK (dias_reales >= plazo_dias),
    intereses           BIGINT        NOT NULL CHECK (intereses >= 0),
    retencion           BIGINT        NOT NULL CHECK (retencion >= 0),
    neto_al_vencimiento BIGINT        NOT NULL,
    estado              VARCHAR(20)   NOT NULL CHECK (estado IN ('ACTIVO', 'PAGADO')),
    registrado_en       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_cdt_vencimiento_posterior CHECK (vencimiento > apertura),
    CONSTRAINT ck_cdt_neto CHECK (neto_al_vencimiento = monto + intereses - retencion)
);

CREATE INDEX ix_cdt_cliente ON cdt (cliente_id);
