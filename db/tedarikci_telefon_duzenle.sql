-- Yalnız tedarikçi iletişim bilgilerini telefon biçimine döndürür.
-- Müşterilerdeki e-posta alanına ve diğer tablolara dokunmaz.
BEGIN;
SET LOCAL lock_timeout='5s';
DO $$ BEGIN
    IF current_database()<>'proje_erd_utf8' OR current_setting('server_encoding')<>'UTF8' THEN
        RAISE EXCEPTION 'Bu güncelleme yalnızca proje_erd_utf8 içindir.';
    END IF;
END $$;
LOCK TABLE public.tedarikciler IN ACCESS EXCLUSIVE MODE;
UPDATE public.tedarikciler
SET iletisim=NULLIF(btrim(regexp_replace(iletisim,'[^[:space:]@]+@[^[:space:]@]+','','g'),' -–—;,|'),'')
WHERE iletisim LIKE '%@%';
DO $$ BEGIN
    IF EXISTS (SELECT 1 FROM public.tedarikciler WHERE iletisim IS NOT NULL
               AND (iletisim !~ '^[+0-9() .-]+$' OR iletisim !~ '[0-9]')) THEN
        RAISE EXCEPTION 'Telefon dışındaki bir iletişim metni otomatik dönüştürülemedi; işlem geri alındı.';
    END IF;
END $$;
ALTER TABLE public.tedarikciler DROP COLUMN IF EXISTS eposta;
COMMIT;
