"""Crea una base SQLite como la dejaría la versión N de la app, a partir del esquema que exporta Room.

Sirve para probar una migración de verdad: se instala la app nueva, se copia esta base a su carpeta de
datos y se abre la app. Room ve la versión vieja y debe migrarla conservando las filas.

    python tools/make_schema_db.py app/schemas/com.arely.dosisruido.data.AppDatabase/1.json salida.db --con-datos

`--con-datos` agrega dos jornadas de ejemplo (una cerrada y una abierta) solo si el esquema es el de `jornada`
de la versión 1; para versiones futuras hay que adaptar `insert_sample_rows`.
"""

import argparse
import json
import sqlite3
import sys
from pathlib import Path


def build(schema_path: Path, out: Path) -> int:
    db = json.loads(schema_path.read_text(encoding="utf-8"))["database"]
    if out.exists():
        out.unlink()
    con = sqlite3.connect(out)
    for entity in db["entities"]:
        table = entity["tableName"]
        con.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            con.execute(index["createSql"].replace("${TABLE_NAME}", table))
    for query in db["setupQueries"]:  # room_master_table con el identity hash de esa versión
        con.execute(query)
    con.execute(f"PRAGMA user_version = {db['version']}")
    con.commit()
    con.close()
    return db["version"]


def insert_sample_rows(out: Path) -> None:
    con = sqlite3.connect(out)
    rows = [
        # clientUuid, inicioMs, finMs, cerrada, laeq, max, dosisLow, dosis, dosisHigh, twa, estado, cobertura, nBolsillo, sinCalibrar, fuente, sincronizada
        ("v1-cerrada-0001", 1_762_000_000_000, 1_762_003_600_000, 1, 84.2, 97.5, 55.0, 80.0, 130.0, 83.9, "determined", 1.0, 120, 1, "MIC", 1),
        ("v1-abierta-0002", 1_762_100_000_000, 1_762_100_900_000, 0, 79.0, 90.1, 10.0, 15.0, 30.0, 70.0, "determined", 0.98, 0, 1, "UNPROCESSED", 0),
    ]
    con.executemany("INSERT INTO jornada VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", rows)
    con.commit()
    con.close()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("schema", type=Path)
    ap.add_argument("out", type=Path)
    ap.add_argument("--con-datos", action="store_true")
    args = ap.parse_args()
    version = build(args.schema, args.out)
    if args.con_datos:
        insert_sample_rows(args.out)
    print(f"Base de la versión {version} creada en {args.out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
