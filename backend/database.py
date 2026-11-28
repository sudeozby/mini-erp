"""PostgreSQL baglantisi ve yalnizca okuma yapan baglanti kontrolu."""

import os
from pathlib import Path

import psycopg2
from dotenv import load_dotenv
from psycopg2.extras import RealDictCursor


# Terminal hangi klasorde olursa olsun bu dosyanin yanindaki .env okunur.
load_dotenv(Path(__file__).resolve().with_name(".env"))


def get_db_connection():
    """Yeni baglanti acar. Kullanan kod is bitince baglantiyi kapatmalidir."""
    return psycopg2.connect(
        host=os.environ["DB_HOST"],
        port=os.environ["DB_PORT"],
        dbname=os.environ["DB_NAME"],
        user=os.environ["DB_USER"],
        password=os.getenv("DB_PASS", ""),
        connect_timeout=5,
        # Mevcut proje_erd SQL_ASCII; ornek metinler Windows-1254 ile kaydedilmis.
        # Bu baglantida mevcut Turkce metinlerin kodlamasini acikca belirtiyoruz.
        client_encoding="WIN1254",
        application_name="mini_erp",
        cursor_factory=RealDictCursor,
    )


def test_connection():
    """Veri degistirmeden baglanilan veritabanini kontrol eder."""
    conn = get_db_connection()
    try:
        with conn.cursor() as cur:
            cur.execute(
                "SELECT current_database() AS veritabani, "
                "current_user AS kullanici"
            )
            result = cur.fetchone()
            print(f"Baglanti basarili: {result['veritabani']} / {result['kullanici']}")
    finally:
        conn.close()


if __name__ == "__main__":
    try:
        test_connection()
    except (psycopg2.Error, KeyError):
        print(
            "Baglanti kurulamadi. PostgreSQL'in calistigini ve "
            "backend/.env icindeki adres, port, veritabani, kullanici ve sifreyi kontrol et."
        )
        raise SystemExit(1)
