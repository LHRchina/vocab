import csv
import json
import os
import tempfile
import unittest
from unittest.mock import patch, MagicMock
from pathlib import Path
import notes

class Lessons(unittest.TestCase):
    raw=(notes.HERE/'hard-fork.lesson').read_text(encoding='utf-8')
    def test_example(self):
        result=notes.parse(self.raw)
        self.assertEqual(len(result['chapters']),5)
        self.assertEqual(len(result['quiz']),6)
        self.assertEqual(len(result['cards']),51)
        self.assertEqual(sum(c[4] in ('phr.','idiom') for c in result['cards']),20)
        with tempfile.TemporaryDirectory() as d:
            dest=Path(d)/'study'
            result['TITLE'][1]='</script><script>text'
            notes.render(result,dest)
            self.assertNotIn('</script><script>',dest.with_suffix('.html').read_text())
            self.assertIn('by virtue of',dest.with_suffix('.md').read_text())
            with dest.with_suffix('.tsv').open() as f:
                rows=list(csv.reader(f,delimiter='\t'))
            self.assertEqual(len(rows),52)
            self.assertTrue(all(len(row)==4 for row in rows))
    def test_source(self):
        line=next(s for s in self.raw.splitlines() if s.startswith("CARD"))
        base='\n'.join(s for s in self.raw.splitlines() if not s.startswith("CARD"))
        data=base+'\n'+line+'\n'+line+'\n'+line.replace('C1|testimony','B2|other')+'\n'+line.replace('testimony','missing')
        self.assertEqual(len(notes.parse(data,"Her testimony.")['cards']),1)
        with self.assertRaises(ValueError):
            notes.parse(data,"testimonyletters")
    def test_endpoint(self):
        with patch.dict(os.environ,{'NOTES_ENDPOINT':'http://example.org', 'NOTES_MODEL':'test'}):
            with self.assertRaises(ValueError):
                notes.analyze('transcript')
        response=MagicMock()
        response.__enter__.return_value.read.return_value=json.dumps({'choices':[{'message':{'content':self.raw}}]}).encode()
        with patch.dict(os.environ,{'NOTES_ENDPOINT':'http://localhost:9000/api','NOTES_MODEL':'test'}),patch('notes.build_opener') as op:
            op.return_value.open.return_value=response
            self.assertEqual(notes.analyze('transcript'),self.raw)
            self.assertEqual(json.loads(op.return_value.open.call_args.args[0].data)['messages'][-1]['content'],'transcript')
    def test_srt(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'text.srt'
            path.write_text('1\n00:00:00,000 --> 00:00:01,100\nHer testimony.\n')
            self.assertEqual(notes.transcript(path),'Her testimony.')

if __name__=='__main__':
    unittest.main()
