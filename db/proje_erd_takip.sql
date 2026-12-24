-- PROJE_ERD TAKIP DOSYASI
-- pgAdmin: proje_erd > Query Tool > Open File ile bu dosyayi ac.
-- Bu dosya yalnizca SELECT sorgulari icerir; veri veya tablo degistirmez.
-- Her bolumu ayri secip Execute ile calistir; sonucu Data Output'ta incele.
-- Once 1. bolumde veritabani adinin proje_erd oldugunu kontrol et.
-- Sifreler ve sifre ozetleri hicbir sorguda gosterilmez.

-- 1. NEREYE BAGLIYIM? HANGI KARAKTER KODLAMASI KULLANILIYOR?
SELECT
    current_database() AS veritabani,
    current_user AS kullanici,
    inet_server_addr() AS sunucu_adresi,
    inet_server_port() AS port,
    current_setting('server_encoding') AS veritabani_kodlamasi,
    current_setting('client_encoding') AS baglanti_kodlamasi;

-- 2. PROJE TABLOLARINDA KAC KAYIT VAR?
SELECT 'kullanicilar' AS tablo, COUNT(*) AS kayit_sayisi FROM public.kullanicilar
UNION ALL SELECT 'musteriler', COUNT(*) FROM public.musteriler
UNION ALL SELECT 'kategoriler', COUNT(*) FROM public.kategoriler
UNION ALL SELECT 'tedarikciler', COUNT(*) FROM public.tedarikciler
UNION ALL SELECT 'urunler', COUNT(*) FROM public.urunler
UNION ALL SELECT 'projeler', COUNT(*) FROM public.projeler
UNION ALL SELECT 'proje_kalemleri', COUNT(*) FROM public.proje_kalemleri
UNION ALL SELECT 'satin_alma_talepleri', COUNT(*) FROM public.satin_alma_talepleri
UNION ALL SELECT 'islem_loglari', COUNT(*) FROM public.islem_loglari;

-- 3. KULLANICILAR: ADLAR, ROLLER VE AKTIFLIK (SIFRE YOK)
SELECT id, kullanici_adi, ad_soyad, rol, aktif_mi
FROM public.kullanicilar
ORDER BY id;

-- 4. MUSTERI METINLERI NASIL GORUNUYOR?
SELECT id, firma_adi, yetkili_kisi, sehir
FROM public.musteriler
ORDER BY id;

-- 5. KATEGORILER
SELECT id, kategori_adi
FROM public.kategoriler
ORDER BY id;

-- 6. TEDARIKCILER
SELECT id, tedarikci_adi
FROM public.tedarikciler
ORDER BY id;

-- 7. URUN ADLARI VE STOK DURUMU
SELECT id, urun_kodu, urun_adi, birim_fiyat, mevcut_stok, kritik_esik
FROM public.urunler
ORDER BY id;

-- 8. OTOMASYONLAR MEVCUT MU?
SELECT event_object_table AS tablo, trigger_name AS tetikleyici
FROM information_schema.triggers
WHERE trigger_schema = 'public'
  AND trigger_name IN ('trg_referans_no_uret', 'trg_kritik_stok_kontrol', 'trg_urun_fiyat_log')
ORDER BY tablo, tetikleyici;

SELECT routine_name AS yordam, routine_type AS tur
FROM information_schema.routines
WHERE routine_schema = 'public'
  AND routine_type = 'PROCEDURE'
  AND routine_name IN ('sp_projeye_urun_ekle', 'sp_satin_alma_onayla')
ORDER BY yordam;

SELECT table_name AS gorunum
FROM information_schema.views
WHERE table_schema = 'public'
  AND table_name IN ('vw_proje_teklif_ozeti', 'vw_saha_malzeme_listesi')
ORDER BY gorunum;

-- NOT: Bu dosya bir canli pano degildir. Guncel durumu gormek icin ilgili
-- sorguyu tekrar calistir. Metin bozuk gorunurse sonucu paylas; bu dosya
-- karakterleri duzeltmeye veya baska veritabanina aktarmaya calismaz.
