Standalone ARJUN memory from CHAKRAVYUH v0.15. No model weights or personal data included. Python 3.10+ and cryptography required. In Termux home, extract both packages, then run

    source ~/arjun015/connect.sh
    cd ~/arjun015
    python -m unittest test_memory test_store
    echo '{"op":"save","text":"My phone is Redmi A4 5G."}' | python arjun.py
    echo '{"op":"search","query":"phone"}' | python arjun.py

Source the script in each new shell. New users get a private local key at ~/.chakravyuh/arjun015.key. Keep a secure separate backup of the key and memory folder. Existing users should set their original profile, project and key before sourcing. For assistant commands in STORE.md switch to ~/v015. Both copies share the same database under the same credentials.
