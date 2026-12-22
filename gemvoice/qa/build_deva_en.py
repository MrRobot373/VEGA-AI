"""Builds nlu/deva_en.tsv, which lets Gem read English that a Hindi speech model wrote down in Hindi letters
("टर्न ऑन द एसी" -> "turn on the ac"). Read by DevaEnglish.kt.

  python3 gemvoice/qa/build_deva_en.py gemvoice/qa/sentences.jsonl.gz gemvoice/src/main/resources/nlu/deva_en.tsv

The file holds three kinds of line:
  w  word  count  spellings     English words and how a Hindi speech model spells them (from the CMU Pronouncing Dictionary)
  b  word  word   count         which word follows which, from Gem's own English training sentences
  h  word  count                common Hindi words, so real Hindi is left alone

Needs: pip install cmudict
"""
import collections, gzip, json, pathlib, re, sys

import cmudict

DEVA = re.compile("[\u0900-\u097f]")
# A line with any of these is Hinglish: it says nothing about English word order.
HINGLISH = {"karo","kar","hai","ko","ka","ki","ke","mein","se","do","band","chalu","kya","aur","nahi","mera","meri","kholo","gaadi","gadi","thoda","zara","kitna","kitni","raha","rahi","mujhe","yaar","bhai","pe","dikhao","batao","lagao","karna","chahiye","wala","wali","haan","hoon"}
# Short words are said too quickly for the dictionary; these are the spellings seen in real transcripts.
SEEN = {"the":["द","थे","दि","दे","ध"],"a":["अ","ए","आ"],"an":["एन","अन","ऐन"],"to":["टू","तो","टु"],"ac":["एसी","एसि"],"of":["ऑफ","ओफ","ऑव"],"off":["ऑफ","ओफ"],"is":["इस","इज"],"this":["दिस","थिस"],"that":["दैट","थैट","देट"],"my":["माय","माइ"],"i":["आई","आइ","ई"],"it":["इट"],"and":["एंड","अंड"],"in":["इन"],"on":["ऑन","ओन","आन"],"you":["यू"],"me":["मी"],"for":["फॉर","फोर"],"please":["प्लीज","प्लीस"],"don't":["डोंट","डोन्ट"],"up":["अप"],"at":["एट"],"what's":["व्हाट्स","वॉट्स"],"what":["व्हाट","वॉट","वाट"],"with":["विथ","विद"],"there":["देयर"],"them":["देम"],"they":["दे"],"then":["देन"],"gem":["जेम"],"we":["वी"],"are":["आर"],"was":["वाज","वास"]}

CMU = cmudict.dict()
CONS = {"B": "ब", "CH": "च", "D": "ड", "DH": "द", "F": "फ़", "G": "ग", "HH": "ह", "JH": "ज", "K": "क", "L": "ल",
        "M": "म", "N": "न", "NG": "ं", "P": "प", "R": "र", "S": "स", "SH": "श", "T": "ट", "TH": "थ", "V": "व",
        "W": "व", "Y": "य", "Z": "ज़", "ZH": "ज़"}
VOW = {"AA": ("आ", "ा"), "AE": ("ऐ", "ै"), "AH": ("अ", ""), "AO": ("ऑ", "ॉ"), "AW": ("आउ", "ाउ"), "AY": ("आइ", "ाइ"),
       "EH": ("ए", "े"), "EY": ("ए", "े"), "ER": ("अर", "र"), "IH": ("इ", "ि"), "IY": ("ई", "ी"), "OW": ("ओ", "ो"), "OY": ("ऑय", "ॉय"),
       "UH": ("उ", "ु"), "UW": ("ऊ", "ू")}
HALANT = "्"

def eng(phones):
    out, prev_cons = [], False
    ph = [re.sub(r"\d", "", p) for p in phones]
    for i, p in enumerate(ph):
        nxt = ph[i + 1] if i + 1 < len(ph) else None
        if p in VOW:
            ind, mat = VOW[p]
            if p == "ER" and not prev_cons: out.append("अर")
            elif p == "ER": out.append(HALANT * 0 + "र")  # consonant + inherent a + र, e.g. ड्राइवर
            else: out.append(mat if prev_cons else ind)
            prev_cons = p == "ER"
        else:
            if p in ("N", "M") and prev_cons is False and out and nxt and nxt not in VOW:
                out.append("ं"); prev_cons = False; continue     # nasal before a consonant: अनुस्वार (विंडो)
            if p == "NG":
                out.append("ंग"); prev_cons = True; continue
            if prev_cons: out.append(HALANT)
            out.append(CONS[p]); prev_cons = True
    return "".join(out).rstrip(HALANT)


def fold(s):
    """One spelling for sounds the speech model mixes up (long and short vowels, dots under letters)."""
    for a,b in (("ज़","ज"),("फ़","फ"),("ड़","ड"),("ढ़","ढ"),("\u093c",""),("\u0901","\u0902"),("ऑ","ओ"),("ॉ","ो"),("ई","इ"),("ी","ि"),("ऊ","उ"),("ू","ु"),("ऐ","ए"),("ै","े"),("औ","ओ"),("ौ","ो")): s=s.replace(a,b)
    return s


def main(sentences, target):
    english, hindi = [], collections.Counter()
    words = pathlib.Path(__file__).parent.parent / "src/main/resources/nlu/hi_words.txt"
    for w in words.read_text(encoding="utf-8").split():
        hindi[fold(w)] = 2
    for line in gzip.open(sentences, "rt", encoding="utf-8"):
        r = json.loads(line)
        if r["origin"].endswith("+d"):        # a machine-made Hindi-letter copy
            continue
        if DEVA.search(r["text"]):
            hindi.update({fold(re.sub(r"[।,.!?]", "", w)): 3 for w in r["text"].split()})
            continue
        text = " ".join(re.sub(r"[^a-z0-9' ]", " ", r["text"].lower()).split())
        if not set(text.split()) & HINGLISH:
            english += [text] * (2 if r["origin"].startswith("lab") else 1)
    count, pairs = collections.Counter(), collections.Counter()
    for t in english:
        w = ["<s>"] + t.split()
        count.update(w)
        pairs.update(zip(w, w[1:]))
    forms = {}
    for w, c in count.items():
        if w == "<s>" or not re.fullmatch(r"[a-z']+", w) or c < 2 and w not in CMU:
            continue
        if w in CMU:
            forms[w] = sorted({fold(eng(p)) for p in CMU[w][:3]})
        elif len(w) <= 4 and not re.search("[aeiou]", w):        # an abbreviation, said letter by letter
            forms[w] = [fold("".join(eng(CMU[x][0]) for x in w if x in CMU))]
    for w, l in SEEN.items():
        forms[w] = sorted(set(forms.get(w, [])) | {fold(x) for x in l})
    with open(target, "w", encoding="utf-8") as f:
        f.write(f"w\t<s>\t{count['<s>']}\t\n")
        for w in sorted(forms):
            f.write(f"w\t{w}\t{count[w]}\t{'|'.join(forms[w])}\n")
        for (a, b), c in sorted(pairs.items()):
            if (a in forms or a == "<s>") and b in forms:
                f.write(f"b\t{a}\t{b}\t{c}\n")
        for w, c in sorted(hindi.items()):
            if c >= 2 and DEVA.search(w):
                f.write(f"h\t{w}\t{c}\n")
    print(len(forms), "English words,", len(pairs), "pairs,", len(hindi), "Hindi words")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
