# Mini-ERP

Proje Bazlı Stok ve Tedarik Yönetim Sistemi — ders projesi.

**Teknolojiler:** Java / Spring Boot, PostgreSQL, HTML / JavaScript.

## Mevcut durum

- Giriş, sunucuda doğrulanan oturum, çıkış ve dört rol için yetki kontrolleri hazır.
- Müşteri, ürün, kategori, tedarikçi ve kullanıcı yönetimi hazır.
- Kullanıcı kendi şifresini değiştirir; unutulan şifreyi yönetici geçici şifreyle sıfırlar. Geçici şifre sonraki girişte değiştirilir; eski oturumlar geçersiz olur. Yeni şifreler 8–256 karakterdir.
- Açılır menü, ayrı proje sayfası, müşteri/ürün sekmeleri, stok sekmeleri ve listelerde arama/sayfalama bulunur. Yöneticinin Yapılacaklar alanında taslak projeler ve şifre talepleri; yönetici ve depo sorumlusunda bekleyen satın alma talepleri gösterilir.
- Proje oluşturma, taslak düzenleme, ürün/kalem yönetimi, onay, iptal ve kurulum tamamlama hazır.
- Stok girişi, kritik stok listesi, otomatik satın alma talebi, satın alma onayı/iptali ve işlem kayıtları hazır.
- Proje toplamı ve birim fiyatlarda tarihli TCMB USD/EUR bilgi karşılıkları gösterilir; kayıtlı TL fiyatlar değiştirilmez. İnternet/kur kaynağı yoksa TL işlemleri devam eder.
- Şifre sıfırlama talepleri giriş veya hesap ekranından iletilir; yönetici ana sayfasında ve kullanıcı listesinde görünür. Talepler tek başına şifreyi değiştirmez.
- Tedarikçilerde yalnız telefon bilgisi tutulur; veritabanındaki alan adı `iletisim` olarak korunur.
- Fiyatlı teklif ve fiyatsız malzeme listesi yazdırılabilir; tarayıcıdan PDF olarak kaydedilebilir.
- PostgreSQL şeması 9 tablo, 3 trigger, 2 stored procedure ve 2 view içerir. Örnek veriler ve ER diyagramı `db/` klasöründedir.

## Klasörler

- `backend-java/`: Güncel Java uygulaması ve testleri.
- `backend-java/src/main/resources/static/`: Uygulama ekranları.
- `db/`: Şema, örnek veriler, geçiş dosyaları ve ER diyagramı.

## Kurulum

Güncel ortak dal `main`:

```powershell
git clone -b main https://github.com/sudeozby/mini-erp.git
cd mini-erp
```

Kurulum ve çalıştırma adımları: [Java rehberi](backend-java/README.md).

UTF8 veritabanı kullanılır. Bağlantı adı `backend-java/local.properties` içindeki `DB_NAME` değeridir; mevcut kurulumda `proje_erd_utf8`, yeni bir kurulumda `proje_erd` olabilir. Tablolar pgAdmin veya DBeaver ile incelenebilir.

## Ekranlar

Sunucu çalışırken [giriş](http://127.0.0.1:8080/login.html), [ana menü](http://127.0.0.1:8080/index.html) ve [API test ekranı](http://127.0.0.1:8080/docs) açılabilir. Menü, giriş yapılan kullanıcının rolüne göre çalışan ekranları gösterir.

Mevcut kurulumda yalnız telefon düzenine dönüş için `db/tedarikci_telefon_duzenle.sql` kullanılır. Yeni kurulum şeması ve örnek veriler zaten yalnız telefon içerir.

Kullanıcı, müşteri, kategori, tedarikçi, ürün, proje ve proje kalemi ekleme, güncelleme ve silme işlemleri; işlemi yapan kullanıcı ve kayıt numarasıyla mevcut işlem loguna yazılır. Şifreler ve şifre özetleri log açıklamasına eklenmez. Bekleyen satın alma talepleri yönetici ve depo sorumlusunun Yapılacaklar listesinde görünür; liste sayfa açılışında, Yenile ile, sekmeye dönüldüğünde ve açıkken 60 saniyede bir yenilenir. Önceden loglanmamış eski işlemler geriye dönük oluşturulmaz.
