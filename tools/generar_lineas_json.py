#!/usr/bin/env python3
"""
Genera un JSON de líneas receptoras para importar en la app Reporte de Campo.
Acepta un CSV/TXT con una línea por renglón o una columna llamada linea/linea_receptora.

Uso:
  python generar_lineas_json.py lineas.csv --proyecto ALACTE --version 2026-06-19 --salida lineas_alacte.json
"""
import argparse, csv, json, re
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('entrada')
parser.add_argument('--proyecto', default='ALACTE')
parser.add_argument('--version', default='base-local')
parser.add_argument('--brigada', default='')
parser.add_argument('--fecha-actualizacion', default='')
parser.add_argument('--salida', default='lineas_receptoras.json')
args = parser.parse_args()

text = Path(args.entrada).read_text(encoding='utf-8-sig')
lineas = []
try:
    rows = list(csv.DictReader(text.splitlines()))
    if rows and rows[0]:
        candidates = ['linea', 'linea_receptora', 'lr', 'LINEA', 'LÍNEA']
        key = next((c for c in candidates if c in rows[0]), None)
        if key:
            for r in rows:
                v = str(r.get(key, '')).strip()
                if re.fullmatch(r'-?\d+', v): lineas.append(int(v))
except Exception:
    pass

if not lineas:
    for token in re.findall(r'-?\d+', text):
        lineas.append(int(token))

out = {
    'proyecto': args.proyecto,
    'brigada': args.brigada,
    'version': args.version,
    'fecha_actualizacion': args.fecha_actualizacion,
    'lineas_receptoras': sorted(set(lineas))
}
Path(args.salida).write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
print(f'Generado {args.salida} con {len(out["lineas_receptoras"])} líneas')
