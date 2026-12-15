"""Vega voice decoder (reference implementation; the Kotlin port in core/ must give the same numbers).

Pipeline for one spoken command:
  1. recogniser A (IndicConformer) -> text           [always]
  2. NLU(text) + SoundIndex(text)  -> scores per action
  3. if not sure: recogniser B (Whisper) -> text -> NLU + SoundIndex, averaged in   [second ear, idea 2]
  4. owner memory (idea 4) and context prior (idea 5) adjust the scores
  5. policy (idea 3): ACT if sure, else SHOW_TOP3, else ASK_AGAIN

Everything here is plain Python so it can be ported line by line.
"""
import math, re, collections
from dataclasses import dataclass, field

# ---------- phonetic key (idea 1) ----------
FOLD = [("़", ""), ("ँ", "ं"), ("ी", "ि"), ("ू", "ु"), ("ै", "े"), ("ौ", "ो"), ("ॉ", "ो"), ("्", ""), ("ई", "इ"), ("ऊ", "उ"),
        ("ऐ", "ए"), ("औ", "ओ"), ("ऑ", "ओ"), ("ढ", "ड"), ("ध", "द"), ("ठ", "ट"), ("थ", "त"), ("भ", "ब"), ("घ", "ग"),
        ("ख", "क"), ("छ", "च"), ("झ", "ज"), ("फ", "प"), ("व", "ब"), ("श", "स"), ("ष", "स"), ("ण", "न"), ("ं", "न")]

def phonetic_key(devanagari: str) -> str:
    """Fold the spellings a recogniser varies on (long/short vowels, aspiration, nukta, halant). Input must be Devanagari."""
    t = devanagari
    for a, b in FOLD:
        t = t.replace(a, b)
    return " ".join(re.sub(r"[^ऀ-ॿ ]", " ", t).split())

def grams(key: str, lo=2, hi=4):
    """Character n-grams inside each word padded with spaces (like scikit-learn's char_wb)."""
    out = collections.Counter()
    for w in key.split():
        w = f" {w} "
        for n in range(lo, hi + 1):
            for i in range(len(w) - n + 1):
                out[w[i:i + n]] += 1
    return out

class SoundIndex:
    """TF-IDF over character n-grams of phonetic keys, cosine similarity, inverted index."""
    def __init__(self):
        self.entries = []          # (key, action, weight)
        self.vecs = []             # sparse normalised vectors, dict gram -> value
        self.post = collections.defaultdict(list)
        self.df = collections.Counter()

    def build(self, items):
        """items: iterable of (devanagari_text, action, weight)."""
        keys = [(phonetic_key(t), a, w) for t, a, w in items]
        uniq = {}
        for k, a, w in keys:
            if k: uniq.setdefault((k, a), 0.0); uniq[(k, a)] = max(uniq[(k, a)], w)
        self.entries = [(k, a, w) for (k, a), w in uniq.items()]
        tfs = [grams(k) for k, _, _ in self.entries]
        for tf in tfs: self.df.update(tf.keys())
        self.n = len(self.entries)
        for i, tf in enumerate(tfs):
            v = self._vec(tf); self.vecs.append(v)
            for g, x in v.items(): self.post[g].append((i, x))
        return self

    def idf(self, g):
        return math.log((1 + self.n) / (1 + self.df.get(g, 0))) + 1.0

    def _vec(self, tf):
        v = {g: (1 + math.log(c)) * self.idf(g) for g, c in tf.items() if g in self.df}
        norm = math.sqrt(sum(x * x for x in v.values())) or 1.0
        return {g: x / norm for g, x in v.items()}

    def search(self, devanagari, k=10, exclude=lambda key: False):
        q = self._vec(grams(phonetic_key(devanagari)))
        acc = collections.defaultdict(float)
        for g, x in q.items():
            for i, y in self.post.get(g, ()):
                acc[i] += x * y
        best = sorted(acc.items(), key=lambda t: -t[1])
        out = []
        for i, s in best:
            key, a, w = self.entries[i]
            if exclude(key): continue
            out.append((key, a, s, w))
            if len(out) == k: break
        return out

def vote(hits, actions, power=4.0):
    """Turn the nearest sentences into a probability per action (closer matches count much more)."""
    v = [0.0] * len(actions); idx = {a: i for i, a in enumerate(actions)}
    for _, a, s, w in hits:
        if a in idx: v[idx[a]] += w * s ** power
    t = sum(v)
    return [x / t for x in v] if t > 0 else None

# ---------- context prior (idea 5) ----------
@dataclass
class Context:
    screen: str = ""                       # "media", "navigation", "climate", "phone", ...
    state: dict = field(default_factory=dict)   # keys: call.incoming, nav.active, choices.shown, question.asked

SCREEN_BOOST = {"media": ("media.", "volume."), "navigation": ("nav.",), "climate": ("hvac.", "seat.heat", "seat.vent", "steering.heat"),
                "phone": ("call.", "contact.", "msg.")}

def context_prior(actions, ctx: Context, screen_boost=1.6, state_boost=1.8):
    p = [1.0] * len(actions)
    pre = SCREEN_BOOST.get(ctx.screen, ())
    st = ctx.state
    for i, a in enumerate(actions):
        if pre and a.startswith(pre): p[i] *= screen_boost
        if a.startswith("call.control") and st.get("call.incoming"): p[i] *= state_boost
        if a == "nav.stop" and st.get("nav.active") is False: p[i] /= state_boost      # nothing to stop
        if a in ("nav.select", "media.select", "contact.select") and not st.get("choices.shown"): p[i] /= state_boost
        if a == "dialog.answer" and not st.get("question.asked"): p[i] /= state_boost
    return p

# ---------- risk tiers (idea 3, refined) ----------
# Measured (voice/eval_policy.py, speakers not used for tuning): info 0.5 / comfort+media 0.6 / risky 0.8 ->
# 89% done right, 47% without the top-3 screen, 1.8% wrong (all harmless), 0% wrong on a risky action.
RISKY = set("""door.open door.lock door.safety door.extras boot.set win.set win.adjust win.correct win.stop sunroof.set
call.dial call.place call.control msg.draft msg.followup engine.control engine.auto_stop ev.charge ev.charge_limit
ev.charge_current ev.schedule security.mode privacy.set trip.reset seat.move seat.recline seat.fold seat.fine_adjust
seat.memory steering.adjust mirror.fold hybrid.mode cng.source assistant.settings wiper.set washer.spray light.exterior""".split())
INFO_EXTRA = {"manual.ask", "weather.get", "assistant.smalltalk", "none", "msg.read", "media.info"}

def tier(action):
    if action in RISKY: return "risky"
    if action.endswith((".status", ".info", ".view", ".status.more")) or action in INFO_EXTRA: return "info"
    return "comfort"

# ---------- decision ----------
@dataclass
class Decision:
    kind: str                 # ACT | SHOW_TOP3 | ASK_AGAIN
    actions: list             # best first
    scores: list
    used_second_ear: bool = False

class Decoder:
    def __init__(self, actions, nlu, index: SoundIndex, owner: SoundIndex = None, mix=0.5,
                 second_ear_below=0.6, act_at=None, show_at=0.15):
        self.actions, self.nlu, self.index, self.owner = actions, nlu, index, owner
        self.mix, self.second_ear_below, self.show_at = mix, second_ear_below, show_at
        # act_at: one number for every action, or None for the risk tiers below
        self.act_at = act_at or {"info": 0.5, "comfort": 0.6, "risky": 0.8}
        self.owner_items = []

    def score_text(self, text, exclude=lambda key: False):
        p = self.nlu(text)
        dev = text if re.search(r"[ऀ-ॿ]", text) else _to_dev(text)
        v = vote(self.index.search(dev, exclude=exclude), self.actions)
        if self.owner is not None and self.owner.n:
            hits = [h for h in self.owner.search(dev, k=5) if h[2] >= 0.75]   # only near-exact repeats of the owner's own words
            if hits:
                vo = vote(hits, self.actions)
                return [0.25 * a + 0.75 * b for a, b in zip(p, vo)]
        return [(1 - self.mix) * a + self.mix * b for a, b in zip(p, v)] if v else p

    def decide(self, text_a, second_ear=None, ctx: Context = None, exclude=lambda key: False):
        s = self.score_text(text_a, exclude); used = False
        if second_ear is not None and max(s) < self.second_ear_below:
            tb = second_ear()
            if tb:
                sb = self.score_text(tb, exclude); s = [(x + y) / 2 for x, y in zip(s, sb)]; used = True
        if ctx is not None:
            pr = context_prior(self.actions, ctx); s = [x * y for x, y in zip(s, pr)]; t = sum(s); s = [x / t for x in s]
        order = sorted(range(len(s)), key=lambda i: -s[i])
        acts, sc = [self.actions[i] for i in order[:3]], [s[i] for i in order[:3]]
        need = self.act_at[tier(acts[0])] if isinstance(self.act_at, dict) else self.act_at
        if sc[0] >= need: kind = "ACT"
        elif sc[0] >= self.show_at: kind = "SHOW_TOP3"
        else: kind = "ASK_AGAIN"
        return Decision(kind, acts, sc, used)

    # ---------- owner memory (idea 4) ----------
    def confirm(self, heard_text, action):
        """Call after the driver confirms (or picks from the top 3). Stores the heard words for next time."""
        dev = heard_text if re.search(r"[ऀ-ॿ]", heard_text) else _to_dev(heard_text)
        self.owner_items.append((dev, action, 1.0))
        self.owner = SoundIndex().build(self.owner_items)

def _to_dev(t):
    import sys, pathlib
    sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "nlu"))
    from translit import to_devanagari
    return to_devanagari(t)
