# Mini-ERP

Proje Bazlı Stok ve Tedarik Yönetim Sistemi — ders projesi.

**Teknolojiler:** Java / Spring Boot, PostgreSQL, HTML / JavaScript.

## Durum

- Veritabanı, örnek veriler ve ER diyagramı hazır.
- Giriş ekranı, oturum kontrolü, çıkış, rol bazlı temel menü ve API test ekranı hazır.
- Müşteri ekleme, listeleme, güncelleme ve silme Java API ve ekran üzerinden hazır.
- Proje listeleme ve taslak oluşturma API'leri hazır; ürün CRUD'u ve diğer proje işlemleri geliştirme aşamasında.

## Klasörler

- `backend-java/`: Güncel Java sunucusu.
- `db/`: SQL dosyaları ve ER diyagramı.
- backend-java/src/main/resources/static/: Java sunucusunun sunduğu giriş ve temel menü ekranları.
- `backend/`: Korunan eski Python sürümü.

## Kurulum

Java sürümü `java-gecis` dalındadır:

```powershell
git clone -b java-gecis https://github.com/sudeozby/mini-erp.git
cd mini-erp
```

Devamı: [Java kurulum ve çalıştırma](backend-java/README.md).

Mevcut veritabanının adı **proje_erd**. Tabloları pgAdmin veya DBeaver ile inceleyebilirsin.

## Arayüz

Java sunucusu çalışırken giriş ekranı http://127.0.0.1:8080/login.html,
oturum açıldıktan sonraki temel menü http://127.0.0.1:8080/index.html
adresindedir. Menüdeki diğer modüller geliştirme aşamasındadır ve henüz
tıklanabilir değildir. Ekranlar mevcut /api/login, /api/me ve
/api/logout uçlarını kullanır. Eski frontend/ içindeki boş yer
tutucu dosyalar kaldırılmıştır.
