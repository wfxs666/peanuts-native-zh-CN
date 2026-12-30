import io, os, glob, sys

todo = [l.rstrip('\n').split('\t') for l in io.open(r'D:\Android2\zh\todo\all.tsv', encoding='utf-8')]
by_id = {t[0]: (t[1], t[2]) for t in todo}

out = {}
bad = 0
for p in sorted(glob.glob(r'D:\Android2\zh\zh\b*.tsv')):
    for line in io.open(p, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or '\t' not in line:
            continue
        i, zh = line.split('\t', 1)
        if i in by_id and zh:
            out[i] = zh

# start from the APK-era dictionary
dict_final = {}
for line in io.open(r'D:\Download\pn_apk\dict_all.tsv', encoding='utf-8'):
    line = line.rstrip('\n')
    if line and '\t' in line:
        en, zh = line.split('\t', 1)
        if en and zh:
            dict_final[en] = zh
for i, zh in out.items():
    en = by_id[i][1]
    dict_final[en] = zh

with io.open(r'D:\Android2\zh\dict_final.tsv', 'w', encoding='utf-8', newline='\n') as f:
    for en in sorted(dict_final):
        zh = dict_final[en]
        f.write(en + '\t' + zh + '\n')

print('translated ids', len(out), 'of', len(by_id), 'final dict', len(dict_final))
missing = [i for i in by_id if i not in out]
print('missing', len(missing))
