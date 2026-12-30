"""Only direct user commands may save notes. Never parse generated or retrieved text."""
import os

def handle(message,previous=None):
    parts=message.strip().split(None,1)
    if not parts or parts[0].casefold()!='/store':
        return None
    text=parts[1].strip() if len(parts)>1 else previous
    if not text:
        return {'state':'needs_text','message':'Use /Store followed by a note, or reply /Store after an answer in chat.'}
    if not all(os.environ.get('ARJUN_'+k) for k in ('KEY','PROJECT','PROFILE')):
        return {'state':'not_saved','message':'Configure ARJUN_KEY, ARJUN_PROFILE and ARJUN_PROJECT first.'}
    try:
        from arjun import open_store
        db=open_store()
        try:
            ids=db.save(text)
        finally:
            db.close()
    except (ValueError,ImportError,OSError) as exc:
        return {'state':'not_saved','message':str(exc)}
    return {'state':'saved','memory':'ARJUN','ids':ids}
