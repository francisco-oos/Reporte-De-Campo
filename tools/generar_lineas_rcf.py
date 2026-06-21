"""
Convierte un JSON de líneas receptoras en .rcf cifrado para enviarlo por WhatsApp.
Uso:
    python generar_lineas_rcf.py samples/lineas_receptoras_ALACTE.json lineas_receptoras_ALACTE.rcf
"""
import base64
import hashlib
import json
import os
import sys
from pathlib import Path

try:
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
except ImportError:
    print("Instala dependencia: pip install cryptography")
    raise

APP_SECRET = "REPORTE_CAMPO_ALACTE_2026_CAMBIAR_ANTES_DE_PRODUCCION"


def encrypt_json(in_path: str, out_path: str) -> None:
    plain = Path(in_path).read_text(encoding="utf-8")
    json.loads(plain)  # valida que sí sea JSON
    key = hashlib.sha256(APP_SECRET.encode("utf-8")).digest()
    iv = os.urandom(12)
    data = AESGCM(key).encrypt(iv, plain.encode("utf-8"), None)
    envelope = {
        "format": "RCF-AES-GCM-v1",
        "iv": base64.b64encode(iv).decode("ascii"),
        "data": base64.b64encode(data).decode("ascii"),
    }
    Path(out_path).write_text(json.dumps(envelope, ensure_ascii=False, indent=2), encoding="utf-8")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print("Uso: python generar_lineas_rcf.py entrada.json salida.rcf")
        sys.exit(1)
    encrypt_json(sys.argv[1], sys.argv[2])
    print(f"Archivo generado: {sys.argv[2]}")
