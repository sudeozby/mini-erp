# Mini-ERP

Proje Bazlı Stok ve Tedarik Yönetim Sistemi — ders projesi.

**Teknolojiler:** Java / Spring Boot, PostgreSQL, HTML / JavaScript.

## Mevcut durum

- Giriş, sunucuda doğrulanan oturum, çıkış ve dört rol için yetki kontrolleri hazır.
- Müşteri, ürün, kategori, tedarikçi ve kullanıcı yönetimi hazır.
- Proje oluşturma, taslak düzenleme, ürün/kalem yönetimi, onay, iptal ve kurulum tamamlama hazır.
- Stok girişi, kritik stok listesi, otomatik satın alma talebi, satın alma onayı/iptali ve işlem kayıtları hazır.
- Fiyatlı teklif ve fiyatsız malzeme listesi yazdırılabilir; tarayıcıdan PDF olarak kaydedilebilir.
- PostgreSQL şeması 9 tablo, 3 trigger, 2 stored procedure ve 2 view içerir. Örnek veriler ve ER diyagramı `db/` klasöründedir.

## Klasörler

- `backend-java/`: Güncel Java uygulaması ve testleri.
- `backend-java/src/main/resources/static/`: Uygulama ekranları.
- `db/`: Şema, örnek veriler, geçiş dosyaları ve ER diyagramı.
- `backend/`: Korunan eski Python sürümü.

## Kurulum

Güncel ortak dal `java-gecis`:

```powershell
git clone -b java-gecis https://github.com/sudeozby/mini-erp.git
cd mini-erp
```

Kurulum ve çalıştırma adımları: [Java rehberi](backend-java/README.md).

UTF8 veritabanı kullanılır. Bağlantı adı `backend-java/local.properties` içindeki `DB_NAME` değeridir; mevcut kurulumda `proje_erd_utf8`, yeni bir kurulumda `proje_erd` olabilir. Tablolar pgAdmin veya DBeaver ile incelenebilir.

## Ekranlar

Sunucu çalışırken [giriş](http://127.0.0.1:8080/login.html), [ana menü](http://127.0.0.1:8080/index.html) ve [API test ekranı](http://127.0.0.1:8080/docs) açılabilir. Menü, giriş yapılan kullanıcının rolüne göre çalışan ekranları gösterir.
