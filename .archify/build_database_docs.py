import base64
import html
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
OUT = Path(sys.argv[1]).resolve()
snapshot = json.loads((OUT / 'schema-snapshot.json').read_text(encoding='utf-8'))
esc = html.escape

descriptions = {
 'users': {
  'id': 'Định danh tài khoản. Các bảng nghiệp vụ liên kết người dùng bằng UUID này; chương trình lấy ID từ phiên đăng nhập trên server.',
  'username': 'Tên đăng nhập, dài 3–32 ký tự, chỉ gồm chữ Latin, số, dấu chấm, gạch dưới và gạch ngang. UNIQUE và index LOWER(username) ngăn cả trùng khác hoa/thường.',
  'password_algo': 'Tên thuật toán băm mật khẩu. PasswordHashService hiện dùng PBKDF2WithHmacSHA256 để tạo và kiểm tra mật khẩu.',
  'password_iterations': 'Số vòng lặp khi dẫn xuất khóa mật khẩu. Mặc định 600000; DB yêu cầu số dương, dịch vụ băm kiểm tra bộ tham số hỗ trợ trước khi xác thực.',
  'password_salt': 'Salt ngẫu nhiên riêng cho mật khẩu, mã hóa Base64. Dịch vụ tạo salt 16 byte; DB yêu cầu chuỗi không rỗng.',
  'password_hash': 'Kết quả dẫn xuất khóa mật khẩu, lưu Base64. Dùng cùng salt, thuật toán và số vòng lặp để đối chiếu khi đăng nhập; không chứa mật khẩu gốc.',
  'full_name': 'Họ tên hiển thị trong hồ sơ; sau trim phải có ít nhất 1 ký tự, tối đa 100 ký tự.',
  'gender': 'Giới tính hiển thị: Nam, Nữ, Khác hoặc Chưa cập nhật. DB giới hạn đúng bốn giá trị này.',
  'dob': 'Ngày sinh trong hồ sơ; được để trống, nếu có thì không được lớn hơn CURRENT_DATE của database.',
  'password_changed_at': 'Mốc đổi mật khẩu gần nhất. UserRepository cập nhật khi đổi hash; AuthService đồng thời vô hiệu hóa những phiên khác sau khi transaction thành công.',
  'created_at': 'Thời điểm tạo tài khoản; mặc định thời gian hiện tại khi INSERT.',
  'updated_at': 'Thời điểm cập nhật hồ sơ, liên kết email hoặc đổi mật khẩu. Repository chủ động gán CURRENT_TIMESTAMP khi UPDATE.',
  'email': 'Email liên kết để nhận OTP cho thao tác tài khoản/đổi mật khẩu. Có thể NULL; DB hiện không có UNIQUE hoặc CHECK định dạng email. Liên kết được xử lý qua xác minh OTP và UPDATE khi email còn NULL.'
 },
 'datasets': {
  'id': 'Định danh bộ dữ liệu; dùng khi xem, tải, chỉnh sửa, đổi quyền chia sẻ, xóa và gắn sao.',
  'owner_id': 'Chủ sở hữu, tham chiếu users.id. NULL được chương trình dùng cho dataset mẫu hệ thống; repository không cho sửa/xóa dataset mẫu.',
  'type': 'Loại dữ liệu: GRAPH cho đồ thị hoặc CPU cho danh sách tiến trình. Giá trị này quyết định bộ kiểm tra và workspace được nạp.',
  'title': 'Tên dataset trên danh sách và hộp thoại. Sau trim phải còn nội dung, tối đa 100 ký tự.',
  'description': 'Mô tả dataset, tối đa 1000 ký tự; chuỗi rỗng là hợp lệ.',
  'visibility': 'PRIVATE: chỉ chủ sở hữu được truy cập; PUBLIC: dùng chung. Server kiểm tra quyền khi đọc/tải/gắn sao; chỉ chủ sở hữu được sửa dataset của mình.',
  'canonical_data': 'Dữ liệu đầu vào đã được chuẩn hóa ở dạng JSONB. GRAPH chứa nodes và edges; CPU chứa các processes. Đây là đầu vào để nạp lại workspace, không phải bảng kết quả/trace thuật toán.',
  'config_metadata': 'Tham số chạy kèm dataset ở dạng JSONB. GRAPH dùng algorithm, mode, source, destination; CPU dùng algorithm, quantum, priorityMode và các tham số MLFQ. Server kiểm tra tham số và từ chối xung đột với canonical_data.',
  'version': 'Phiên bản dùng chống ghi đè khi nhiều nơi cùng sửa. Bắt đầu từ 1; UPDATE/đổi visibility phải gửi expectedVersion khớp, sau đó tăng 1. Không tạo bảng lịch sử từng phiên bản.',
  'usage_count': 'Bộ đếm lượt DATASET_LOAD được ghi nhận mới. Tăng cùng transaction ghi load event; gửi lại cùng yêu cầu hợp lệ không tăng thêm. Không phải số lượt chạy GRAPH/CPU.',
  'created_at': 'Thời điểm dataset được tạo; mặc định CURRENT_TIMESTAMP.',
  'updated_at': 'Thời điểm sửa nội dung hoặc đổi visibility. incrementUsageCount chỉ tăng usage_count, không đổi version hay updated_at.'
 },
 'dataset_load_events': {
  'id': 'Định danh riêng của một sự kiện tải dataset.',
  'dataset_id': 'Dataset đã tải, tham chiếu datasets.id. Xóa dataset sẽ xóa các sự kiện tải của dataset đó.',
  'user_id': 'Tài khoản thực hiện tải, tham chiếu users.id. Đây có thể là người khác với owner_id của dataset PUBLIC.',
  'idempotency_key': 'Mã ý định tải do client gửi, dài 1–64 ký tự. Bộ ba (dataset_id, user_id, idempotency_key) là duy nhất; không có FK sang idempotency_records.',
  'loaded_at': 'Thời điểm sự kiện tải được ghi nhận. Dùng phản ánh hoạt động tải, khác thời điểm hoàn thành chạy thuật toán.'
 },
 'dataset_stars': {
  'dataset_id': 'Dataset được gắn sao; vừa thuộc khóa chính ghép vừa là FK tới datasets.id.',
  'user_id': 'Người gắn sao; vừa thuộc khóa chính ghép vừa là FK tới users.id. Mỗi tài khoản chỉ có tối đa một sao trên một dataset.',
  'created_at': 'Thời điểm bản ghi gắn sao được tạo. Bỏ sao là DELETE; gắn lại sau khi bỏ sẽ tạo bản ghi với thời điểm mới.'
 },
 'idempotency_records': {
  'id': 'Định danh bản ghi lưu kết quả của một thao tác có chống xử lý lặp.',
  'user_id': 'Tài khoản gửi yêu cầu, tham chiếu users.id. Phạm vi chống trùng tách riêng theo tài khoản.',
  'operation': 'Tên thao tác, dài 1–32 ký tự. DatasetLoadService hiện dùng DATASET_LOAD, DATASET_CREATE và DATASET_UPDATE; DB chỉ kiểm tra chiều dài, không giới hạn theo enum.',
  'idempotency_key': 'Mã ý định của client, dài 1–64 ký tự. Bộ (user_id, operation, idempotency_key) là UNIQUE; cùng chuỗi khóa ở tài khoản hoặc operation khác có phạm vi khác.',
  'payload_digest': 'Dấu vân tay SHA-256 của nội dung yêu cầu, chuỗi hex 64 ký tự do server tính. Giúp phát hiện tái sử dụng cùng khóa cho nội dung khác; DB chỉ CHECK độ dài bằng 64.',
  'response_payload': 'Snapshot JSONB của kết quả đã xử lý, để trả lại khi retry hợp lệ. Dataset ID có thể nằm trong JSON nhưng không phải FK; service vẫn kiểm tra sự tồn tại và quyền truy cập hiện tại.',
  'status_code': 'Trạng thái kết quả được lưu. Luồng dataset hiện lưu OK và yêu cầu giá trị này hợp lệ trước khi replay; DB chỉ yêu cầu NOT NULL và giới hạn 32 ký tự.',
  'created_at': 'Thời điểm lập bản ghi kết quả. Model/service gán thời điểm và DB cũng có mặc định CURRENT_TIMESTAMP.',
  'expires_at': 'Mốc hết hạn kết quả. DatasetLoadService đặt TTL 24 giờ; khóa hết hạn bị từ chối khi tra cứu. Có hàm cleanupExpired, nhưng sự tồn tại của hàm không đồng nghĩa đã có lịch dọn tự động.'
 },
 'account_usages': {
  'user_id': 'Tài khoản chạy thuật toán, FK tới users.id và là một phần khóa chính ghép.',
  'run_id': 'UUID của lần chạy do request mang lên. Kết hợp user_id để chống đếm trùng khi retry; không tham chiếu bảng runs, vì schema hiện không có bảng đó.',
  'algorithm_type': 'Nhóm sử dụng được server ghi: GRAPH hoặc CPU. Trường này không lưu tên thuật toán cụ thể như Dijkstra/FCFS. DB là varchar(20), hiện không có CHECK giới hạn hai giá trị.',
  'completed_at': 'Thời điểm server ghi nhận lần xử lý thành công. AccountUsageRepository gom theo ngày Asia/Ho_Chi_Minh để trả thống kê tài khoản; không phải thời lượng animation trên client.'
 },
 'migration_history': {
  'installed_rank': 'Thứ tự cài migration do migrator ghi. NOT NULL nhưng không có UNIQUE hoặc khóa chính riêng.',
  'version': 'Phiên bản migration, lưu chuỗi như 1, 2, 3, 4. Đây là khóa chính, khác datasets.version.',
  'description': 'Tên mô tả migration, ví dụ initial_schema hoặc add_account_usages.',
  'type': 'Loại migration do công cụ ghi, hiện là SQL.',
  'script': 'Đường dẫn/tên tài nguyên SQL đã được thực thi, dùng để truy vết thay đổi schema.',
  'checksum': 'Checksum SHA-256 của nội dung script. Migrator đối chiếu để phát hiện script đã áp dụng bị sửa; varchar(64) không có CHECK riêng về định dạng.',
  'installed_by': 'Tên role PostgreSQL thực thi migration (current_user); không tham chiếu users.username của ứng dụng.',
  'installed_on': 'Thời điểm ghi lịch sử migration; mặc định CURRENT_TIMESTAMP.',
  'execution_time_ms': 'Thời gian thực thi migration tính bằng mili giây, phục vụ kiểm tra vận hành.',
  'success': 'TRUE nếu migration thành công, FALSE là trạng thái lỗi/dirty. Migrator kiểm tra trường này và dừng khi phát hiện migration lỗi.'
 }
}

titles = {
 'users': ('Tài khoản và hồ sơ', 'Lưu danh tính, hồ sơ và thông tin xác thực bền vững. Không chứa phiên TCP hoặc mã OTP.'),
 'datasets': ('Bộ dữ liệu Graph/CPU', 'Lưu đầu vào và tham số để người dùng mở lại, chia sẻ và sử dụng trong workspace.'),
 'dataset_load_events': ('Sự kiện tải dataset', 'Mỗi bản ghi là một ý định tải mới của một tài khoản đối với một dataset.'),
 'dataset_stars': ('Dấu sao của người dùng', 'Bảng nối nhiều–nhiều giữa người dùng và dataset, biểu diễn trạng thái gắn sao hiện tại.'),
 'idempotency_records': ('Kết quả yêu cầu chống lặp', 'Lưu dấu vân tay và kết quả đã xử lý để retry không tạo tác động lần thứ hai.'),
 'account_usages': ('Lượt chạy thuật toán', 'Lưu lần chạy đã được server ghi nhận để thống kê mức sử dụng của tài khoản.'),
 'migration_history': ('Lịch sử nâng cấp schema', 'Bảng kỹ thuật do DatabaseMigrator quản lý; độc lập với dữ liệu người dùng và dataset.')
}
order = list(titles)
constraints = snapshot['constraints']
cols = {t:[c for c in snapshot['columns'] if c['table_name']==t] for t in order}
assert set(descriptions)==set(cols)
for t in order:
    assert set(descriptions[t]) == {c['column_name'] for c in cols[t]}, t

def roles(t, c):
    return [label for kind,label in [('p','pk'),('f','fk'),('u','uk')] if any(k['kind']==kind and k['table_name']==t and c in (k['columns'] or []) for k in constraints)]

def source(t):
    if t=='migration_history':
        return [{'path':'server/src/main/java/com/algorithmstudio/server/persistence/migration/DatabaseMigrator.java','line':274,'end_line':285}]
    v = 4 if t=='account_usages' else 3 if t=='dataset_stars' else 1
    fn = next((ROOT/'server/src/main/resources/db/migration').glob(f'V{v}__*.sql'))
    lines = fn.read_text(encoding='utf-8').splitlines()
    start = next(i+1 for i,s in enumerate(lines) if re.search(r'CREATE TABLE IF NOT EXISTS '+t+r'\s*\(',s))
    end = next(i+1 for i,s in enumerate(lines) if i+1>start and s.strip()==');')
    refs = [{'path':fn.relative_to(ROOT).as_posix(),'line':start,'end_line':end}]
    if t=='users':
        refs.append({'path':'server/src/main/resources/db/migration/V2__add_user_email.sql','line':7})
    return refs

positions = {
 'users':(0,1,'Tài khoản'), 'account_usages':(1,1,'Tài khoản'),
 'datasets':(0,3,'Bộ dữ liệu'),
 'dataset_load_events':(0,2,'Tương tác dataset'), 'dataset_stars':(1,2,'Tương tác dataset'),
 'idempotency_records':(0,0,'Hạ tầng dữ liệu'), 'migration_history':(1,0,'Hạ tầng dữ liệu')
}
entities=[]
for t in order:
    attrs=[]
    for c in cols[t]:
        a={'name':c['column_name'],'type':c['sql_type'] + (' NULL' if c['nullable'] else '')}
        rs=roles(t,c['column_name'])
        if rs: a['key']=rs[0] if len(rs)==1 else rs
        fk=next((k for k in constraints if k['kind']=='f' and k['table_name']==t and c['column_name'] in k['columns']),None)
        if fk: a['references']=fk['target_table']+'.'+fk['target_columns'][0]
        attrs.append(a)
    row,col,tag=positions[t]
    entities.append({'id':t,'label':t,'row':row,'col':col,'tag':tag,'attributes':attrs,'sources':source(t)})
rels=[]
for k in constraints:
    if k['kind']!='f': continue
    child=k['table_name']; parent=k['target_table']; column=k['columns'][0]
    rels.append({'id':child+'_'+column,'from':parent,'to':child,'fromCardinality':'one','toCardinality':'many','fromOptional':next(c['nullable'] for c in cols[child] if c['column_name']==column),'toOptional':True,'identifying':all('pk' in roles(child,c) for c in k['columns'])})
revision=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
candidate={'schema_version':1,'diagram_type':'erd','meta':{'title':'AlgoVisual · Quan hệ dữ liệu PostgreSQL','locale':'vi','quality_profile':'standard','output':(OUT/'database-diagram.html').relative_to(ROOT).as_posix(),'repository':{'url':'https://github.com/DPEldich/LapTrinhUngDungMang.git','revision':revision,'link_mode':'local-only'}},'layout':{'mode':'grid','entityW':380,'headerH':50,'rowH':26,'gapX':94,'gapY':90},'entities':entities,'relationships':rels,
 'cards':[{'dot':'cyan','title':'Khóa và bội số','items':['PK: khóa chính. FK: khóa ngoại. UK: thành phần ràng buộc duy nhất.','Mọi quan hệ có phía con 0..n; riêng datasets.owner_id cho phép không có người sở hữu.']},{'dot':'amber','title':'Khóa ghép','items':['dataset_stars: PK(dataset_id, user_id). account_usages: PK(user_id, run_id).','load_events: UK(dataset_id,user_id,idempotency_key); idempotency: UK(user_id,operation,idempotency_key).']},{'dot':'slate','title':'Phạm vi','items':['7 bảng, 56 trường, 7 FK trong schema public. Tất cả FK ON DELETE CASCADE.','NULL được ghi trên trường nullable. migration_history không có FK. run_id và idempotency_key không phải FK.']}]}
(OUT/'candidate.json').write_text(json.dumps(candidate,ensure_ascii=False,indent=2),encoding='utf-8')

if '--html' not in sys.argv:
    print('Candidate: '+str(OUT/'candidate.json'))
    sys.exit(0)

svg=(ROOT/'ERD.svg').read_bytes()
sections=[]
for t in order:
    rows=[]
    for c in cols[t]:
        name=c['column_name']; rs=roles(t,name)
        key=', '.join(s.upper() for s in rs) or '—'
        nullable='Có' if c['nullable'] else 'Không'
        default=c['default_value'] if c['default_value'] is not None else 'Không có'
        rows.append(f'<tr><th scope="row"><code>{esc(name)}</code></th><td><code>{esc(c["sql_type"])}</code></td><td>{key}<br>NULL: {nullable}</td><td><code>{esc(default)}</code></td><td>{esc(descriptions[t][name])}</td></tr>')
    keys=[k for k in constraints if k['table_name']==t and k['kind'] in ('p','u','f')]
    key_html=''.join('<li><code>'+esc(k['definition'])+'</code></li>' for k in keys)
    check_html=''.join('<li><code>'+esc(k['definition'])+'</code></li>' for k in constraints if k['table_name']==t and k['kind']=='c')
    indexes=''.join('<li><code>'+esc(i['indexname'])+'</code>: <code>'+esc(i['indexdef'])+'</code></li>' for i in snapshot['indexes'] if i['tablename']==t and not any(k['name']==i['indexname'] for k in keys))
    refs=' · '.join(f'<a href="{esc(r["path"],quote=True)}">{esc(Path(r["path"]).name)}:{r["line"]}</a>' for r in source(t))
    extra=''
    if check_html: extra+='<details><summary>Các CHECK trong database</summary><ul>'+check_html+'</ul></details>'
    if indexes: extra+='<details><summary>Index bổ sung</summary><ul>'+indexes+'</ul></details>'
    sections.append(f'''<section id="{t}"><h2>{order.index(t)+1}. <code>{t}</code> — {titles[t][0]}</h2><p>{titles[t][1]}</p>
<div class="scroll"><table><caption>Toàn bộ {len(cols[t])} trường của {t}</caption><thead><tr><th scope="col">Trường</th><th scope="col">Kiểu PostgreSQL</th><th scope="col">Khóa / NULL</th><th scope="col">Mặc định</th><th scope="col">Ý nghĩa và cách dùng trong chương trình</th></tr></thead><tbody>{''.join(rows)}</tbody></table></div>
<p><strong>Khóa và liên kết:</strong></p><ul>{key_html}</ul>{extra}<p class="muted">Nguồn định nghĩa: {refs}</p></section>''')

relationship_rows=[]
relation_meaning={
 ('datasets','owner_id'):'Một người dùng sở hữu 0..n dataset; mỗi dataset có 0..1 chủ sở hữu vì owner_id có thể NULL.',
 ('dataset_load_events','dataset_id'):'Một dataset có 0..n sự kiện tải; mỗi sự kiện bắt buộc thuộc đúng 1 dataset.',
 ('dataset_load_events','user_id'):'Một người dùng có 0..n sự kiện tải; mỗi sự kiện bắt buộc thuộc đúng 1 người dùng.',
 ('dataset_stars','dataset_id'):'Một dataset được 0..n tài khoản gắn sao; mỗi dòng sao thuộc đúng 1 dataset.',
 ('dataset_stars','user_id'):'Một người dùng gắn sao 0..n dataset; mỗi dòng sao thuộc đúng 1 người dùng.',
 ('idempotency_records','user_id'):'Một người dùng có 0..n kết quả chống lặp; mỗi bản ghi thuộc đúng 1 người dùng.',
 ('account_usages','user_id'):'Một người dùng có 0..n lần chạy được ghi nhận; mỗi lần ghi nhận thuộc đúng 1 người dùng.'
}
for k in constraints:
    if k['kind']=='f':
        relationship_rows.append('<tr><td><code>'+esc(k['table_name']+'.'+k['columns'][0])+'</code></td><td><code>'+esc(k['target_table']+'.'+k['target_columns'][0])+'</code></td><td>'+relation_meaning[k['table_name'],k['columns'][0]]+'</td><td>ON DELETE CASCADE</td></tr>')

doc='''<!doctype html>
<html lang="vi"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="dark"><title>AlgoVisual — Tài liệu cơ sở dữ liệu</title>
<style>
*{box-sizing:border-box}html{color-scheme:dark;scroll-behavior:auto}body{margin:0;background:#10151c;color:#e8eef5;font:14px/1.65 Arial,sans-serif}main{max-width:1480px;margin:auto;padding:28px}h1,h2,h3{font-size:14px;line-height:1.5;margin:0 0 12px;font-weight:700}h1{letter-spacing:.2px}h2{padding-bottom:8px;border-bottom:1px solid #344050}h3{margin-top:22px}p{margin:10px 0}a{color:#9bceff;text-underline-offset:3px}a:focus-visible,summary:focus-visible{outline:2px solid #9bceff;outline-offset:4px}section{margin:30px 0}header,.note{padding:18px;background:#171e28;border:1px solid #344050;border-radius:6px}.muted{color:#b5c1d0}nav{margin:18px 0}nav a{display:inline-block;margin:0 18px 8px 0}.scroll{overflow-x:auto}table{width:100%;min-width:1000px;border-collapse:collapse;background:#171e28}caption{text-align:left;padding:8px 0;color:#b5c1d0}th,td{border:1px solid #344050;padding:10px 12px;text-align:left;vertical-align:top;font-weight:400}thead th{background:#202b39;font-weight:700}tbody th{min-width:150px}td:last-child{min-width:260px}code,pre{font:inherit}code{color:#c5e1ff;overflow-wrap:anywhere}pre{padding:16px;background:#171e28;border:1px solid #344050;white-space:pre-wrap;overflow-wrap:anywhere}li{margin:6px 0}details{margin:10px 0}summary{cursor:pointer;color:#b7d8ff}figure{margin:16px 0}figure img{display:block;width:100%;height:auto;background:#10151c;border:1px solid #344050}figcaption{margin-top:8px;color:#b5c1d0}footer{border-top:1px solid #344050;margin-top:30px;padding-top:14px;color:#b5c1d0}@media(max-width:640px){main{padding:16px}th,td{padding:8px}nav a{margin-right:12px}}@media print{body{background:#fff;color:#111}main{max-width:none;padding:0}header,.note,table,thead th,pre{background:#fff;color:#111}a,code,.muted,caption,figcaption,footer{color:#222}section{break-inside:auto}.scroll{overflow:visible}tr{break-inside:avoid}}
</style></head><body><main>
<header><h1>ALGOVISUAL — CƠ SỞ DỮ LIỆU VÀ CÁCH CHƯƠNG TRÌNH SỬ DỤNG</h1>
<p><strong>7 bảng · 56 trường · 7 khóa ngoại.</strong> <code>users</code> và <code>datasets</code> là hai thực thể chính. Các bảng còn lại lưu sự kiện tải, dấu sao, kết quả chống lặp, lượt chạy và lịch sử nâng cấp schema.</p>
<p class="muted">Đối chiếu trực tiếp metadata của PostgreSQL: <code>algovisual.public</code>, ngày 15/11/2026 (UTC+7); so khớp migration V1–V4 và mã Java tại commit <code>REVISION</code>. Chỉ đọc cấu trúc, không đưa dữ liệu tài khoản hoặc thông tin kết nối vào tài liệu.</p></header>
<nav aria-label="Mục lục"><a href="#erd">Sơ đồ ERD</a><a href="#relations">Các quan hệ</a>NAV<a href="#flows">Luồng thực tế</a><a href="#json">Dữ liệu JSONB</a><a href="#notes">Điểm cần phân biệt</a><a href="#sources">Mã nguồn đối chiếu</a></nav>
<section id="erd"><h2>Sơ đồ quan hệ dữ liệu</h2><p><a href="ERD.svg" download="ERD.svg">Tải ERD.svg</a> · SVG được nhúng sẵn bên dưới, nên nội dung vẫn xem được khi chỉ mang theo file HTML.</p>
<figure><a href="ERD.svg" aria-label="Mở sơ đồ ERD dạng SVG để phóng lớn"><img src="data:image/svg+xml;base64,SVGDATA" alt="ERD AlgoVisual: bảy bảng, đầy đủ 56 trường và bảy khóa ngoại. Chi tiết quan hệ được trình bày trong bảng ngay bên dưới."></a><figcaption>PK: khóa chính; FK: khóa ngoại; UK: trường tham gia ràng buộc duy nhất (có thể là khóa ghép). Nhánh chân quạ là phía nhiều; vòng tròn là có thể không có bản ghi. Trường có chữ NULL được phép trống. Đường liền: FK thuộc PK của bảng con; đường nét đứt: FK không thuộc PK. Xem các bộ khóa ghép trong từng bảng, không suy ra mỗi thành phần UK là duy nhất riêng lẻ.</figcaption></figure></section>
<section id="relations"><h2>Các bảng liên kết như thế nào?</h2><div class="scroll"><table><thead><tr><th scope="col">Cột giữ FK (bảng con)</th><th scope="col">Tham chiếu (bảng cha)</th><th scope="col">Bội số và ý nghĩa</th><th scope="col">Khi xóa bản ghi cha</th></tr></thead><tbody>RELATIONSHIPS</tbody></table></div>
<p><code>users</code> ↔ <code>datasets</code> có quan hệ nhiều–nhiều qua <code>dataset_stars</code> cho tính năng yêu thích và qua <code>dataset_load_events</code> cho lịch sử tải. Cùng một cặp người–dataset có thể có nhiều sự kiện tải với các khóa ý định khác nhau.</p>
<p><code>migration_history</code> đứng độc lập, không có FK. <code>account_usages</code> chỉ liên kết người dùng, không liên kết dataset; schema hiện không thể JOIN trực tiếp một lần chạy với dataset nguồn.</p>
<div class="note"><strong>Xóa dây chuyền:</strong> cả 7 FK đều dùng <code>ON DELETE CASCADE</code>. Xóa một user ở DB sẽ xóa dataset thuộc user, sự kiện tải, sao, bản ghi chống lặp và lượt chạy của user. Dataset bị xóa còn kéo theo sao/sự kiện tải của những người dùng khác trên dataset đó. Đây là hành vi của ràng buộc DB; tài liệu không khẳng định ứng dụng có màn hình xóa tài khoản.</div></section>
SECTIONS
<section id="flows"><h2>Dữ liệu được dùng trong chương trình thực tế</h2>
<p>Client JavaFX gửi operation qua TCP mã hóa → server xác thực và kiểm tra quyền → service điều phối → repository dùng JDBC/PreparedStatement truy cập PostgreSQL. Client không truy cập database trực tiếp.</p>
<h3>1. Đăng ký, đăng nhập và cập nhật tài khoản</h3><ol><li><code>AuthHandlers → AuthService → PasswordHashService / UserRepository</code>: đăng ký tạo UUID và bốn trường thông số băm rồi INSERT vào <code>users</code>.</li><li>Đăng nhập tra username (không phân biệt hoa/thường), đọc thông số băm để kiểm tra mật khẩu. <code>users.id</code> trở thành định danh trong principal của phiên đã xác thực.</li><li>Cập nhật hồ sơ sửa <code>full_name, gender, dob, updated_at</code>. Liên kết email qua OTP mới ghi <code>email</code>. Đổi mật khẩu ghi lại bộ thông số băm và <code>password_changed_at</code>, đồng thời hủy các phiên khác sau khi commit.</li></ol>
<h3>2. Tạo, sửa và chia sẻ dataset</h3><ol><li><code>WorkspaceDatasetCoordinator / RemoteDatasetClient → DatasetHandlers → DatasetService</code> kiểm tra dữ liệu Graph/CPU và quyền.</li><li><code>DATASET_CREATE</code> tạo một dòng <code>datasets</code> có <code>owner_id</code> là user hiện tại. Việc tạo dataset và ghi kết quả vào <code>idempotency_records</code> nằm trong cùng transaction.</li><li><code>DATASET_UPDATE</code> gửi phiên bản đang biết; repository UPDATE có điều kiện <code>id = ? AND version = ?</code>, tăng version và cập nhật thời gian. Phiên bản cũ gây xung đột, tránh ghi đè sửa đổi mới.</li><li><code>DATASET_SET_VISIBILITY</code> đổi PRIVATE/PUBLIC và tăng version. Danh sách lấy dataset PUBLIC hoặc thuộc chính user; <code>LEFT JOIN users</code> lấy tên chủ sở hữu, vẫn giữ dataset mẫu có owner NULL.</li></ol>
<h3>3. Tải dataset và gửi lại yêu cầu sau lỗi mạng</h3><ol><li><code>DATASET_GET</code> xem dữ liệu; <code>DATASET_LOAD</code> mới đi qua luồng ghi nhận lượt tải.</li><li><code>DatasetLoadService</code> khóa theo <code>(user, operation, key)</code>, tra <code>idempotency_records</code> và kiểm tra quyền truy cập dataset.</li><li>Lần tải mới: INSERT <code>dataset_load_events</code> → tăng <code>datasets.usage_count</code> → lưu snapshot phản hồi vào <code>idempotency_records</code>. Ba thao tác cùng một transaction: thành công cùng nhau hoặc rollback cùng nhau.</li><li>Retry cùng user/operation/key và cùng digest, còn hạn: kiểm tra dataset còn tồn tại và user còn quyền, rồi trả snapshot đã lưu; không ghi thêm event, không tăng bộ đếm. Khóa gắn với payload/dataset khác hoặc đã hết hạn bị báo xung đột.</li></ol>
<h3>4. Gắn sao và màn hình đóng góp</h3><ol><li><code>DATASET_SET_STAR</code> khóa dòng dataset và kiểm tra PUBLIC hoặc quyền chủ sở hữu.</li><li>Gắn sao INSERT vào <code>dataset_stars</code> với <code>ON CONFLICT (dataset_id, user_id) DO NOTHING</code>. Bỏ sao DELETE đúng cặp khóa.</li><li>Danh sách tính <code>star_count</code> bằng COUNT và <code>starred_by_me</code> bằng JOIN theo user. Màn hình đóng góp gọi danh sách dataset PUBLIC, xếp hạng theo sao hoặc lượt tải và hiển thị tên chủ sở hữu qua <code>datasets.owner_id → users.id</code>; đây là xếp hạng dataset, không phải cộng tổng theo tác giả.</li></ol>
<h3>5. Chạy thuật toán và thống kê tài khoản</h3><ol><li><code>AlgorithmService</code> xử lý GRAPH/CPU. Khi xử lý thành công, request có <code>runId</code> và phiên đã đăng nhập thì gọi <code>AccountUsageService</code> ghi <code>account_usages</code>.</li><li>INSERT dùng <code>ON CONFLICT (user_id, run_id) DO NOTHING</code>; retry cùng runId không tăng số bản ghi. Luồng chạy thiếu runId hoặc chưa đăng nhập không được ghi vào bảng này.</li><li><code>ACCOUNT_USAGE_STATS</code> lấy 7 ngày hoàn chỉnh trước hôm nay, từ ngày hôm nay trừ 7 đến hết hôm qua, theo giờ Việt Nam; không tính hôm nay. Ví dụ truy vấn ngày 15/11/2026 trả khoảng 08–14/11/2026. Repository gom <code>completed_at</code> theo ngày <code>Asia/Ho_Chi_Minh</code>, service bổ sung ngày có số đếm 0 để hiển thị.</li></ol>
<h3>6. Nâng cấp cấu trúc database</h3><p><code>MigrationCli → DatabaseMigrator</code> đọc SQL V1–V4, kiểm tra version/checksum/success trong <code>migration_history</code>, rồi thực thi phần chưa áp dụng. V1 tạo bốn bảng đầu, V2 thêm email, V3 thêm sao, V4 thêm lượt chạy. Bảng lịch sử được migrator tự tạo trước các script. Role ứng dụng chỉ được cấp DML trên sáu bảng nghiệp vụ; bảng migration do công cụ quản lý.</p></section>
<section id="json"><h2>JSONB bên trong datasets</h2><p>Đỉnh, cạnh và tiến trình được lưu trong JSONB, không tách thành các bảng <code>nodes</code>, <code>edges</code> hay <code>processes</code>. Những tên này là thuộc tính JSON; quan hệ giữa chúng được service/validator kiểm tra, không phải FK PostgreSQL.</p>
<div class="scroll"><table><thead><tr><th scope="col">Loại</th><th scope="col">canonical_data</th><th scope="col">config_metadata</th><th scope="col">Cách dùng</th></tr></thead><tbody><tr><td>GRAPH</td><td><code>nodes</code>: danh sách ID đỉnh; <code>edges</code>: các cạnh gồm đỉnh đầu, đỉnh cuối và trọng số.</td><td><code>algorithm, mode, source, destination</code></td><td>Nạp đồ thị và tham số tìm đường. Server xác minh cạnh/source/destination tham chiếu đỉnh hợp lệ và kiểm tra dữ liệu thuật toán.</td></tr><tr><td>CPU</td><td>Mảng tiến trình hoặc object chứa <code>processes</code>, với định danh và thông số thời gian/độ ưu tiên của tiến trình.</td><td><code>algorithm, quantum, priorityMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost</code></td><td>Nạp đầu vào và cấu hình lập lịch. Server kiểm tra FCFS/SJF/SRTF/RR/PRIORITY/MLFQ và tham số tương ứng.</td></tr></tbody></table></div>
<p>Nếu cùng tham số xuất hiện trong dữ liệu và metadata nhưng khác giá trị, <code>DatasetService</code> từ chối. Các trường được phép có trong JSON được định nghĩa riêng cho GRAPH và CPU.</p></section>
<section id="notes"><h2>Những điểm dễ nhầm khi đọc schema</h2><ul><li><strong>Lượt tải ≠ lượt chạy:</strong> <code>usage_count / dataset_load_events</code> đo DATASET_LOAD; <code>account_usages</code> đo lần chạy đã ghi nhận. Một dataset có thể được tải một lần rồi chạy nhiều lần.</li><li><strong>Cột hiển thị ≠ cột DB:</strong> <code>ownerUsername, starCount, starredByMe, isOwner, readonly</code> được JOIN/tính trong repository/model; không có các cột đó trong bảng datasets.</li><li><strong>Khóa chống lặp ≠ FK:</strong> cùng chuỗi <code>idempotency_key</code> trong hai bảng được service phối hợp theo ngữ cảnh; DB không ràng buộc FK giữa chúng. <code>run_id</code> cũng không liên kết một bảng lịch sử kết quả.</li><li><strong>PK/UK ghép:</strong> chỉ toàn bộ tổ hợp cột là duy nhất; user_id hoặc dataset_id riêng lẻ vẫn được lặp.</li><li><strong>JSONB ≠ bảng kết quả:</strong> schema lưu đầu vào, cấu hình và sự kiện; không có bảng riêng lưu toàn bộ đường đi, Gantt, frame hay trace mô phỏng.</li><li><strong>DEFAULT ≠ tự cập nhật:</strong> DEFAULT thời gian chạy lúc INSERT; <code>updated_at</code> được mã repository gán khi sửa. Không thấy trigger cập nhật thời gian trong schema đã đối chiếu.</li><li><strong>Ràng buộc ở hai tầng:</strong> PostgreSQL bảo vệ PK/FK/UNIQUE/CHECK; quyền truy cập, định dạng email, bộ tham số thuật toán, seed chỉ đọc và TTL chống lặp còn phụ thuộc mã server.</li><li><strong>Phiên và OTP:</strong> được quản lý trong bộ nhớ server, không có bảng sessions hoặc OTP trong schema này.</li></ul></section>
<section id="sources"><h2>Mã nguồn đối chiếu</h2><p>Các liên kết sau mở file trong cây dự án khi đặt Database.html tại gốc repo. Bản HTML vẫn chứa trọn nội dung giải thích và sơ đồ khi tách khỏi repo.</p><ul>SOURCES</ul><p class="muted">Phạm vi: schema public được cấu hình cho chương trình hiện tại. Metadata được đọc từ pg_catalog để bao gồm cả migration_history dù role ứng dụng không có quyền đọc dữ liệu của bảng này. Tài liệu không kiểm tra dữ liệu từng dòng và không suy ra tình trạng áp dụng migration chỉ từ việc file SQL tồn tại.</p></section>
<footer>HTML tĩnh · Arial 14px · Dark mode · Không JavaScript, font mạng hay thư viện ngoài. Các lệnh/ràng buộc trong tài liệu chỉ là nội dung giải thích.</footer>
</main></body></html>
'''
source_files=[
 ('server/src/main/resources/db/migration/V1__initial_schema.sql','V1 — bốn bảng nghiệp vụ ban đầu'),
 ('server/src/main/resources/db/migration/V2__add_user_email.sql','V2 — email'),
 ('server/src/main/resources/db/migration/V3__add_dataset_stars.sql','V3 — dấu sao'),
 ('server/src/main/resources/db/migration/V4__add_account_usages.sql','V4 — lượt chạy'),
 ('server/src/main/java/com/algorithmstudio/server/persistence/migration/DatabaseMigrator.java','Tạo migration_history, kiểm tra checksum và chạy migration'),
 ('server/src/main/java/com/algorithmstudio/server/persistence/repository/DatasetRepository.java','CRUD dataset, version, JOIN chủ sở hữu và dấu sao'),
 ('server/src/main/java/com/algorithmstudio/server/persistence/repository/DatasetLoadService.java','Transaction tải/tạo/sửa và chống xử lý lặp'),
 ('server/src/main/java/com/algorithmstudio/server/dataset/DatasetService.java','Phân quyền, validation Graph/CPU và dữ liệu JSONB'),
 ('server/src/main/java/com/algorithmstudio/server/persistence/repository/UserRepository.java','Đọc/ghi tài khoản và email'),
 ('server/src/main/java/com/algorithmstudio/server/auth/AuthService.java','Xác thực, OTP và đổi mật khẩu'),
 ('server/src/main/java/com/algorithmstudio/server/auth/PasswordHashService.java','Bộ thông số băm mật khẩu'),
 ('server/src/main/java/com/algorithmstudio/server/algorithm/AlgorithmService.java','Điều kiện ghi lượt chạy GRAPH/CPU'),
 ('server/src/main/java/com/algorithmstudio/server/persistence/repository/AccountUsageRepository.java','Chống đếm trùng và tổng hợp lượt chạy theo ngày'),
 ('server/src/main/java/com/algorithmstudio/server/usage/AccountUsageService.java','Thống kê 7 ngày hoàn chỉnh trước hôm nay theo giờ Việt Nam'),
 ('client/src/main/java/com/algorithmstudio/service/remote/WorkspaceDatasetCoordinator.java','Liên kết workspace với dataset trên server'),
 ('client/src/main/java/com/algorithmstudio/controller/ContributionsController.java','Màn hình đóng góp')
]
for path,_ in source_files: assert (ROOT/path).is_file(),path
doc=doc.replace('REVISION',revision[:12]).replace('SVGDATA',base64.b64encode(svg).decode()).replace('RELATIONSHIPS',''.join(relationship_rows)).replace('SECTIONS','\n'.join(sections)).replace('NAV',''.join(f'<a href="#{t}">{t}</a>' for t in order)).replace('SOURCES',''.join(f'<li><a href="{p}">{esc(label)}</a> — <code>{esc(p)}</code></li>' for p,label in source_files))
assert '<script' not in doc.lower()
assert not re.search(r'\son\w+\s*=',doc,re.I)
assert doc.count('<tr><th scope="row">')==56
assert 'font:14px/1.65 Arial,sans-serif' in doc
(ROOT/'Database.html').write_text(doc,encoding='utf-8')
print('Created '+str(ROOT/'Database.html'))
