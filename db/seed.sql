--rollback sistemi ile kopukluk onleme
-- Hash sistemi var yani sifre yine neyse o ama veritabanında direkt sifre
-- yerine gizlenmiş bir kalıp kullanacak
BEGIN;

INSERT INTO kullanicilar (kullanici_adi, sifre_hash, ad_soyad, rol) VALUES
('admin', 'pbkdf2_sha256$600000$422722b0b96111ad5d4839034b0e8a75$14a2eb2b75731d6838ef4ee713417c4293a9e4f72908cade1025fd604d5ed1cd', 'Sistem Yöneticisi', 'ADMIN'),
('proje1', 'pbkdf2_sha256$600000$f52a9a675511972fb7374fe3dbcfb24c$0d6fe90c9b9178d9c5eb18e39834fc8f11509a430521fa4b62685cb1f291bd5b', 'Ahmet Yılmaz', 'PROJE_UZMANI'),
('depo1', 'pbkdf2_sha256$600000$c560810f1a8f211651db4b3259e81e95$6acc3a7b20b7a1815f839f8cd7886b4b4a2b40a4f61517e071c2d03443fb03d1', 'Mehmet Demir', 'DEPO_SORUMLUSU'),
('saha1', 'pbkdf2_sha256$600000$4bbd984e8c37a7bd7c374091b1ae0d36$f1f6093a3bd9ab60c171dec1a0c740cdbd92d6d9299e070375106426986cbe75', 'Can Kaya', 'SAHA_EKIBI')
ON CONFLICT (kullanici_adi) DO NOTHING;

-- 2. KATEGORİLER
INSERT INTO kategoriler (kategori_adi) VALUES
('Donanım'),
('Kablolama'),
('Yazılım & Lisans'),
('Sarf Malzeme')
ON CONFLICT (kategori_adi) DO NOTHING;

-- 3. TEDARİKÇİLER
INSERT INTO tedarikciler (tedarikci_adi, iletisim) VALUES
('Anadolu Teknoloji A.Ş.', 'info@anadolutek.com - 0312 111 22 33'),
('Global Kablo Ltd.', 'satis@globalkablo.com - 0216 444 55 66')
ON CONFLICT (tedarikci_adi) DO NOTHING;

-- 4. MÜŞTERİLER
-- firma_adi UNIQUE olmadığı için örnek müşteriyi firma adı + eposta ile kontrol ediyoruz.
-- Bu dosya tek bağlantıdan çalıştırılmalıdır.
INSERT INTO musteriler (firma_adi, yetkili_kisi, telefon, eposta, sehir)
SELECT v.* FROM (VALUES
('Yıldız Savunma Sanayi', 'Elif Arslan', '0532 100 20 30', 'elif@yildizsavunma.com', 'Ankara'),
('Marmara Lojistik', 'Burak Şahin', '0533 400 50 60', 'burak@marmaralojistik.com', 'İstanbul')
) AS v(firma_adi, yetkili_kisi, telefon, eposta, sehir)
WHERE NOT EXISTS (
    SELECT 1 FROM musteriler m
    WHERE m.firma_adi = v.firma_adi AND m.eposta = v.eposta
);

-- 5. ÜRÜNLER (URN-001 stoğu 12, kritik eşik 10 -> 3 adet projeye eklenince Trigger tetiklenir!)
-- urunler kategorunun numarasina degil direkt adina baglanir
-- Alt sorgular kayıt bulunmazsa NULL döndürür; eksik bağlantıda işlem hata versin.
DO $$
BEGIN
    IF (SELECT COUNT(*) FROM kategoriler WHERE kategori_adi IN
        ('Donanım', 'Kablolama', 'Yazılım & Lisans', 'Sarf Malzeme')) <> 4
       OR (SELECT COUNT(*) FROM tedarikciler WHERE tedarikci_adi IN
        ('Anadolu Teknoloji A.Ş.', 'Global Kablo Ltd.')) <> 2 THEN
        RAISE EXCEPTION 'Örnek ürünler için gerekli kategori veya tedarikçi eksik.';
    END IF;
END;
$$;

INSERT INTO urunler (urun_kodu, urun_adi, kategori_id, tedarikci_id, birim_fiyat, mevcut_stok, kritik_esik)
SELECT v.urun_kodu, v.urun_adi,
       (SELECT id FROM kategoriler WHERE kategori_adi = v.kategori_adi),
       (SELECT id FROM tedarikciler WHERE tedarikci_adi = v.tedarikci_adi),
       v.birim_fiyat, v.mevcut_stok, v.kritik_esik
FROM (VALUES
('URN-001', 'Endüstriyel Kontrol Ünitesi', 'Donanım', 'Anadolu Teknoloji A.Ş.', 4500.00, 12, 10),
('URN-002', 'CAT6 Zırhlı Kablo (100m)', 'Kablolama', 'Global Kablo Ltd.', 1250.00, 50, 15),
('URN-003', 'Yönetim Yazılımı Lisansı', 'Yazılım & Lisans', 'Anadolu Teknoloji A.Ş.', 8000.00, 25, 5),
('URN-004', 'Montaj Bağlantı Seti', 'Sarf Malzeme', 'Global Kablo Ltd.', 350.00, 100, 20)
) AS v(urun_kodu, urun_adi, kategori_adi, tedarikci_adi, birim_fiyat, mevcut_stok, kritik_esik)
ON CONFLICT (urun_kodu) DO NOTHING;

-- Tekrar çalıştırmak mevcut stok ve fiyatları başlangıç değerlerine döndürmez.
-- Proje, kalem, talep ve loglar sonraki adımda işlemler denenirken oluşacak.
COMMIT;
