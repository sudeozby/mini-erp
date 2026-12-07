# Mini-ERP

Proje Bazlı Stok ve Tedarik Yönetim Sistemi — ders projesi.

**Teknolojiler:** Java / Spring Boot, PostgreSQL, HTML / JavaScript.

## Durum

- Veritabanı, örnek veriler ve ER diyagramı hazır.
- Giriş ekranı, oturum kontrolü, çıkış, rol bazlı temel menü ve API test ekranı hazır.
- Ürün listeleme, ekleme, güncelleme ve silme Java API'sinde ve ürün ekranında hazır.
- Kategori ve tedarikçi CRUD API'leri ile ortak yönetim ekranı hazır.
- Müşteri ekleme, listeleme, güncelleme ve silme Java API ve ekran üzerinden hazır.
- Proje listeleme ve taslak oluşturma API'leri hazır; diğer proje işlemleri geliştirme aşamasında.

## Klasörler

- `backend-java/`: Güncel Java sunucusu.
- `db/`: SQL dosyaları ve ER diyagramı.
- `backend-java/src/main/resources/static/`: Java sunucusunun sunduğu giriş, menü, ürün ve tanım yönetimi ekranları.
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
adresindedir. Yönetici ve depo sorumlusu için **Ürünler** kartı
http://127.0.0.1:8080/urunler.html sayfasını; **Kategoriler** ve
**Tedarikçiler** kartları http://127.0.0.1:8080/tanimlar.html sayfasını açar. Diğer kartların çoğu
geliştirme aşamasındadır. Giriş ve ürün ekranları Java API'sini aynı
adreste kullandığı için oturum çerezi isteklere eklenir. Ürün ekranı
`/api/urunler` ve `/api/urunler/secenekler` uçlarıyla PostgreSQL'deki
ürün, kategori ve tedarikçi kayıtlarını okur. Tanım yönetimi ekranı
`/api/kategoriler` ve `/api/tedarikciler` uçlarıyla bu iki tablodaki kayıtları yönetir.
