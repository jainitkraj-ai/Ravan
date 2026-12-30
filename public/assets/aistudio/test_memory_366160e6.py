import unittest,tempfile,os
from pathlib import Path
from arjun import Memory,context
from cryptography.exceptions import InvalidTag
class Tests(unittest.TestCase):
 def setUp(self):
    self.temp=tempfile.TemporaryDirectory()
    self.key=os.urandom(32)
    self.db=self.open()
 def open(self,user='raj',project='A',key=None):
    return Memory(self.temp.name,key or self.key,user,project)
 def tearDown(self):
    self.db.close()
    self.temp.cleanup()
 def test_persistence(self):
    self.db.save('TATHASTU speech practice')
    self.db.close()
    self.db=self.open()
    self.assertEqual(context(self.db,'speech',100)[0]['text'],'TATHASTU speech practice')
 def test_delete(self):
    ids=self.db.save('speech '*300)
    self.assertEqual(self.db.forget(ids),len(ids))
    self.assertFalse(context(self.db,'speech',10000))
 def test_scopes(self):
    self.db.save('speech')
    for x in (self.open('other'),self.open(project='B'),self.open(key=os.urandom(32))):
        self.assertFalse(context(x,'speech',100))
        x.close()
 def test_rank(self):
    self.db.save('practice speech')
    self.db.save('practice')
    self.assertEqual(context(self.db,'speech practice',100)[0]['id'],1)
 def test_budget(self):
    self.db.save('speech')
    self.assertFalse(context(self.db,'speech',2))
 def test_hindi(self):
    self.db.save('भाषण अभ्यास')
    self.assertTrue(context(self.db,'भाषण',100))
 def test_disk(self):
    self.db.save('BlueNotebook779')
    for f in Path(self.temp.name).glob('*'):
        self.assertNotIn(b'bluenotebook779',f.read_bytes().lower())
 def test_tamper(self):
    self.db.save('speech')
    self.db.db.execute('UPDATE notes SET body=randomblob(60)')
    with self.assertRaises(InvalidTag):context(self.db,'speech',100)
if __name__=='__main__':unittest.main()
