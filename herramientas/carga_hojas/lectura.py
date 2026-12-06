"""Lectura y limpieza de las hojas de calculo de CRECONF.

Las hojas se llenaron a mano: fechas en varios formatos, montos con coma
decimal o punto de miles, celdas con "#VALUE!", numeros de hoja repetidos.
Aqui se normaliza todo a tipos de Python; si un valor no se puede
interpretar se devuelve None (y el generador decide que hacer).
"""
import datetime as dt
import re
import unicodedata
from decimal import Decimal, InvalidOperation, ROUND_HALF_UP
from pathlib import Path

import openpyxl

DATOS = Path(__file__).parent / "datos"
ZONA = "-04"  # America/La_Paz (sin horario de verano)


def hoja(archivo, pestana, fila_encabezado=1):
    """Filas de una pestaña como diccionarios {encabezado: valor}. Omite filas vacias."""
    wb = openpyxl.load_workbook(DATOS / archivo, data_only=True, read_only=True)
    ws = next(w for w in wb.worksheets if w.title.strip() == pestana.strip())
    filas = list(ws.iter_rows(values_only=True))
    encabezado = [texto(c) for c in filas[fila_encabezado - 1]]
    salida = []
    for fila in filas[fila_encabezado:]:
        if not any(texto(c) for c in fila):
            continue
        salida.append({encabezado[i]: fila[i] for i in range(min(len(encabezado), len(fila))) if encabezado[i]})
    return salida


def texto(v):
    if v is None:
        return ""
    if isinstance(v, float) and v.is_integer():
        v = int(v)
    return re.sub(r"\s+", " ", str(v)).strip()


def sin_tildes(s):
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")


def clave(s):
    """Para comparar nombres: mayusculas, sin tildes, sin espacios dobles."""
    return re.sub(r"\s+", " ", sin_tildes(texto(s)).upper()).strip()


# "JOAN BENIANO 2DO", "OSWALDO RUTH 3ER PEDIDO", "MITZY ESCOBAR-2DO PEDIDO" -> cliente base
_ORDINAL = re.compile(r"[\s\-]*(\d+\s*(DO|RO|ER|TO|VO|MO|NO|ERO)|SEGUNDO|TERCER|TERCERO|CUARTO|QUINTO|SEXTO)"
                      r"(\s+PEDIDO)?\s*$")


def cliente_base(nombre):
    return _ORDINAL.sub("", clave(nombre)).strip(" -")


def nombre_bonito(nombre):
    """DAN CUELLAR -> Dan Cuellar (respeta siglas cortas como SRL)."""
    partes = []
    for p in texto(nombre).split(" "):
        partes.append(p if (p.isupper() and len(p) <= 3 and p.isalpha() and p not in ("DE", "LA", "EL", "Y")) else p.capitalize())
    return " ".join(partes)


def fecha(v):
    """datetime (hora local de Bolivia) o None. Solo acepta fechas razonables (2026)."""
    if v is None or v == "":
        return None
    if isinstance(v, dt.datetime):
        f = v
    elif isinstance(v, dt.date):
        f = dt.datetime(v.year, v.month, v.day)
    else:
        s = texto(v)
        f = None
        for formato in ("%d/%m/%Y %H:%M:%S", "%d/%m/%Y %H:%M", "%d/%m/%Y", "%d/%m/%y", "%Y/%m/%d", "%Y-%m-%d %H:%M:%S",
                        "%Y-%m-%d"):
            try:
                f = dt.datetime.strptime(s, formato)
                break
            except ValueError:
                continue
        if f is None:
            return None
    if f.year != 2026:
        return None
    return f.replace(microsecond=0)


def monto(v):
    """Decimal o None. '1.590,00' -> 1590.00 ; '507,5' -> 507.5 ; '1.500' -> 1500."""
    if v is None or v == "":
        return None
    if isinstance(v, (dt.date, dt.datetime)):
        return None
    if isinstance(v, (int, float)):
        return Decimal(str(v)).quantize(Decimal("0.01"), ROUND_HALF_UP)
    s = texto(v).replace("Bs", "").replace(" ", "")
    if not s or "#" in s or re.fullmatch(r"\d{1,2}/\d{1,2}/\d{2,4}", s):
        return None
    if "," in s and "." in s:
        s = s.replace(".", "").replace(",", ".")
    elif "," in s:
        s = s.replace(",", ".")
    elif re.fullmatch(r"-?\d{1,3}(\.\d{3})+", s):
        s = s.replace(".", "")
    try:
        return Decimal(s).quantize(Decimal("0.01"), ROUND_HALF_UP)
    except InvalidOperation:
        return None


def telefono(v):
    digitos = re.sub(r"\D", "", texto(v))
    return digitos if len(digitos) >= 7 else None


def sql(v):
    """Literal SQL."""
    if v is None:
        return "NULL"
    if isinstance(v, bool):
        return "TRUE" if v else "FALSE"
    if isinstance(v, (int, Decimal)):
        return str(v)
    if isinstance(v, dt.datetime):
        return "'" + v.strftime("%Y-%m-%d %H:%M:%S") + ZONA + "'"
    if isinstance(v, dt.date):
        return "'" + v.isoformat() + "'"
    return "'" + str(v).replace("'", "''") + "'"
