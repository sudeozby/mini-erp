# Mini-ERP

Proje Bazlı Stok ve Tedarik Yönetim Sistemi — ders projesi.

**Teknolojiler:** Java / Spring Boot, PostgreSQL, HTML / JavaScript.

## Durum

- Veritabanı, örnek veriler ve ER diyagramı hazır.
- Giriş, oturum kontrolü, çıkış ve `/docs` test ekranı çalışıyor.
- CRUD işlemleri ve kullanıcı ekranları henüz geliştirilmedi.

## Klasörler

- `backend-java/`: Güncel Java sunucusu.
- `db/`: SQL dosyaları ve ER diyagramı.
- `frontend/`: Arayüz için ayrılan dosyalar.
- `backend/`: Korunan eski Python sürümü.

## Kurulum

Java sürümü `java-gecis` dalındadır:

```powershell
git clone -b java-gecis https://github.com/sudeozby/mini-erp.git
cd mini-erp
```

Devamı: [Java kurulum ve çalıştırma](backend-java/README.md).

Mevcut veritabanının adı **proje_erd**. Tabloları pgAdmin veya DBeaver ile inceleyebilirsin.
