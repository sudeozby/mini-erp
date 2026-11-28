"""Mini-ERP uygulamasinin FastAPI giris noktasi."""

from contextlib import closing
import secrets
from threading import Lock
import time

from fastapi import Depends, FastAPI, HTTPException, Request, Response
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field
import psycopg2

from backend.database import get_db_connection
from backend.security import verify_password


app = FastAPI(title="Mini-ERP API")

# Yerel ders uygulamasi tek sunucu sureciyle calisir.
# Sunucu kapaninca bu bellek temizlenir; kullanicilar tekrar giris yapar.
SESSION_COOKIE = "mini_erp_session"
SESSION_SECONDS = 8 * 60 * 60
sessions: dict[str, tuple[int, float]] = {}
session_lock = Lock()


class LoginRequest(BaseModel):
    kullanici_adi: str = Field(min_length=1, max_length=50)
    sifre: str = Field(min_length=1, max_length=256)


class UserInfo(BaseModel):
    id: int
    kullanici_adi: str
    ad_soyad: str
    rol: str


class LoginResponse(BaseModel):
    mesaj: str
    kullanici: UserInfo


@app.exception_handler(psycopg2.Error)
async def database_error_handler(request: Request, exc: psycopg2.Error):
    # Baglanti bilgileri ve SQL ayrintilari tarayiciya gonderilmez.
    return JSONResponse(
        status_code=503, content={"detail": "Veritabanina su anda ulasilamiyor."}
    )


def get_current_user(request: Request) -> dict:
    token = request.cookies.get(SESSION_COOKIE)
    with session_lock:
        session = sessions.get(token)
        if session and session[1] <= time.time():
            sessions.pop(token, None)
            session = None
    if session is None:
        raise HTTPException(status_code=401, detail="Lutfen giris yapin.")

    # Rol ve aktiflik bilgisi tarayicidan degil, her istekte veritabanindan okunur.
    with closing(get_db_connection()) as conn:
        with conn.cursor() as cur:
            cur.execute(
                "SELECT id, kullanici_adi, ad_soyad, rol, aktif_mi "
                "FROM kullanicilar WHERE id = %s", (session[0],)
            )
            user = cur.fetchone()
    if not user or not user["aktif_mi"]:
        with session_lock:
            sessions.pop(token, None)
        raise HTTPException(status_code=401, detail="Oturum gecersiz. Tekrar giris yapin.")
    return user


@app.get("/")
def root():
    """Sunucunun istek alip yanit verebildigini gosterir."""
    return {"mesaj": "Mini-ERP sunucusu calisiyor!"}


@app.post("/api/login", response_model=LoginResponse)
def login(data: LoginRequest, request: Request, response: Response):
    with closing(get_db_connection()) as conn:
        with conn.cursor() as cur:
            cur.execute(
                "SELECT id, kullanici_adi, ad_soyad, rol, aktif_mi, sifre_hash "
                "FROM kullanicilar WHERE kullanici_adi = %s",
                (data.kullanici_adi,),
            )
            user = cur.fetchone()

    # Olmayan kullanicida da ayni maliyette sifre kontrolu yapilir.
    dummy_hash = "pbkdf2_sha256$600000$" + "0" * 32 + "$" + "0" * 64
    valid = verify_password(data.sifre, user["sifre_hash"] if user else dummy_hash)
    if not user or not valid:
        raise HTTPException(status_code=401, detail="Kullanici adi veya sifre hatali.")
    if not user["aktif_mi"]:
        raise HTTPException(status_code=403, detail="Hesabiniz pasife alinmis.")

    token = secrets.token_urlsafe(32)
    now = time.time()
    with session_lock:
        for expired in [key for key, value in sessions.items() if value[1] <= now]:
            sessions.pop(expired, None)
        sessions.pop(request.cookies.get(SESSION_COOKIE), None)
        sessions[token] = (user["id"], now + SESSION_SECONDS)
    response.set_cookie(
        key=SESSION_COOKIE, value=token, max_age=SESSION_SECONDS,
        httponly=True, samesite="strict",
        secure=False,  # Yerel HTTP icin; HTTPS yayinda True olmalidir.
    )
    response.headers["Cache-Control"] = "no-store"
    return {"mesaj": "Giris basarili.", "kullanici": user}


@app.get("/api/me", response_model=UserInfo)
def me(response: Response, user: dict = Depends(get_current_user)):
    response.headers["Cache-Control"] = "no-store"
    return user


@app.post("/api/logout")
def logout(request: Request, response: Response):
    with session_lock:
        sessions.pop(request.cookies.get(SESSION_COOKIE), None)
    response.delete_cookie(SESSION_COOKIE, httponly=True, samesite="strict")
    response.headers["Cache-Control"] = "no-store"
    return {"mesaj": "Cikis yapildi."}
