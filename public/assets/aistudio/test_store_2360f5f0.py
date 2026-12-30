import tempfile,os,secrets,unittest
from unittest.mock import patch
from store_command import handle
from arjun import open_store
class Store(unittest.TestCase):
 def test_command(self):
    with tempfile.TemporaryDirectory() as d,patch.dict(os.environ,HOME=d,ARJUN_KEY=secrets.token_hex(32),ARJUN_PROFILE='demo',ARJUN_PROJECT='test'):
        self.assertEqual(handle('/Store')['state'],'needs_text')
        self.assertEqual(handle('/Store Bluebird project')['state'],'saved')
        self.assertEqual(handle('/store','Practice Hindi')['state'],'saved')
        db=open_store()
        try:
            self.assertEqual(list(db.find('bluebird'))[0]['text'],'Bluebird project')
            self.assertEqual(list(db.find('Hindi'))[0]['text'],'Practice Hindi')
        finally:db.close()
 def test_no_implicit(self):
    for text in ['Tell me about /Store','/StoreMore hello','ordinary']:
        self.assertIsNone(handle(text))
 def test_setup(self):
    with patch.dict(os.environ,clear=True):
        self.assertEqual(handle('/Store my note')['state'],'not_saved')
