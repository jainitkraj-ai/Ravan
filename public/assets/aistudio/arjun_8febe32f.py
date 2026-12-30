"""ARJUN local keyword retrieval with encrypted payloads and keyed term index."""
import hashlib,hmac,json,os,secrets,sqlite3,unicodedata
from pathlib import Path
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

def terms(text):
    s=unicodedata.normalize('NFKC',text).casefold()
    s=''.join(c if unicodedata.category(c)[0] in 'LMN' else ' ' for c in s)
    return set(s.split())-set('a the is of for on my me and to what in i are was from with please how do you hai ka ki ke'.split())

class Memory:
    def __init__(self,root,key,profile,project):
        if len(key)!=32 or not all(isinstance(v,str) and v.strip() for v in (profile,project)):
            raise ValueError('Require 32-byte key, profile and project')
        scope=json.dumps([profile,project],ensure_ascii=False).encode()
        derive=lambda label:hmac.digest(key,label+b'\0'+scope,'sha256')
        self.box=AESGCM(derive(b'content'))
        self.index=derive(b'index')
        root=Path(root)
        root.mkdir(mode=0o700,parents=True,exist_ok=True)
        self.db=sqlite3.connect(root/(derive(b'file').hex()+'.db'))
        self.db.executescript("""
        PRAGMA foreign_keys=ON;
        PRAGMA secure_delete=ON;
        PRAGMA temp_store=MEMORY;
        CREATE TABLE IF NOT EXISTS notes(id INTEGER PRIMARY KEY AUTOINCREMENT, body BLOB);
        CREATE TABLE IF NOT EXISTS tags(term BLOB, id INTEGER REFERENCES notes ON DELETE CASCADE, PRIMARY KEY(term,id));
        CREATE INDEX IF NOT EXISTS bynote ON tags(id);
        CREATE TEMP TABLE query(term BLOB PRIMARY KEY);
        """)
    def tag(self,s):return hmac.digest(self.index,s.encode(),'sha256')
    def save(self,text):
        if not isinstance(text,str) or not terms(text):raise ValueError('No searchable text')
        ids=[]
        with self.db:
            for start in range(0,len(text),800):
                chunk=text[max(0,start-60):start+800]
                i=self.db.execute('INSERT INTO notes DEFAULT VALUES').lastrowid
                nonce=secrets.token_bytes(12)
                blob=nonce+self.box.encrypt(nonce,chunk.encode(),str(i).encode())
                self.db.execute('UPDATE notes SET body=? WHERE id=?',(blob,i))
                self.db.executemany('INSERT INTO tags VALUES(?,?)',((self.tag(t),i) for t in terms(chunk)))
                ids.append(i)
        return ids
    def forget(self,ids):
        with self.db:
            return self.db.executemany('DELETE FROM notes WHERE id=?',((i,) for i in ids)).rowcount
    def find(self,q):
        with self.db:
            self.db.execute('DELETE FROM query')
            self.db.executemany('INSERT INTO query VALUES(?)',((self.tag(t),) for t in terms(q)))
            for i, in self.db.execute('SELECT id FROM query JOIN tags USING(term) GROUP BY id ORDER BY count(*) DESC,id DESC'):
                blob=self.db.execute('SELECT body FROM notes WHERE id=?',(i,)).fetchone()[0]
                yield {'id':i,'text':self.box.decrypt(blob[:12],blob[12:],str(i).encode()).decode()}
    def close(self):self.db.close()

def context(memory,q,budget,size=len):
    used=[]
    for row in memory.find(q):
        candidate=json.dumps(used+[row],ensure_ascii=False)
        if size(candidate)>budget:continue
        used.append(row)
        if size(candidate)>=budget:break
    return used

def open_store():
    return Memory(Path.home()/'.chakravyuh'/'arjun',bytes.fromhex(os.environ['ARJUN_KEY']),os.environ['ARJUN_PROFILE'],os.environ['ARJUN_PROJECT'])

if __name__=='__main__':
    import sys
    job=json.load(sys.stdin)
    db=open_store()
    try:
        if job['op']=='save':result=db.save(job['text'])
        elif job['op']=='forget':result=db.forget(job['ids'])
        elif job['op']=='search':
            query = job['query']
            result = context(db, query, job['chars']) if 'chars' in job else list(db.find(query))
        else:raise ValueError('Unknown memory action')
        print(json.dumps(result,ensure_ascii=False))
    finally:db.close()
