# Java uygulaması

## Kurulum ve çalıştırma

1. Java JDK 21 veya üzeri ve PostgreSQL gerekir. Maven Wrapper projeye dahildir; ilk kullanımda internet gerekir.
2. Mevcut UTF8 veritabanın hazırsa yeniden kurma. Yalnızca yeni ve boş bir UTF8 veritabanı kurarken önce `db/schema.sql`, ardından `db/seed.sql` çalıştırılır. Sunucu bu dosyaları otomatik çalıştırmaz.
3. Proje ana klasöründen Java klasörüne geç:

```powershell
cd backend-java
```

`local.properties` henüz yoksa örnek dosyayı kopyala:

```powershell
Copy-Item local.properties.example local.properties
```

Bu dosyaya kendi PostgreSQL bağlantı bilgilerini yaz. `DB_NAME`, kullandığın UTF8 veritabanının gerçek adı olmalıdır (`proje_erd_utf8` veya yeni kurulumda seçtiğin ad). Şifrenin etrafına tırnak ekleme. `local.properties` Git'e gönderilmez.

4. Sunucuyu başlat:

```powershell
.\mvnw.cmd spring-boot:run
```

Durdurmak için `Ctrl+C` kullan. Sunucu yeniden başlayınca tekrar giriş gerekir.

## Ekranlar ve roller

Adreslerin başı `http://127.0.0.1:8080` şeklindedir.

| Ekran | Adres | Yetki |
| --- | --- | --- |
| Giriş / ana menü | `/login.html`, `/index.html` | Tüm hesaplar |
| Müşteriler | `/musteriler.html` | Admin ve proje uzmanı; silme yalnız admin |
| Ürünler | `/urunler.html` | Admin ve depo sorumlusu |
| Kategori ve tedarikçiler | `/tanimlar.html` | Admin ve depo sorumlusu |
| Stok ve kritik stok | `/stok.html` | Admin ve depo sorumlusu |
| Satın alma talepleri | `/satin-alma.html` | Admin ve depo sorumlusu |
| Kullanıcılar | `/kullanicilar.html` | Yalnız admin |
| İşlem kayıtları | `/islem-loglari.html` | Yalnız admin |
| Ürün kataloğu | `/urun-katalog.html` | Admin ve proje uzmanı |
| Proje oluşturma / taslak düzenleme | Ana menüde Projeler | Admin ve proje uzmanı; uzman kendi projelerini yönetir |
| Proje kalemleri, durum ve çıktılar | `/proje-islemleri.html` | Admin ve proje uzmanı; saha ekibi onaylı/tamamlanmış projelerin fiyatsız listesini görür ve onaylı kurulumu tamamlar |
| API test ekranı | `/docs` | İşlem yetkileri API'de kontrol edilir |

Örnek verilerde `admin`, `proje1`, `depo1`, `saha1` hesapları bulunur; örnek şifreleri `12345`tir. Yeni kullanıcı oluştururken şifre en az 8 karakter olmalıdır. Şifreler PBKDF2 özeti olarak saklanır.

## Temel iş kuralları

- Oturum, rol, proje sahipliği ve durum kontrolleri Java API'sinde yapılır. Saha ekibine fiyat alanları gönderilmez.
- Ürünler sıfır stokla açılır. Ürün düzenleme stok miktarını değiştirmez; açıklamalı stok girişi ayrı ekrandadır.
- Taslak projeye ürün eklenince stok düşer. Adet değişiminde fark işlenir; kalem silme veya proje iptalinde stok bir kez iade edilir.
- Stok azalırken kritik eşiğin altındaysa trigger talep oluşturur; bekleyen talep varsa ikincisini açmaz. Yalnız kritik stok ekranını açmak veya eşiği değiştirmek talep oluşturmaz. Bekleyen talepler yönetici ve depo sorumlusunun Yapılacaklar alanında görünür; açılışta, Yenile ile, sekmeye dönüldüğünde ve görünürken 60 saniyede bir yenilenir.
- Kullanıcı ve temel kayıtların başarılı ekleme/güncelleme/silme işlemleri, yapan kullanıcı ve kayıt numarasıyla loglanır. İşlem ve log aynı transaction içindedir; hata olursa birlikte geri alınır. Şifre veya özeti loglanmaz. İşlem kayıtları ekranı son 500 kaydı gösterir; eski eksik loglar sonradan üretilmez.
- Satın alma onayı ürünün teslim alınmasıdır: yordam stoğu artırır ve log oluşturur. Aynı talep tekrar onaylanamaz. Bu teslimat için ayrıca stok girişi yapılmaz.
- Onaylı projede kalemler değiştirilemez. Onaylı projeyi yalnız admin iptal edebilir; tamamlanan proje kapalıdır. Yalnız boş taslak silinebilir.
- İlişkili müşteri, ürün, kategori, tedarikçi ve proje sahibi kullanıcı korunur. Kendi admin hesabını kapatma/silme ve son aktif admin'i kaldırma engellenir.
- Fiyatlı teklif ve fiyatsız listede “Yazdır / PDF olarak kaydet” kullanılır. İşlem düğmeleri, sayfa başlığı ve durum mesajı yazdırmada gizlenir; proje/çıktı başlığı korunur.

## Kontroller

Java klasöründe, gerçek veritabanına bağlanmayan controller ve şifre testleri:

```powershell
.\mvnw.cmd "-Dtest=*ControllerTest,PasswordHasherTest,PasswordVerifierTest,PasswordRequestServiceTest,UserAuditTest,CurrencyServiceTest" test
```

Son kontrolde gerçek veritabanını kullanmayan 122 Java testi ve 10 JavaScript testi başarılıdır. Ekran mantığı testleri Node.js kuruluysa proje ana klasöründen çalıştırılabilir:

```powershell
node --test backend-java/src/test/js/critical-ui.test.cjs
```

Gerçek trigger, yordam, view ve proje → stok düşüşü → talep → satın alma onayı → stok artışı akışı ayrı test veritabanında denenmelidir. Bağlantı bilgileri değiştirilmeden önce hangi veritabanının kullanıldığı kontrol edilmelidir.
