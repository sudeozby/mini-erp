-- Burada tablolarda 3NF normalizasyonu var 
-- 1NF: Tek hücrede tek değer (tekrar eden sütun yok).

--2NF: Bileşik birincil/aday anahtar varsa, anahtar dışındaki her sütun anahtarın bir parçasına değil tamamına bağımlı olmalı.

--3NF: Anahtar olmayan sütunlar birbirini belirlememeli (geçişli bağımlılık yok).

CREATE TABLE kullanicilar (
    id SERIAL PRIMARY KEY,
    kullanici_adi VARCHAR(50) UNIQUE NOT NULL,
    sifre_hash VARCHAR(255) NOT NULL,
    ad_soyad VARCHAR(100) NOT NULL,
    rol VARCHAR(20) NOT NULL CHECK (rol IN ('ADMIN', 'PROJE_UZMANI', 'DEPO_SORUMLUSU', 'SAHA_EKIBI')),
    aktif_mi BOOLEAN DEFAULT TRUE
);

CREATE TABLE musteriler (
    id SERIAL PRIMARY KEY,
    firma_adi VARCHAR(150) NOT NULL,
    yetkili_kisi VARCHAR(100),
    telefon VARCHAR(20),
    eposta VARCHAR(100),
    sehir VARCHAR(50)
);

CREATE TABLE kategoriler (
    id SERIAL PRIMARY KEY,
    kategori_adi VARCHAR(100) UNIQUE NOT NULL
);

CREATE TABLE tedarikciler (
    id SERIAL PRIMARY KEY,
    tedarikci_adi VARCHAR(150) UNIQUE NOT NULL,
    iletisim VARCHAR(150)
);

CREATE TABLE urunler (
    id SERIAL PRIMARY KEY,
    urun_kodu VARCHAR(50) UNIQUE NOT NULL,
    urun_adi VARCHAR(150) NOT NULL,
    kategori_id INT REFERENCES kategoriler(id) ON DELETE SET NULL,
    tedarikci_id INT REFERENCES tedarikciler(id) ON DELETE SET NULL,
    birim_fiyat DECIMAL(12, 2) NOT NULL CHECK (birim_fiyat >= 0),
    mevcut_stok INT DEFAULT 0 CHECK (mevcut_stok >= 0),
    kritik_esik INT DEFAULT 10 CHECK (kritik_esik >= 0)
);

CREATE TABLE projeler (
    id SERIAL PRIMARY KEY,
    referans_no VARCHAR(50) UNIQUE,
    proje_adi VARCHAR(200) NOT NULL,
    musteri_id INT REFERENCES musteriler(id) ON DELETE RESTRICT,
    olusturan_id INT REFERENCES kullanicilar(id) ON DELETE SET NULL,
    durum VARCHAR(30) DEFAULT 'TASLAK' CHECK (durum IN ('TASLAK', 'ONAYLANDI', 'TAMAMLANDI', 'IPTAL')),
    toplam_tutar DECIMAL(15, 2) DEFAULT 0.00,
    olusturma_tarihi TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE proje_kalemleri (
    id SERIAL PRIMARY KEY,
    proje_id INT REFERENCES projeler(id) ON DELETE CASCADE,
    urun_id INT REFERENCES urunler(id) ON DELETE RESTRICT,
    adet INT NOT NULL CHECK (adet > 0),
    anlik_birim_fiyat DECIMAL(12, 2) NOT NULL
);

CREATE TABLE satin_alma_talepleri (
    id SERIAL PRIMARY KEY,
    urun_id INT REFERENCES urunler(id) ON DELETE CASCADE,
    talep_edilen_adet INT NOT NULL CHECK (talep_edilen_adet > 0),
    durum VARCHAR(20) DEFAULT 'BEKLIYOR' CHECK (durum IN ('BEKLIYOR', 'ONAYLANDI', 'IPTAL')),
    talep_tarihi TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE islem_loglari (
    id SERIAL PRIMARY KEY,
    tablo_adi VARCHAR(50),
    islem_turu VARCHAR(20),
    aciklama TEXT,
    tarih TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- ==========================================
-- 2. TRIGGER'LAR (TETİKLEYİCİLER)
-- ==========================================

-- TRIGGER 1: Proje eklendiğinde otomatik Referans No üretir (PRJ-YYYYAAGG-01)
CREATE OR REPLACE FUNCTION fn_referans_no_uret()
RETURNS TRIGGER AS $$
DECLARE
    v_tarih_str VARCHAR(8);
    v_son_no INT;
BEGIN
    v_tarih_str := TO_CHAR(CURRENT_DATE, 'YYYYMMDD');
    SELECT COALESCE(MAX(CAST(SPLIT_PART(referans_no, '-', 3) AS INT)), 0) + 1
    INTO v_son_no
    FROM projeler
    WHERE referans_no LIKE 'PRJ-' || v_tarih_str || '-%';

    NEW.referans_no := 'PRJ-' || v_tarih_str || '-' || LPAD(v_son_no::TEXT, 2, '0');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_referans_no_uret
BEFORE INSERT ON projeler
FOR EACH ROW
EXECUTE FUNCTION fn_referans_no_uret();

-- TRIGGER 2: Stok kritik eşiğin altına düşerse otomatik satın alma talebi açar
CREATE OR REPLACE FUNCTION fn_kritik_stok_kontrol()
RETURNS TRIGGER AS $$
DECLARE
    v_bekleyen_var_mi INT;
BEGIN
    IF NEW.mevcut_stok < NEW.kritik_esik AND NEW.mevcut_stok < OLD.mevcut_stok THEN
        SELECT COUNT(*) INTO v_bekleyen_var_mi
        FROM satin_alma_talepleri
        WHERE urun_id = NEW.id AND durum = 'BEKLIYOR';

        IF v_bekleyen_var_mi = 0 THEN
            INSERT INTO satin_alma_talepleri (urun_id, talep_edilen_adet, durum)
            VALUES (NEW.id, (NEW.kritik_esik * 2) - NEW.mevcut_stok, 'BEKLIYOR');
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_kritik_stok_kontrol
AFTER UPDATE OF mevcut_stok ON urunler
FOR EACH ROW
EXECUTE FUNCTION fn_kritik_stok_kontrol();

-- TRIGGER 3: Ürün birim fiyatı değiştiğinde otomatik log kaydı oluşturur
CREATE OR REPLACE FUNCTION fn_urun_fiyat_log()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.birim_fiyat <> NEW.birim_fiyat THEN
        INSERT INTO islem_loglari (tablo_adi, islem_turu, aciklama)
        VALUES (
            'urunler',
            'FIYAT_GUNCELLEME',
            NEW.urun_kodu || ' kodlu ürünün fiyatı ' || OLD.birim_fiyat || ' -> ' || NEW.birim_fiyat || ' olarak güncellendi.'
        );
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_urun_fiyat_log
AFTER UPDATE OF birim_fiyat ON urunler
FOR EACH ROW
EXECUTE FUNCTION fn_urun_fiyat_log();

-- ==========================================
-- 3. STORED PROCEDURE'LER (SAKLI YORDAMLAR)
-- ==========================================

-- SP 1: Projeye ürün ekler, stok düşer ve proje toplam tutarını günceller
CREATE OR REPLACE PROCEDURE sp_projeye_urun_ekle(
    p_proje_id INT,
    p_urun_id INT,
    p_adet INT
)
LANGUAGE plpgsql AS $$
DECLARE
    v_mevcut_stok INT;
    v_birim_fiyat DECIMAL(12, 2);
BEGIN
    SELECT mevcut_stok, birim_fiyat INTO v_mevcut_stok, v_birim_fiyat
    FROM urunler WHERE id = p_urun_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Ürün bulunamadı! ID: %', p_urun_id;
    END IF;

    IF v_mevcut_stok < p_adet THEN
        RAISE EXCEPTION 'Yetersiz stok! Mevcut stok: %, İstenen: %', v_mevcut_stok, p_adet;
    END IF;

    INSERT INTO proje_kalemleri (proje_id, urun_id, adet, anlik_birim_fiyat)
    VALUES (p_proje_id, p_urun_id, p_adet, v_birim_fiyat);

    UPDATE urunler SET mevcut_stok = mevcut_stok - p_adet WHERE id = p_urun_id;

    UPDATE projeler
    SET toplam_tutar = (
        SELECT COALESCE(SUM(adet * anlik_birim_fiyat), 0)
        FROM proje_kalemleri
        WHERE proje_id = p_proje_id
    )
    WHERE id = p_proje_id;
END;
$$;

-- SP 2: Satın alma talebini onaylar, stoğu artırır ve log kaydı düşer
CREATE OR REPLACE PROCEDURE sp_satin_alma_onayla(p_talep_id INT)
LANGUAGE plpgsql AS $$
DECLARE
    v_urun_id INT;
    v_adet INT;
    v_durum VARCHAR(20);
BEGIN
    SELECT urun_id, talep_edilen_adet, durum INTO v_urun_id, v_adet, v_durum
    FROM satin_alma_talepleri WHERE id = p_talep_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Satın alma talebi bulunamadı! ID: %', p_talep_id;
    END IF;

    IF v_durum <> 'BEKLIYOR' THEN
        RAISE EXCEPTION 'Bu talep zaten işleme alınmış!';
    END IF;

    UPDATE satin_alma_talepleri SET durum = 'ONAYLANDI' WHERE id = p_talep_id;
    UPDATE urunler SET mevcut_stok = mevcut_stok + v_adet WHERE id = v_urun_id;

    INSERT INTO islem_loglari (tablo_adi, islem_turu, aciklama)
    VALUES ('satin_alma_talepleri', 'ONAY', p_talep_id || ' nolu satın alma onaylandı, ' || v_adet || ' adet stok eklendi.');
END;
$$;

-- ==========================================
-- 4. VIEW'LAR (TEKLİF PDF & SAHA LİSTESİ)
-- ==========================================

CREATE OR REPLACE VIEW vw_proje_teklif_ozeti AS
SELECT
    p.id AS proje_id,
    p.referans_no,
    p.proje_adi,
    p.olusturma_tarihi,
    p.durum,
    p.toplam_tutar,
    m.firma_adi AS musteri_firma,
    m.yetkili_kisi,
    m.telefon,
    u_kul.ad_soyad AS hazirlayan,
    ur.urun_kodu,
    ur.urun_adi,
    k.kategori_adi,
    pk.adet,
    pk.anlik_birim_fiyat,
    (pk.adet * pk.anlik_birim_fiyat) AS satir_toplami
FROM projeler p
JOIN musteriler m ON p.musteri_id = m.id
LEFT JOIN kullanicilar u_kul ON p.olusturan_id = u_kul.id
JOIN proje_kalemleri pk ON p.id = pk.proje_id
JOIN urunler ur ON pk.urun_id = ur.id
LEFT JOIN kategoriler k ON ur.kategori_id = k.id;

CREATE OR REPLACE VIEW vw_saha_malzeme_listesi AS
SELECT
    p.id AS proje_id,
    p.referans_no,
    p.proje_adi,
    p.durum,
    m.firma_adi AS musteri_firma,
    m.sehir,
    m.yetkili_kisi,
    m.telefon,
    ur.urun_kodu,
    ur.urun_adi,
    k.kategori_adi,
    pk.adet
FROM projeler p
JOIN musteriler m ON p.musteri_id = m.id
JOIN proje_kalemleri pk ON p.id = pk.proje_id
JOIN urunler ur ON pk.urun_id = ur.id
LEFT JOIN kategoriler k ON ur.kategori_id = k.id
WHERE p.durum IN ('ONAYLANDI', 'TAMAMLANDI');