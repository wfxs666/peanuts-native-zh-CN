import io, os, collections, json

rows = [l.rstrip('\n').split('\t') for l in io.open(r'D:\Android2\zh\cand.tsv', encoding='utf-8')]
kinds = collections.defaultdict(set)
files = collections.defaultdict(set)
for f, i, k, lit in rows:
    kinds[lit].add(k)
    files[lit].add(f)

d = {}
for line in io.open(r'D:\Download\pn_apk\dict_all.tsv', encoding='utf-8'):
    line = line.rstrip('\n')
    if line and '\t' in line:
        en, zh = line.split('\t', 1)
        d[en] = zh

def cls(lit):
    ks = kinds[lit]
    if 'ui' in ks:
        return 'ui'
    if ks == {'log'}:
        return 'log'
    return 'plain'

todo = []
for lit in kinds:
    c = cls(lit)
    if c == 'log':
        continue
    if lit in d:
        continue
    todo.append((lit, c))

todo.sort(key=lambda t: (t[1] != 'ui', t[0]))
os.makedirs(r'D:\Android2\zh\todo', exist_ok=True)
with io.open(r'D:\Android2\zh\todo\all.tsv', 'w', encoding='utf-8', newline='\n') as f:
    for n, (lit, c) in enumerate(todo):
        f.write('%d\t%s\t%s\n' % (n, c, lit))

print('todo', len(todo), 'ui', sum(1 for t in todo if t[1] == 'ui'), 'plain', sum(1 for t in todo if t[1] == 'plain'))
print('dict-only-covered', len(d))
