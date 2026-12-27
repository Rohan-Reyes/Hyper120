#!/usr/bin/env python3
"""Turns the GitHub reports into the phone catalog on the website and in the app's Device page.

  python tools/update_catalog.py                          # fetch the public issues, refresh web/
  python tools/update_catalog.py --issues issues.json     # from a saved `gh issue list --json number,title,author,body`
  update_catalog.py --base phones.json --out /var/www/hyper120   # what m700 runs daily (tools/server/hyper120-catalog.*)

data/phones.json holds what a phone is (chip, screen, drawing). This adds what people report:
  * one vote per person and phone; one good result counts as working, because a game that stays at 60
    says as much about the game as about the phone
  * a phone that is not in data/phones.json is listed once 2 people reported it under the same name
Writes phones.json and community.json, each only when its content changed. Reads public data, needs no token.
"""
import argparse, collections, datetime, json, os, re, sys, tempfile, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import merge_results as games

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
API = 'https://api.github.com/repos/%s/issues?state=all&per_page=100&sort=created&direction=asc&page=%d'
DEVICE = re.compile(r'^Device: (.+?) \(([^()]*), ([^(),]+)\)\s*$', re.M)
CODE = re.compile(r'[a-z][a-z0-9_]{1,24}')


def fetch():
    out = []
    for page in range(1, 60):   # GitHub allows 60 anonymous calls an hour
        req = urllib.request.Request(API % (games.REPO, page), headers={
            'User-Agent': 'phone-catalog', 'Accept': 'application/vnd.github+json'})
        with urllib.request.urlopen(req, timeout=30) as r:
            batch = json.load(r)
        out += [{'number': i['number'], 'title': i['title'] or '', 'body': i.get('body') or '',
                 'author': {'login': (i.get('user') or {}).get('login') or 'ghost'}} for i in batch if 'pull_request' not in i]
        if len(batch) < 100:
            return out
    raise RuntimeError('more issues than expected, raise the page limit')


def result(title, body):
    """True: ran above 60 or reached the requested rate. False: it did not. None: the report doesn't say."""
    m = re.search(r'requested (\d+) ?Hz \| display mode \d+ ?Hz \| Hyper120 test ([\d.]+) FPS', body) \
        or re.search(r'Tested at: (\d+)Hz \|.*?Measured: ([\d.]+) FPS', body)
    if m and int(m[1]) > 60 and float(m[2]) > 0 and float(m[2]) >= 0.95 * int(m[1]):
        return True
    said = re.search(r'^### Result\s*\n(.+)$', body, re.M)
    said = said[1] if said else title
    if re.search(r'not working|stuck|clamped|stayed below', said, re.I):
        return None if games.invalid_stuck(body) else False   # never asked for more than 60: the game list skips it too
    if re.search(r'\bworks (above|at upto)|\bworks \((?:6[5-9]|[7-9]\d|1\d\d) FPS\)', said, re.I):
        return True
    return False if m and int(m[1]) > 60 and float(m[2]) > 0 else None


def reports(issues, base):
    """-> ({code: {person: worked}}, {code: {name: people}})"""
    by_name = {p['name'].lower(): p['code'] for p in base}
    known = {c for p in base for c in [p['code'], *p.get('codes', [])]}
    votes, names = collections.defaultdict(dict), collections.defaultdict(lambda: collections.defaultdict(set))
    for i in issues:
        title, body, who = i['title'], (i.get('body') or '').replace('\r\n', '\n'), i['author']['login']
        if 'PowerKeeper: missing' in body:
            continue
        m = DEVICE.search(body)
        if m:
            name, code = m[1].strip(), m[3].strip().lower()
            ok = result(title, body)
        else:   # the form on GitHub: a name typed by hand, so only phones we already know
            d = re.search(r'^### Device Model & Codename\s*\n+(.+)$', body, re.M)
            st = re.search(r'^### What happened in the Hyper120 test\?\s*\n+(.+)$', body, re.M)
            if not d or not st:
                continue
            typed = d[1].strip().lower()
            inside = re.search(r'\(([a-z0-9_]+)\)\s*$', typed)
            name = re.sub(r'\s*\(.*$', '', typed)
            code = inside[1] if inside else by_name.get(name)
            if code not in known:
                continue
            ok = True if 'requested rate or higher' in st[1] else False if 'below' in st[1] else None
        if not code or not CODE.fullmatch(code):
            continue
        if m and games.MODEL.match(name):
            names[code][name].add(who)
        if ok is not None:
            votes[code][who] = votes[code].get(who, False) or ok
    return votes, names


def catalog(issues, base):
    votes, names = reports(issues, base)
    also = {c: p['code'] for p in base for c in p.get('codes', [])}   # hardware twins sold under one name
    for c, main in also.items():
        for who, ok in votes.pop(c, {}).items():
            votes[main][who] = votes[main].get(who, False) or ok
    out = []
    known = {p['code'] for p in base}
    for p in base:
        v = votes.get(p['code'], {})
        out.append({**p, 'works': sum(v.values()), 'reports': len(v)})
    for code, v in votes.items():
        if code in known or not names.get(code):
            continue
        name, people = max(names[code].items(), key=lambda kv: (len(kv[1]), kv[0]))
        if len(people) >= 2 and len(v) >= 2:
            out.append({'code': code, 'name': name, 'works': sum(v.values()), 'reports': len(v)})
    return sorted(out, key=lambda p: (-p['reports'], p['name']))


def load(path):
    try:
        with open(path, encoding='utf-8') as f:
            return json.load(f)
    except (OSError, ValueError):
        return {}


def save(path, key, content):
    """Replaces the file in one step, and only when the content changed. The version only ever goes up."""
    old = load(path)
    if old.get(key) == content:
        return False
    today = datetime.date.today()   # dated versions stay ahead even after someone redeploys an older file
    data = {'version': max(old.get('version', 0) + 1, int(today.strftime('%Y%m%d'))), 'updated': today.isoformat(), key: content}
    fd, tmp = tempfile.mkstemp(dir=os.path.dirname(path) or '.', prefix='.catalog-')
    try:
        with os.fdopen(fd, 'w', encoding='utf-8', newline='\n') as f:
            json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
            f.write('\n')
        os.chmod(tmp, 0o644)
        os.replace(tmp, path)
    except BaseException:
        os.unlink(tmp)
        raise
    return True


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--issues')
    ap.add_argument('--base', default=os.path.join(ROOT, 'data', 'phones.json'))
    ap.add_argument('--out', default=os.path.join(ROOT, 'web'))
    a = ap.parse_args()
    base = load(a.base)
    if not base.get('phones'):
        sys.exit(f'{a.base}: no phones')
    if a.issues:
        with open(a.issues, encoding='utf-8') as f:
            issues = json.load(f)
    else:
        issues = fetch()
    phones, played = catalog(issues, base['phones']), games.merge(issues)
    total = sum(p['reports'] for p in phones)
    path = os.path.join(a.out, 'phones.json')
    before = sum(p.get('reports', 0) for p in load(path).get('phones', []))
    if total < before * 0.8:   # GitHub hiccup or a bad parse: yesterday's catalog is better than a gutted one
        sys.exit(f'only {total} phone reports, had {before}: keeping the old catalog')
    a1 = save(path, 'phones', phones)
    a2 = save(os.path.join(a.out, 'community.json'), 'games', played)
    print(f'{len(issues)} issues, {len(phones)} phones, {total} phone reports, {len(played)} games;',
          'phones updated;' if a1 else 'phones unchanged;', 'games updated' if a2 else 'games unchanged')


if __name__ == '__main__':
    main()
