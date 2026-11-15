import datetime as dt
import json
import os
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / '.archify' / ('erd-database-' + dt.datetime.now(dt.timezone(dt.timedelta(hours=7))).strftime('%Y%m%d-%H%M%S'))
OUT.mkdir(parents=True, exist_ok=False)
cfg = {}
for line in (ROOT / 'config/server.properties').read_text(encoding='utf-8').splitlines():
    if line.strip() and not line.lstrip().startswith(('#', '!')) and '=' in line:
        key, value = line.split('=', 1)
        cfg[key.strip()] = value.strip()
schema = cfg.get('db.schema', 'public')
env = dict(os.environ, PGPASSWORD=cfg['db.password'], PGOPTIONS='-c default_transaction_read_only=on -c statement_timeout=10000', PGCLIENTENCODING='UTF8')
query = r"""
WITH tabs AS (
 SELECT c.oid,c.relname FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname=:'schema' AND c.relkind IN ('r','p')
)
SELECT json_build_object(
 'database',current_database(),'schema',:'schema',
 'tables',(SELECT json_agg(t ORDER BY t.table_name) FROM (SELECT relname AS table_name FROM tabs) t),
 'columns',(SELECT json_agg(a ORDER BY a.table_name,a.ordinal_position) FROM (
  SELECT t.relname AS table_name,a.attname AS column_name,a.attnum AS ordinal_position,
  format_type(a.atttypid,a.atttypmod) AS sql_type,NOT a.attnotnull AS nullable,
  pg_get_expr(d.adbin,d.adrelid) AS default_value,col_description(t.oid,a.attnum) AS comment
  FROM tabs t JOIN pg_attribute a ON a.attrelid=t.oid AND a.attnum>0 AND NOT a.attisdropped
  LEFT JOIN pg_attrdef d ON d.adrelid=t.oid AND d.adnum=a.attnum
 ) a),
 'constraints',(SELECT json_agg(k ORDER BY k.table_name,k.name) FROM (
  SELECT t.relname AS table_name,c.conname AS name,c.contype AS kind,pg_get_constraintdef(c.oid) AS definition,
  (SELECT json_agg(a.attname ORDER BY u.ord) FROM unnest(c.conkey) WITH ORDINALITY u(num,ord) JOIN pg_attribute a ON a.attrelid=t.oid AND a.attnum=u.num) AS columns,
  CASE WHEN c.contype='f' THEN c.confrelid::regclass::text END AS target_table,
  (SELECT json_agg(a.attname ORDER BY u.ord) FROM unnest(c.confkey) WITH ORDINALITY u(num,ord) JOIN pg_attribute a ON a.attrelid=c.confrelid AND a.attnum=u.num) AS target_columns
  FROM tabs t JOIN pg_constraint c ON c.conrelid=t.oid WHERE c.contype IN ('p','u','f','c')
 ) k),
 'indexes',(SELECT json_agg(i ORDER BY i.tablename,i.indexname) FROM (SELECT tablename,indexname,indexdef FROM pg_indexes WHERE schemaname=:'schema') i)
);
"""
cmd = [r'C:\Program Files\PostgreSQL\18\bin\psql.exe', '-X', '-w', '-h', cfg['db.host'], '-p', cfg['db.port'], '-U', cfg['db.user'], '-d', cfg['db.name'], '-A', '-t', '-v', 'ON_ERROR_STOP=1', '-v', 'schema='+schema]
result = subprocess.run(cmd, input=query, env=env, capture_output=True, text=True, encoding='utf-8', check=True)
snapshot = json.loads(result.stdout)
snapshot['inspected_at'] = dt.datetime.now(dt.timezone(dt.timedelta(hours=7))).isoformat(timespec='seconds')
(OUT / 'schema-snapshot.json').write_text(json.dumps(snapshot,ensure_ascii=False,indent=2),encoding='utf-8')
assert len(snapshot['tables']) == 7
assert len([k for k in snapshot['constraints'] if k['kind']=='f']) == 7
print(OUT)
print(json.dumps({'tables':[t['table_name'] for t in snapshot['tables']], 'columns':len(snapshot['columns']), 'foreign_keys':7}, ensure_ascii=False))
