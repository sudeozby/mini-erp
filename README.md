> **Java geçiş dalı:** Güncel Java kurulum ve çalıştırma bilgileri [backend-java/README.md](backend-java/README.md) dosyasındadır. Aşağıdaki ana rehber korunan Python sürümünü anlatır. Aynı `proje_erd` veritabanı kullanılır.

# Mini-ERP — Proje Bazlı Stok ve Tedarik Yönetim Sistemi

Müşteri projelerine ürün atayan, stok takibi yapan ve kritik stokta satın alma talebi oluşturan ders projesi. Python/FastAPI, PostgreSQL ve ilerleyen aşamada HTML/JavaScript arayüzü kullanılır.

## Mevcut durum

- 9 tablo, 3 trigger, 2 stored procedure ve 2 view hazır.
- Örnek veriler ve PBKDF2 ile saklanan test şifreleri hazır.
- Giriş, oturum sorgulama ve çıkış sunucuda çalışıyor.
- Yanlış şifre, olmayan kullanıcı, boş alan, dört rol ve pasif hesap senaryoları test edildi.
- CRUD ekranları ve API işlemleri henüz geliştirilmedi. Giriş ekranı diğer arayüzlerle birlikte hazırlanacak; `frontend/` dosyaları şimdilik boş.

## Klasörler

```text
ERP_proje/
├── backend/
│   ├── .env.example       # Paylaşılabilir ayar örneği
│   ├── .env               # Kişisel bağlantı ayarları; Git'e girmez
│   ├── database.py        # PostgreSQL bağlantısı
│   ├── security.py        # Şifre özeti doğrulama
│   ├── main.py            # FastAPI, giriş ve oturum işlemleri
│   └── requirements.txt   # Python paketleri
├── db/
│   ├── schema.sql         # Yeni veritabanının tam kurulumu
│   ├── seed.sql           # Örnek veriler
│   ├── migrations/        # Mevcut veritabanına uygulanacak güncellemeler
│   ├── mini_erp_erd.pgerd # Düzenlenebilir ER diyagramı
│   └── mini_erp_erd.pgerd.png
├── frontend/             # Arayüz için ayrılan dosyalar
└── .gitignore
```

## 1. Gerekenler

- Python 3.13 (mevcut geliştirme sürümü: 3.13.5).
- Çalışan PostgreSQL sunucusu ve pgAdmin.
- VS Code veya bir terminal. Git ile çalışılacaksa Git.

GitHub deposuna erişim yetkin varsa projeyi şu komutlarla indir:

```powershell
git clone https://github.com/sudeozby/mini-erp.git
cd mini-erp
```

Projeyi kendi bilgisayarına aldıktan sonra VS Code'da proje ana klasörünü aç. Aşağıdaki PowerShell komutları, `backend` klasörü içinden değil **proje ana klasöründen** çalıştırılır. Her bilgisayar kendi sanal ortamını ve `.env` dosyasını oluşturur.

## 2. Python ortamını oluştur

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r backend/requirements.txt
.\.venv\Scripts\python.exe -m pip check
```

VS Code'da `Ctrl + Shift + P` → `Python: Select Interpreter` üzerinden `.venv` ortamını seç. Yukarıdaki komutlar ortamın Python'unu doğrudan kullandığı için ayrıca aktivasyon komutu gerekmez.

## 3. PostgreSQL veritabanını kur

**Yeni kurulum:** pgAdmin'de doğru sunucuya bağlan. Databases → Create → Database yoluyla `proje_erd` adlı boş veritabanı oluştur. Yeni veritabanında Encoding değerini **UTF8** seç; gerekirse Definition bölümünde Template olarak `template0` kullan.

`proje_erd` üzerinde Query Tool aç ve dosyaları UTF-8 olarak açarak sırayla çalıştır:

1. `db/schema.sql`: Tabloları, trigger'ları, yordamları ve view'ları oluşturur. Yalnızca boş/yeni veritabanında çalıştır.
2. `db/seed.sql`: Test kullanıcılarını, müşterileri ve ürünleri ekler. Başarıyla bitince `COMMIT` görünür.

`seed.sql` hata verirse aynı Query Tool'da `ROLLBACK;` çalıştırıp hatayı çöz. Yeniden çalıştırma mevcut kayıtların şifrelerini, stoklarını veya fiyatlarını sıfırlamaz.

**Mevcut geliştirme veritabanı:** Sude'nin `proje_erd` veritabanı zaten kurulu ve güncel. Burada `schema.sql` yeniden çalıştırılmaz. `db/migrations/001_yordamlari_esitle.sql` eski kurulumdaki iki yordamı güncellemek içindir; Sude'nin veritabanına uygulanmıştır. Yeni kurulumda ayrıca gerekmez.

Mevcut geliştirme veritabanı `SQL_ASCII`, metinleri Windows-1254 kodlamasındadır. `database.py` bu nedenle bağlantıda `WIN1254` kullanır. UTF8 sunucuda PostgreSQL desteklenen Türkçe metinleri bu bağlantı kodlamasına dönüştürür. Bu mevcut ayar tüm Unicode karakterlerini desteklemez; genişletme aşamasında kodlamalar ayrıca ele alınmalıdır. Başka bir projeye ait `branch`, `logs`, `sales`, `staff` tabloları yeni kuruluma dahil değildir.

## 4. Kendi bağlantı ayarlarını yaz

```powershell
Copy-Item backend/.env.example backend/.env
```

Bu kopyalama adımı yalnızca `.env` henüz yoksa yapılır; var olan kişisel ayarlarının üzerine yazma.

`backend/.env` dosyasını kendi bilgisayarına göre düzenle:

```dotenv
DB_HOST=localhost
DB_PORT=5432
DB_NAME=proje_erd
DB_USER=postgres
DB_PASS=""
```

Şifre isteyen bağlantıda kendi PostgreSQL şifreni `DB_PASS` satırındaki çift tırnakların arasına yaz. Şifreyi sohbet, ekran görüntüsü veya Git üzerinden paylaşma. Yerel bağlantıda şifre sorulmaması diğer bilgisayarda da aynı ayarın geçerli olduğu anlamına gelmez.

Bağlantıyı kontrol et:

```powershell
.\.venv\Scripts\python.exe backend/database.py
```

Beklenen: `Baglanti basarili: proje_erd / postgres` (kullanıcı adın farklı olabilir).

## 5. Sunucuyu çalıştır

```powershell
.\.venv\Scripts\python.exe -m uvicorn backend.main:app --host 127.0.0.1 --port 8000
```

Terminal açık kalmalı. Durdurmak için `Ctrl + C` kullan. Kod değişikliği yaptıktan sonra bu komutla yeniden başlat.

- Sunucu kontrolü: <http://127.0.0.1:8000/>
- API test ekranı: <http://127.0.0.1:8000/docs>

8000 portu kullanımdaysa önce daha önce açılmış sunucu terminalini kontrol et. Oturum testleri boyunca aynı adresi kullan; `localhost` ve `127.0.0.1` arasında geçiş yapma.

## 6. Giriş ve oturum kontrolü

Aşağıdaki hesaplar yalnızca yerel geliştirme ve sunum içindir; hepsinin şifresi `12345`:

| Kullanıcı | Rol |
|---|---|
| admin | ADMIN |
| proje1 | PROJE_UZMANI |
| depo1 | DEPO_SORUMLUSU |
| saha1 | SAHA_EKIBI |

`/docs` üzerinde ilgili işlemi açıp `Try it out` ve `Execute` kullan:

1. `POST /api/login`: `{"kullanici_adi":"admin","sifre":"12345"}` gönder. Beklenen `200` ve kullanıcı bilgileri.
2. `GET /api/me`: Bilgi girmeden çalıştır. Beklenen `200` ve aynı kullanıcı. Tarayıcı oturum çerezini otomatik gönderir.
3. `POST /api/logout`: Beklenen `200`.
4. Yeniden `GET /api/me`: Beklenen `401`.

Yanlış şifre veya olmayan kullanıcı `401`, boş alanlar `422`, doğru şifreli pasif hesap `403` döndürür. Rol bilgisinin dönmesi, henüz yazılmamış CRUD işlemlerinin yetkilendirildiği anlamına gelmez.

Oturumlar sekiz saat geçerlidir ve sunucunun belleğinde tutulur. Sunucu yeniden başlatıldığında tekrar giriş gerekir. Mevcut ders sürümü tek sunucu süreciyle çalışır; birden fazla worker ile başlatılmaz.

## 7. Git ile çalışma

Yerel depo `main` dalıyla başlatılmış ve ilk haftanın altyapısı GitHub'a yüklenmiştir. Depo: <https://github.com/sudeozby/mini-erp>. `origin`, bu deponun yerel bağlantı adıdır. Projeyi klonlamak Git geçmişini de getirir; ZIP ile alınan dosyalarda geçmiş bulunmaz.

```powershell
git status
```

`.env`, `.venv`, Python geçici dosyaları ve yerel yordam yedekleri Git'e dahil edilmez. `.env.example`, SQL dosyaları, kaynak kodlar ve ER diyagramı paylaşılır.

Git kullanıcı adını/e-postanı kendi bilgilerinle ayarla; başka ekip üyesinin kimliğini kullanma. Özel depoda birlikte çalışmak için depo sahibinin arkadaşını ayrıca erişime davet etmesi gerekir.

## İlk kurulum kontrol listesi

- Paket kontrolü hatasız.
- Veritabanı bağlantısı başarılı.
- Örnek veriler: 4 kullanıcı, 4 kategori, 2 tedarikçi, 2 müşteri, 4 ürün.
- Ana sayfa ve `/docs` açılıyor.
- Giriş → oturum sorgusu → çıkış → erişimin reddedilmesi çalışıyor.
- Test sonunda `saha1` aktif durumda.

Bu rehber mevcut dosyalar ve yapılan kontroller temelinde hazırlanmıştır. İkinci bilgisayarda sıfırdan kurulum henüz denenmemiştir.
