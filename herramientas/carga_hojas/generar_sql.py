"""Genera salida/carga.sql a partir de las hojas de calculo de CRECONF (carpeta datos/).

Uso (desde herramientas/carga_hojas, con openpyxl instalado):
    python generar_sql.py
    docker exec -i creconf-db-local psql -v ON_ERROR_STOP=1 -U creconf_user -d creconf < salida/carga.sql

El SQL corre en UNA transaccion: si algo falla, no se carga nada. Se niega a
correr dos veces sobre la misma base (deja una marca en la bitacora).
Ver README.md de esta carpeta: que se carga, de donde y que se supone.
"""
import collections
import datetime as dt
import json
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

from lectura import (hoja, texto, clave, cliente_base, nombre_bonito, fecha, monto, telefono, sql, DATOS)

SALIDA = Path(__file__).parent / "salida"
CERO = Decimal("0.00")
HORA_ENTREGA = dt.time(10, 0)

# ---------------------------------------------------------------------------- catalogo
# Familias de producto que aparecen en las hojas y un precio de REFERENCIA por
# linea (Estándar, Premium, Élite). Las hojas no traen cantidades ni tallas:
# la cantidad de prendas se estima como total / precio de referencia y el
# precio unitario se ajusta para que el total del pedido sea el de la hoja.
FAMILIAS = {
    "Kit polera y short": ("Polera", (160, 200, 250)),
    "Polera": ("Polera", (115, 145, 180)),
    "Polera polo": ("Polera", (125, 155, 190)),
    "Polera manga larga": ("Polera", (130, 160, 200)),
    "Buzo deportivo": ("Buzo", (250, 300, 350)),
    "Chamarra y pantalón": ("Chamarra", (280, 330, 380)),
    "Gorra": ("Gorra", (35, 45, 55)),
    "Camisa": ("Polera", (140, 170, 200)),
    "Ponchillo": ("Polera", (120, 150, 180)),
}
LINEAS = ("Estándar", "Premium", "Élite")


def familia(producto):
    p = clave(producto)
    if "BUSO" in p or "BUZO" in p:
        return "Buzo deportivo"
    if "CHAMARRA" in p:
        return "Chamarra y pantalón"
    if "GORRA" in p:
        return "Gorra"
    if "PONCHILLO" in p:
        return "Ponchillo"
    if "CAMISA" in p:
        return "Camisa"
    if "SHORT" in p:
        return "Kit polera y short"
    if "MANGA LARGA" in p:
        return "Polera manga larga"
    if "POLO" in p:
        return "Polera polo"
    return "Polera"


def linea(v):
    k = clave(v)
    return "Premium" if k.startswith("PREM") else "Élite" if k.startswith("ELI") else "Estándar"


def precio_ref(fam, lin):
    return Decimal(FAMILIAS[fam][1][LINEAS.index(lin)])


CIUDADES = {"SANTA CRUZ": "Santa Cruz de la Sierra", "": "Santa Cruz de la Sierra"}


def ciudad(v):
    k = clave(v)
    return CIUDADES.get(k, nombre_bonito(texto(v)))


# Estados de las hojas -> estados del sistema
ESTADOS = {
    "COORDINANDO DISENO": "Coordinando Diseño",
    "DISENO APROBADO": "Diseño Aprobado",
    "COORDINANDO LISTA": "Coordinando Lista",
    "LISTA Y DISENO CONFIRMADOS": "Coordinando Lista",
    "LISTA Y DISENO CONFIR...": "Coordinando Lista",
    "EN PRODUCCION": "En Producción",
    "PEDIDO TERMINADO": "Listo para Despacho",
    "PENDIENTE DE ENTREGA": "Listo para Despacho",
    "ENTREGADO": "Entregado",
    "PERDIDO": "Cancelado",
    "": "Registrado",
}
ORDEN_ESTADOS = ["Registrado", "Coordinando Diseño", "Diseño Aprobado", "Coordinando Lista", "En Producción",
                 "Listo para Despacho", "Entregado", "Cancelado"]
# Etapas del sistema en orden; las hojas usan otro orden y "Costura" = Confección
ETAPAS = ["Corte", "Impresión", "Confección", "Plancha", "Terminado"]
ETAPA_HOJA = {"IMPRESION": 1, "CORTE": 0, "COSTURA": 2, "CONFECCION": 2, "PLANCHA": 3, "TERMINADO": 4}
TIPO_ENTREGA = {"DELIVERY": "Delivery Local", "EN OFICINA": "Retiro en Almacén", "ENVIO NACIONAL": "Envío Nacional"}
DIRECCION_ALMACEN = "Retiro en almacén CRECONF"


class Aviso(list):
    def __call__(self, msg):
        self.append(msg)


avisos = Aviso()


# ============================================================================ lectura de pedidos

def indexar(filas, campo_cliente, campo_fecha):
    idx = collections.defaultdict(list)
    for f in filas:
        c = clave(f.get(campo_cliente))
        if c:
            idx[c].append(f)
    for lista in idx.values():
        lista.sort(key=lambda f: fecha(f.get(campo_fecha)) or dt.datetime.min)
    return idx


def del_dia(lista, campo_fecha, dia, tolerancia=0):
    """Primera fila de la lista cuya fecha cae el mismo dia (o a +-tolerancia dias)."""
    for f in lista:
        d = fecha(f.get(campo_fecha))
        if d and abs((d.date() - dia).days) <= tolerancia:
            return f
    return None


def leer_pedidos():
    hist_ger = hoja("Gerencia_Cerebro_ERP.xlsx", "Historial")
    activos_ger = hoja("Gerencia_Cerebro_ERP.xlsx", "Pedidos Activos")
    crm = [(f, "Roger") for f in hoja("Asesor_Roger.xlsx", "CRM Ventas")] + \
          [(f, "Junior") for f in hoja("Asesor_Junior.xlsx", "CRM Ventas")]
    hist_ase = [(f, "Roger") for f in hoja("Asesor_Roger.xlsx", "Historial")] + \
               [(f, "Junior") for f in hoja("Asesor_Junior.xlsx", "Historial")]
    idx_ase = indexar([f for f, _ in hist_ase + crm], "Cliente", "Fecha")
    idx_desp = indexar(hoja("Atenci_n_al_Cliente.xlsx", "Historial Despachos"), "Cliente", "Fecha entregado")
    para_despacho = hoja("Atenci_n_al_Cliente.xlsx", "Pedidos Para Despacho")
    idx_para = indexar(para_despacho, "Cliente", "Fecha Último Estado")
    control_prod = hoja("Producci_n.xlsx", "Control Producción")
    idx_ctrl = indexar(control_prod, "Cliente", "Fecha Ingreso")
    idx_prod = indexar(hoja("Producci_n.xlsx", "Historial Producción"), "Cliente", "Fecha Ingreso")
    idx_tallas = indexar(hoja("Tallas.xlsx", "Historial") + hoja("Tallas.xlsx", "Hojas de Trabajo"), "Cliente",
                         "Fecha de Ingreso")
    idx_dis = indexar(hoja("Gerencia_Cerebro_ERP.xlsx", "Histórico Diseño"), "Cliente", "Fecha Asignación")

    pedidos = collections.OrderedDict()  # (cliente, dia, familia) -> pedido

    def agregar(f, origen, asesor, campo_fecha, campo_ultimo, campo_disenador):
        cliente = texto(f.get("Cliente"))
        producto = texto(f.get("Producto"))
        if not cliente or clave(cliente) == "PEDIDO DE PRUEBA" or clave(producto) == "PRUEBA":
            return None
        fi = fecha(f.get(campo_fecha)) or fecha(f.get(campo_ultimo))
        if fi is None:
            avisos(f"Sin fecha de ingreso, se omite: {cliente} ({origen})")
            return None
        k = (clave(cliente), fi.date(), familia(producto))
        p = pedidos.get(k)
        nuevo = p is None
        if nuevo:
            p = pedidos[k] = {"cliente": cliente, "fecha_ingreso": fi, "producto": producto, "origenes": []}
        p["origenes"].append(origen)
        # completa lo que falte (la primera hoja que trae el dato gana)
        for campo, valor in (("asesor", asesor or texto(f.get("Asesor")).capitalize()),
                             ("telefono", telefono(f.get("Telefono") or f.get("Teléfono"))),
                             ("ciudad", texto(f.get("Ciudad"))),
                             ("linea", texto(f.get("Línea"))),
                             ("hoja", texto(f.get("N° Hoja") or f.get("Nº Hoja"))),
                             ("disenador", texto(f.get(campo_disenador)).capitalize() if campo_disenador else ""),
                             ("fecha_entrega", fecha(f.get("Fecha de Entrega"))),
                             ("total", monto(f.get("Total (Bs)"))),
                             ("anticipo", monto(f.get("Anticipo")))):
            if valor not in (None, "") and p.get(campo) in (None, ""):
                p[campo] = valor
        estado = ESTADOS.get(clave(f.get("Estado")).replace("Ó", "O"))
        if estado is None:
            avisos(f"Estado desconocido '{f.get('Estado')}' en {cliente}: se toma Registrado")
            estado = "Registrado"
        ultimo = fecha(f.get(campo_ultimo))
        if estado != "Registrado" and (p.get("estado") in (None, "Registrado") or
                                       ORDEN_ESTADOS.index(estado) > ORDEN_ESTADOS.index(p["estado"])):
            p["estado"] = estado
            p["estado_hoja"] = texto(f.get("Estado"))
        p.setdefault("estado", estado)
        p.setdefault("estado_hoja", texto(f.get("Estado")))
        if ultimo and (p.get("fecha_ultimo") is None or ultimo > p["fecha_ultimo"]):
            p["fecha_ultimo"] = ultimo
        return p

    for f in hist_ger:
        agregar(f, "Gerencia/Historial", None, "Fecha de Ingreso", "Fecha Ultimo Estado", "Diseñador Asignado")
    for f in activos_ger:
        agregar(f, "Gerencia/Pedidos Activos", None, "Fecha de Ingreso", "Ultimo Estado", "Diseñador")
    for f, asesor in crm + hist_ase:
        agregar(f, f"Asesor {asesor}", asesor, "Fecha", "Fecha Último Estado", "Diseñador")
    for f in control_prod:
        f = dict(f, Estado=f.get("Estado Pedido"))
        agregar(f, "Producción/Control", None, "Fecha Ingreso", "Fecha Última Etapa", None)

    # Pedidos para despacho: se enlazan con un pedido ya leido del mismo cliente
    for f in para_despacho:
        c = clave(f.get("Cliente"))
        candidatos = [p for (k, _, _), p in pedidos.items() if k == c and p["estado"] not in ("Entregado", "Cancelado")]
        p = candidatos[-1] if candidatos else None
        if p is None:
            f2 = dict(f, Estado=f.get("Estado del Pedido"))
            p = agregar(f2, "Atención/Para Despacho", texto(f.get("Asesor")).capitalize(), "Fecha Último Estado",
                        "Fecha Último Estado", None)
            if p is None:
                continue
        p["para_despacho"] = f
        estado = ESTADOS.get(clave(f.get("Estado del Pedido")))
        if estado and ORDEN_ESTADOS.index(estado) >= ORDEN_ESTADOS.index(p["estado"]):
            p["estado"], p["estado_hoja"] = estado, texto(f.get("Estado del Pedido"))
        if p.get("fecha_entrega") is None:
            p["fecha_entrega"] = fecha(f.get("Fecha de Entrega"))
        if p.get("prendas") is None and monto(f.get("Prendas a Entregar")):
            p["prendas"] = int(monto(f.get("Prendas a Entregar")))

    # ------------------------------------------------ enriquecer cada pedido
    usados_desp = set()
    for (c, dia, _), p in pedidos.items():
        # montos de las hojas de los asesores (mismo cliente y dia)
        fa = del_dia(idx_ase.get(c, []), "Fecha", dia, tolerancia=1)
        if fa:
            for campo, col in (("total", "Total (Bs)"), ("anticipo", "Anticipo")):
                if p.get(campo) is None:
                    p[campo] = monto(fa.get(col))
            p["saldo_hoja"] = monto(fa.get("Saldo (Bs)"))
        ctrl = del_dia(idx_ctrl.get(c, []), "Fecha Ingreso", dia)
        if ctrl:
            p["etapa_hoja"] = texto(ctrl.get("Etapa Producción"))
            p["fecha_ultima_etapa"] = fecha(ctrl.get("Fecha Última Etapa"))
        fp = del_dia(idx_prod.get(c, []), "Fecha Ingreso", dia)
        if fp:
            p["fin_produccion"] = fecha(fp.get("Fecha Finalización"))
        ft = del_dia(idx_tallas.get(c, []), "Fecha de Ingreso", dia)
        if ft:
            p["lista_asignada"] = fecha(ft.get("Fecha de Asignación") or ft.get("Fecha de Asigación"))
        # diseño: el de ese cliente asignado mas cerca de la fecha de ingreso
        dis = [d for d in idx_dis.get(c, []) if fecha(d.get("Fecha Asignación"))]
        if dis:
            d = min(dis, key=lambda d: abs((fecha(d.get("Fecha Asignación")) - p["fecha_ingreso"]).total_seconds()))
            if abs((fecha(d.get("Fecha Asignación")).date() - dia).days) <= 10:
                p["diseno_hoja"] = d
                if not p.get("disenador"):
                    p["disenador"] = texto(d.get("Diseñador")).capitalize()
        # despacho entregado: el primero de ese cliente, no usado, entregado despues del ingreso
        if p["estado"] == "Entregado":
            for i, d in enumerate(idx_desp.get(c, [])):
                fe = fecha(d.get("Fecha entregado"))
                if (c, i) not in usados_desp and fe and fe >= p["fecha_ingreso"]:
                    usados_desp.add((c, i))
                    p["despacho_hoja"] = d
                    break
    return list(pedidos.values())


# ============================================================================ SQL

class Sql(list):
    def __call__(self, s):
        self.append(s)


def generar():
    out = Sql()
    pedidos = leer_pedidos()
    pedidos.sort(key=lambda p: p["fecha_ingreso"])
    resumen = collections.Counter()

    out("-- Carga de las hojas de calculo de CRECONF. Generado por herramientas/carga_hojas/generar_sql.py")
    out("-- NO subir a git: contiene datos reales de clientes.")
    out("BEGIN;")
    out("""DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM bitacora WHERE tabla_afectada = 'hojas_drive' AND accion = 'INSERT') THEN
    RAISE EXCEPTION 'Las hojas ya se importaron en esta base (ver bitacora). No se carga nada.';
  END IF;
END $$;""")
    # Datos historicos: fechas de entrega pasadas y estados finales directos. Los
    # triggers de dinero (pagos -> anticipo/saldo) y de stock SIGUEN activos.
    out("ALTER TABLE pedido DISABLE TRIGGER USER;")
    for t, trg in (("cliente", "trg_bitacora_cliente"), ("insumo", "trg_bitacora_insumo"), ("usuario", "trg_bitacora_usuario")):
        out(f"ALTER TABLE {t} DISABLE TRIGGER {trg};")
    out("""CREATE TEMP TABLE imp_base AS SELECT
  (SELECT COALESCE(MAX(CAST(SUBSTRING(nro_hoja FROM '^PED-2026-([0-9]+)$') AS INT)), 0) FROM pedido) AS ped,
  (SELECT COALESCE(MAX(CAST(SUBSTRING(nro_diseno FROM '^DIS-2026-([0-9]+)$') AS INT)), 0) FROM diseno) AS dis,
  (SELECT COALESCE(MAX(CAST(SUBSTRING(nro_proforma FROM '^PRO-2026-([0-9]+)$') AS INT)), 0) FROM cotizacion) AS pro,
  (SELECT COUNT(*) FROM cliente) AS cli;""")
    out("CREATE TEMP TABLE imp_cliente (k TEXT PRIMARY KEY, id INT);")
    out("CREATE TEMP TABLE imp_pedido (n INT PRIMARY KEY, id INT);")
    out("CREATE TEMP TABLE imp_insumo (k TEXT PRIMARY KEY, id INT);")

    # ------------------------------------------------ personas (sin acceso: usuario deshabilitado)
    personas = [("roger", "Roger", "Asesor", "Ventas"), ("junior", "Junior", "Asesor", "Ventas"),
                ("luis", "Luis", "Diseñador", "Diseño"), ("douglas", "Douglas", "Diseñador", "Diseño")]
    for user, nombre, rol, area in personas:
        out(f"""INSERT INTO usuario (id_rol, username, nombre, email, password, habilitado)
SELECT (SELECT id_rol FROM rol WHERE nombre = {sql(rol)}), {sql(user)}, {sql(nombre)}, {sql(user + '@creconf.com')},
       crypt(gen_random_uuid()::TEXT, gen_salt('bf', 10)), FALSE
WHERE NOT EXISTS (SELECT 1 FROM usuario WHERE lower(username) = {sql(user)});""")
        out(f"""INSERT INTO empleado (id_usuario, tipo_contrato, area_responsable)
SELECT id_usuario, 'Indefinido', {sql(area)} FROM usuario WHERE lower(username) = {sql(user)}
ON CONFLICT (id_usuario) DO NOTHING;""")

    def empleado(user):
        return f"(SELECT e.id_empleado FROM empleado e JOIN usuario u USING (id_usuario) WHERE lower(u.username) = {sql(user)})"

    def usuario(user):
        return f"(SELECT id_usuario FROM usuario WHERE lower(username) = {sql(user)})"

    # ------------------------------------------------ catalogo
    for tipo in sorted({t for t, _ in FAMILIAS.values()}):
        out(f"""INSERT INTO tipo_producto (nombre, descripcion, dificultad_produccion, tiempo_produccion_horas)
SELECT {sql(tipo)}, 'Creado al importar las hojas', 'Media', 4
WHERE NOT EXISTS (SELECT 1 FROM tipo_producto WHERE nombre = {sql(tipo)});""")

    def nombre_producto(fam, lin):
        return f"{fam} {lin}"

    usados = {(familia(p["producto"]), linea(p.get("linea"))) for p in pedidos}
    for fam, lin in sorted(usados):
        n = nombre_producto(fam, lin)
        out(f"""INSERT INTO producto (id_tipo_producto, nombre, linea, descripcion, precio_base)
SELECT (SELECT MIN(id_tipo_producto) FROM tipo_producto WHERE nombre = {sql(FAMILIAS[fam][0])}), {sql(n)}, {sql(lin)},
       'Importado de las hojas. Precio de referencia estimado: revisalo en Catálogo.', {precio_ref(fam, lin)}
WHERE NOT EXISTS (SELECT 1 FROM producto WHERE nombre = {sql(n)});""")
        out(f"""INSERT INTO variante_producto (id_producto, talla, color_base, sobreprecio)
SELECT id_producto, 'Surtido', 'Según diseño', 0 FROM producto p WHERE nombre = {sql(n)}
  AND NOT EXISTS (SELECT 1 FROM variante_producto v WHERE v.id_producto = p.id_producto AND v.talla = 'Surtido');""")
        resumen["productos"] += 1

    def variante(fam, lin):
        return (f"(SELECT v.id_variante FROM variante_producto v JOIN producto p USING (id_producto) "
                f"WHERE p.nombre = {sql(nombre_producto(fam, lin))} AND v.talla = 'Surtido')")

    # ------------------------------------------------ clientes (uno por nombre base)
    # Mismo telefono y mismo primer nombre = mismo cliente ("JUAN PABLO NIQUELADOS-NEGRO" -> "JUAN PABLO").
    # Personas distintas que comparten un telefono de contacto se mantienen separadas.
    por_telefono = collections.defaultdict(set)
    for p in pedidos:
        if p.get("telefono"):
            por_telefono[p["telefono"]].add(cliente_base(p["cliente"]))
    unir = {}
    for nombres in por_telefono.values():
        grupos = collections.defaultdict(list)
        for nb in nombres:
            grupos[nb.split(" ")[0][:3]].append(nb)
        for grupo in grupos.values():
            canonico = min(grupo, key=lambda s: (" " not in s, len(s), s))  # el mas corto con nombre y apellido
            for nb in grupo:
                unir[nb] = canonico
    clientes = collections.OrderedDict()
    for p in pedidos:
        k = cliente_base(p["cliente"])
        k = unir.get(k, k)
        c = clientes.setdefault(k, {"nombre": nombre_bonito(k), "telefono": None, "ciudad": None})
        c["telefono"] = c["telefono"] or p.get("telefono")
        c["ciudad"] = c["ciudad"] or (ciudad(p.get("ciudad")) if p.get("ciudad") else None)
        p["cliente_k"] = k
    cotizaciones = [f for f in hoja("Asesor_Junior.xlsx", "Historial Cotizaciones") if (monto(f.get("Total (Bs)")) or 0) > 0]
    for f in cotizaciones:
        k = unir.get(cliente_base(f.get("Cliente")), cliente_base(f.get("Cliente")))
        clientes.setdefault(k, {"nombre": nombre_bonito(k), "telefono": None, "ciudad": None})
    for i, (k, c) in enumerate(clientes.items(), start=1):
        out(f"""WITH c AS (INSERT INTO cliente (nombre, telefono, nro_documento, ciudad)
  VALUES ({sql(c['nombre'][:150])}, {sql(c['telefono'])}, 'SIN-CI-' || LPAD(({i} + (SELECT cli FROM imp_base))::TEXT, 4, '0'),
          {sql(c['ciudad'] or 'Santa Cruz de la Sierra')}) RETURNING id_cliente)
INSERT INTO imp_cliente SELECT {sql(k)}, id_cliente FROM c;""")
    resumen["clientes"] = len(clientes)

    # ------------------------------------------------ pedidos, lineas, pagos, diseño, produccion, despacho
    n_dis = 0
    for n, p in enumerate(pedidos, start=1):
        fam, lin = familia(p["producto"]), linea(p.get("linea"))
        estado = p["estado"]
        total, anticipo = p.get("total"), p.get("anticipo") or CERO
        notas = [f"Importado de las hojas ({', '.join(sorted(set(p['origenes'])))})."]
        if p.get("hoja"):
            notas.append(f"N° de hoja original: {p['hoja']}.")
        if clave(p["cliente"]) != p["cliente_k"]:
            notas.append(f"Cliente en la hoja: {p['cliente']}.")
        notas.append(f"Producto en la hoja: {p['producto'] or '—'}.")
        if p.get("estado_hoja") and clave(p["estado_hoja"]) != clave(estado):
            notas.append(f"Estado en la hoja: {p['estado_hoja']}.")
        pd = p.get("para_despacho") or {}
        saldo_desp = monto(pd.get("Saldo (Bs)")) if pd else None
        if total is None and saldo_desp is not None and anticipo:
            total = anticipo + saldo_desp
        if total is None:
            if anticipo > 0 and estado in ("Entregado", "Listo para Despacho"):
                total = anticipo
                notas.append("Total no registrado en la hoja: se toma lo pagado.")
            else:
                total = CERO
                notas.append("Total aún no definido en la hoja." + (f" Anticipo registrado en la hoja: Bs {anticipo}." if anticipo else ""))
                anticipo = CERO
        if saldo_desp is not None and total > 0 and estado != "Entregado":
            anticipo = max(CERO, total - saldo_desp)
        if anticipo > total:
            notas.append(f"La hoja registra un anticipo (Bs {anticipo}) mayor al total: se toma el total.")
            anticipo = total
        # cantidad estimada y precio que cuadra con el total
        ref = precio_ref(fam, lin)
        estimada = p.get("prendas") or max(1, int((total / ref).to_integral_value(ROUND_HALF_UP))) if total > 0 else (p.get("prendas") or 1)
        cant = estimada
        if total > 0 and not p.get("prendas"):
            for delta in sorted(range(-max(1, estimada // 3), max(1, estimada // 3) + 1), key=abs):
                c2 = estimada + delta
                if c2 >= 1 and (total * 100) % c2 == 0:
                    cant = c2
                    break
        precio = (total / cant).quantize(Decimal("0.01"), ROUND_HALF_UP)
        total_linea = precio * cant
        if total_linea != total:
            anticipo = min(anticipo, total_linea)
        total = total_linea
        if not p.get("prendas"):
            notas.append(f"Cantidad estimada ({cant}) = total / precio de referencia; las hojas no traen cantidades ni tallas.")

        fi = p["fecha_ingreso"]
        entrega = p.get("fecha_entrega") or (fi + dt.timedelta(days=7))
        if entrega.date() < fi.date():
            entrega = fi + dt.timedelta(days=7)
        ultimo = p.get("fecha_ultimo") or fi
        estado_insert = "Registrado" if estado == "Cancelado" else estado
        out(f"""WITH x AS (INSERT INTO pedido (nro_hoja, id_cliente, id_asesor, linea, fecha_ingreso, fecha_entrega_estimada,
  total_pedido, prendas_a_entregar, observaciones, estado_pedido, fecha_ultimo_estado)
  VALUES ('PED-2026-' || LPAD(({n} + (SELECT ped FROM imp_base))::TEXT, 4, '0'),
          (SELECT id FROM imp_cliente WHERE k = {sql(p['cliente_k'])}), {empleado('roger' if p.get('asesor') == 'Roger' else 'junior')},
          {sql(lin)}, {sql(fi)}, {sql(entrega.date())}, {total}, {cant}, {sql(' '.join(notas))},
          {sql(estado_insert)}, {sql(ultimo)}) RETURNING id_pedido)
INSERT INTO imp_pedido SELECT {n}, id_pedido FROM x;""")
        ped = f"(SELECT id FROM imp_pedido WHERE n = {n})"
        out(f"INSERT INTO detalle_pedido (id_pedido, id_variante, cantidad, precio_unitario) VALUES ({ped}, {variante(fam, lin)}, {cant}, {precio});")
        resumen[f"pedidos · {estado}"] += 1

        # pagos (Verificado: el trigger calcula anticipo, saldo y estado de pago)
        despacho = p.get("despacho_hoja") or {}
        fecha_entregado = fecha(despacho.get("Fecha entregado")) or (ultimo if estado == "Entregado" else None)
        pagos = []
        # Tipos de pago de V18 (mismo mapeo que la migracion): un anticipo se clasifica por su % del total
        def tipo_anticipo(monto):
            pct = round(monto * 100 / total, 2) if total else 0
            return "Anticipo de diseño" if pct < 50 else ("Anticipo del 50%" if pct == 50 else "Anticipo superior al 50%")
        if estado == "Entregado":
            if anticipo > 0 and anticipo < total:
                pagos += [(tipo_anticipo(anticipo), anticipo, fi),
                          ("Cancelación del saldo restante", total - anticipo, max(fecha_entregado, fi))]
            elif total > 0:
                pagos.append(("Pago total", total, max(fecha_entregado, fi)))
        elif anticipo > 0:
            pagos.append(("Pago total" if anticipo == total else tipo_anticipo(anticipo), anticipo, fi))
        for tipo, m, cuando in pagos:
            out(f"""INSERT INTO pago (id_pedido, monto_pagado, tipo_pago, metodo_pago, estado_confirmacion, fecha_pago)
VALUES ({ped}, {m}, {sql(tipo)}, 'Efectivo', 'Verificado', {sql(cuando)});""")
            resumen["pagos"] += 1

        # diseño
        disenador = {"Luis": "luis", "Douglas": "douglas"}.get(p.get("disenador"))
        if disenador and estado not in ("Registrado",):
            n_dis += 1
            dh = p.get("diseno_hoja") or {}
            asignado = fecha(dh.get("Fecha Asignación")) or fi
            trabajo = fecha(dh.get("Fecha de Trabajo"))
            aprobado = fecha(dh.get("Fecha Aprobación"))
            en_diseno = estado == "Coordinando Diseño"
            if en_diseno or estado == "Cancelado":
                estado_dis, aprobado = ("En Proceso" if trabajo else "Pendiente"), None
            else:
                estado_dis = "Aprobado"
                aprobado = aprobado or p.get("lista_asignada") or (asignado + dt.timedelta(days=1))
                aprobado = max(aprobado, asignado)
            if trabajo and trabajo < asignado:
                trabajo = asignado
            if trabajo and aprobado and trabajo > aprobado:
                trabajo = aprobado
            if estado_dis == "Aprobado" and trabajo is None:
                trabajo = asignado
            horas = round(Decimal((aprobado - asignado).total_seconds()) / 3600, 2) if aprobado else None
            out(f"""INSERT INTO diseno (nro_diseno, id_pedido, id_disenador, estado_diseno, fecha_asignacion, fecha_trabajo,
  fecha_aprobacion, tiempo_respuesta_horas, archivo_muestra_url)
VALUES ('DIS-2026-' || LPAD(({n_dis} + (SELECT dis FROM imp_base))::TEXT, 4, '0'), {ped}, {empleado(disenador)},
        {sql(estado_dis)}, {sql(asignado)}, {sql(trabajo)}, {sql(aprobado)}, {sql(horas)}, NULL);""")
            resumen["diseños"] += 1

        # produccion: etapas completas o hasta la etapa actual
        completas, en_curso = 0, None
        if estado in ("Listo para Despacho", "Entregado"):
            completas = 5
        elif estado == "En Producción":
            idx = ETAPA_HOJA.get(clave(p.get("etapa_hoja")).replace("Ó", "O"), 0)
            completas, en_curso = idx, idx
            if idx == 4 and clave(p.get("estado_hoja")).startswith("EN PROD"):
                pass
        if completas or en_curso is not None:
            inicio = p.get("lista_asignada") or fi + dt.timedelta(days=1)
            fin = p.get("fin_produccion") or p.get("fecha_ultima_etapa") or (fecha_entregado - dt.timedelta(hours=2) if fecha_entregado else None) \
                or ultimo
            if fin is None or fin <= inicio:
                fin = inicio + dt.timedelta(hours=20)
            tramos = completas + (1 if en_curso is not None else 0)
            paso = (fin - inicio) / max(1, tramos)
            for i in range(tramos):
                a = inicio + paso * i
                b = inicio + paso * (i + 1)
                completa = i < completas
                horas = round(Decimal(paso.total_seconds()) / 3600, 2)
                out(f"""INSERT INTO seguimiento_produccion (id_pedido, etapa_produccion, id_empleado_responsable, fecha_inicio, fecha_fin,
  horas_reales, estado_etapa, fecha_ultima_etapa)
VALUES ({ped}, {sql(ETAPAS[i])}, {empleado('produccion')}, {sql(a)}, {sql(b if completa else None)},
        {sql(horas if completa else None)}, {sql('Completado' if completa else 'En Proceso')}, {sql(b if completa else a)});""")
                resumen["etapas de producción"] += 1

        # despacho
        if estado == "Entregado":
            tipo = TIPO_ENTREGA.get(clave(despacho.get("Tipo de envío")), "Retiro en Almacén")
            ciudad_d = ciudad(despacho.get("Ciudad") or p.get("ciudad"))
            out(f"""INSERT INTO despacho_agenda (id_pedido, id_usuario_registra, tipo_entrega, empresa_transporte, ciudad_destino,
  direccion_destino, fecha_programada, fecha_entregado, estado_despacho, observaciones_finales)
VALUES ({ped}, {usuario('almacen')}, {sql(tipo)}, {sql('No registrada' if tipo == 'Envío Nacional' else None)}, {sql(ciudad_d)},
        {sql(DIRECCION_ALMACEN if tipo == 'Retiro en Almacén' else 'No registrada en la hoja')},
        {sql(dt.datetime.combine(entrega.date(), HORA_ENTREGA))}, {sql(max(fecha_entregado, fi))}, 'Entregado',
        'Importado de las hojas');""")
            resumen["despachos entregados"] += 1
        elif estado == "Listo para Despacho" and clave(p.get("estado_hoja")) == "PENDIENTE DE ENTREGA":
            suspendido = "SUSPENDIDO" in clave(pd.get("Dirección"))
            out(f"""INSERT INTO despacho_agenda (id_pedido, id_usuario_registra, tipo_entrega, ciudad_destino, direccion_destino,
  fecha_programada, estado_despacho, observaciones_finales)
VALUES ({ped}, {usuario('almacen')}, 'Retiro en Almacén', {sql(ciudad(p.get('ciudad')))}, {sql(DIRECCION_ALMACEN)},
        {sql(dt.datetime.combine(entrega.date(), HORA_ENTREGA))}, {sql('Observado' if suspendido else 'Programado')},
        {sql('Suspendido según la hoja de Atención al Cliente' if suspendido else None)});""")
            resumen["despachos pendientes"] += 1

        if estado == "Cancelado":
            out(f"UPDATE pedido SET estado_pedido = 'Cancelado' WHERE id_pedido = {ped};")

    # ------------------------------------------------ cotizaciones
    for i, f in enumerate(cotizaciones, start=1):
        out(f"""INSERT INTO cotizacion (nro_proforma, id_cliente, id_asesor, fecha_emision, detalle_pedido, total, enlace_pdf_url)
VALUES ('PRO-2026-' || LPAD(({i} + (SELECT pro FROM imp_base))::TEXT, 4, '0'),
        (SELECT id FROM imp_cliente WHERE k = {sql(unir.get(cliente_base(f.get('Cliente')), cliente_base(f.get('Cliente'))))}), {empleado('junior')},
        {sql(fecha(f.get('Fecha de Emisión')))}, {sql(texto(f.get('Detalle del Pedido')))}, {monto(f.get('Total (Bs)'))},
        {sql(texto(f.get('Enlace al PDF')) or None)});""")
        resumen["cotizaciones"] += 1

    inventario(out, usuario, resumen)
    stock_de_clubes(out, resumen)

    # ------------------------------------------------ cierre
    out("DELETE FROM bitacora WHERE accion = 'ALERTA' AND fecha_evento = CURRENT_TIMESTAMP; -- alertas del historial importado")
    out("ALTER TABLE pedido ENABLE TRIGGER USER;")
    for t, trg in (("cliente", "trg_bitacora_cliente"), ("insumo", "trg_bitacora_insumo"), ("usuario", "trg_bitacora_usuario")):
        out(f"ALTER TABLE {t} ENABLE TRIGGER {trg};")
    out(f"""INSERT INTO bitacora (id_usuario, tabla_afectada, registro_afectado, accion, datos_nuevos)
VALUES ({usuario('admin')}, 'hojas_drive', {resumen.total()}, 'INSERT', {sql(json.dumps(dict(resumen), ensure_ascii=False))}::jsonb);""")
    out("COMMIT;")
    return out, resumen


# ============================================================================ inventario

def clave_codigo(v):
    return clave(v).replace(" ", "").replace("-", "")


def inventario(out, usuario, resumen):
    items = collections.OrderedDict()
    for f in hoja("Sistema_de_Inventario_CREFCONF.xlsx", "Inventario"):
        codigo = texto(f.get("Código"))
        nombre = texto(f.get("Producto"))
        if not nombre:
            continue
        k = clave_codigo(codigo) or "SINCOD" + clave(nombre)
        if k in items:
            avisos(f"Insumo repetido en la hoja, se usa la primera fila: {codigo} {nombre}")
            continue
        items[k] = {"codigo": codigo or None, "nombre": nombre, "categoria": texto(f.get("Categoría")) or "Sin categoría",
                    "unidad": texto(f.get("Unidad")).capitalize() or "Unidad", "final": monto(f.get("Existencias")) or CERO,
                    "minimo": monto(f.get("Stock Mínimo")) or CERO, "detalles": texto(f.get("Detalles")) or None,
                    "actualizado": fecha(f.get("Última Actualización")), "movs": []}
    for f in hoja("Sistema_de_Inventario_CREFCONF.xlsx", "Historial"):
        k = clave_codigo(f.get("Código"))
        cant = monto(f.get("Cantidad"))
        cuando = fecha(f.get("Fecha y Hora"))
        tipo = {"INGRESO": "Entrada", "EGRESO": "Salida"}.get(clave(f.get("Movimiento")))
        if not k or not cant or cant <= 0 or not cuando or not tipo:
            resumen["movimientos omitidos (datos incompletos)"] += 1
            continue
        if k not in items:
            items[k] = {"codigo": texto(f.get("Código")), "nombre": texto(f.get("Producto")) or texto(f.get("Código")),
                        "categoria": "Sin categoría", "unidad": "Unidad", "final": None, "minimo": CERO,
                        "detalles": "Solo aparece en el historial de movimientos", "actualizado": None, "movs": []}
        obs = f"Solicitante: {nombre_bonito(texto(f.get('Solicitante')))}."
        if texto(f.get("Observaciones")):
            obs += " " + texto(f.get("Observaciones"))
        items[k]["movs"].append((cuando, tipo, cant, obs))

    codigos = set()
    todos = []
    for i, (k, it) in enumerate(items.items(), start=1):
        movs = sorted(it["movs"])
        neto, minimo_acum = CERO, CERO
        for _, tipo, cant, _ in movs:
            neto += cant if tipo == "Entrada" else -cant
            minimo_acum = min(minimo_acum, neto)
        final = it["final"] if it["final"] is not None else max(CERO, neto)
        # saldo de apertura: el necesario para que ninguna salida deje stock negativo
        apertura = max(CERO, final - neto, -minimo_acum)
        ajuste = apertura + neto - final
        codigo = (it["codigo"] or f"SIN-COD-{i:03d}")[:50]
        base, j = codigo, 2
        while codigo.upper() in codigos:
            codigo = f"{base}-{j}"
            j += 1
        codigos.add(codigo.upper())
        out(f"""WITH x AS (INSERT INTO insumo (codigo_sku, nombre, categoria, unidad_medida, stock_inicial, existencias_actuales,
  stock_minimo, detalles) SELECT {sql(codigo)}, {sql(it['nombre'][:150])}, {sql(it['categoria'][:50])}, {sql(it['unidad'][:20])},
  {apertura}, {apertura}, {it['minimo']}, {sql(it['detalles'])}
  WHERE NOT EXISTS (SELECT 1 FROM insumo WHERE upper(codigo_sku) = upper({sql(codigo)})) RETURNING id_insumo)
INSERT INTO imp_insumo SELECT {sql(k)}, id_insumo FROM x;""")
        for cuando, tipo, cant, obs in movs:
            todos.append((cuando, k, tipo, cant, obs))
        if ajuste > 0:
            fin = (movs[-1][0] if movs else dt.datetime(2026, 9, 28)) + dt.timedelta(minutes=1)
            todos.append((fin, k, "Salida", ajuste, "Ajuste al importar: cuadra el stock con las existencias de la hoja."))
            resumen["ajustes de stock al importar"] += 1
        it["codigo_final"] = codigo
        resumen["insumos"] += 1
    for cuando, k, tipo, cant, obs in sorted(todos, key=lambda t: t[0]):
        out(f"""INSERT INTO movimiento_inventario (id_insumo, id_usuario_solicitante, tipo_movimiento, cantidad, observaciones, fecha_hora)
SELECT id, {usuario('almacen')}, {sql(tipo)}, {cant}, {sql(obs[:500])}, {sql(cuando)} FROM imp_insumo WHERE k = {sql(k)};""")
        resumen["movimientos de inventario"] += 1
    for k, it in items.items():
        ultima = it["actualizado"] or (max(m[0] for m in it["movs"]) if it["movs"] else None)
        if ultima:
            out(f"UPDATE insumo SET ultima_actualizacion = {sql(ultima)} WHERE id_insumo = (SELECT id FROM imp_insumo WHERE k = {sql(k)});")


# ============================================================================ poleras de clubes (stock en almacen)

def stock_de_clubes(out, resumen):
    """Poleras de hincha Oriente Petrolero / Blooming: stock por talla (pestaña CONTROL TOTAL)."""
    archivo = DATOS / "ORIENTE_BLOOMING.xlsx"
    if not archivo.exists():
        return
    import openpyxl
    ws = next(w for w in openpyxl.load_workbook(archivo, data_only=True, read_only=True).worksheets
              if w.title.strip() == "CONTROL TOTAL")
    filas = [[texto(c) for c in f] for f in ws.iter_rows(values_only=True)]
    for club, col in (("Oriente Petrolero", 0), ("Blooming", 3)):
        producto = f"Polera {club} (hincha)"
        out(f"""INSERT INTO producto (id_tipo_producto, nombre, linea, descripcion, precio_base)
SELECT (SELECT MIN(id_tipo_producto) FROM tipo_producto WHERE nombre = 'Polera'), {sql(producto)}, 'Premium',
       'Polera oficial para venta directa (hoja ORIENTE-BLOOMING)', 150
WHERE NOT EXISTS (SELECT 1 FROM producto WHERE nombre = {sql(producto)});""")
        dentro = False
        for f in filas:
            celda = f[col] if len(f) > col else ""
            if clave(celda) == "TALLA":
                dentro = True
                continue
            if dentro and clave(celda).startswith("TOTAL"):
                break
            if not dentro or not celda:
                continue
            for sexo, c in (("Hombre", col + 1), ("Mujer", col + 2)):
                cant = monto(f[c]) if len(f) > c else None
                if cant and cant > 0:
                    out(f"""INSERT INTO stock_producto (id_producto, tipo_almacen, cantidad, precio_remate, ubicacion_almacen, motivo_ingreso)
VALUES ((SELECT MIN(id_producto) FROM producto WHERE nombre = {sql(producto)}), 'Remate', {int(cant)}, 150,
        {sql(f'Talla {celda} · {sexo}')}, 'Stock de la hoja ORIENTE-BLOOMING (conteo del almacén)');""")
                    resumen["stock de poleras de club (filas)"] += 1
    # STRIVO EXCLUSIVAS no se pudo descargar entero: stock leido de su pestaña CONTROL TOTAL
    producto = "Polera Strivo edición exclusiva"
    out(f"""INSERT INTO producto (id_tipo_producto, nombre, linea, descripcion, precio_base)
SELECT (SELECT MIN(id_tipo_producto) FROM tipo_producto WHERE nombre = 'Polera'), {sql(producto)}, 'Premium',
       'Polera para venta directa (hoja STRIVO EXCLUSIVAS)', 150
WHERE NOT EXISTS (SELECT 1 FROM producto WHERE nombre = {sql(producto)});""")
    for version, cant in (("1ra versión", 1), ("2da versión", 2), ("3ra versión", 4)):
        out(f"""INSERT INTO stock_producto (id_producto, tipo_almacen, cantidad, precio_remate, ubicacion_almacen, motivo_ingreso)
VALUES ((SELECT MIN(id_producto) FROM producto WHERE nombre = {sql(producto)}), 'Remate', {cant}, 150,
        {sql(version)}, 'Stock de la hoja STRIVO EXCLUSIVAS (conteo del almacén)');""")
        resumen["stock de poleras de club (filas)"] += 1


if __name__ == "__main__":
    SALIDA.mkdir(exist_ok=True)
    sentencias, resumen = generar()
    (SALIDA / "carga.sql").write_text("\n".join(sentencias) + "\n", encoding="utf-8")
    lineas = [f"{k}: {v}" for k, v in sorted(resumen.items())] + ["", f"Avisos ({len(avisos)}):"] + [f"  - {a}" for a in avisos]
    (SALIDA / "resumen.txt").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    print("\n".join(lineas[:40]))
    print(f"\nSQL: {SALIDA / 'carga.sql'} ({len(sentencias)} sentencias)")
