"""Tiny UI driver for Android/tools/repro-16.sh: reads the screen with uiautomator and taps by text.

  repro-ui.py texts                    every text and content description on screen
  repro-ui.py tap TEXT                 first element whose text contains TEXT (exit 1 if none)
  repro-ui.py tap-any T1 T2 ...        first element matching any of them (exit 1 if none)
  repro-ui.py tap-top TEXT             highest element whose text is exactly TEXT (not the tab bar)
  repro-ui.py tap-bottom TEXT          lowest element whose text is exactly TEXT (the tab bar)
  repro-ui.py scroll-tap TEXT         scrolls down until TEXT shows, taps it
  repro-ui.py daily CONS=WORD,...      types the Mot du jour whose consonants are on screen
  repro-ui.py type WORD                types WORD on the game keyboard, then Valider
  repro-ui.py sprint SRC SECONDS       plays Sprint: reads the hint, finds its word in SRC's cards, types it
"""
import glob
import re
import subprocess
import sys
import time
import unicodedata
import xml.etree.ElementTree as ET


def screen():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    raw = subprocess.run(["adb", "exec-out", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "replace")
    start = raw.find("<?xml")
    if start < 0:
        return []
    nodes = []
    try:
        root = ET.fromstring(raw[start:])
    except ET.ParseError:
        return []
    for node in root.iter("node"):
        for label in (node.get("text") or "", node.get("content-desc") or ""):
            box = re.findall(r"\d+", node.get("bounds") or "")
            if label and len(box) == 4:
                x1, y1, x2, y2 = map(int, box)
                nodes.append((label, (x1 + x2) // 2, (y1 + y2) // 2))
    return nodes


def press(x, y):
    subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)])


def tap(*wanted, nodes=None):
    for label, x, y in nodes if nodes is not None else screen():
        if any(w.lower() in label.lower() for w in wanted):
            press(x, y)
            print(f"tap « {label} »")
            return 0
    return 1


def exact(nodes, text):
    return [(x, y) for label, x, y in nodes if label == text]


def plain(word):
    word = word.replace("œ", "oe").replace("Œ", "OE").replace("æ", "ae").replace("Æ", "AE")
    word = "".join(c for c in unicodedata.normalize("NFD", word) if not unicodedata.combining(c))
    return re.sub(r"[^A-Z ]", "", word.upper())


def type_word(word):
    nodes = screen()
    keys = {}
    for letter in set(plain(word).replace(" ", "")):
        spots = exact(nodes, letter)
        if not spots:
            print(f"touche {letter} introuvable")
            return 1
        keys[letter] = max(spots, key=lambda p: p[1])  # the keyboard is at the bottom
    space = exact(nodes, "Espace") or exact(nodes, "espace")
    for c in plain(word):
        if c == " ":
            if not space:
                return 1
            press(*space[0])
        else:
            press(*keys[c])
    valider = exact(nodes, "Valider")
    if valider:
        press(*valider[-1])
    print(f"tapé {plain(word)}")
    return 0


def cards(src):
    hints = {}
    for path in glob.glob(f"{src}/Android/core/src/main/kotlin/com/poupoutch/cnsnn/core/*.kt"):
        text = open(path, encoding="utf-8").read()
        for word, hint in re.findall(r'Row\("([^"]+)",\s*"([^"]+)"', text):
            hints[hint] = word
        for word, hint in re.findall(r'Card\("[^"]*",\s*"([^"]+)",\s*"([^"]+)"', text):
            hints[hint] = word
    for path in glob.glob(f"{src}/Shared/*.tsv"):
        for line in open(path, encoding="utf-8"):
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 4 and not line.startswith("#"):
                hints[parts[3]] = parts[2]
    return hints


def sprint(src, seconds):
    hints = cards(src)
    print(f"{len(hints)} indices connus")
    end = time.time() + seconds
    found = 0
    while time.time() < end:
        nodes = screen()
        labels = [label for label, _, _ in nodes]
        if any("Rejouer" in label for label in labels):
            break
        hint = next((label.strip("« »").strip() for label in labels if label.startswith("«")), None)
        word = hints.get(hint) if hint else None
        if word and type_word(word) == 0:
            found += 1
        elif not hint and tap("Suivant", "suivante", "Continuer", "Rejouer une carte", nodes=nodes) == 0:
            pass
        else:
            tap("Passer ce mot", "Passer ·", "Passer", nodes=nodes)
        time.sleep(1.5)
    print(f"{found} mots tapés")
    return 0


if __name__ == "__main__":
    command = sys.argv[1]
    if command == "texts":
        for label, _, _ in screen():
            print(label)
        sys.exit(0)
    if command == "tap-top":
        spots = exact(screen(), sys.argv[2])
        if not spots:
            sys.exit(1)
        press(*min(spots, key=lambda p: p[1]))
        sys.exit(0)
    if command == "tap-bottom":
        spots = exact(screen(), sys.argv[2])
        if not spots:
            sys.exit(1)
        press(*max(spots, key=lambda p: p[1]))
        sys.exit(0)
    if command == "scroll-tap":
        # Scrolls the page down until an element starting with TEXT shows, then taps it.
        for _ in range(8):
            nodes = screen()
            spots = [(x, y) for label, x, y in nodes if label.startswith(sys.argv[2])]
            if spots:
                press(*min(spots, key=lambda p: p[1]))
                print(f"tap « {sys.argv[2]} »")
                sys.exit(0)
            subprocess.run(["adb", "shell", "input", "swipe", "540", "1600", "540", "700", "400"])
            time.sleep(1)
        sys.exit(1)
    if command == "daily":
        # The day's word from its consonants on screen ("Consonnes : C, R, T, T"); argv[2] = "CONS=WORD,...".
        answers = dict(pair.split("=") for pair in sys.argv[2].split(","))
        for _ in range(5):
            label = next((l for l, _, _ in screen() if l.startswith("Consonnes : ")), None)
            if label:
                cons = label.removeprefix("Consonnes : ").replace(", ", "").replace(" ", "")
                word = answers.get(cons)
                print(f"consonnes {cons} -> {word}")
                sys.exit(type_word(word) if word else 1)
            time.sleep(2)
        sys.exit(1)
    if command == "type":
        sys.exit(type_word(sys.argv[2]))
    if command == "sprint":
        sys.exit(sprint(sys.argv[2], int(sys.argv[3])))
    sys.exit(tap(*sys.argv[2:]))
