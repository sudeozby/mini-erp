"""Copy only Mini-ERP objects into a NEW UTF8 database; source is read-only.
Run from repository root: .venv/Scripts/python.exe db/migrate_utf8.py
Reads backend/.env. Refuses to overwrite an existing target. No application config edits.
"""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import psycopg2
from psycopg2 import sql
from dotenv import dotenv_values

TABLES = ['kullanicilar', 'musteriler', 'kategoriler', 'tedarikciler', 'urunler',
          'projeler', 'proje_kalemleri', 'satin_alma_talepleri', 'islem_loglari']
VIEWS = ['vw_proje_teklif_ozeti', 'vw_saha_malzeme_listesi']
ROOT = Path(__file__).resolve().parents[1]
TARGET = 'proje_erd_utf8'


def decode_text(raw):
    try:
        value = raw.decode('utf-8')
    except UnicodeDecodeError:
        value = raw.decode('cp1254', errors='strict')
    # Decode only explicit Unicode escapes, not arbitrary backslash sequences.
    return re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), value)


def schema_text(raw):
    # SQL_ASCII can contain a mixture of UTF8 and Windows-1254 comments/messages.
    lines = []
    for line in raw.splitlines(keepends=True):
        try:
            lines.append(line.decode('utf-8'))
        except UnicodeDecodeError:
            lines.append(line.decode('cp1254', errors='strict'))
    return ''.join(lines)


def main():
    cfg = dotenv_values(ROOT / 'backend/.env')
    args = dict(host=cfg['DB_HOST'], port=cfg['DB_PORT'], user=cfg['DB_USER'],
                password=cfg.get('DB_PASS', ''), connect_timeout=5)
    source_name = cfg['DB_NAME']
    if source_name == TARGET:
        raise RuntimeError('Source must differ from target.')
    source = psycopg2.connect(dbname=source_name, client_encoding='SQL_ASCII', **args)
    source.set_session(readonly=True, isolation_level='REPEATABLE READ')
    admin = psycopg2.connect(dbname='postgres', **args)
    admin.autocommit = True
    target = None
    try:
        with admin.cursor() as q:
            q.execute('SELECT 1 FROM pg_database WHERE datname=%s', (TARGET,))
            target_exists = bool(q.fetchone())
            if target_exists:
                if '--resume-empty-target' not in sys.argv:
                    raise RuntimeError('Target exists; refusing to overwrite it.')
                probe = psycopg2.connect(dbname=TARGET, **args)
                probe.set_session(readonly=True)
                try:
                    with probe.cursor() as check:
                        check.execute("SELECT count(*) FROM pg_class WHERE relnamespace='public'::regnamespace")
                        classes = check.fetchone()[0]
                        check.execute("SELECT count(*) FROM pg_proc WHERE pronamespace='public'::regnamespace")
                        if classes or check.fetchone()[0]:
                            raise RuntimeError('Resume requires a completely empty public schema.')
                        check.execute('SHOW server_encoding')
                        if check.fetchone()[0] != 'UTF8':
                            raise RuntimeError('Resume target must be UTF8.')
                finally:
                    probe.rollback()
                    probe.close()
        with source.cursor() as q:
            q.execute('SHOW server_encoding')
            if q.fetchone()[0] != 'SQL_ASCII':
                raise RuntimeError('This migration expects the checked SQL_ASCII source.')
            q.execute('SELECT pg_export_snapshot()')
            snapshot = q.fetchone()[0]
            # Discover the actual trigger function names instead of guessing them.
            q.execute("""SELECT DISTINCT p.oid, p.proname
                FROM pg_trigger t JOIN pg_proc p ON p.oid=t.tgfoid
                JOIN pg_class c ON c.oid=t.tgrelid
                JOIN pg_namespace n ON n.oid=c.relnamespace
                WHERE NOT t.tgisinternal AND n.nspname='public' AND c.relname=ANY(%s)
                UNION SELECT oid,proname FROM pg_proc
                WHERE pronamespace='public'::regnamespace
                  AND proname IN ('sp_projeye_urun_ekle','sp_satin_alma_onayla')
                ORDER BY 2""", (TABLES,))
            routine_ids = q.fetchall()
            if len(routine_ids) != 5:
                raise RuntimeError('Expected 3 trigger functions and 2 procedures.')
            routines = []
            for oid, name in routine_ids:
                q.execute("SELECT encode(convert_to(pg_get_functiondef(%s), 'SQL_ASCII'),'hex')", (oid,))
                routines.append(schema_text(bytes.fromhex(q.fetchone()[0])))
            views = []
            for name in VIEWS:
                q.execute("SELECT encode(convert_to(pg_get_viewdef(%s::regclass,true),'SQL_ASCII'),'hex')", ('public.'+name,))
                views.append((name, schema_text(bytes.fromhex(q.fetchone()[0]))))
            data = {}
            sequences = []
            fixes = {'windows1254_fields': 0, 'escaped_unicode_fields': 0}
            for table in TABLES:
                q.execute("""SELECT column_name,data_type FROM information_schema.columns
                    WHERE table_schema='public' AND table_name=%s ORDER BY ordinal_position""", (table,))
                columns = q.fetchall()
                text_types = {'text','character varying','character'}
                expressions = [sql.SQL("encode(convert_to({},'SQL_ASCII'),'hex')").format(sql.Identifier(c))
                               if t in text_types else sql.Identifier(c) for c,t in columns]
                q.execute(sql.SQL('SELECT {} FROM public.{} ORDER BY id').format(
                    sql.SQL(',').join(expressions),sql.Identifier(table)))
                rows = []
                for row in q.fetchall():
                    values = []
                    for value, (_, typ) in zip(row, columns):
                        if value is not None and typ in text_types:
                            raw = bytes.fromhex(value)
                            try: raw.decode('utf-8')
                            except UnicodeDecodeError: fixes['windows1254_fields'] += 1
                            if re.search(rb'\\u[0-9a-fA-F]{4}',raw): fixes['escaped_unicode_fields'] += 1
                            value = decode_text(raw)
                        values.append(value)
                    rows.append(tuple(values))
                data[table] = (columns, rows)
                q.execute("SELECT pg_get_serial_sequence(%s,'id')", ('public.'+table,))
                sequence = q.fetchone()[0]
                if sequence:
                    q.execute(sql.SQL('SELECT last_value,is_called FROM {}').format(
                        sql.Identifier(*sequence.split('.'))))
                    sequences.append((sequence,*q.fetchone()))
        dump = Path(r'C:\PostgreSQL\bin\pg_dump.exe')
        env = os.environ.copy()
        env['PGPASSWORD'] = args['password']
        env['PGCONNECT_TIMEOUT'] = '5'
        sections = []
        for section in ['pre-data','post-data']:
            cmd = [str(dump),'--host',args['host'],'--port',str(args['port']),
                   '--username',args['user'],'--dbname',source_name,'--no-password',
                   '--schema-only','--no-owner','--no-privileges','--encoding=SQL_ASCII',
                   '--snapshot='+snapshot,'--section='+section]
            for table in TABLES:
                cmd += ['--table=public.'+table]
            result = subprocess.run(cmd, env=env, capture_output=True)
            if result.returncode:
                raise RuntimeError('Schema export failed: '+result.stderr.decode('utf-8',errors='replace'))
            # psql meta-commands have no effect on the SQL schema and cannot run via JDBC/psycopg.
            script = '\n'.join(line for line in schema_text(result.stdout).splitlines()
                               if not line.startswith('\\'))
            script = script.replace("SET client_encoding = 'SQL_ASCII';", "SET client_encoding = 'UTF8';")
            sections.append(script)
        if not target_exists:
            with admin.cursor() as q:
                q.execute(sql.SQL("CREATE DATABASE {} WITH TEMPLATE template0 ENCODING 'UTF8' LC_COLLATE 'C' LC_CTYPE 'C'").format(sql.Identifier(TARGET)))
        print('Separate UTF8 target ready: '+TARGET, flush=True)
        target = psycopg2.connect(dbname=TARGET,client_encoding='UTF8',**args)
        with target.cursor() as q:
            q.execute(sections[0])
            # Load original IDs before triggers exist; avoids reference/log/stock side effects.
            for table,(columns,rows) in data.items():
                if rows:
                    query = sql.SQL('INSERT INTO public.{} ({}) VALUES ({})').format(
                        sql.Identifier(table),sql.SQL(',').join(sql.Identifier(c) for c,_ in columns),
                        sql.SQL(',').join(sql.Placeholder() for _ in columns))
                    q.executemany(query,rows)
            for sequence,last,called in sequences:
                q.execute('SELECT setval(%s::regclass,%s,%s)',(sequence,last,called))
            q.execute("SET search_path TO public, pg_catalog")
            for definition in routines:
                q.execute(definition)
            q.execute(sections[1])
            q.execute("SET search_path TO public, pg_catalog")
            for name,definition in views:
                q.execute(sql.SQL('CREATE VIEW public.{} AS ').format(sql.Identifier(name))+sql.SQL(definition))
            counts = {}
            for table,(columns,expected) in data.items():
                q.execute(sql.SQL('SELECT {} FROM public.{} ORDER BY id').format(
                    sql.SQL(',').join(sql.Identifier(c) for c,_ in columns),sql.Identifier(table)))
                actual = q.fetchall()
                if actual != expected:
                    raise RuntimeError('Data verification failed for '+table)
                counts[table] = len(actual)
            for sequence,last,called in sequences:
                q.execute(sql.SQL('SELECT last_value,is_called FROM {}').format(sql.Identifier(*sequence.split('.'))))
                if q.fetchone() != (last,called):
                    raise RuntimeError('Sequence verification failed.')
            q.execute("SELECT count(*) FROM pg_trigger WHERE NOT tgisinternal AND tgrelid IN (SELECT oid FROM pg_class WHERE relnamespace='public'::regnamespace)")
            if q.fetchone()[0] != 3: raise RuntimeError('Trigger verification failed.')
            for name in VIEWS:
                q.execute(sql.SQL('SELECT * FROM public.{} LIMIT 0').format(sql.Identifier(name)))
            q.execute("SELECT current_setting('server_encoding')")
            if q.fetchone()[0] != 'UTF8': raise RuntimeError('Encoding verification failed.')
        target.commit()
        print(json.dumps({'source':source_name,'target':TARGET,'counts':counts,'text_fixes':fixes,
            'all_columns_verified':True,'sequences_verified':True,'triggers':3,
            'routines':[name for _,name in routine_ids],'views':VIEWS,
            'application_connection_changed':False},ensure_ascii=True))
    except Exception:
        if target: target.rollback()
        raise
    finally:
        source.rollback()
        source.close()
        admin.close()
        if target: target.close()

if __name__ == '__main__':
    main()
