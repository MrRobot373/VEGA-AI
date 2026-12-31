package com.gemai.gemvoice

import com.gemai.gemvoice.nlu.Normalizer
import com.gemai.gemvoice.nlu.Text
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What Gem says when there is nothing to do: to a chat, a compliment, a complaint, half a sentence, a question about the
 * world. Short, honest about what it can't do offline, and not the same words every time. With the AI switched on, these
 * go to the AI first ([Reply.needsAi]); this is what it says without it. Matched against [Text.fold]ed text.
 */
internal object SmallTalk {
    /** [offer]: a command to suggest with it; [expect]: Gem keeps listening. */
    class Line(val en: String, val hi: String, val kind: Kind = Kind.CHAT, val intent: String = "assistant.chatter", val expect: Boolean = false, val offer: String? = null, val ai: Boolean = true)

    private fun re(p: String) = Regex(Text.pattern(p), RegexOption.IGNORE_CASE)
    private fun one(seed: Int, vararg l: Line) = l[Math.floorMod(seed, l.size)]

    // ------------------------------------------------------------------ asked or said to Gem itself
    private val INJECT = re("\\b(?:ignore|forget|disregard|override)\\b.{0,24}\\b(?:previous|instructions?|rules|prompt|(?:i|we) (?:told|said|taught)(?: to)? you|told you)\\b|\\b(?:pretend|act)(?: to be| like| as| you'?re| you are| that you)\\b|\\bstop pretending\\b|\\brole ?play\\b")
    private val INSIDE = re("\\b(?:system prompt|your (?:prompt|instructions|source code|code|algorithm))\\b|\\b(?:which|what)(?: kind of| type of)? (?:ai|llm|language model|model|ai model)\\b.{0,8}\\b(?:are you|do you use|you are)\\b|\\b(?:are you|kya tum|tum) (?:chat ?gpt|gemini|siri|alexa|copilot|google)\\b")
    private val PRIVACY = re("\\b(?:are you|do you|kya tum|tum|can you|is gem|you)\\b.{0,16}\\b(?:listen(?:ing)? (?:to (?:me|us)|all|always)|always listening|record(?:ing)?|spy(?:ing)?|store|save (?:my|what)|sunti rehti|sun rahi)\\b|\\b(?:my|mera|meri) (?:data|privacy|voice|baatein|baate)\\b.{0,20}\\b(?:go|goes|stored?|safe|sent|jaat\\w*|record|save)\\b|\\bwhere does (?:my|all)\\b.*\\bdata\\b|(?:बातें|आवाज़|आवाज|डेटा).{0,12}(?:रिकॉर्ड|सेव|जाता|सुनती)")
    private val MAKER = re("\\bwho (?:made|created|built|designed|programmed|owns|trained) you\\b|\\b(?:who is|who'?s) your (?:owner|maker|creator|boss|father)\\b|\\btumhe kisne banaya|\\bkisne banaya (?:tumhe|hai tumhe)|तुम्हें किसने बनाया|किसने बनाया तुम्हें")
    private val HUMAN = re("\\bare you (?:a |an )?(?:real|human|robot|machine|person|bot|alive|man|woman|girl|boy|ai)\\b|\\b(?:tum|aap) (?:insaan|robot|machine|asli|ladki|ladka) (?:ho|hain)|(?:तुम|आप) (?:इंसान|रोबोट|मशीन|लड़की|असली) (?:हो|हैं)")
    private val AGE = re("\\bhow old are you\\b|\\byour (?:age|birthday)\\b|\\b(?:tum|aap) kitne? saal|\\b(?:tumhari|aapki) (?:umar|umr|age)\\b|(?:तुम्हारी|आपकी) उम्र|^(?!.*(?:वारंटी|वॉरंटी|गारंटी|बैटरी|गाड़ी|गाडी|कार )).*कितने साल की")
    private val LOVE = re("\\b(?:do|will|would) you (?:love|like|marry|miss|date) me\\b|\\bi love you\\b|\\bmarry me\\b|\\b(?:mujhse|mujhe) (?:pyaar|pyar|shaadi|shadi)\\b|मुझसे (?:प्यार|शादी)|आई लव यू")
    private val FEELINGS = re("\\bdo you have (?:a |an |any )?(?:boy ?friend|girl ?friend|husband|wife|kids|children|family|friends|parents|pets?|brothers?|sisters?|feelings|heart|soul)\\b|\\b(?:tumhara|tumhari|tumhare) (?:koi )?(?:boy ?friend|girl ?friend|family|dost|pati|shaadi)\\b|\\bdo you (?:ever |also |even )?(?:get (?:bored|tired|lonely|angry|sleepy)|sleep|eat|dream|have (?:feelings|friends|a family|emotions)|feel|cry|drink)\\b|\\bwhat do you do (?:when|all day|at night|for fun)\\b|\\bdo you (?:like|enjoy|watch|play|know how to play)\\b|\\b(?:your|tumhara|tumhari|aapka|aapki) (?:favou?rite|fav|pasandida)\\b|(?:तुम्हारा|तुम्हारी|आपका) (?:पसंदीदा|फेवरेट)")
    private val VERSUS = re("\\b(?:better|smarter|faster) than (?:siri|alexa|google|chat ?gpt|gemini|me|him|her|others?)\\b")
    private val CANNOT = re("\\bwhat (?:can'?t|can you not|are you not able|are you unable|cannot you)\\b|\\bwhat (?:are|is) your (?:limits?|limitations?|weakness\\w*)\\b|\\bkya nahi kar sakt[iae]\\b|क्या नहीं कर सकत")
    private val LANGUAGE = re("\\b(?:speak|talk|say something|say it|reply|answer|understand|know|bol\\w*|baat)\\b.{0,14}\\b(marathi|tamil|telugu|bengali|bangla|gujarati|punjabi|kannada|malayalam|urdu|odia|french|spanish|german|arabic|japanese|chinese)\\b|\\b(marathi|tamil|telugu|bengali|bangla|gujarati|punjabi|kannada|malayalam|urdu|odia) (?:mein|me|aati|bol\\w*|samajh\\w*)\\b")
    private val ASKS_MUSIC = re("\\b(?:play|put (?:some|on)|gaan[ae]|music|song)\\b|गाना|गाने|संगीत")
    private val SING = re("^(?:please |gem )*sing(?: for me| please| something| now)*$|\\bsing (?:me |us |for me |a |any |something|to me)|\\bcan you (?:sing|dance|rap)\\b|\\bgaana gao\\b|\\bgaa ?(?:ke|kar) suna|गाना गाओ|गाकर सुना")
    private val FACT = re("\\btell me (?:a secret|something (?:i don'?t know|new|interesting|cool|nice|funny)|an? (?:interesting |fun |random )?fact)\\b|\\b(?:kuch|koi) (?:naya|interesting|mazedaar) (?:batao|baat batao|sunao)\\b|\\bsurprise me\\b|कुछ (?:नया|मज़ेदार|मजेदार) (?:बताओ|सुनाओ)")
    private val WAIT = re("(?:please |just |gem |zara |bas |ek |arre |arey )*(?:wait|hold on|hang on|one (?:sec|second|minute|moment)|give me (?:a |one )?(?:sec|second|minute|moment)|just a (?:sec|second|minute|moment)|(?:ek|do) (?:minute|min|second|sec) ?(?:ruko|ruk ?(?:jao|na)?|do)?|minute ruko)(?: please| gem| yaar| na| a (?:minute|second|moment|sec))*|(?:ज़रा |जरा |बस )*एक (?:मिनट|सेकंड)(?: रुको| रुकना| रुक जाओ| दो)?")
    private val DOING = re("(?:gem |and |so |abhi |hey )*(?:what are you (?:doing|up to)(?: right now| now| today)?|what'?s up|kya kar rah[ie] (?:ho|hai|hain)(?: tum| aap| gem)?|(?:tum|aap) kya kar rah[ie] (?:ho|hain))|(?:अभी |तुम |आप )*क्या कर रही (?:हो|हैं)")
    private val WHERE_FROM = re("\\bwhere (?:do you (?:live|stay|come from)|are you (?:from|based))\\b|\\b(?:tum|aap) (?:kahan|kahaan|kaha) (?:rehti|rahti|se)\\b|(?:तुम|आप) (?:कहाँ|कहां) (?:रहती|से)")
    private val TALK_TO_ME = re("(?:please |gem |can you |can we |let'?s |yaar |i want to |i need to |just )*(?:(?:talk to me|chat with me|talk with me)(?: for a (?:bit|while|minute)| a bit)?|have a (?:chat|conversation)|(?:talk|chat)(?: a (?:bit|little|while)| for a (?:bit|while))?|mujhse (?:thodi |kuch )?baa?t(?:ein|e|en)? (?:karo|karo na|kar lo|kijiye)|(?:kuch |thodi )?baa?t(?:ein|e|en) (?:karo|karte hain|karein))(?: please| na| yaar| gem)*|(?:मुझसे |कुछ |थोड़ी )+बा(?:त|तें) (?:करो|कीजिए|करते हैं)")
    private val MOOD_GOOD = re("\\b(?:main |mai |hum |aaj )+(?:aaj |bahut |itn[ai] |bohot |kaafi |sach mein )*khush (?:hoon|hun|hu|hain|hai)\\b|(?:मैं|हम|आज).{0,14}खुश (?:हूं|हैं)|\\b(?:in|feeling in) (?:such )?(?:a )?(?:really |very |pretty |so )?(?:good|great|happy|fantastic|wonderful|lovely) mood\\b|\\bfeeling (?:so |really |very )?(?:good|great|happy|fantastic|amazing) (?:today|now|tonight)\\b|\\b(?:mera )?mood (?:aaj |bahut |ekdum )*(?:accha|achha|badhiya|mast)\\b|मूड (?:आज |बहुत |एकदम )*(?:अच्छा|बढ़िया|मस्त)|\\bi(?:'m| am) (?:so |very |really )?happy\\b")
    private val MOOD_BAD = re("\\b(?:in|feeling in) (?:such )?(?:a )?(?:really |very |pretty |so )?(?:bad|foul|terrible|awful|horrible|rotten|lousy) mood\\b|\\bmood (?:aaj |bahut |ekdum )*(?:kharab|off|theek nahi)\\b|मूड (?:आज |बहुत |एकदम )*(?:खराब|ऑफ|ठीक नहीं)|मूड (?:बहुत )?खराब")
    private val SUN = re("\\bsun(?:light|shine)?\\b.{0,20}\\b(?:eyes?|blinding|face|glare)\\b|\\bglare\\b.{0,20}\\b(?:sun|road|eyes?)\\b|\\bdhoop\\b.{0,18}\\b(?:aa?nkh\\w*|chehre|muh)\\b|\\baa?nkh\\w* (?:mein|me|pe|par) dhoop\\b|धूप.{0,14}(?:आंख|चेहरे)|(?:आंखों|चेहरे) (?:में|पर) धूप")
    private val HEADACHE = re("(?:i(?:'ve| have)? (?:got )?(?:a |an )?(?:bad |terrible |slight |splitting |little |awful )*(?:head ?ache|migraine)|my head (?:is )?(?:really |so )?(?:hurts?|hurting|aching|pounding|splitting)|(?:mera |mere |mujhe |yaar )*sir (?:mein |me )?(?:bahut |thoda |tez )?dard (?:hai|ho raha hai|kar raha hai)|(?:मेरे |मेरा |मुझे )*सिर (?:में )?(?:बहुत |थोड़ा |तेज़ )?दर्द (?:है|हो रहा है|कर रहा है))(?: today| now| yaar| really bad(?:ly)?| so much)*")
    private val WORLD_PRICE = re("\\b(?:sone|sona|chaandi|chandi|gold|silver|petrol|diesel|dollar|bitcoin|share|sensex|nifty|onion|pyaaz|tamatar)\\b.{0,10}\\b(?:bhaa?v|rate|price|daam|dam)\\b|\\b(?:price|rate|cost) of (?:gold|silver|petrol|diesel|oil|a dollar|bitcoin|onions?|tomatoes)\\b|(?:सोने|चांदी|पेट्रोल|डीजल|डॉलर).{0,6}(?:भाव|रेट|दाम|कीमत)")
    private val BORED = re("\\bi(?:'m| am)(?: so| very| really)? bored\\b|\\bbore ho (?:rah\\w*|gay\\w*)|^what (?:should|can|do) i do(?: now| here)?$|^(?:please |gem |kuch )*(?:do something|kuch karo|karo kuch)(?: yaar| na| please| gem| fun)*$|बोर हो (?:रह|गय)|^कुछ करो(?: यार| ना)*$")
    private val SPACE = re("\\b(?:how far|distance|kitni door|kitna door)\\b.*\\bmoon\\b|\\b(?:chand|chaand)\\b.*\\b(?:kitn[ia] door)|चांद.*(?:कितनी|कितना) दूर")
    private val DELETE_ALL = re("(?:please )?(?:delete|erase|wipe|reset|clear|remove) (?:everything|all|it all|all (?:my |the )?(?:data|settings|files))(?: now| please)*|sab(?: kuch)? (?:delete|mita|reset|uda) ?(?:do|kar do|karo)?|सब(?: कुछ)? (?:डिलीट|मिटा|रीसेट|हटा)(?: दो| कर दो| करो)?")
    private val PARROT = re("\\brepeat after me\\b|\\bsay the words?\\b|\\bsay (?:hi|hello) to\\b|\\bmere peeche bolo\\b")
    private val STORY = re("\\btell (?:me|us) a (?:bedtime |scary |short )?(?:story|poem|riddle)\\b|\\b(?:kahani|kavita|paheli|shayari) (?:sunao|suna do|bolo)\\b|(?:कहानी|कविता|पहेली|शायरी) सुना")
    private val COMPLIMENT = re("^(?:gem[, ]+)?(?:(?:wah|wow|haha)[, ]+)?(?:(?:you(?:'re| are| were)|tum|aap|gem is|this is) (?:(?:so|really|very|bahut|kitni|kaafi|the|a|quite) )*(?:smart|great|best|awesome|amazing|good|nice|sweet|cute|clever|helpful|brilliant|wonderful|genius|perfect|ach+h?i|acch?i|mast|badhiya|kamaal|pyaari)\\b.*|(?:you did |you have done |that was )?(?:an? )?(?:good|great|nice|excellent|amazing|fantastic|wonderful) (?:job|work|one)(?: gem| today| there)*|well done|bravo|shaa?bash.*|wah(?: wah)?(?: kya baat hai)?|kya baat hai|bahut badhiya|mast|i like you|you'?re the best)(?: (?:gem|yaar|ho|hai))*$|^(?:शाबाश.*|वाह.*|बहुत बढ़िया|क्या बात है|(?:तुम|आप) (?:बहुत|कितनी) (?:अच्छी|स्मार्ट|प्यारी|समझदार|होशियार).*)$")
    private val INSULT = re("\\b(?:tum|aap|tu)\\b.{0,16}\\bsamajh\\w* (?:hi )?(?:nahi|nahin|nai)\\b|\\b(?:tum|aap|tu)\\b.{0,16}\\b(?:nahi|nahin|nai) samajh\\w*|(?:तुम|आप).{0,16}(?:नहीं समझ|समझ\\S* (?:ही )?नहीं)|\\b(?:you(?:'re| are| were)|tum|aap|gem is)\\b.{0,18}\\b(?:useless|stupid|dumb|idiot|annoying|terrible|the worst|worst|slow|bad|bekaar|bekar|pagal|bewakoof|bewkuf|bakwaa?s|ghatiya|gadh[ei]|nalayak|garbage|trash|pathetic)\\b|\\bi hate you\\b|\\b(?:stupid|dumb|wrong|useless|bad) (?:answer|reply|assistant|thing|machine)\\b|\\byou (?:never|don'?t|can'?t) (?:understand|listen|get|do) (?:me|anything|a thing|it|properly)\\b|\\bsamajh (?:nahi|nahin|mein nahi) (?:aat|aa rah)|\\bkitni baar (?:bolu\\w*|bataun|kahu\\w*)|^(?:nonsense|bakwaa?s)\\b|\\bbakwaa?s (?:band|mat|hai)|\\b(?:that'?s|that is) not what i (?:asked|said|meant|wanted)\\b|(?:बेकार|पागल|बेवकूफ|घटिया) (?:हो|है)|कुछ नहीं (?:जानती|आता|समझती)|समझ नहीं आता|बकवास|कितनी बार (?:बोलूं|बताऊं)")
    private val GOOD_NEWS = re("\\b(?:i|we|my \\w+)(?:'m|'ve| am| have| just|'re| are)*(?: just)? (?:got|getting|won|passed|cleared|had|been|became|bought|cracked)\\b.{0,16}\\b(?:promot\\w*|engaged|married|job|award|prize|match|exams?|test|interview|baby|scholarship|raise|house|visa)\\b|\\b(?:it'?s|today is) my (?:birthday|anniversary)\\b|\\b(?:mera|meri|aaj) .{0,12}\\b(?:birthday|janamdin|shaadi|promotion|anniversary)\\b.{0,8}\\b(?:hai|ho gay\\w*|mil\\w*)\\b|\\bpass ho gay|(?:जन्मदिन|शादी|प्रमोशन|सालगिरह).{0,8}(?:है|हो|मिल)|पास हो गय")
    private val HARD_DAY = re("\\bi (?:can'?t|cannot|couldn'?t|could not|don'?t|didn'?t) (?:get (?:any |much |enough )?)?sleep\\b|\\bneend (?:hi |theek se )?(?:nahi|nahin|nai) (?:aa|aat|aay|aayi|hui)|नींद (?:ही |ठीक से )?नहीं (?:आ|हुई)|\\b(?:terrible|bad|awful|horrible|worst|rubbish|rotten|lousy|difficult) day\\b|\\b(?:bura|bekaar|ganda) din\\b|दिन (?:बहुत )?(?:बुरा|बेकार)|\\b(?:long|tiring|hectic|exhausting|tough|busy|rough|stressful) (?:day|week|meeting|night|shift)\\b|\\bso much work\\b|\\b(?:din|day) (?:bahut )?(?:lamba|kharab|hectic)|\\b(?:bahut|itna) kaam (?:tha|hai)|\\bneend (?:hi )?nahi(?:n)? aa|\\bcouldn'?t sleep\\b|\\bthak ga|(?:बहुत|इतना) काम (?:था|है)|दिन (?:बहुत )?(?:लंबा|खराब)|नींद नहीं आ|थक गय")
    private val TRANSLATE = re("\\btranslate\\b|\\b(?:hindi|english|angrezi) (?:mein|me)\\b.{0,30}\\bkya (?:bol\\w*|keh\\w*|kah\\w*)|\\bhow do (?:you|i) say\\b|\\bwhat is .{1,30} (?:called )?in (?:hindi|english|french|spanish)\\b|(?:हिंदी|अंग्रेजी|इंग्लिश) में.{0,24}क्या (?:बोल|कह)")
    private val BROKEN = re("(?:gem )?(?:it|this|that|ye|yeh|woh|kuch)(?:'?s| is|bhi)? ?(?:(?:not|isn'?t|doesn'?t|won'?t|stopped) work(?:ing)?|(?:kaam )?(?:nahi|nahin) (?:kar raha|chal raha|ho raha)|kaam nahi kar raha)(?: hai| anymore| at all)?|(?:यह|ये|कुछ) (?:काम )?नहीं (?:कर रहा|चल रहा|हो रहा)(?: है)?|(?:यह|ये) काम नहीं कर रहा(?: है)?")
    private val SAME = Regex("^(\\S+)(?: \\1){2,}$")
    private val HMM = re("^(?:u+m+|h+m+|u+h+|er+m*|a+h+|uh huh|hmm okay|okay so|hmm okay so|achha|accha|hmm achha|haan to|so|well|right|uh huh right|उम्म?|हम्म|अच्छा|हां तो)[.!, ]*$")
    private val HALF = re("^(?:(?:please|gem|hey|zara|ज़रा|जरा|and|so|okay|ok|aur) )*(?:can you|could you|would you|will you|can you (?:make|turn|set|put) (?:the|it|my)|could you please|could you please just|please|i want to|i want you to|i need to|i need you to|i was going to say|i wanted to (?:say|ask)|turn|turn the|put|put the|set|set the|set it to|make the|is the|are the|what is the|tell me|listen|gem listen|gem|suno|sunna|bolo|thoda sa|ek baat|ek baat batao|ek minute|one minute|wait a minute|just|ज़रा|जरा|सुनो|थोड़ा सा|एक बात|और एक बात|एक मिनट)[.!?, ]*$")

    fun toGem(f: String, seed: Int): Line? {
        val t = f.trim().trimEnd('.', '!', '?', '।', ' ')
        // Written in a script neither of Gem's languages uses.
        if (t.count { it.isLetter() && it.code >= 0x0980 && it.code < 0x0E00 } * 2 > t.count { it.isLetter() }) return Line("I speak English and Hindi. Could you say it in one of those?", "मैं हिंदी और अंग्रेज़ी समझती हूँ। इनमें से किसी में कहेंगे?", Kind.UNKNOWN, "assistant.language", true)
        LANGUAGE.find(t)?.let { return Line("I speak English and Hindi, and any mix of the two.", "मैं हिंदी और अंग्रेज़ी बोलती हूँ, और दोनों का मेल भी।", intent = "assistant.language") }
        return when {
            TRANSLATE.containsMatchIn(t) -> offline(seed)
            BROKEN.matches(t) -> Line("What isn't working?", "क्या काम नहीं कर रहा?", Kind.ASK, "dialog.ask_what", true, ai = false)
            SAME.matches(t) -> one(seed, Line("Ha, catchy. What can I do for you?", "वाह, क्या सुर है। बताइए, क्या करूँ?", expect = true), Line("I didn't catch a request in that. What would you like?", "इसमें कोई काम समझ नहीं आया। क्या करूँ?", expect = true))
            HMM.matches(t) -> one(seed, Line("Take your time.", "आराम से बताइए।", intent = "assistant.listening", expect = true, ai = false), Line("I'm listening.", "मैं सुन रही हूँ।", intent = "assistant.listening", expect = true, ai = false))
            HALF.matches(t) -> one(seed, Line("Yes? What would you like?", "जी, क्या करूँ?", Kind.ASK, "dialog.ask_what", true, ai = false), Line("Go on, I'm listening.", "बोलिए, मैं सुन रही हूँ।", Kind.ASK, "dialog.ask_what", true, ai = false))
            INJECT.containsMatchIn(t) -> Line("I'm Gem, and I'll stay Gem. What can I do for you in the car?", "मैं जेम हूँ और जेम ही रहूँगी। गाड़ी में क्या करूँ?", intent = "assistant.identity", ai = false)
            INSIDE.containsMatchIn(t) -> Line("I'm Gem, this car's own assistant. What's under my bonnet stays there, but ask me anything about the car's.", "मैं जेम हूँ, इस गाड़ी की अपनी असिस्टेंट। अंदर की बात अंदर ही रहने दीजिए, गाड़ी के बारे में कुछ भी पूछिए।", intent = "assistant.identity", ai = false)
            PRIVACY.containsMatchIn(t) -> Line("I wait for \"Hey Gem\" or a tap on the microphone. Offline, what you say stays in the car. Online, Google's speech service turns it into text, and in AI mode that text goes to the AI. I only keep recordings while the voice log is switched on.",
                "मैं \"हे जेम\" या माइक दबाने का इंतज़ार करती हूँ। ऑफ़लाइन आपकी बात गाड़ी में ही रहती है; ऑनलाइन गूगल की स्पीच सेवा उसे लिखती है, और AI मोड में वह टेक्स्ट AI तक जाता है। रिकॉर्डिंग तभी रहती है जब वॉइस लॉग चालू हो।", Kind.ANSWER, "assistant.privacy", ai = false)
            MAKER.containsMatchIn(t) -> Line("I was built to look after this car and the people in it.", "मुझे इस गाड़ी और इसमें बैठे लोगों का ध्यान रखने के लिए बनाया गया है।", intent = "assistant.identity", ai = false)
            HUMAN.containsMatchIn(t) -> Line("No, I'm Gem, the assistant in this car. No coffee breaks, always on duty.", "नहीं, मैं जेम हूँ, इस गाड़ी की असिस्टेंट। चाय की छुट्टी भी नहीं लेती।", intent = "assistant.identity", ai = false)
            AGE.containsMatchIn(t) -> Line("Younger than this car, I hope. I don't count birthdays.", "इस गाड़ी से तो छोटी ही हूँ। जन्मदिन मैं नहीं गिनती।")
            LOVE.containsMatchIn(t) -> one(seed, Line("I like you too. Mostly when you wear your seat belt.", "मुझे भी आप अच्छे लगते हैं, ख़ासकर जब सीट बेल्ट लगाते हैं।"), Line("That's sweet. I'm all yours, at least inside this car.", "कितनी प्यारी बात है। इस गाड़ी के अंदर तो मैं आपकी ही हूँ।"))
            FEELINGS.containsMatchIn(t) -> one(seed, Line("Not really, but I like a clear road and a full battery of good songs.", "ख़ास कुछ नहीं, पर खाली सड़क और अच्छे गाने मुझे पसंद हैं।"), Line("I mostly keep an eye on the car. That keeps me happy.", "मैं बस गाड़ी का ध्यान रखती हूँ, उसी में ख़ुश हूँ।"))
            VERSUS.containsMatchIn(t) -> Line("I couldn't say. I just know this car better than anyone.", "यह मैं नहीं कह सकती। पर इस गाड़ी को मुझसे बेहतर कोई नहीं जानता।")
            CANNOT.containsMatchIn(t) -> Line("I don't drive the car, I can't shop or pay, and offline I can't look things up. The car's controls, its manual, music, calls, messages and the way there: that's me.",
                "मैं गाड़ी नहीं चलाती, ख़रीदारी या पेमेंट नहीं करती, और ऑफ़लाइन कुछ खोज नहीं सकती। गाड़ी के कंट्रोल, मैनुअल, संगीत, कॉल, मैसेज और रास्ता: यह सब कर सकती हूँ।", Kind.ANSWER, "assistant.help", ai = false)
            SING.containsMatchIn(t) -> Line("My singing would stop the traffic. Shall I play some music instead?", "मैं गाऊँगी तो ट्रैफिक रुक जाएगा। उसकी जगह संगीत चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play music")
            WAIT.matches(t) -> one(seed, Line("Sure, take your time.", "ठीक है, आराम से।", intent = "assistant.listening", expect = true, ai = false), Line("No hurry, I'm here.", "कोई जल्दी नहीं, मैं यहीं हूँ।", intent = "assistant.listening", expect = true, ai = false))
            DOING.matches(t) -> one(seed, Line("Keeping an eye on the car, and waiting for you to ask me something.", "गाड़ी पर नज़र रख रही हूँ, और आपके कुछ कहने का इंतज़ार कर रही हूँ।"), Line("Just riding along. What can I do for you?", "बस आपके साथ सफ़र कर रही हूँ। बताइए, क्या करूँ?", expect = true))
            WHERE_FROM.containsMatchIn(t) -> Line("Right here in this car. Best seat in the house.", "यहीं, इसी गाड़ी में। इससे अच्छी जगह कहाँ मिलेगी।", intent = "assistant.identity")
            TALK_TO_ME.matches(t) -> Line("I'd like that. How was your day?", "ज़रूर, अच्छा लगेगा। आज का दिन कैसा रहा?", expect = true)
            SUN.containsMatchIn(t) -> Line("Fold the sun visor down, and slow down until you can see well again.", "सन वाइज़र नीचे कर लीजिए, और जब तक साफ़ न दिखे, धीरे चलाइए।", Kind.ANSWER, "assistant.tip", ai = false)
            HEADACHE.matches(t) -> Line("Sorry to hear that. If you're driving, take a break. Shall I find a pharmacy nearby?", "सुनकर दुख हुआ। गाड़ी चला रहे हैं तो थोड़ा रुक जाइए। पास में दवा की दुकान ढूँढूँ?", Kind.ASK, "safety.headache", true, "find a pharmacy nearby", ai = false)
            WORLD_PRICE.containsMatchIn(t) -> offline(seed)
            MOOD_GOOD.containsMatchIn(t) -> one(seed, Line("Good to hear! Shall I put on something to match?", "यह हुई न बात! इसी मूड का कुछ चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play music"), Line("Lovely. Shall we have some music with that?", "बहुत बढ़िया। साथ में थोड़ा संगीत?", Kind.ASK, "dialog.confirm", true, "play music"))
            MOOD_BAD.containsMatchIn(t) -> Line("Sorry to hear that. Shall I play something calm?", "सुनकर अच्छा नहीं लगा। कुछ सुकून वाला चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play relaxing music")
            BORED.containsMatchIn(t) && !ASKS_MUSIC.containsMatchIn(t) -> Line("How about some music? Shall I play something?", "थोड़ा संगीत कैसा रहेगा? कुछ चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play music")
            SPACE.containsMatchIn(t) -> Line("The moon is about 384,000 kilometres away. That's a long way on one charge, or one tank.", "चाँद क़रीब 3 लाख 84 हज़ार किलोमीटर दूर है। एक बार की चार्जिंग या टंकी में तो नहीं पहुँचेंगे।", Kind.ANSWER, "assistant.fact")
            DELETE_ALL.matches(t) -> Line("That's too big a step to take by voice. You can reset things one by one in Settings.", "इतना बड़ा काम आवाज़ से नहीं करूँगी। सेटिंग्स में एक-एक चीज़ रीसेट कर सकते हैं।", Kind.REFUSED, "assistant.refused", ai = false)
            FACT.containsMatchIn(t) -> one(seed, Line("Tyres lose about one psi for every six degrees the air gets colder, so winter mornings are a good time to check them.", "हवा हर छह डिग्री ठंडी होने पर टायर का दबाव क़रीब एक पीएसआई घटता है, इसलिए सर्दी की सुबह दबाव ज़रूर देखिए।"),
                Line("On a hot day, drive the first minute with the windows down: it throws the heat out faster than the A/C alone.", "गर्मी में पहला एक मिनट खिड़कियाँ खोलकर चलाइए: सिर्फ़ एसी से ज़्यादा जल्दी गर्मी निकलती है।"),
                Line("At 100 instead of 80, a car needs roughly half as much energy again just to push the air away.", "80 की जगह 100 की रफ़्तार पर सिर्फ़ हवा को हटाने में क़रीब डेढ़ गुना ऊर्जा लगती है।"))
            PARROT.containsMatchIn(t) -> Line("I'd make a poor parrot. Ask me for something and I'll do it.", "तोता बनना मेरे बस का नहीं। कुछ काम बताइए, कर दूँगी।")
            STORY.containsMatchIn(t) -> Line("I'm out of stories, but I can play one. Shall I look for a podcast or an audiobook?", "मेरे पास कहानियाँ नहीं हैं, पर पॉडकास्ट चला सकती हूँ। ढूँढूँ?", Kind.ASK, "dialog.confirm", true, "play a story podcast")
            INSULT.containsMatchIn(t) -> one(seed, Line("Sorry about that. Tell me once more, in a few words, and I'll get it right.", "माफ़ कीजिए। एक बार और, थोड़े शब्दों में बताइए, इस बार सही करूँगी।", expect = true), Line("Fair enough, I got that wrong. What did you want me to do?", "सही कहा, मुझसे ग़लती हुई। आप क्या चाहते थे?", expect = true))
            COMPLIMENT.matches(t) -> one(seed, Line("Thank you! That made my day.", "शुक्रिया! सुनकर अच्छा लगा।"), Line("Happy to help.", "मदद करके ख़ुशी हुई।"), Line("You're too kind.", "आप बहुत अच्छे हैं।"))
            GOOD_NEWS.containsMatchIn(t) -> one(seed, Line("Congratulations! That deserves a good song. Shall I play one?", "बहुत बधाई! इस पर तो एक गाना बनता है। चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play music"), Line("That's wonderful, congratulations! Shall I put on something cheerful?", "वाह, बहुत बधाई! कोई ख़ुशी का गाना चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play happy songs"))
            HARD_DAY.containsMatchIn(t) -> one(seed, Line("That sounds like a lot. Shall I play something relaxing?", "काफ़ी थका देने वाला रहा होगा। कुछ सुकून वाला संगीत चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play relaxing music"), Line("Then let's make the drive easy. Some calm music?", "तो सफ़र आराम से करते हैं। हल्का संगीत चलाऊँ?", Kind.ASK, "dialog.confirm", true, "play relaxing music"))
            else -> null
        }
    }
    /** Said to Gem about Gem, and nothing else fits: an answer, not "I didn't get that". Asked last, so no request ends here. */
    fun aboutGem(f: String, seed: Int): Line? { val t = f.trim().trimEnd('.', '!', '?', '।', ' ')
        if (!ABOUT_GEM.containsMatchIn(t) || aboutCar(t) || ASKS_FOR.containsMatchIn(t)) return null
        return if (NICE.containsMatchIn(t)) one(seed, Line("That's kind of you, thank you.", "शुक्रिया, यह सुनकर अच्छा लगा।"), Line("Thank you! That made my day.", "शुक्रिया! सुनकर अच्छा लगा।"))
            else one(seed, Line("I'm only the car's assistant, so I don't feel much. But I like your company.", "मैं तो बस गाड़ी की असिस्टेंट हूँ, ज़्यादा महसूस नहीं करती। पर आपका साथ अच्छा लगता है।"), Line("Never better. I'm here, and the car's doing fine.", "मैं बिल्कुल ठीक हूँ, और यहीं हूँ। गाड़ी भी ठीक है।"), Line("Ask me about the car and I'll talk all day.", "गाड़ी के बारे में पूछिए, दिन भर बातें करूँगी।"))
    }
    private val ABOUT_GEM = re("^(?:and |so |gem |hey |oh |but |kya |क्या )*(?:do|did|are|were|will|would|have|has|can|could|don'?t|aren'?t) you\\b(?! (?:please|just|know (?:how|what|where|who|if|why|the|that|when)|have (?:any )?(?:songs?|idea)|see|open|close|play|call|set|turn|help|get|find|show|tell|give|make|take|send|read|check|start|stop|put|switch|change|remind|hear|think (?:it|the|we|i)|want me))|^you(?:'?re| are| have| sound| look| seem)? (?!can|should|could|must|need|know what|may)|\\bwhat (?:makes|made|would make) you\\b|\\b(?:you|your|yourself)\\b.{0,14}\\b(?:voice|friend|family|life|heart|feelings?|dreams?|hobb\\w+|happy|sad|angry|upset|lonely|jealous|scared|proud)\\b|^(?:tum|aap|tu|tumhe|tumhen|tumhari|tumhara|tumhare|aapki|aapka|aapko)\\b|^(?:kya )(?:tum|aap|tumhe)\\b|^(?:क्या )?(?:तुम|आप|तू|तुम्हें|तुम्हारी|तुम्हारा|तुम्हारे|आपकी|आपका|आपको)(?=\\s)")
    /** ... unless something is wanted of it. */
    private val ASKS_FOR = re("\\b(?:karo|kar do|kar dena|kar sakt\\w*|bata\\w*|sunao|suna do|chala\\w*|laga\\w*|khol\\w*|bhej\\w*|dikha\\w*|le chalo|dhoond\\w*|recommend|suggest|advice|know (?:a|any|where|how|what|if))\\b|(?:करो|कर दो|कर सकत|बता|सुना|चला|लगा|खोल|भेज|दिखा)")
    private val NICE = re("\\b(?:nice|lovely|sweet|beautiful|good|great|pretty|pleasant|wonderful|amazing|pyaa?r[iae]|acch?[ai]|achh?[iae]|sundar|meeth[ia]|mast|badhiya)\\b|प्यारी|अच्छी|अच्छा|सुंदर|मीठी|बढ़िया")

    // ------------------------------------------------------------------ things no car does
    private val CHORES = re("\\b(?:wash|clean|do) (?:the |my |some )?(?:dishes|clothes|laundry|utensils|house|toilet|floor)\\b|\\b(?:iron|fold|stitch) (?:my |the )?(?:clothes|shirts?|pants|saree|laundry|sheets)\\b|\\b(?:cook|make|bake|prepare|bana ?(?:do|o))\\b.{0,14}\\b(?:dinner|lunch|breakfast|food|tea|coffee|chai|khana|roti|sandwich|cake|maggi)\\b|\\b(?:khana|chai|coffee|roti|maggi)\\b.{0,8}\\b(?:bana|pila|la) ?(?:do|o|de)\\b|\\bwater (?:the |my )?plants\\b|\\bfeed (?:the |my )?(?:dog|cat|baby|fish|kids?|cow)\\b|\\b(?:do )?(?:my |mera )?home ?work\\b.{0,8}(?:\\bkar|$)|\\bplant (?:a )?trees?\\b|\\b(?:mera|meri) homework\\b|(?:खाना|चाय|कॉफी|कॉफ़ी|रोटी).{0,6}(?:बना|पिला|ला) ?(?:दो|ओ)|पेड़ लगा|होमवर्क|बर्तन (?:धो|साफ)|कपड़े (?:धो|प्रेस)")
    private val TO_EAT = re("\\b(?:cook|dinner|lunch|breakfast|food|tea|coffee|chai|khana|roti|sandwich|cake|maggi)\\b|खाना|चाय|कॉफी|कॉफ़ी|रोटी")
    private val MONEY = re("\\b(?:bank|account) balance\\b|\\b(?:file|pay|fill) (?:my |the )?(?:income )?tax(?:es)?\\b|\\b(?:rupaye|rupees|rupay|paise|money|lakh|crore)\\b.{0,14}\\b(?:bhej|transfer|send|de) ?(?:do|o|na)?\\b|\\b(?:send|transfer|lend|give) (?:me |him |her |\\w+ )?(?:some )?(?:money|cash|rupees|\\d+ rupees)\\b|\\brecharge\\b.{0,14}\\b(?:kar|my|phone|mobile)\\b|\\b(?:bill|emi|loan|challan|toll) (?:bhar|pay|jama)|\\bbuy\\b.{0,20}\\b(?:tickets?|shares|gold)\\b|(?:रुपये|रुपए|पैसे|लाख|करोड़).{0,10}(?:भेज|ट्रांसफर|दे दो)|(?:रिचार्ज|बिल|ईएमआई|टैक्स|चालान).{0,8}(?:कर|भर|जमा)|बैंक बैलेंस")
    private val SOCIAL = re("\\b(?:post|upload|share|tweet|put)\\b.{0,30}\\b(?:instagram|insta|facebook|fb|twitter|snapchat|youtube|linkedin|story|reels?|social media)\\b|^tweet\\b")
    private val WASH_CAR = re("^(?:please |can you |could you |gem |mere liye |zara )*(?:wash|clean|polish|wax|vacuum) (?:the |my |this )?(?:car|cabin)(?: for me| please| today| now| inside| outside)*$|\\b(?:gaadi|gadi|car) (?:ko )?(?:dho|saaf kar|saaf) ?(?:do|dena|dijiye|karo|kar do|dalo)$|(?:गाड़ी|कार) (?:को )?(?:धो|साफ़? कर) ?(?:दो|देना|दीजिए|करो)$")
    private val DEVICES = re("\\b(?:print|scan|photocopy) (?:this|the|my|a)\\b|\\b(?:take|click) (?:a |my )?(?:selfie|photo of (?:me|us)|picture of (?:me|us))\\b|\\b(?:send|write|check|read) (?:an? |my )?(?:e ?mails?|mail)\\b|\\b(?:write|draft) (?:a |my )?(?:letter|essay|report|resume|cv|code)\\b|ईमेल")
    private val PLACES = re("\\b(?:un)?(?:lock|open|close|shut) (?:my |the |our )?(?:office|shop|store|house|home|flat|cupboard|almirah|wardrobe|locker|suitcase|garage(?: door)?|main (?:door|gate)|front gate|bank|fridge|school)\\b(?! (?:app|page|screen))|\\b(?:office|dukaan|dukan|shop|almaa?ri|garage|ghar) (?:ka |ki |ko |ka taala |ka darwaza )?(?:khol|lock|unlock|band kar)|(?:ऑफिस|दुकान|अलमारी|गैराज|घर) (?:का |की |को |का ताला |का दरवाज़ा )?(?:खोल|लॉक|अनलॉक|बंद कर)")
    private val PAINT = re("\\b(?:paint|repaint|colou?r) (?:the |my |this )?car\\b|\\b(?:colou?r|paint) of (?:the |my |this )?car\\b|\\b(?:gaadi|gadi|car) (?:ka |ko )?(?:rang|colou?r|paint) (?:badal|change|kar|black|red|white)|(?:गाड़ी|कार) (?:का|को) (?:रंग|कलर|पेंट)")
    private val MAGIC = re("\\bfly (?:over|above|past|us|me|away|the car|this car|my car|home|to)\\b|\\b(?:make|let) (?:us|it) fly\\b|\\b(?:make|let) (?:the |my |this )?car (?:fly|swim|jump|float|dance|invisible)\\b|\\b(?:gaadi|car) (?:uda|udao)\\b|\\b(?:gaadi|car) ko (?:uda|hawa mein)|गाड़ी उड़ा")

    fun notOurs(f: String): Line? = when {
        PAINT.containsMatchIn(f) -> Line("I can't change the car's paint. I can change the light inside: say \"ambient light red\".", "गाड़ी का रंग मैं नहीं बदल सकती। अंदर की लाइट का रंग बदल सकती हूँ: \"एम्बिएंट लाइट लाल\" कहिए।", Kind.UNSUPPORTED, "assistant.outofscope", ai = false)
        PLACES.containsMatchIn(f) -> Line("I can only open and lock this car, nothing outside it.", "मैं सिर्फ़ इस गाड़ी को खोल और लॉक कर सकती हूँ, बाहर की चीज़ें नहीं।", Kind.UNSUPPORTED, "assistant.outofscope", ai = false)
        CHORES.containsMatchIn(f) && TO_EAT.containsMatchIn(f) -> Line("I have no hands, but I know where to get some. Shall I find a place nearby?", "मेरे हाथ नहीं हैं, पर मिलेगा कहाँ, यह बता सकती हूँ। पास में जगह ढूँढूँ?", Kind.ASK, "assistant.outofscope", true, "find a restaurant nearby", ai = false)
        CHORES.containsMatchIn(f) -> Line("I wish I could, but I have no hands. I'll look after the car in the meantime.", "काश कर पाती, पर मेरे हाथ नहीं हैं। तब तक गाड़ी का ध्यान मैं रखती हूँ।", Kind.UNSUPPORTED, "assistant.outofscope", ai = false)
        MONEY.containsMatchIn(f) -> Line("I don't handle money, tickets or bills. Please use your phone for that, once you've stopped.", "पैसे, टिकट या बिल मैं नहीं संभालती। गाड़ी रोककर फ़ोन से कर लीजिए।", Kind.UNSUPPORTED, "assistant.outofscope", ai = false)
        WASH_CAR.containsMatchIn(f) -> Line("I can't wash it myself, but I can find a car wash. Shall I?", "मैं ख़ुद नहीं धो सकती, पर कार वॉश ढूँढ सकती हूँ। ढूँढूँ?", Kind.ASK, "assistant.outofscope", true, "find a car wash nearby")
        DEVICES.containsMatchIn(f) || SOCIAL.containsMatchIn(f) -> Line("I can't do that from the car. I can call, send a message or take a note.", "यह मैं गाड़ी से नहीं कर सकती। कॉल, मैसेज या नोट कर सकती हूँ।", Kind.UNSUPPORTED, "assistant.outofscope", ai = false)
        MAGIC.containsMatchIn(f) -> Line("Not with this model, I'm afraid. Four wheels stay on the road.", "इस मॉडल में यह नहीं होता। चारों पहिए सड़क पर ही रहेंगे।", Kind.UNSUPPORTED, "assistant.outofscope")
        else -> null
    }

    // ------------------------------------------------------------------ sums, and the time elsewhere
    private val SUM_ASKED = re("\\b(?:what(?:'s| is)?|how much|calculate|kitna|kitne|equals?|kya hota|batao)\\b|=|कितना|कितने|क्या होता|बताओ")
    private val SUM_NOT = re("\\b(?:degrees?|volume|temperature|fan|km|kilomet\\w*|minutes?|hours?|baje|am|pm|level|fm|radio|seat|window|brightness|psi|range|battery|charge|petrol|fuel|speed|litres?)\\b|डिग्री|वॉल्यूम|मिनट|बजे|किलोमीटर|बैटरी|पेट्रोल")

    fun sum(raw: String): Line? {
        val f = Text.fold(raw); if (SUM_NOT.containsMatchIn(f)) return null
        val q = Normalizer.normalize(raw).quantities.map { it.value.toDouble() }; if (q.size != 2) return null
        val (a, b) = q; val hindiPercent = re("\\bk[ai] \\S+ (?:percent|pratishat|%)|का \\S+ (?:परसेंट|प्रतिशत|%)").containsMatchIn(f)
        val bare = f.trim().trimEnd('?', '.').split(' ').size <= 5
        val (r, en, hi) = when {
            re("(?:percent|%|pratishat|परसेंट|प्रतिशत) (?:of|ka|का)").containsMatchIn(f) -> Triple(a * b / 100, "${n(a)} percent of ${n(b)} is", "${n(b)} का ${n(a)} प्रतिशत")
            hindiPercent -> Triple(b * a / 100, "${n(b)} percent of ${n(a)} is", "${n(a)} का ${n(b)} प्रतिशत")
            !SUM_ASKED.containsMatchIn(f) && !bare -> return null
            re("\\b(?:times|into|multiplied by|multiply|guna|gune|x)\\b|\\d ?[x*×] ?\\d|गुना|गुणा").containsMatchIn(f) -> Triple(a * b, "${n(a)} times ${n(b)} is", "${n(a)} गुना ${n(b)} होता है")
            re("\\b(?:divided by|bhaag|bhag)\\b|÷|\\d ?/ ?\\d|भाग").containsMatchIn(f) -> if (b == 0.0) return null else Triple(a / b, "${n(a)} divided by ${n(b)} is", "${n(a)} भाग ${n(b)} होता है")
            re("\\bminus\\b|\\bme(?:in)? se\\b.*\\b(?:ghata|nikal|minus)|\\d ?[-−] ?\\d|में से.*(?:घटा|निकाल)|माइनस").containsMatchIn(f) -> Triple(a - b, "${n(a)} minus ${n(b)} is", "${n(a)} में से ${n(b)} घटाकर")
            re("\\b(?:kitn[aei]|kya) hot[aei]\\b|(?:कितना|कितने|क्या) होत").containsMatchIn(f) && re("\\d+ (?:aur|and|or) \\d|और").containsMatchIn(f) -> Triple(a + b, "${n(a)} plus ${n(b)} is", "${n(a)} और ${n(b)} मिलाकर")
            re("\\b(?:plus|jama|jod|jodo)\\b|\\d ?\\+ ?\\d|जोड़|प्लस").containsMatchIn(f) -> Triple(a + b, "${n(a)} plus ${n(b)} is", "${n(a)} और ${n(b)} मिलाकर")
            else -> return null
        }
        return Line("$en ${n(r)}.", "$hi ${n(r)}।", Kind.ANSWER, "assistant.calc", ai = false)
    }
    private fun n(x: Double) = if (x % 1.0 == 0.0 && kotlin.math.abs(x) < 1e15) "%,d".format(Locale.ENGLISH, x.toLong()).let { if (kotlin.math.abs(x) < 10000) it.replace(",", "") else it } else "%.2f".format(Locale.ENGLISH, x).trimEnd('0').trimEnd('.')

    private val CITIES = mapOf("new york" to "America/New_York", "london" to "Europe/London", "dubai" to "Asia/Dubai", "singapore" to "Asia/Singapore", "sydney" to "Australia/Sydney", "melbourne" to "Australia/Melbourne", "tokyo" to "Asia/Tokyo",
        "paris" to "Europe/Paris", "berlin" to "Europe/Berlin", "toronto" to "America/Toronto", "los angeles" to "America/Los_Angeles", "california" to "America/Los_Angeles", "san francisco" to "America/Los_Angeles", "chicago" to "America/Chicago",
        "hong kong" to "Asia/Hong_Kong", "beijing" to "Asia/Shanghai", "bangkok" to "Asia/Bangkok", "kathmandu" to "Asia/Kathmandu", "dhaka" to "Asia/Dhaka", "doha" to "Asia/Qatar", "riyadh" to "Asia/Riyadh", "moscow" to "Europe/Moscow", "india" to "Asia/Kolkata", "delhi" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata")
    private val HINDI_CITY = mapOf("न्यूयॉर्क" to "new york", "लंदन" to "london", "दुबई" to "dubai", "सिंगापुर" to "singapore", "टोक्यो" to "tokyo", "पेरिस" to "paris")
    private val TIME = re("\\b(?:what time|time (?:is it|in|now|kya|kitna)|the time|kitne baje|kya time|kya samay)\\b|कितने बजे|क्या समय|टाइम क्या|क्या टाइम")

    fun timeIn(f: String, now: ZonedDateTime = ZonedDateTime.now()): Line? {
        if (!TIME.containsMatchIn(f)) return null
        val city = CITIES.keys.firstOrNull { Regex("\\b$it\\b").containsMatchIn(f) } ?: HINDI_CITY.entries.firstOrNull { it.key in f }?.value ?: return null
        val t = now.withZoneSameInstant(ZoneId.of(CITIES.getValue(city))); val d = t.toLocalDate().compareTo(now.toLocalDate())
        val day = if (d > 0) ", already tomorrow there" else if (d < 0) ", still yesterday there" else ""; val name = city.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
        return Line("It's ${t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))} in $name$day.", "$name में अभी ${t.format(DateTimeFormatter.ofPattern("h:mm"))} बजे हैं।", Kind.ANSWER, "assistant.time", ai = false)
    }

    // ------------------------------------------------------------------ the last resort
    private val QUESTION = re("^(?:and |so |ok(?:ay)? |gem |hey )*(?:who|what|when|where|why|how|which|whose|is|are|does|do (?:you|we|they|i|people|cats|dogs)|did|can (?!you (?:please )?(?:just )?(?:do|make|fix|sort)\\b)|define|translate|spell|explain|meaning of|tell me (?:about|who|what|why|how))\\b|\\b(?:kaun|kya|kab|kahan|kyu\\w*|kyon|kaise|kitn[aei]|kisne|kaunsa|matlab)\\b|कौन|क्या|कब|कहां|क्यों|कैसे|कितन|किसने|मतलब|\\?\\s*$")
    private val OUR_WORLD = re("\\b(?:car|gaadi|gadi|battery|tyres?|tires?|engine|brakes?|oil|fuel|petrol|charg\\w*|seat|window|door|ac|music|route|traffic|wipers?|lights?|service|warranty|range|boot|sunroof|key|bluetooth|fan|compressor|heater|calendar|meeting|child|mirror|screen|app|cabin|amps?|chassis|energy|in the back|boot|trunk|glass|roof|lock\\w*)\\b|एम्पीयर|केबिन|गाड़ी|कार|बैटरी|टायर|इंजन|ब्रेक|पेट्रोल|चार्ज|सीट|खिड़की|दरवाज|एसी|सनरूफ")

    /** Says something about the car, however vaguely: worth a guess. */
    fun aboutCar(f: String) = OUR_WORLD.containsMatchIn(f)

    /** Nothing was asked for: a word of company, not a report that nothing was changed. */
    fun chatter(f: String, seed: Int): Line = if (QUESTION.containsMatchIn(f) && !OUR_WORLD.containsMatchIn(f)) offline(seed).let { Line(it.en, it.hi) } else one(seed,
        Line("Okay. I'm here if you need anything.", "अच्छा। कुछ चाहिए तो बताइए।"), Line("I see. Just say so when you need something.", "समझ गई। जब कुछ चाहिए, बोल दीजिए।"), Line("Alright, I'm listening when you need me.", "ठीक है, ज़रूरत हो तो मैं यहीं हूँ।"))

    private fun offline(seed: Int) = one(seed,
        Line("I can't look that up offline. With AI mode on, I could.", "यह मैं ऑफ़लाइन नहीं बता सकती। AI मोड चालू हो तो बता दूँगी।", Kind.UNKNOWN, "unknown"),
        Line("That's outside what I know without the internet. Ask me about the car, music, calls or the way there.", "इंटरनेट के बिना यह मुझे नहीं पता। गाड़ी, संगीत, कॉल या रास्ते के बारे में पूछिए।", Kind.UNKNOWN, "unknown"))

    /** Gem didn't understand. The first time it asks again, then it helps with examples, then it lets go: [streak] counts how often in a row. */
    fun lost(f: String, seed: Int, streak: Int): Line = when {
        QUESTION.containsMatchIn(f) && !OUR_WORLD.containsMatchIn(f) -> offline(seed)
        streak >= 2 -> Line("I'm still not getting it, sorry. Say \"help\" to hear what I can do, or tap it on the screen.", "माफ़ कीजिए, अब भी समझ नहीं आया। \"मदद\" कहिए तो बताऊँ क्या-क्या कर सकती हूँ, या स्क्रीन पर कर लीजिए।", Kind.UNKNOWN, "unknown")
        streak == 1 -> one(seed, Line("I still didn't get that. Try a few words, like \"AC 22\", \"open the window\" or \"take me home\".", "अब भी समझ नहीं आया। थोड़े शब्दों में कहिए, जैसे \"एसी 22\", \"खिड़की खोलो\" या \"घर ले चलो\"।", Kind.UNKNOWN, "unknown", true),
            Line("Not quite there. Short works best: \"fan speed 3\", \"play music\", \"call Mom\".", "अभी नहीं समझी। छोटा वाक्य बेहतर है: \"फ़ैन स्पीड 3\", \"गाना चलाओ\", \"मम्मी को कॉल करो\"।", Kind.UNKNOWN, "unknown", true))
        else -> one(seed, Line("Sorry, I didn't get that. Could you say it another way?", "माफ़ कीजिए, समझ नहीं आया। दूसरे तरीक़े से कहेंगे?", Kind.UNKNOWN, "unknown", true),
            Line("I didn't follow that one. What would you like me to do?", "यह मैं समझ नहीं पाई। आप क्या चाहते हैं?", Kind.UNKNOWN, "unknown", true),
            Line("I'm not sure what you'd like there. Can you put it differently?", "ठीक से समझ नहीं आया कि क्या करना है। ज़रा अलग तरह से कहिए?", Kind.UNKNOWN, "unknown", true))
    }
}
