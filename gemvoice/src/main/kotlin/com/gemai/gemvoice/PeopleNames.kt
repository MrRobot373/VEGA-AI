package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Sound
import com.gemai.gemvoice.nlu.Text

/**
 * Finds who is meant among the phone's contacts. The Hindi recogniser writes "राहुल" where the phone says "Rahul", and
 * people say "mummy" for a contact saved as "Mom": names are compared by how they sound, family words by what they mean.
 */
object PeopleNames {
    private val FAMILY: List<Set<String>> = listOf(
        "mom mum mommy mummy mumma mamma mama maa ma amma ammi mother mataji माँ मां मा मम्मी मम्मा मॉम अम्मा अम्मी माताजी मदर",
        "dad daddy papa pappa father pitaji abba abbu baba bapu पापा पिताजी डैड डैडी अब्बा अब्बू बाबा बापू फादर",
        "brother bro bhai bhaiya bhaiyya भाई भैया भइया ब्रदर", "sister sis didi behen behan bahan दीदी बहन बहना सिस्टर",
        "wife wifey biwi patni पत्नी बीवी वाइफ", "husband hubby pati पति हस्बैंड",
        "grandma granny grandmother dadi दादी", "grandpa granddad grandfather dada दादा", "nani नानी", "nana नाना", "boss sir बॉस", "uncle chacha चाचा अंकल", "aunt aunty auntie chachi चाची आंटी",
    ).map { l -> l.split(' ').map(Text::fold).toSet() }
    private val SMALL = "ko se ka ki ke ji to the my mere meri mera hamari hamare please wala wali को से का की के जी मेरी मेरे मेरा हमारी हमारे जरा ज़रा".split(' ').map(Text::fold).toSet()

    /** How a name sounds, in either script: "राहुल" and "Raahul" are the same, "Priya" and "प्रिया" too. */
    internal fun key(word: String): String {
        var k = (if (Text.hasDevanagari(word)) Text.translit(word) else word.lowercase()).filter { it.isLetter() }
        for ((a, b) in listOf("aa" to "a", "ee" to "i", "ii" to "i", "oo" to "u", "uu" to "u", "ou" to "u", "au" to "o", "ai" to "e", "ph" to "f", "ck" to "k", "sh" to "s", "th" to "t", "dh" to "d", "bh" to "b", "gh" to "g", "kh" to "k", "ch" to "c", "jh" to "j",
            "w" to "v", "z" to "j", "q" to "k", "x" to "ks", "iy" to "i", "y" to "i")) k = k.replace(a, b)
        k = k.replace(Regex("(.)\\1+"), "$1")
        return if (k.length > 3 && k.endsWith("a")) k.dropLast(1) else k
    }

    private fun parts(s: String) = Text.fold(s).replace(Regex("[^\\p{L}\\p{M}\\p{N} ]"), " ").split(' ').filter { it.isNotBlank() }

    /** The contact among [names] that [spoken] means, or null. */
    fun find(spoken: String, names: List<String>): String? {
        val said = parts(spoken).filter { it !in SMALL }.ifEmpty { return null }
        val keys = said.map(::key)
        // The whole name first, then one word of it.
        names.firstOrNull { n -> parts(n).map(::key) == keys }?.let { return it }
        if (said.size == 1) {
            names.firstOrNull { n -> parts(n).any { it == said[0] } }?.let { return it }
            FAMILY.firstOrNull { said[0] in it }?.let { group -> return names.firstOrNull { n -> parts(n).any { it in group } } }
            if (keys[0].length >= 3) names.firstOrNull { n -> parts(n).any { key(it) == keys[0] } }?.let { return it }
        } else names.firstOrNull { n -> val p = parts(n).map(::key); keys.all { it in p } }?.let { return it }
        // "मेहता" is written with an "a" that nobody says ("mehata"): without the inner ones, if only one contact fits.
        val bare = keys.map(::bare)
        if (bare.all { it.length >= 3 }) names.filter { n -> val p = parts(n).map { bare(key(it)) }; bare.all { it in p } }.singleOrNull()?.let { return it }
        // "Raul" is Rahul: the breath in the middle is easily missed.
        if (said.size == 1) { fun soft(w: String) = (if (Text.hasDevanagari(w)) Text.hinglish(w) else w).let { key(it.take(1) + it.drop(1).replace("h", "")) }
            val k = soft(said[0]); if (k.length >= 3) names.filter { n -> parts(n).any { it.contains('h') && soft(it) == k } }.singleOrNull()?.let { return it } }
        // Hindi writes "Aarav" and "Aarab" alike to many ears.
        if (keys.all { it.length >= 4 }) { val soft = keys.map { it.replace('b', 'v') }; names.filter { n -> val p = parts(n).map { key(it).replace('b', 'v') }; soft.all { it in p } }.singleOrNull()?.let { return it } }
        // One sound off ("कहुल", "रहुल"), and only for a name long enough to be sure.
        if (said.size == 1 && Text.hasDevanagari(said[0]) && keys[0].length >= 5) return names.filter { n -> parts(n).any { p -> key(p).let { it.length >= 5 && oneOff(it, keys[0]) } } }.singleOrNull()
        return null
    }

    /**
     * The contact that sounds most like [spoken] when none is it: "क्रिया" for Priya, "RF" for Aarav. A guess to ask about, never one to
     * call. Null when nobody comes close, or two do.
     */
    fun near(spoken: String, names: List<String>): String? {
        val said = parts(spoken).filter { it !in SMALL }.ifEmpty { return null }
        fun soft(w: String) = bare(key((LETTERS_ONLY.matchEntire(w)?.let { w.map { c -> SPELLED[c] ?: "" }.joinToString("") } ?: if (Text.hasDevanagari(w)) Text.hinglish(w) else w)).replace('f', 'v').replace('b', 'v').replace("h", ""))
        fun like(a: String, b: String): Double { val n = maxOf(a.length, b.length); return if (n < 2) 0.0 else 1.0 - Sound.distance(a, b).toDouble() / n }
        val score = names.map { n -> val p = parts(n); n to said.zip(p).map { (a, b) -> like(soft(a), soft(b)) }.let { l -> if (l.isEmpty()) 0.0 else l.average() } }.sortedByDescending { it.second }
        val (best, s) = score.firstOrNull() ?: return null
        return best.takeIf { s >= 0.6 && (score.getOrNull(1)?.second ?: 0.0) < s - 0.1 }
    }
    private val LETTERS_ONLY = Regex("[bcdfghjklmnpqrstvwxyz]{2,3}")
    private val SPELLED = mapOf('r' to "aar", 'f' to "ef", 'v' to "vi", 'p' to "pi", 'b' to "bi", 'm' to "em", 'n' to "en", 's' to "es", 'l' to "el", 'k' to "ke", 'j' to "je", 'g' to "ji", 't' to "ti", 'd' to "di", 'c' to "si")

    private fun bare(k: String) = k.take(1) + k.drop(1).replace("a", "")
    private fun oneOff(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++
        return a.drop(i + 1) == b.drop(i + 1) || a.drop(i) == b.drop(i + 1) || a.drop(i + 1) == b.drop(i)
    }
}
