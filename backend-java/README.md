# Java sunucusu

## Kurulum ve çalıştırma

1. Java JDK 21 veya üzeri ve PostgreSQL kurulu olmalı. Ayrıca Maven kurmana gerek yok; ilk çalıştırmada internet gerekir.
2. Veritabanı zaten kuruluysa tekrar kurma. Yeni bilgisayarda `proje_erd` adlı UTF8 veritabanı oluştur; önce `db/schema.sql`, sonra `db/seed.sql` çalıştır.
3. Proje ana klasöründen:

```powershell
cd backend-java
Copy-Item local.properties.example local.properties
```

Kopyalama komutunu yalnızca `local.properties` henüz yoksa kullan. Bu dosyaya kendi bağlantı bilgilerini yaz. `DB_NAME=proje_erd` olmalı; şifrenin etrafına tırnak ekleme. Dosya Git'e gönderilmez.

4. Sunucuyu başlat:

```powershell
.\mvnw.cmd spring-boot:run
```

Durdurmak için `Ctrl+C` kullan.

## Test ekranı

<http://127.0.0.1:8080/docs>

- `POST /api/login`: Giriş.
- `GET /api/me`: Oturumdaki kullanıcı.
- `POST /api/logout`: Çıkış.
- `GET /api/urunler`: Ürünleri kategori, tedarikçi, fiyat ve stok bilgileriyle listele.
- `GET /api/urunler/secenekler`: Ürün formu için kategori ve tedarikçi seçenekleri.
- `POST /api/urunler`, `PUT /api/urunler/{id}`, `DELETE /api/urunler/{id}`: Ürün ekle, güncelle ve sil.
- `GET /api/kategoriler`, `POST /api/kategoriler`, `PUT /api/kategoriler/{id}`, `DELETE /api/kategoriler/{id}`: Kategori yönetimi.
- `GET /api/tedarikciler`, `POST /api/tedarikciler`, `PUT /api/tedarikciler/{id}`, `DELETE /api/tedarikciler/{id}`: Tedarikçi yönetimi.

Deneme hesapları: `admin`, `proje1`, `depo1`, `saha1`. Yerel test şifreleri: `12345`.

Sunucu yeniden başlatılınca tekrar giriş gerekir. Ürün, kategori ve tedarikçi işlemleri UTF8 veritabanı gerektirir; SQL_ASCII veritabanında API açıklayıcı bir hata döndürür.

## Giriş ekranı

Sunucu açıkken http://127.0.0.1:8080/login.html adresinden giriş yap.
Başarılı girişte http://127.0.0.1:8080/index.html açılır. Ekranlar
Java sunucusuyla aynı adreste çalıştığı için oturum çerezi API isteklerine
otomatik eklenir. Menüde henüz geliştirilmemiş modüller yalnızca bilgi
amaçlı gösterilir; ürün işlemlerinin yetkileri Java API'sinde de denetlenir.

## Ürün yönetimi

Yönetici (`admin`) veya depo sorumlusu (`depo1`) hesabıyla giriş yapıp menüde **Ürünler** kartını aç. Sayfanın doğrudan adresi <http://127.0.0.1:8080/urunler.html>.

- Formdaki kategori ve tedarikçi listeleri veritabanındaki `kategoriler` ve `tedarikciler` tablolarından gelir. Boş bırakılabilirler.
- Yeni ürün `mevcut_stok = 0` ile açılır. Ürün düzenleme formu stok miktarını değiştirmez; stok girişi ayrı bir iş akışıdır.
- Fiyat değiştirilirse `trg_urun_fiyat_log` tetikleyicisi değişimi `islem_loglari` tablosuna kaydeder.
- `proje_kalemleri` veya `satin_alma_talepleri` içinde kullanılan ürün silinemez. Böylece proje ve satın alma kayıtları korunur.
- Proje uzmanı ile saha ekibinin ürün yönetimi API'sine erişimi yoktur. Menüde görülen proje uzmanı **Ürün Kataloğu** ayrı bir işlevdir.

Ürün API davranış testleri için `backend-java` klasöründe şu komutu çalıştır:

```powershell
.\mvnw.cmd -Dtest=ProductControllerTest test
```

Bu testler gerçek veritabanını değiştirmeden rol, stok, doğrulama ve silme kurallarını kontrol eder. Gerçek trigger ve veritabanı bağlantısı ayrıca yerel PostgreSQL üzerinde sınanmalıdır.

## Kategori ve tedarikçi yönetimi

`admin` veya `depo1` ile giriş yapınca menüdeki **Kategoriler** ve **Tedarikçiler** kartları <http://127.0.0.1:8080/tanimlar.html> sayfasının ilgili bölümünü açar. Bu sayfa `/api/kategoriler` ve `/api/tedarikciler` uçlarıyla kayıtları listeler, ekler, düzenler ve siler.

- `kategoriler`: `id` ve benzersiz `kategori_adi` tutar. `urunler.kategori_id` bu kimliğe bağlanır.
- `tedarikciler`: `id`, benzersiz `tedarikci_adi` ve isteğe bağlı `iletisim` tutar. `urunler.tedarikci_id` bu kimliğe bağlanır.
- Kullanılmayan bir kategori veya tedarikçi silinebilir. Ürüne bağlı olan kayıt silinirse ürünün sınıflandırma/tedarik bilgisi kaybolacağı için API `409` döndürür; önce ürün bağlantısı değiştirilmelidir.
- Yeni kategori veya tedarikçi, ürün formundaki seçim listesinde sayfa yenilenince görünür. Bu işlemler ürün stoğunu değiştirmez.

Controller davranış testleri gerçek veritabanına yazmadan çalışır:

```powershell
.\mvnw.cmd -Dtest=CategoryControllerTest,SupplierControllerTest test
```

Yerel PostgreSQL denemesinde her iki tabloda geçici kayıt ekleme, güncelleme ve silme; bağlı kayıtları silmenin `409` ile reddi doğrulandı. Deneme kayıtları kaldırıldı.

## Müşteri yönetimi

Giriş yaptıktan sonra /musteriler.html ekranını aç. Admin ve Proje Uzmanı
müşterileri listeleyebilir, ekleyebilir ve güncelleyebilir. Silme yalnızca
Admin için açıktır; projede kullanılan müşteri silinmez.

- GET /api/musteriler: Müşterileri listeler; proje formu id ve firma_adi alanlarını kullanır.
- POST /api/musteriler: Müşteri ekler.
- PUT /api/musteriler/{id}: Müşteriyi günceller.
- DELETE /api/musteriler/{id}: Müşteriyi siler; projede kullanılıyorsa 409 döner.

Müşteri API'si UTF8 veritabanı gerektirir. Eski SQL_ASCII veritabanındaki
müşterileri değiştirmeden önce ayrı UTF8 veritabanına taşıyıp doğrulayın.
