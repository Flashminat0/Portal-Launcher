#!/usr/bin/env python3
"""The other half of the play time page: fetches the sheet the launcher keeps of what was played, and sends back a few words for the player.

  play-notes.py sheet              prints the sheet
  play-notes.py send notes.json    {"by": "...", "hello": "...", "games": {"<key from the sheet>": "a tip"}}
  play-notes.py notes              prints the words that are there now
  play-notes.py new                says "new" when something was played since the last notes, else "same"

Both go through the player's own script at Google (see docs/drive-saves.gs). Its address is the line with script.google.com in drive.txt;
put a copy of that file next to this one, or say where it is with PORTAL_DRIVE. It has the secret in it: keep it to yourself."""
import base64, hashlib, json, os, re, sys, time, urllib.parse, urllib.request

SHEET, WORDS = "RetroArch/.portal/played.tsv", "RetroArch/.portal/notes.json"
HELLO, TIP = 260, 330  # letters; what fits on the page

def address():
    at = os.environ.get("PORTAL_DRIVE") or os.path.join(os.path.dirname(os.path.abspath(__file__)), "drive.txt")
    for s in open(at).read().split():
        if s.startswith("https://script.google.com/"): return s
    sys.exit("no script in " + at)

def ask(more, body=None):
    u = address(); u += ("&" if "?" in u else "?") + more
    try: s = urllib.request.urlopen(urllib.request.Request(u, data=body, headers={"Content-Type": "text/plain"} if body else {}), timeout=90).read().decode()
    except OSError as e: sys.exit("could not reach the script: " + type(e).__name__)  # not its address, which is secret
    if not s.startswith("ok\n"): sys.exit("the script says: " + s[:200].replace("\n", " "))
    return s[3:]

def there():
    out = {}
    for l in ask("do=list").split("\n"):
        p = l.split("\t")
        if len(p) == 4: out[p[0]] = (p[1], p[2])
    return out

def get(t, path):
    if path not in t: return None
    b = base64.b64decode(ask("do=get&id=" + urllib.parse.quote(t[path][0])))
    if hashlib.md5(b).hexdigest() != t[path][1]: sys.exit("it came broken: " + path)
    return b.decode()

def main():
    what = sys.argv[1] if len(sys.argv) > 1 else ""
    t = there()
    sheet = get(t, SHEET)
    if sheet is None: sys.exit("no sheet yet: open the launcher once with Wi-Fi")
    sum_ = hashlib.md5(sheet.encode()).hexdigest()
    if what == "sheet": print(sheet, end="")
    elif what == "notes": print(get(t, WORDS) or "{}")
    elif what == "new":
        old = get(t, WORDS)
        print("same" if old and json.loads(old).get("sheet") == sum_ else "new")
    elif what == "send" and len(sys.argv) == 3:
        n = json.load(open(sys.argv[2]))
        keys = {l.split("\t")[1] for l in sheet.split("\n") if l.startswith("game\t")}
        clean = lambda s: re.sub(r"\s+", " ", str(s)).strip()
        out = {"by": clean(n.get("by", ""))[:40], "when": int(time.time()), "sheet": sum_, "hello": clean(n.get("hello", "")), "games": {k: clean(v) for k, v in n.get("games", {}).items()}}
        bad = ["%s is not on the sheet" % k for k in out["games"] if k not in keys] + ["the tip for %s is %d letters, %d at most" % (k, len(v), TIP) for k, v in out["games"].items() if len(v) > TIP]
        if len(out["hello"]) > HELLO: bad.append("hello is %d letters, %d at most" % (len(out["hello"]), HELLO))
        if bad: sys.exit("\n".join(bad))
        b = json.dumps(out, ensure_ascii=False).encode()
        ask("do=put&path=%s&sum=%s" % (urllib.parse.quote(WORDS, safe=""), hashlib.md5(b).hexdigest()), base64.b64encode(b))
        print("sent: %d tips" % len(out["games"]))
    else: sys.exit(__doc__)
main()
