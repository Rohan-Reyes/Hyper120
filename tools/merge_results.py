#!/usr/bin/env python3
"""Turns game reports filed on GitHub into web/community.json ("What players report" in the app).

  python tools/merge_results.py            # needs the gh CLI, read-only
  python tools/merge_results.py issues.json # from a saved `gh issue list --json number,title,author,body`

Rules, so the numbers mean something:
  * one vote per person, game and phone: their newest report wins
  * phones without PowerKeeper are skipped, the override can't work there
  * only official model names are published; people name their phones after themselves
  * a game needs reports from at least 2 people
FPS is only taken from the hyper120-result block, which the app fills in when Live mode measured the game.
"""
import collections, datetime, json, os, re, subprocess, sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'web', 'community.json')   # update_catalog.py keeps the same file up to date
REPO = 'Rohan-Reyes/Hyper120'
MODEL = re.compile(r'^(?:Xiaomi|Redmi|REDMI|POCO|Mi)\b[ A-Za-z0-9+]{1,28}$')
BLOCK = re.compile(r'```hyper120-result\s*\n(.*?)\n```', re.S)


def invalid_stuck(body):
    """True when the body shows the game was not asked for more than 60 Hz: unticked, nothing recorded, or 60 Hz or lower.
    Older report formats have none of these lines and are kept."""
    c = re.search(r'^Selected\W+Configured request: (\d+) Hz', body, re.M)
    return bool(c and int(c.group(1)) <= 60) or bool(re.search(r'^Unselected\b', body, re.M)) \
        or 'No request recorded' in body


def parse(issue):
    """-> (package, codename, model or None, works, fps) or None."""
    title, body = issue['title'], (issue.get('body') or '').replace('\r\n', '\n')
    m = BLOCK.search(body)
    if m:
        try:
            o = json.loads(m.group(1))
            pkg, code, model = str(o['pkg']), str(o['codename']), str(o['device'])
            works, fps = o['result'] == 'works', int(o.get('fps') or 0)
        except (ValueError, KeyError, TypeError):
            return None
    else:
        p = re.search(r'\(`([A-Za-z0-9_.]+)` v', body)
        d = re.search(r'^Device: (.+?) \(([^()]*), ([^(),]+)\)\s*$', body, re.M)
        r = re.search(r'^### Result\s*\n(.+)$', body, re.M)
        if not p or not d or not r or not re.match(r'Works|Stuck', r.group(1)):
            return None
        pkg, model, code = p.group(1), d.group(1).strip(), d.group(3).strip()
        works, fps = r.group(1).startswith('Works'), 0
        if not works and invalid_stuck(body):
            return None
    if 'PowerKeeper: missing' in body or not re.fullmatch(r'[A-Za-z0-9_.]{3,100}', pkg):
        return None
    return pkg, code, model if MODEL.match(model) else None, works, fps if 20 <= fps <= 200 else 0


def merge(issues):
    seen, names = {}, collections.defaultdict(collections.Counter)
    for i in sorted(issues, key=lambda x: x['number']):
        r = parse(i)
        if not r:
            continue
        pkg, code, model, works, fps = r
        if model:
            names[code][model] += 1
        seen[(pkg, i['author']['login'], code)] = (works, fps)
    games = collections.defaultdict(list)
    for (pkg, who, code), (works, fps) in seen.items():
        games[pkg].append((who, code, works, fps))
    out = {}
    for pkg, rs in sorted(games.items()):
        if len({r[0] for r in rs}) < 2:
            continue
        per = collections.defaultdict(list)
        for who, code, works, fps in rs:
            if names[code]:
                per[names[code].most_common(1)[0][0]].append((works, fps))
        devices = []
        for name, v in sorted(per.items(), key=lambda kv: (-len(kv[1]), kv[0])):
            up = sum(w for w, _ in v)
            if up * 2 != len(v):   # evenly split says nothing about this phone
                devices.append({'name': name, 'works': up * 2 > len(v), 'fps': max(f for _, f in v)})
        out[pkg] = {'works': sum(r[2] for r in rs), 'stuck': sum(not r[2] for r in rs),
                    'best': max(r[3] for r in rs), 'devices': devices[:5]}
    return out


def main():
    if len(sys.argv) > 1:
        with open(sys.argv[1], encoding='utf-8') as f:
            issues = json.load(f)
    else:
        issues = json.loads(subprocess.run(['gh', 'issue', 'list', '--repo', REPO, '--state', 'all', '--limit', '3000',
            '--json', 'number,title,author,body'], check=True, capture_output=True, encoding='utf-8').stdout)
    games = merge(issues)
    old = {}
    if os.path.exists(OUT):
        with open(OUT, encoding='utf-8') as f:
            old = json.load(f)
    if old.get('games') == games:
        return print('no change')
    data = {'version': old.get('version', 0) + 1, 'updated': datetime.date.today().isoformat(), 'games': games}
    with open(OUT, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, ensure_ascii=False, separators=(',', ':'))
        f.write('\n')
    print(f'{len(issues)} issues -> {len(games)} games, {sum(g["works"] + g["stuck"] for g in games.values())} reports')


if __name__ == '__main__':
    main()
