"""Write Roman-script (English / Hinglish) sentences in Devanagari the way a Hindi speech model writes what it hears.

IndicConformer (Hindi) writes "Start home guidance now" as "स्टार्ट होम गाइडेंस नाओ". The NLU never saw English in
Devanagari, so it fails on that. This makes Devanagari copies of the Roman training sentences:
English words through their pronunciation (CMU dictionary), Hindi words in Roman spelling through ITRANS rules.

  python translit.py "window neeche karo"      -> विंडो नीचे करो
"""
import re, sys, functools
import cmudict
from indic_transliteration import sanscript

CMU = cmudict.dict()
# Common Hinglish words that are also English dictionary words: in Roman Hindi they are Hindi.
HINDI_FORCE = set("""do band me mein to par se hai ho na de le chal hi ab mat kal sab bas jab pe tak dar
kar karo kardo kya ye yeh wo woh vo aur bhi koi kuch thoda zara jara wala wali wale ka ki ke ko main hum tum aap
abhi phir fir bahut bohot zyada jyada kam sirf mera meri mere apna apni apne iska uska chalu bandh khol kholo
lagao laga lagado chalao chala badhao badha ghatao ghata neeche niche upar thanda garam garm achha accha haan han
nahi nahin mat yaar yar bhai ji gaana gana gaane awaaz awaz raasta rasta ghar""".split())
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

def hindi(w):
    w = w.lower()
    w = re.sub(r"ee", "ii", w); w = re.sub(r"oo", "uu", w); w = w.replace("w", "v").replace("z", "j").replace("q", "k")
    w = w.replace("x", "ks"); w = re.sub(r"c(?!h)", "k", w); w = w.replace("chh", "Ch")
    if w.endswith("a") and len(w) >= 2: w = w[:-1] + "A"          # karna -> करना
    if w.endswith("i") and not w.endswith("ii"): w = w[:-1] + "I"  # gaadi -> गाडी
    d = sanscript.transliterate(w, sanscript.ITRANS, sanscript.DEVANAGARI)
    d = re.sub("न्(?=[क-ह])", "ं", d)                              # band -> बंद
    d = re.sub("्(?![रयव])", "", d)                                  # chat spelling drops the vowel: rakhna -> रखना
    return d.rstrip("्")

@functools.lru_cache(maxsize=None)
def word(w, prefer_hindi):
    lw = w.lower()
    if not re.fullmatch(r"[a-z']+", lw): return w
    if lw in HINDI_FORCE and prefer_hindi: return hindi(lw)
    if lw in CMU and (not prefer_hindi or lw not in HINDI_FORCE): return eng(CMU[lw][0])
    if len(lw) <= 3 and lw.isalpha() and lw in {"ac", "usb", "gps", "ev", "cng", "abs", "tv", "fm", "am", "led"}:
        return " ".join(eng(CMU[c][0]) if c in CMU else c for c in lw)
    return hindi(lw)

def to_devanagari(text, lang="hinglish"):
    if re.search(r"[ऀ-ॿ]", text): return text
    words = re.findall(r"[A-Za-z']+|\d+|[^\sA-Za-z\d]+", text)
    return " ".join(word(w, lang != "en") for w in words if not re.fullmatch(r"[^\w]+", w))

if __name__ == "__main__":
    for s in sys.argv[1:] or ["Start home guidance now", "window neeche karo", "charging off rakhna yaar", "Give it a wash",
                              "AC thoda kam kar do", "The co-driver glass", "gaadi ka passenger window band karo", "Hood down"]:
        print(s, "->", to_devanagari(s))
