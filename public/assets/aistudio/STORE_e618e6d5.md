# ARJUN memory commands
Included in v015. Install cryptography and set ARJUN_KEY, ARJUN_PROFILE and ARJUN_PROJECT as described in README.md. Keep the key private and stable. The encrypted database lives under ~/.chakravyuh/arjun outside the model directory. Keep that folder and the key during updates.

    python assistant.py chat

Enter /Store after an answer to save just that answer. Enter /Store followed by a note to save the note instead. /exit closes chat. The previous reply is only in memory for the current session. Unfinished requests use a separate recovery journal. A successful write returns saved and the note IDs.

    python assistant.py text "/Store My project codename is Bluebird"
    python assistant.py recall "What is my project codename?"

Recall uses the current profile and project. Search matches keywords and can miss synonyms. Stored notes do not modify model weights. This command applies to the Python assistant, not the native shell runner, RAVAN website or ChatGPT.
