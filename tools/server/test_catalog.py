#!/usr/bin/env python3
"""python tools/server/test_catalog.py"""
import json, os, subprocess, sys, tempfile, unittest

TOOLS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
sys.path.insert(0, TOOLS)
import update_catalog as u

BASE = [{'code': 'rodin', 'name': 'POCO X7 Pro'}, {'code': 'sapphire', 'name': 'Redmi Note 13', 'codes': ['sapphiren']}]


def issue(n, who, title='', dev='POCO X7 Pro (2412DPC0AG, rodin)', extra=''):
    return {'number': n, 'title': title, 'author': {'login': who}, 'body': f'```\nDevice: {dev}\nPowerKeeper: found\n{extra}\n```'}


def get(issues, code):
    return next(((p['works'], p['reports']) for p in u.catalog(issues, BASE) if p['code'] == code), None)


class T(unittest.TestCase):
    def test_one_vote_per_person_and_good_wins(self):
        i = [issue(1, 'a', '[Game] X - Works above 60 - P'), issue(2, 'a', '[Game] Y - Stuck at 60 - P'), issue(3, 'b', '[Game] Y - Stuck at 60 - P')]
        self.assertEqual(get(i, 'rodin'), (1, 2))

    def test_measurements(self):
        apply = 'Apply check: requested %dHz | display mode 60Hz | Hyper120 test %s FPS (median)'
        self.assertIs(u.result('[Compatibility] - Apply check: 120', apply % (120, '119.7')), True)
        self.assertIs(u.result('[Compatibility] - Apply check: 60', apply % (120, '60.1')), False)
        self.assertIsNone(u.result('x', apply % (60, '60.1')))      # asking for 60 proves nothing
        self.assertIsNone(u.result('x', apply % (120, '0.0')))
        self.assertIsNone(u.result('[Game] X - Not sure - P', ''))
        self.assertIs(u.result('[Compatibility] X - Works (120 FPS)', ''), True)

    def test_twin_codename_in_the_form_counts(self):
        body = '### What happened in the Hyper120 test?\n\nThe test reached the requested rate or higher\n\n### Device Model & Codename\n\nRedmi Note 13 (sapphiren)'
        self.assertEqual(get([{'number': 1, 'title': '[Compatibility]', 'author': {'login': 'a'}, 'body': body}], 'sapphire'), (1, 1))

    def test_stuck_without_a_request_is_not_a_failure(self):
        for line in ('Unselected • No new requests will be sent', 'Selected • Configured request: 60 Hz'):
            self.assertIsNone(u.result('[Game] X - Stuck at 60 - P', line))
        self.assertIs(u.result('[Game] X - Stuck at 60 - P', 'Selected • Configured request: 120 Hz'), False)

    def test_185_hz_results_are_kept(self):
        block = '```hyper120-result\n{"pkg":"a.b.c","codename":"x","device":"Redmi K90","result":"works","fps":184}\n```'
        self.assertEqual(u.games.parse({'title': '', 'body': block})[4], 184)

    def test_unknown_phones_need_two_people(self):
        one = issue(1, 'a', '[Game] X - Works above 60', 'Redmi 99 (A, foo)')
        self.assertIsNone(get([one], 'foo'))
        self.assertEqual(get([one, issue(2, 'b', '[Game] X - Works above 60', 'Redmi 99 (A, foo)')], 'foo'), (2, 2))
        bad = [issue(n, w, '[Game] X - Works above 60', '<script>x (A, foo)') for n, w in ((1, 'a'), (2, 'b'))]
        self.assertIsNone(get(bad, 'foo'))
        bad = [issue(n, w, '[Game] X - Works above 60', 'Redmi 99 (A, "><img)') for n, w in ((1, 'a'), (2, 'b'))]
        self.assertEqual(len(u.catalog(bad, BASE)), 2)

    def test_twins_and_other_brands(self):
        i = [issue(1, 'a', '[Game] X - Works above 60', 'Redmi Note 13 (A, sapphiren)'), issue(2, 'a', '[Game] X - Stuck at 60', 'Redmi Note 13 (A, sapphire)')]
        self.assertEqual(get(i, 'sapphire'), (1, 1))
        i[0]['body'] = i[0]['body'].replace('PowerKeeper: found', 'PowerKeeper: missing')
        self.assertEqual(get(i, 'sapphire'), (0, 1))

    def test_github_form(self):
        f = {'number': 1, 'title': 't', 'author': {'login': 'a'}, 'body': '### What happened in the Hyper120 test?\n\nThe test reached the requested rate or higher\n\n### Device Model & Codename\n\nPOCO X7 Pro (rodin)\n'}
        self.assertEqual(get([f], 'rodin'), (1, 1))
        f['body'] = f['body'].replace('POCO X7 Pro (rodin)', 'poco x7 pro')
        self.assertEqual(get([f], 'rodin'), (1, 1))
        f['body'] = f['body'].replace('poco x7 pro', 'Nokia 3310')
        self.assertEqual(get([f], 'rodin'), (0, 0))

    def test_files(self):
        with tempfile.TemporaryDirectory() as d:
            def go(issues, ok=True):
                for n, o in (('i', issues), ('b', {'version': 1, 'phones': BASE})):
                    with open(os.path.join(d, n), 'w') as f:
                        json.dump(o, f)
                r = subprocess.run([sys.executable, os.path.join(TOOLS, 'update_catalog.py'), '--issues', d + '/i', '--base', d + '/b', '--out', d], capture_output=True, text=True)
                self.assertEqual(r.returncode == 0, ok, r.stderr)
                return u.load(d + '/phones.json')
            many = [issue(n, f'p{n}', '[Game] X - Works above 60') for n in range(10)]
            first = go(many)
            self.assertEqual(go(many), first)                      # nothing new, nothing rewritten
            self.assertEqual(go([], ok=False), first)              # an empty answer keeps the old catalog
            self.assertEqual(go(many + [issue(11, 'z', '[Game] X - Works above 60')])['version'], first['version'] + 1)


unittest.main()
