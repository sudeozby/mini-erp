-- UTF8 veritabaninda yeni fiyat loglarini dogru Turkce ile uretir.
-- Eski log kayitlarini veya urun fiyatlarini degistirmez.
BEGIN;
DO $$ BEGIN
 IF current_setting('server_encoding') <> 'UTF8' THEN
  RAISE EXCEPTION 'Bu duzeltme yalnizca UTF8 veritabaninda uygulanabilir.';
 END IF;
END $$;
CREATE OR REPLACE FUNCTION public.fn_urun_fiyat_log()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.birim_fiyat <> NEW.birim_fiyat THEN
        INSERT INTO public.islem_loglari (tablo_adi, islem_turu, aciklama)
        VALUES (
            'urunler',
            'FIYAT_GUNCELLEME',
            NEW.urun_kodu || ' kodlu ürünün fiyatı ' || OLD.birim_fiyat || ' -> ' || NEW.birim_fiyat || ' olarak güncellendi.'
        );
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
COMMIT;
