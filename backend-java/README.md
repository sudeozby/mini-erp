# Mini-ERP Java sunucusu

Bu klasör Java geçişinin başlangıcıdır. Python sürümü `backend/` altında korunur.
Web sunucusu, PostgreSQL bağlantısı, giriş, oturum kontrolü, çıkış ve /docs test ekranı hazırdır.

## Gerekenler

Java JDK 21 veya üzeri; mevcut bilgisayarda JDK 24.0.1 kullanılıyor.
Maven Wrapper, Maven'i ilk çalıştırmada indirir; ayrıca Maven kurulumu gerekmez.
İlk derlemede internet erişimi gerekir.

## Çalıştırma

Proje ana klasöründeki PowerShell terminalinden:

```powershell
cd backend-java
.\mvnw.cmd spring-boot:run
```

`JAVA_HOME` hatası alınırsa JDK klasörünü kontrol et. Bu bilgisayarda:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-24'
.\mvnw.cmd spring-boot:run
```

Tarayıcıda <http://127.0.0.1:8080/> aç:

```json
{"mesaj":"Mini-ERP Java sunucusu calisiyor!"}
```

Durdurmak için sunucunun terminalinde Ctrl+C kullan.
Python sunucusu 8000, bu Java sunucusu 8080 portunu kullanır.
Java test ekranı: <http://127.0.0.1:8080/docs>.

## Dosyalar

- `pom.xml`: Java hedef sürümü, paketler ve derleme ayarları.
- `mvnw.cmd`, `mvnw`, `.mvn/`: Maven Wrapper.
- `src/main/java/com/minierp/MiniErpApplication.java`: Uygulamayı başlatır.
- `src/main/java/com/minierp/StatusController.java`: GET / isteğine yanıt verir.
- `src/main/resources/application.properties`: Uygulama adı, adres ve port.
- `src/test/`: Spring başlangıç projesinin uygulama açılış kontrolü.
- `target/`: Derleme çıktıları; Git'e dahil edilmez.

Paketlemek ve başlangıç kontrolünü çalıştırmak için:

```powershell
.\mvnw.cmd verify
```

Mevcut proje_erd kurulu olduğundan SQL kurulum dosyalarını yeniden çalıştırma.

## PostgreSQL bağlantısı

`backend-java/local.properties.example` dosyasını `backend-java/local.properties`
olarak kopyala. Kendi veritabanı bilgilerini yaz. `.properties` dosyasında
şifrenin etrafına tırnak koyma; `local.properties` Git dışında tutulur.
Mevcut bilgisayarda Python ayarları bu yerel dosyaya kopyalanmıştır.
Ortam değişkenleri dosyadaki ayarların önüne geçebilir.

Sunucuyu yeniden başlatıp <http://127.0.0.1:8080/api/database-status> aç.
Beklenen alanlar `veritabani`, `kullanici`, `kodlama`.
Bu sorgu sadece bağlantı bilgisini okur. SQL dosyaları otomatik çalıştırılmaz.

Mevcut `proje_erd` veritabanı SQL_ASCII ve örnek Türkçe metinleri Windows-1254
kodlamasındadır. Bu kontrol Türkçe tablo verisi okumaz. pgJDBC UTF-8 kullanır;
Kullanıcı ad alanı için aşağıda açıklanan okuma uyarlaması uygulanmıştır; diğer metin alanları ve yazma işlemleri henüz ele alınmamıştır.

## Kullanici okuma asamasi

`UserRepository.findByUsername` yalnizca parametreli SELECT yapar.
`DatabaseUser` kullanici bilgisini sunucu icinde tasir; sifre ozeti JSON ve
metin gosteriminden gizlenir. Giris endpointi bu siniflari kullanir.

SQL_ASCII veritabanindaki ad alaninin ham baytlari bytea olarak alinir ve
bu veritabani icin dogrulanan Windows-1254 ile Java'da okunur. UTF8 veritabaninda
UTF-8 kullanilir. Bu sadece mevcut veriyi okuma uyarlamasidir; veritabanini
ve harf yerine saklanmis backslash-u metinlerini duzeltmez. Diger metin
alanlarinin okuma/yazma islemleri ilerleyen asamada ayrica ele alinmalidir.

Gercek proje_erd uzerinde yalnizca okuma yapan kontrolu calistirmak icin
backend-java klasorunde:

```powershell
.\mvnw.cmd '-Dmini.erp.database.test=true' '-Dtest=UserRepositoryReadTest' test
```

Bu kontrol yerel ayarlar ve mevcut ornek hesaplari gerektirir. Normal
`mvnw.cmd test` calistirmasinda bu veritabani kontrolu otomatik yapilmaz.

## Sifre dogrulama asamasi

`PasswordVerifier.verify(girilenSifre, kayitliOzet)`, Python ile ayni
PBKDF2-HMAC-SHA256 bicimini kullanir: 600000 tekrar, 16 bayt salt,
32 bayt ozet. Yalnizca dogru/yanlis sonucunu dondurur; kayitlari degistirmez.
Giris ve oturum islemleri bu sinifi kullanir.

Yerel algoritma kontrolleri ve mevcut veritabaninda salt okunur kontroller:

```powershell
.\mvnw.cmd '-Dmini.erp.database.test=true' '-Dtest=PasswordVerifierTest,UserRepositoryReadTest' test
```

## Java girisi ve oturum olusturma

`POST /api/login` JSON olarak `kullanici_adi` ve `sifre` alir.
Basarili giriste yalnizca kullanici bilgileri ve mesaj doner; sifre ozeti donmez.
Servlet oturumu sunucu bellegindedir. `userId` ve sekiz saatlik mutlak son tarih
saklanir; kullanici/sifre/oturum kaydi veritabanina yazilmaz.
Yeni giris onceki oturumu gecersiz kilar. Yanlis bilgiler 401, pasif hesap 403,
eksik veya bos alanlar 422 dondurur. Yerel HTTP icin cookie Secure=false,
HttpOnly=true, SameSite=Strict ayarlanmistir.

Oturum sorgusu ve cikis asagidaki bolumde aciklanmistir. CRUD ve ekran yetkileri henuz eklenmedi.
Giris isteginin body ornegi:

```json
{"kullanici_adi":"admin","sifre":"12345"}
```

Salt okunur giris testleri:

```powershell
.\mvnw.cmd '-Dmini.erp.database.test=true' '-Dtest=LoginReadTest' test
```

## Oturum sorgulama ve cikis

- `GET /api/me`: Oturum ve sekiz saatlik mutlak son tarih kontrol edilir.
  Kullanici ID'si ile veritabanindan guncel rol ve aktiflik okunur.
  Oturum yoksa/suresi dolmussa, hesap pasifse veya bulunamazsa 401 doner.
- `POST /api/logout`: Sunucu oturumunu gecersiz kilar ve cerezini siler.
  Zaten cikis yapilmisken de 200 doner. Veritabanina yazma yapilmaz.


Salt okunur akisi kontrol etmek icin:

```powershell
.\mvnw.cmd '-Dmini.erp.database.test=true' '-Dtest=SessionReadTest' test
```

Pasif/silinmis hesap senaryolari gercek kayitlara dokunmadan bellek ornekleriyle denenir.

## API test ekrani

<http://127.0.0.1:8080/docs> uzerinden Try it out ve Execute ile test yapilabilir.
Giris, oturum sorgusu ve cikis; admin, proje1, depo1 ve saha1 hesaplariyla dogrulandi.
Test hesaplarinin sifresi yalnizca yerel ders gelistirmesi icin 12345'tir.
