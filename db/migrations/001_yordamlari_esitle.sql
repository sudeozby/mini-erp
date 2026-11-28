-- Mevcut veritabani icin: yalnizca iki yordami schema.sql ile esitler.
-- Tablolari yeniden olusturmaz. Yeni kurulumda schema.sql yeterlidir.
BEGIN;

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

COMMIT;
