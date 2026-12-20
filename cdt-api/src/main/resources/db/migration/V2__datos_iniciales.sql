-- Datos de la sección 4.1 del enunciado.
-- UUID fijos para que las pruebas y la sesión simulada del front sean deterministas.

INSERT INTO cuenta (id, cliente_id, numero, tipo, estado, saldo_disponible) VALUES
    ('8f2c41d0-0000-4000-8000-000000004821', 'c-48d2a1', '0231-0094-4821', 'AHORROS',   'ACTIVA',     18500000),
    ('1a7e93b5-0000-4000-8000-000000000356', 'c-48d2a1', '0231-7712-0356', 'CORRIENTE', 'ACTIVA',      3200000),
    ('3c5d7e9f-0000-4000-8000-000000009917', 'c-48d2a1', '0231-2208-9917', 'AHORROS',   'EMBARGADA',  40000000),
    ('4d6e8fa1-0000-4000-8000-000000002265', 'c-7b19e0', '0231-4410-2265', 'AHORROS',   'ACTIVA',       900000),
    ('5e7f9ab2-0000-4000-8000-000000005512', 'c-a3f562', '0231-6087-5512', 'AHORROS',   'ACTIVA',    120000000),
    ('6f8aabc3-0000-4000-8000-000000007730', 'c-a3f562', '0231-6087-7730', 'CORRIENTE', 'INACTIVA',    2500000);

INSERT INTO cdt (id, cliente_id, cuenta_id, monto, plazo_dias, tasa_ea, apertura, vencimiento,
                 dias_reales, intereses, retencion, neto_al_vencimiento, estado, registrado_en) VALUES
    ('5d90c7e2-0000-4000-8000-000000000001', 'c-48d2a1', '8f2c41d0-0000-4000-8000-000000004821',
     8000000, 180, 9.85, '2026-09-14', '2027-03-15', 182, 383669, 26857, 8356812, 'ACTIVO',
     '2026-09-14T15:00:00Z'),
    ('5d90c7e2-0000-4000-8000-000000000002', 'c-48d2a1', '1a7e93b5-0000-4000-8000-000000000356',
     15000000, 360, 10.40, '2026-12-01', '2027-11-26', 360, 1537571, 107630, 16429941, 'ACTIVO',
     '2026-12-01T15:00:00Z');
