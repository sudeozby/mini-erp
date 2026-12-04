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

Deneme hesapları: `admin`, `proje1`, `depo1`, `saha1`. Yerel test şifreleri: `12345`.

Sunucu yeniden başlatılınca tekrar giriş gerekir. Sude'nin eski SQL_ASCII veritabanındaki metin sorunu devam ediyor; yeni UTF8 kurulumunda Java UTF8 okuma yolunu kullanır.

## Giriş ekranı

Sunucu açıkken http://127.0.0.1:8080/login.html adresinden giriş yap.
Başarılı girişte http://127.0.0.1:8080/index.html açılır. Ekranlar
Java sunucusuyla aynı adreste çalıştığı için oturum çerezi API isteklerine
otomatik eklenir. Menüde henüz geliştirilmemiş modüller yalnızca bilgi
amaçlı gösterilir. Müşteri API'sinde işlem yetkileri Java tarafında kontrol edilir; diğer modüllerin yetkileri geliştirilirken eklenecektir.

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
