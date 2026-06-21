"""
Lector de archivos .rcf de Reporte de Campo.
Uso:
    python leer_reporte_rcf.py reporte_campo_2026-06-19_1713_JUAN.rcf
"""
import base64
import hashlib
import json
import sys
from pathlib import Path

try:
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
except ImportError:
    print("Instala dependencia: pip install cryptography")
    raise

APP_SECRET = "REPORTE_CAMPO_ALACTE_2026_CAMBIAR_ANTES_DE_PRODUCCION"


def decrypt_rcf(path: str) -> dict:
    envelope = json.loads(Path(path).read_text(encoding="utf-8"))
    if envelope.get("format") != "RCF-AES-GCM-v1":
        raise ValueError("Formato no compatible")
    key = hashlib.sha256(APP_SECRET.encode("utf-8")).digest()
    iv = base64.b64decode(envelope["iv"])
    data = base64.b64decode(envelope["data"])
    plain = AESGCM(key).decrypt(iv, data, None)
    return json.loads(plain.decode("utf-8"))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print("Uso: python leer_reporte_rcf.py archivo.rcf")
        sys.exit(1)
    report = decrypt_rcf(sys.argv[1])
    print(json.dumps(report, ensure_ascii=False, indent=2))
