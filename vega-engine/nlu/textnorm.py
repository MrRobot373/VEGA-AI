"""Text normalisation shared by training and the device.

The device must apply exactly the same steps before the model sees the text
(see ../README.md, "Normalisation contract"). Keep this file small and boring.
"""
import re
import unicodedata

# Wake phrases the recogniser may leave at the start of a command.
_WAKE = re.compile(r"^(?:(?:hey|hi|hello|ok|okay)\s+)?(?:vega|gem|jem|jim|वेगा|जेम)\s+")


def normalize(text: str) -> str:
    """NFC, lower case, punctuation and symbols to spaces, wake phrase removed, spaces collapsed."""
    text = unicodedata.normalize("NFC", text).lower()
    # Remove every punctuation (P*) and symbol (S*) character, including the Devanagari danda.
    # Combining vowel signs (M*) are kept: they are part of Devanagari words.
    text = "".join(" " if unicodedata.category(ch)[0] in "PS" else ch for ch in text)
    text = " ".join(text.split())
    text = _WAKE.sub("", text + " ").strip()
    return text
