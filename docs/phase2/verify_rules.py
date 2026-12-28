#!/usr/bin/env python3
"""校验 Foresight 第二阶段规则库、特征规格、覆盖矩阵与回测命例。"""
import json, os, re, sys
from collections import Counter, defaultdict

BASE = os.path.dirname(os.path.abspath(__file__))
RULES = os.path.join(BASE, 'rules')
BOOKS = {'原注滴天髓', '子平真诠评注', '滴天髓阐微', '渊海子平'}
TOPICS = {'OVERALL', 'YEAR', 'DECADE', 'MARRIAGE', 'CHILDREN', 'CAREER', 'WEALTH', 'PARENTS', 'SIBLINGS', 'HEALTH', 'PERSONALITY', 'MIGRATION'}
FILE_TOPIC = {'overall.json': 'OVERALL', 'career.json': 'CAREER', 'wealth.json': 'WEALTH', 'marriage.json': 'MARRIAGE',
              'children.json': 'CHILDREN', 'annual.json': 'YEAR', 'parents.json': 'PARENTS', 'siblings.json': 'SIBLINGS',
              'health.json': 'HEALTH', 'personality.json': 'PERSONALITY',
              'migration.json': 'MIGRATION'}
OPS = {'eq', 'ne', 'in', 'notIn', 'gt', 'gte', 'lt', 'lte', 'exists', 'contains'}
TEN = ['比肩', '劫财', '食神', '伤官', '偏财', '正财', '七煞', '正官', '偏印', '正印']
GRP = ['比劫', '食伤', '财', '官煞', '印']
ELE = ['WOOD', 'FIRE', 'EARTH', 'METAL', 'WATER']
POS = ['year', 'month', 'day', 'hour']
GAN = '甲乙丙丁戊己庚辛壬癸'
ZHI = '子丑寅卯辰巳午未申酉戌亥'

errors = []
def err(m): errors.append(m)
def load(p):
    with open(p, encoding='utf-8') as f: return json.load(f)
def text(p):
    with open(p, encoding='utf-8') as f: return f.read()

man = load(os.path.join(RULES, 'manifest.json'))
if set(man.get('sources', {})) != BOOKS: err('manifest.sources 未覆盖四部源文档')
src = {b: re.split(r'\r?\n', text(os.path.join(RULES, 'sources', fn))) for b, fn in man['sources'].items()}
if set(man['files']) != set(FILE_TOPIC): err('manifest.files 与十一个主题文件不一致')
tpl = load(os.path.join(RULES, 'templates', 'summary.json'))

# 滴天髓阐微：排除现代批注
f3 = src['滴天髓阐微']
banned3 = set()
for i, l in enumerate(f3, 1):
    if '添情' in l or '若思按' in l or i >= 3283: banned3.add(i)
banned3.add(46)

# 渊海子平：允许范围
def allowed4(n):
    return (53 <= n <= 107) or (449 <= n <= 525) or (534 <= n <= 573) or (1130 <= n <= 1156) or (318 <= n <= 355) or (752 <= n <= 837) or (864 <= n <= 923) or (1157 <= n <= 1300) or (1399 <= n <= 1683)

# 特征索引
spec = text(os.path.join(BASE, 'feature-engine-v2-spec.md'))
sec = spec.split('## 2. 特征索引', 1)[1].split('\n## 3.', 1)[0]
paths = set()
for line in sec.splitlines():
    if not line.startswith('|'): continue
    cell = line.split('|')[1]
    for p in re.findall(r'\x60([^\x60]+)\x60', cell):
        exp = [p]
        for key, vals in (('{X}', TEN), ('{G}', GRP), ('{E}', ELE), ('{pos}', POS), ('{干}', list(GAN))):
            exp = [e.replace(key, v) for e in exp for v in vals] if any(key in e for e in exp) else exp
        paths.update(exp)
if len(paths) < 100: err('特征索引解析失败')

def check_cite(owner, c):
    b = c.get('book')
    if b not in src: err(f'{owner}: 未知书名 {b}'); return
    a, e, q = c.get('lineStart'), c.get('lineEnd'), c.get('quote')
    if not q or not isinstance(a, int) or not isinstance(e, int) or a < 1 or e < a or e > len(src[b]):
        err(f'{owner}: 引用字段无效'); return
    if not c.get('chapter'): err(f'{owner}: 缺少 chapter')
    if q not in '\n'.join(src[b][a - 1:e]): err(f'{owner}: 引文未逐字命中 {b} {a}-{e}: {q[:30]}')
    if b == '滴天髓阐微' and any(i in banned3 for i in range(a, e + 1)): err(f'{owner}: 引用了被排除的现代批注 {a}')
    if b == '渊海子平' and not all(allowed4(i) for i in range(a, e + 1)): err(f'{owner}: 渊海子平引用超出允许范围 {a}')

def walk(owner, c, out):
    if not isinstance(c, dict): err(f'{owner}: 条件不是对象'); return
    for k in ('all', 'any'):
        if k in c:
            if not c[k]: err(f'{owner}: 空 {k}')
            for x in c[k]: walk(owner, x, out)
            return
    if 'not' in c: walk(owner, c['not'], out); return
    if 'relation' in c:
        if not c['relation'].get('type'): err(f'{owner}: relation 缺少 type')
        return
    p, op = c.get('path'), c.get('op')
    if op not in OPS: err(f'{owner}: 无效运算符 {op}')
    if op != 'exists' and 'value' not in c: err(f'{owner}: 缺少 value')
    if op in ('in', 'notIn') and not isinstance(c.get('value'), list): err(f'{owner}: {op} 需要数组')
    if p not in paths: err(f'{owner}: 未定义特征 {p}')
    out.add(p)

rules = []
per = Counter()
for fn in man['files']:
    arr = load(os.path.join(RULES, fn))
    if not isinstance(arr, list) or not arr: err(f'{fn} 不是非空数组'); continue
    per[fn] = len(arr)
    for r in arr:
        if FILE_TOPIC.get(fn) not in r.get('topics', []): err(f'{r.get("id")}: 主题与文件 {fn} 不符')
        rules.append(r)

ids = Counter(r['id'] for r in rules)
for i, n in ids.items():
    if n > 1: err(f'重复 id {i}')
seen_topics = set()
books_used = Counter()
ncite = 0
for r in rules:
    i = r['id']
    for k in ('name', 'topics', 'category', 'ruleType', 'school', 'gender', 'when', 'overrides', 'priority', 'then', 'citations', 'status'):
        if k not in r: err(f'{i}: 缺少 {k}')
    seen_topics.update(r['topics'])
    if not set(r['topics']) <= TOPICS: err(f'{i}: 无效主题')
    if r['ruleType'] not in ('lookup', 'composite', 'heuristic'): err(f'{i}: ruleType')
    if r['school'] not in ('ANY', 'ZHENQUAN_GUANSHA', 'DITIAN_SHISHANG'): err(f'{i}: school')
    if r['gender'] not in ('ANY', 'MALE', 'FEMALE'): err(f'{i}: gender')
    if r['status'] not in ('draft', 'reviewed', 'verified'): err(f'{i}: status')
    if not (0 <= r['priority'] <= 100): err(f'{i}: priority')
    th = r['then']
    if th['polarity'] not in ('POSITIVE', 'NEUTRAL', 'NEGATIVE', 'CAUTION'): err(f'{i}: polarity')
    if th.get('level') not in (None, 'GOOD', 'FAIR', 'MIXED', 'CAUTION'): err(f'{i}: level')
    if th['section'] not in tpl['sections']: err(f'{i}: 未定义 section {th["section"]}')
    used = set()
    walk(i, r['when'], used)
    for t in (th['title'], th['textTemplate']):
        for ph in re.findall(r'\{([^}]+)\}', t):
            if ph != 'evidence':
                if ph not in paths: err(f'{i}: 未定义占位符 {ph}')
                used.add(ph)
    if any(p.startswith(('luck.', 'year.')) for p in used) and r['topics'] not in (['YEAR'], ['YEAR', 'DECADE']): err(f'{i}: 非流年主题使用岁运特征')
    if 'DECADE' in r['topics'] and (r['topics'] != ['YEAR', 'DECADE'] or any(p.startswith('year.') for p in used)): err(f'{i}: 十年大运主题只能挂在不依赖流年特征的纯大运规则上')
    if any(p.startswith('pillars.hour') or p == 'kin.childStage' for p in used) and not r.get('requiresHourPillar'): err(f'{i}: 依赖时柱但未设 requiresHourPillar')
    if 'HEALTH' in r['topics']:
        if not re.search('健康|留意', th['textTemplate']): err(f'{i}: 健康文案缺少倾向/留意措辞')
    if r['gender'] == 'FEMALE' and re.search('淫|贱|娼|克夫', th['textTemplate']): err(f'{i}: 女命文案含贬义')
    if not r['citations']: err(f'{i}: 无引用')
    for c in r['citations']:
        ncite += 1; books_used[c.get('book')] += 1
        check_cite(i, c)
if seen_topics != TOPICS: err(f'主题未全覆盖: {TOPICS - seen_topics}')
if set(books_used) != BOOKS: err('规则引用未覆盖四部源文档')

graph = {r['id']: r['overrides'] for r in rules}
for i, os_ in graph.items():
    for o in os_:
        if o not in graph: err(f'{i}: overrides 指向不存在的 {o}')
state = {}
def dfs(n):
    state[n] = 1
    for o in graph.get(n, []):
        if state.get(o) == 1: err(f'overrides 成环: {n} -> {o}')
        elif o not in state: dfs(o)
    state[n] = 2
for n in graph:
    if n not in state: dfs(n)

# 回测
bt = load(os.path.join(BASE, 'backtest-cases.json'))['cases']
if len(bt) < 30: err('回测命例少于 30')
byid = {r['id']: r for r in rules}
for c in bt:
    i = c['id']
    ps = [c['pillars'][k] for k in POS]
    for p in ps:
        if len(p) != 2 or p[0] not in GAN or p[1] not in ZHI or GAN.index(p[0]) % 2 != ZHI.index(p[1]) % 2: err(f'{i}: 无效干支 {p}')
    s = c['source']
    check_cite(i, s)
    line = re.sub(r'[\s、，,\xa0]', '', src[s['book']][s['lineStart'] - 1])
    if ''.join(ps) not in line: err(f'{i}: 四柱与原文不符')
    if c['gender'] not in ('MALE', 'FEMALE'): err(f'{i}: gender')
    for f in c['expected']['features']:
        if f['path'] not in paths: err(f'{i}: 未定义特征 {f["path"]}')
    for rid in c['expected']['rules']:
        r = byid.get(rid)
        if not r: err(f'{i}: 未知规则 {rid}'); continue
        if r['gender'] not in ('ANY', c['gender']): err(f'{i}: {rid} 性别不符')
        if r['school'] not in ('ANY', c.get('childrenSchool', 'ZHENQUAN_GUANSHA')): err(f'{i}: {rid} 学派不符')

# 覆盖矩阵
cov = text(os.path.join(BASE, 'coverage-matrix.md'))
for b in BOOKS:
    if b not in cov: err(f'覆盖矩阵缺少 {b}')
for r in rules:
    if r['id'] not in cov: err(f'覆盖矩阵缺少规则 {r["id"]}')

print(f'规则总数: {len(rules)}')
for fn in man['files']: print(f'  {fn}: {per[fn]}')
print(f'引用总数: {ncite} ' + ' '.join(f'{b}={books_used[b]}' for b in sorted(BOOKS)))
print(f'回测命例: {len(bt)}')
if errors:
    print(f'失败 {len(errors)} 项:')
    for e in errors: print('  -', e)
    sys.exit(1)
print('校验通过')
