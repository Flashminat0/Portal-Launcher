"""Lists of ratings for the launcher, one for each console, from the Metadata.zip of the LaunchBox Games Database
(https://gamesdb.launchbox-app.com/Metadata.zip). Put the folder it makes in your Google Drive folder, as "ratings".

  python3 launchbox-ratings.py Metadata.zip ratings
"""
import collections, os, re, sys, zipfile
import xml.etree.ElementTree as ET

CONSOLES = {"Nintendo Game Boy": "gb", "Nintendo Game Boy Color": "gbc", "Nintendo Game Boy Advance": "gba", "Nintendo DS": "nds", "Nintendo 3DS": "n3ds",
            "Nintendo Entertainment System": "nes", "Nintendo Famicom Disk System": "nes", "Super Nintendo Entertainment System": "snes", "Nintendo 64": "n64",
            "Nintendo Virtual Boy": "virtualboy", "Nintendo Pokemon Mini": "pokemini", "Sony PSP": "psp"}

def main(archive, out):
    games, others, depth = {}, collections.defaultdict(set), 0
    with zipfile.ZipFile(archive) as z, z.open("Metadata.xml") as f:
        steps = iter(ET.iterparse(f, events=("start", "end")))
        _, root = next(steps)
        for event, e in steps:
            depth += 1 if event == "start" else -1
            if event == "start" or depth: continue
            text = lambda tag: (e.findtext(tag) or "").strip()
            if e.tag == "Game" and text("Platform") in CONSOLES:
                votes, stars = int(float(text("CommunityRatingCount") or 0)), float(text("CommunityRating") or 0)
                if votes and stars: games[text("DatabaseID")] = (CONSOLES[text("Platform")], text("Name"), f"{stars:.2f}", str(votes), (text("ReleaseDate") or text("ReleaseYear"))[:4], text("Genres").split(";")[0].strip())
            elif e.tag == "GameAlternateName": others[text("DatabaseID")].add(text("AlternateName"))
            root.clear()
    lists = collections.defaultdict(set)
    for key, (console, name, *rest) in games.items():
        for n in {name, *others.get(key, ())} - {""}: lists[console].add("\t".join(re.sub(r"[\t\r\n]+", " ", x) for x in (n, *rest)))
    os.makedirs(out, exist_ok=True)
    for console, lines in sorted(lists.items()):
        with open(os.path.join(out, console + ".tsv"), "w", encoding="utf-8") as f: f.write("\n".join(sorted(lines)) + "\n")
        print(f"{console}: {len(lines)} names")

if __name__ == "__main__":
    if len(sys.argv) != 3: sys.exit(__doc__)
    main(*sys.argv[1:])
