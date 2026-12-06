# Carga de las hojas de cálculo de CRECONF

Lee las hojas de Google Sheets que CRECONF usaba antes del sistema y genera **un solo archivo SQL**
(`salida/carga.sql`) que las carga en la base, en **una transacción**: si algo falla, no se carga nada.
Se niega a correr dos veces en la misma base (deja una marca en la bitácora: tabla `hojas_drive`).

> Las carpetas `datos/` y `salida/` tienen datos reales de clientes y están en `.gitignore`: **no se suben a git**.

## Pasos (Git Bash o PowerShell, desde esta carpeta)

1. Descarga cada hoja de Drive como Excel (`Archivo → Descargar → Microsoft Excel`) dentro de `datos/`, con estos nombres:
   `Gerencia_Cerebro_ERP.xlsx`, `Asesor_Roger.xlsx`, `Asesor_Junior.xlsx`, `Atenci_n_al_Cliente.xlsx`,
   `Producci_n.xlsx`, `Tallas.xlsx`, `Sistema_de_Inventario_CREFCONF.xlsx`, `ORIENTE_BLOOMING.xlsx`.
2. `pip install openpyxl`
3. `python generar_sql.py` → muestra un resumen (pedidos por estado, clientes, pagos…) y escribe `salida/carga.sql`
   y `salida/resumen.txt`.
4. **Respalda** la base (queda dentro del contenedor, en `/tmp/respaldo.dump`):
   `docker exec creconf-db-local pg_dump -U creconf_user -Fc -f /tmp/respaldo.dump creconf`
5. Carga: `docker cp salida/carga.sql creconf-db-local:/tmp/carga.sql`
   y `docker exec creconf-db-local psql -v ON_ERROR_STOP=1 -U creconf_user -d creconf -f /tmp/carga.sql`
   Al final no debe aparecer ERROR. (`docker cp` evita que PowerShell cambie las tildes del archivo.)

Para deshacer, restaura el respaldo:
`docker exec creconf-db-local psql -U creconf_user -d postgres -c "DROP DATABASE creconf WITH (FORCE);" -c "CREATE DATABASE creconf;"`
y luego `docker exec creconf-db-local pg_restore -U creconf_user -d creconf /tmp/respaldo.dump`.

## Qué se carga y de dónde

| En el sistema | Sale de |
|---|---|
| Pedidos entregados / perdidos (Cancelado) | Gerencia · Historial (+ Historial de cada asesor) |
| Pedidos en curso | Gerencia · Pedidos Activos, CRM Ventas de Roger y Junior, Producción · Control, Atención · Pedidos Para Despacho |
| Clientes | Nombre y teléfono de esos pedidos (un cliente por persona, ver abajo) |
| Pagos (Verificados, en efectivo) | Anticipo y total/saldo de las hojas; los entregados quedan pagados |
| Diseños | Diseñador de cada pedido + Gerencia · Histórico Diseño (fechas y tiempo de respuesta) |
| Etapas de producción | Tallas (inicio), Producción · Control (etapa actual) e Historial Producción (fin) |
| Despachos | Atención · Historial Despachos (tipo y fecha de entrega) y Pedidos Para Despacho (pendientes) |
| Insumos y kárdex | Inventario · Inventario y su Historial de movimientos |
| Stock de poleras de club | ORIENTE-BLOOMING · CONTROL TOTAL y STRIVO EXCLUSIVAS (conteo del almacén) |
| Cotizaciones | Historial Cotizaciones de Junior |

## Supuestos (las hojas no traen todo lo que pide el sistema)

- **Cantidades:** las hojas no tienen cantidades ni tallas. Cada pedido lleva una línea con un producto genérico
  (p. ej. "Polera Premium", talla "Surtido") y cantidad estimada = total / precio de referencia; el precio unitario
  se ajusta para que el total sea el de la hoja. Los precios de referencia están en `FAMILIAS` (`generar_sql.py`).
- **Número de hoja:** se generan `PED-2026-NNNN` en orden de fecha; el N° original va en *Observaciones*.
- **Clientes:** se quita "2DO PEDIDO", "3ER" etc. del nombre; y si dos nombres comparten teléfono y empiezan igual,
  son el mismo cliente. El nombre de la hoja queda en las observaciones del pedido. Sin CI: `SIN-CI-NNNN`.
- **Personal:** Roger y Junior (asesores), Luis y Douglas (diseñadores) se crean como empleados con su usuario
  **deshabilitado** (no pueden entrar; siguen siendo solo 5 cuentas habilitadas). Las etapas quedan a cargo de
  `produccion` y los movimientos/despachos los registra `almacen`.
- **Inventario:** el stock se reconstruye desde los movimientos (como exige el sistema): se calcula un stock inicial y,
  si hace falta, un movimiento "Ajuste al importar" para que las existencias queden iguales a la hoja.
- **No se cargan:** los leads de SEGUIMIENTOS y el historial de ventas de poleras de club (no hay tablas para eso).
