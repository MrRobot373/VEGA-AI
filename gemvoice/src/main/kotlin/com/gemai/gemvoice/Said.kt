package com.gemai.gemvoice

/**
 * Ways people ask for something without naming it ("गाड़ी नहीं मिल रही", "who's driving"), each with the plain command it stands for.
 * Words are compared by their sound, so one line covers Hindi and Hindi typed in English letters. In a line: (a/b) one of them,
 * [a] may be there, _ any one word, * up to three words, {x} the words the command takes over.
 */
object Said {
    /** Worked out once for each word; first here, because the lists below need it. */
    private val sounds = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** "Dikhana", "laga dena", "khol lo": asked the polite way, the same as "dikhao", "laga do", "khol do". */
    private val POLITELY: Map<String, String> by lazy { buildMap {
        for (v in "dikha laga baja chala suna bata bula jala hata ghata badha bana jaga utha khiska jhuka ghuma bujha mila".split(' ')) put(Words.key(v + "na"), Words.key(v + "o"))
        for (v in "khol rakh bhej dhoond bol dekh likh ruk rok bhar".split(' ')) put(Words.key(v + "na"), Words.key(v + "o"))
        put(Words.key("karna"), Words.key("karo")); put(Words.key("dena"), Words.key("do")); for (v in listOf("dijiye", "dijiyega", "dedo")) put(Words.key(v), Words.key("do")); put(Words.key("kijiye"), Words.key("karo")) } }
    private const val LINES = """
> turn everything off
(turn/switch) everything off (except/but/apart) * ; * (chhodkar/chhod/alawa/siwa) sab [kuch] (band/off) (karo/kar do) ; * (छोड़कर/छोड़/अलावा/सिवा) सब [कुछ] (बंद/ऑफ) (करो/कर दो)
> fold the mirrors
(sheeshe) (mod/mor/mode) (do/lo/dena)
> dim the screen
(screen/display) [thodi/thoda/zara] dim (karo/kar do)
> #body.trunk.get
(dikki/boot) (band/khuli/khula) hai (na/kya)
> set the volume to {n} percent
[turn/bring/put/get] [the] [music] volume (up/down) to {n} [percent]
> turn on the wipers
get [the] wipers going ; wipers going
> fold the mirrors
(sheeshe/side ke sheeshe) (mod/mor) (do/lo/dena)
> note {x}
{x} note (kar lo/karo/kar do/kar lena)
> wake me up in {n} minutes
set [an/the] alarm (for/in) {n} minutes ; alarm {n} (minute/minutes) (ka/baad) *
> charge to {n} percent
set [the] limit to {n} [percent] ; limit {n} [percent/pratishat] [pe/par/tak] (karo/kar do/rakho/set karo)
> what fuel does this car use
* (which/what) (petrol/fuel) to use
> how much battery is left
(tell me/check/show) [me] [the] battery (level/percentage/status) ; [batao] battery kitni hai [batao] ; battery ka level *
> turn on pet mode
(leave/keep) [the] (climate/ac) (on/running) for * (dog/cat/pet/puppy) ; (dog/pet/cat/puppy/kutta/billi/doggy) * (gaadi/car) mein (rahega/rahegi/hai/rahenge/ruk*) * ; (leaving/leave) * (dog/pet/cat/puppy) in [the] car ; (kutte/pet/billi/dog) ke liye *
> set the relaxing theme
(light/lights) [ko] (sukoon/aaram) (wali/jaisi) *
> petrol is {n} rupees a litre
* paid {n} [rupees] (for/per) * petrol *
> start charging at {n} pm
* (until/till/at) {n} tonight * charg* *
> set the charging current to {n} ampere
{n} (amps/amp/ampere) (is/are) enough * charg* *
> set the charging current to 16 amps
jitna * current ho sake * charge *
> turn on battery preconditioning
battery (ko) pehle se garam *
> electricity is {n} rupees a unit
* bijli ki unit {n} *
> when is the next service
(service/servicing) ke liye kab *
> how big is the battery
* battery kitne (unit/kwh/kilowatt) *
> how much luggage fits in the boot
* kitne (bag/bags/suitcase/suitcases) *
> search YouTube for {x}
{x} youtube (pe/par) (search/dhoondo) *
> cancel navigation
[ab] (raasta/rasta/directions) (mat/na) (dikhao/batao) *
> find a service centre
* who can (fix/repair) (my/the) car *
> remind me in {n} minutes to {x}
in {n} minutes (tell/remind/ask) me to {x}
> wake me up in half an hour
* half an hour of sleep *
> the baby is sleeping
* little (1/one) (has/is/just/) * (dozed off/asleep/fell asleep/sleeping) *
> let's go
(right/alright) off we go
> #ui.front
* (see/show) [me] the front of (my/the/) car *
> #ui.rear
* (see/show) [me] the (back/rear) of (my/the/) car *
> unlock the rear windows
peeche walon ko (sheesha/window/khidki) (kholne do/chalane do) *
> shuffle the songs
gaane ulte seedhe *
> #body.sunroof.get
* (sunroof/chhat) khul* to nahi * ; (sunroof/chhat) * (band/khula/khuli) hai (kya/na)
> #body.hood.get
* (bonnet/hood) khul* to nahi * ; (bonnet/hood) * (band/khula/khuli) hai (kya/na)
> #body.frunk.get
* (front boot/front trunk/frunk/aage wali dikki/aage ki dikki) khul* to nahi * ; (front boot/front trunk/frunk/aage wali dikki/aage ki dikki) * (band/khula/khuli) hai (kya/na)
> #body.fuel_flap.get
* ({P}) khul* to nahi * ; ({P}) * (band/khula/khuli) hai (kya/na)
> #body.charge_flap.get
* ({C}) khul* to nahi * ; ({C}) * (band/khula/khuli) hai (kya/na)
> open the door
door
> turn on recirculation
* same air * (inside/round/around) *
> turn off my seat heating
meri seat [ab] garam (mat/na) karo *
> find my car
* (gaadi/car) dhoondne mein *
> #light.turn_signal.off
[the] (blinker/indicator) is still on (stop it/off/turn it off) ; (indicator/blinker) abhi bhi * (band/off) *
> set the ocean theme
* like the (sea/ocean) *
> how far can I drive
[abhi] kitne (kilometre/kilometer/km) (aur/) (chalegi/chal/jayegi) * ; kitne (km/kilometer/kilometre) ka (tel/petrol/charge) *
> start charging at {n} pm
charge * (tonight/night) from {n} ; charge from {n} tonight
> #status.battery_light.get
battery ki warning (light/batti) *
> speak in English
(answer/reply/talk/speak/respond) [to me] in english
> speak in Hindi
(answer/reply/talk/speak/respond) [to me] in hindi
> prepare the car for exit
(we are/i am) getting out close everything ; (hum/main) utar (rahe/raha/rahi) (hain/hoon) sab [kuch] band *
> I am feeling hot
uff * ; [uff] (kitni/bahut/itni) garmi hai [aaj/re/na] ; so hot (today/in here) * ; * (bhatti/tandoor/oven) jaisa * ; phew *
> what fuel does this car use
(kitne/kaun se/kis) octane * ; what (petrol/fuel) should i * ; * kaun sa (tel/petrol/fuel) (bolun/maangun/dalwaun/bharwaun/daalun/lena/dalwana/bharwana) *
> what is the mileage
is (this/the/my) car good on (fuel/petrol) ; (gaadi/car) average kya * ; kitne ka average *
> find a petrol pump
(petrol pump/fuel station/gas station) (le chalo/chalo/jaana hai/dikhao/dhoondo/kahan hai/chahiye) * ; we need (petrol/fuel) [soon/now]
> find a charging station
(charging station/charger/charging point) (le chalo/chalo/jaana hai/dikhao/dhoondo/chahiye) * ; i need to charge (somewhere/soon) * ; kahin charge (karna hai/karo) *
> how healthy is the battery
has [the/my] battery lost * ; how is [the/my] battery holding up * ; battery ki (umar/zindagi/life) * ; battery (kitni/kitne) (kharab/purani/kamzor) *
> when will charging finish
when can i unplug * ; (kab tak/kitni der mein) (full/charge) ho (jayegi/jaega/jayega) * ; charging mein kitna * (baaki/lagega/bacha) * ; (kab tak/kitni der mein) (charge/full) *
> charge to {n} percent
{n} (percent/pratishat) se (zyada/jyada/upar) charge (mat/na) * ; don't charge (past/above/over/beyond/more than) {n} [percent] ; {n} (percent/pratishat) (tak/pe) hi charge *
> charge to 100 percent
(fill/top) [the/my] battery [right/all the way] up ; (battery) (full/poori/puri) (karo/kar do/bhar do/bharo) ; fill [the/my] battery [up/completely]
> have the car ready by {n} {b}
i need the car (at/by) {n} [tomorrow/today] {b=(morning/evening)} ; [be/get/car] ready for {n} {b=(am/pm)} ; we (go out/leave/are leaving) at {n} [this/in the/tomorrow] {b=(evening/morning)} * ; [kal] (subah/shaam) {n} baje (gaadi/car) {b=(chahiye/taiyaar/ready)} * ; * (subah/shaam) {n} baje * (gaadi/car) {b=(taiyaar/ready/thandi/garam)} * ; (i'm/we're) (going/leaving) out at {n} * {b=(evening/morning)}
> set the charging current to 16 amps
charge * (as much/maximum/max/full/most) current *
> turn off battery preconditioning
* battery [don't] don't (warm/heat) it * ; leave [the] battery * ; battery (garam/warm) (karna/karo) (rehne do/mat/band) * ; don't (warm/heat) [the/my] battery *
> set energy recovery to standard
({R}) (wapas/phir se/back to) (normal/standard) *
> set energy recovery to low
(less/lower/reduce/weaker) ({R}) * ; ({R}) (thoda/thodi) (kam/low/halka) *
> turn on one pedal driving
(ek/one/1) hi pedal * ; * with one pedal
> turn on the power outlet
i want to plug in (kettle/my kettle/laptop/my laptop/something/fridge/heater/tv) * ; (gaadi/car) se (bijli/current) (do/chahiye/lena/nikalo/lo) * ; * (outlet/socket) (ki zaroorat) hai *
> turn off the power outlet
(gaadi/car) se (bijli/current) (dena band/band/mat do) * ; no more power from [the/my] car ; [power] (outlet/socket) ki zaroorat nahi * ; done with * (outlet/socket) * (off)
> unlock the charging cable
[charging] [wali] cable (nikalne do/nikalni do/nikaalne do) * ; (free/release) [the] charging (plug/cable/connector)
> lock the charging cable
make sure nobody * cable * ; [charging] cable ko lock *
> electricity is {n} rupees a unit
i pay {n} rupees per unit * ; [ghar] [pe/par] unit {n} (rupees/rupaye) * ; [ghar] [pe/par] (bijli) [ka] unit {n} *
> will the battery last until {x}
{x} tak battery (chal/pahunch/jayegi/chalegi) * ; can (we/i/it) get to {x} without charging * ; (battery) {x} tak *
> what should the tyre pressure be
how many bar * (tyre/tyres/tires) * ; what pressure should * ; (kitni/kitna) (hawa/pressure) (dalwani/bharwani/rakhna/rakhni/daalni/bharni/dalwana) * (tyre/tyres) * ; (tyre/tyres) mein kitna pressure *
> #status.odometer.get
(ye/yeh) (gaadi/car) (kul/total/ab tak) kitn* * ; how much has (this/the/my) car (been driven/driven/run) ; (gaadi/car) kul kitn* *
> how long have I been driving
driving time [please] ; bina ruke kitni der * ; (hum/main) kitni der se *
> trip summary
aaj kitna (chale/chala/chali) [hum/main] *
> when is the next service
(service/servicing) (due/baaki) hai * ; is [a/the/my] service due * ; agli (service/servicing) *
> open the car manual
[car] manual (open/please) ; where is the manual
> how do I change a flat tyre
(tyre/tire) (phat/fat/puncture) * ; how * (put on/fit) * spare *
> #status.battery_light.get
battery (warning/wali/) (light/batti) (ka/ki) (matlab/meaning) * ; battery warning light * ; * red battery (light/sign) *
> how much luggage fits in the boot
is [the] (boot/trunk) big enough * ; (boot/dikki/trunk) mein kitn* (jagah/saamaan/samaan/space) *
> how do I charge at home
can i use * (socket/plug) * (home/charge) * ; ghar (pe/par) charging *
> how do I refuel
(petrol/tel) (bharwane/bharne/dalwane) ke liye kya * ; how do i fill * (petrol/fuel/tank) *
> play music
(gaana/gaane/music) (lagao/laga do/bajao) ; kuch (gaane/gaana/music) *
> what song is this
[abhi] (kya/kaun sa gaana) (baj/chal) raha hai ; who sings this *
> shuffle the songs
(gaane/gaano/songs) (ko) (mix/mila/shuffle/random) * ; (gaane/gaano) ko mila * ; mix up the songs
> repeat this song
(isi/issi/yahi/ye) (gaane/gaana) [ko] (baar baar/repeat/phir se) * ; * play it on repeat * ; isi (gaane/gaana) *
> like this song
this is a good (1/one) [save it/like it] ; i love this [song] [save it/like it] ; ye (gaana) (achha/accha/pasand) hai save *
> play {x}
i feel like (hearing/listening to) {x} ; i want to (hear/listen to) {x=(tum hi ho)}
> play songs by {x}
something by {x} ; {x} ka kuch (sunao/bajao/chalao/lagao) ; {x} ke gaane *
> mute
no sound [please] ; (awaaz/sound) bilkul band *
> unmute
mute (off/hatao/hata do/band karo) ; sound back on ; (awaaz/sound) wapas *
> open the FM radio
[let us/let me/lets] hear [the/some] radio ; radio (sunao/suna do/bajao)
> avoid toll roads
toll nahi (dena/chahiye) * ; i don't want to pay * toll* ; bina toll *
> find a restaurant nearby
* khane (ki jagah/ka kuch/ke liye) * (dhoondo/batao/dikhao) ; kahin khana *
> find an ATM nearby
* (need/want) * cash ; (paise/cash) nikal* * atm * ; [nearest] atm *
> find a service centre
[the/my] car needs (a mechanic/repair/fixing/looking at) ; (workshop/garage/mechanic) (le chalo/chalo/dhoondo/chahiye) * ; * (workshop/garage) (dhoondo/dikhao/batao)
> how far is {x}
yahan se {x} (kitna/kitni) * ; {x} yahan se (kitna/kitni) * ; what is the distance to {x}
> answer the call
(call/phone) (accept/pick up/utha lo/uthao/utha do) * ; (accept/pick up) [the] (call/phone)
> reject the call
(call/phone) (decline/reject) * ; (decline/reject) [the] (call/phone) ; i can't talk [now/right now] *
> call back
jisne (call/phone) kiya tha * ; ring [the] last number *
> show recent calls
(did/has) (anybody/anyone/somebody/someone) call* * ; * kisne (call/phone) *
> send a message to {x} saying {y}
write to {x} that {y} ; {x} ko (sms/message/msg) karo [ki] {y} ; let {x} know [that] {y}
> send a WhatsApp to {x} saying {y}
whatsapp karo {x} ko ki {y} ; whatsapp (pe/par) {x} ko (message/msg) (karo/bhejo) [ki] {y} ; tell {x} on whatsapp [that] {y}
> note {x}
likh lo {x} ; yaad ke liye (likho/likh lo) {x} ; write down that {x}
> show my notes
* (mere/meri) notes * ; what is in my notes ; notes mein kya *
> remind me at {n} {b} to {x}
shaam [ko] {n} baje (remind/yaad) (karna/dilana/dila dena) {x} {b=(hai/karna hai)}
> wake me up at {n} am
{n} am alarm [please] ; i need to be up (by/at) {n} [tomorrow] ; [an] alarm for {n} am
> open WhatsApp
whatsapp [app]
> search the web for {x}
what does the (web/internet) say about {x} ; (browser/internet/web/google) (mein/pe/par) {x} (search/dhoondo/dekho) * ; (internet/web/google) (pe/par) (dekho/dhoondo) {x}
> I want to sleep for {n} minutes
i need a {n} minute (nap/sleep/rest) ; * sona hai {n} (minute/minutes) ; * {n} (minute/minutes) (sona/neend/jhapki/aaram) *
> wake me up in half an hour
aadhe ghante ki (neend/jhapki) *
> I am awake
(end/stop) [the/my] nap
> the baby is awake
(she/he/the baby) is awake * ; * awake again *
> let's go
(everyone/everybody) is in * ; sab (baith gaye/aa gaye) * chal*
> we are leaving
that is us [bye/goodbye] ; (hum) utar rahe hain sab band * ; we're getting out close everything
> who am I
which profile is active ; (pehchana/pahchana/pehchano) (mujhe) [kya] ; kis ki profile *
> save my voice
get to know my voice
> turn off valet mode
* back from the valet ; valet mode se (bahar/baahar/nikalo) * ; (exit/leave) valet *
> what can you do
(tumhe/aapko) kya kya (aata/aati) * ; what are you good at
> say that again
(1 more time/once more) ; ek baar phir (bolo/batao/kaho)
> close it
(theek hai/ok) band (karo/kar do)
> no, the passenger one
no i (meant/mean) [the] (passenger/passengers) [one/window/side] ; nahi mera matlab (passenger) *
> #ui.voice.louder
[zara/thoda] (oonchi/uncchi/tez) awaaz mein (bolo/baat karo) ; apni awaaz (badhao/badha do/tez karo) ; [a] (bit/little) louder
> #ui.voice.slower
not so fast * ; (aaram/araam) se (bolo/batao) *
> switch to offline mode
don't use [the] internet * ; internet (mat/na) (use/istemal/chalao) * ; internet (use/istemal) (mat/na) *
> switch to hybrid mode
(use/put) [the] [assistant/gem] [in] hybrid mode * ; gem (ko) hybrid mode *
> switch to AI mode
(use/put) [the] [assistant/gem] [in/on] [full] (ai/a i) [mode] * ; gem (ko) (ai/a i) mode *
> set the screen brightness to {n} percent
(screen/display) (at/to) {n} [percent] ; (screen/display) {n} (percent/pratishat) (pe/par) *
> turn on maximum heating
heater (full/max/maximum/poora) *
> turn on the air purifier
filter the (cabin) air ; (hawa/air) saaf (karo/kar do) ; clean [the] [cabin] air
> flash the headlights
* ko dipper (do/maaro/maro) ; give (him/her/them) a flash
> start karaoke
we want to sing * ; (humein/hum/mujhe) karaoke *
> turn on camp mode
we're camping * ; camping (tonight/here) *
> turn on guest mode
[a/the] guest (is driving/profile/mode) [today/please] ; guest (profile/mode) (please/lagao/on/chalu) *
> night comfort mode
night driving mode
> prepare the car for entry
* (on our way/coming) to the car * ; open up we're getting in ; * baithne wale hain * (ready/taiyaar) * ; * ke paas aa rahe hain *
> #ui.front
i want to see the front * ; the car from [the] front ; (gaadi/car) (aage/saamne) se dikhao
> #ui.rear
* i want to see the back ; the car from [the] (back/behind) ; (gaadi/car) peeche se dikhao
> show the car from above
[a] bird's eye view * ; (gaadi/car) upar se dikhao ; top view *
> stop speaking
(theek hai/ok) [ab] (chup/shant) * ; [ab] chup * ; that is enough talking ; okay okay stop talking
> which gear am I in
[abhi] gear (kis/kaun) * hai
> is the parking brake on
(parking brake/hand brake/handbrake) on hai ya off *
> how big is the battery
how many (kwh/kilowatt hours) ; battery (ka/ki) (size/capacity) * ; (kitni/kitne) badi battery *
> where is the chassis number
chassis number kahan *
> what time is it
how late is it
> raise my seat
i want to sit (higher/up higher) ; [mujhe] [thoda] (ooncha/upar) baithna hai
> lower my seat
i want to sit lower ; [mujhe] [thoda] (neecha/neeche) baithna hai
> raise the passenger seat
[the] passenger wants to sit higher
> lower the passenger seat
[the] passenger wants to sit lower
> recline my seat
[seat ka] backrest (peeche) (karo/kar do) ; let me lean back *
> lock the rear windows
(don't let/stop) * (back seat/kids/children/rear) * windows * ; bachche * (sheeshe/window/khidki) (na/mat) *
> turn on walk away locking
(auto lock/lock/lock by yourself) when i walk (off/away) ; main door jaun to [apne aap] lock (ho jana/karo/kar do/ho jao)
> turn off walk away locking
no walk away (lock/locking) ; main door jaun to lock (mat/na) * ; don't lock * when i walk *
> open the boot
(open/pop) the back of the car ; * saamaan rakhna hai * (dikki/boot) (kholo/khol do)
> close the boot
(close/shut) the back of the car
> open the fuel flap
petrol bharwana hai dhakkan (kholo/khol do)
> close the fuel flap
({P}) (band karo/band kar do) ; petrol bhar gaya dhakkan (band karo/band kar do)
> turn on the parking lights
(chhoti/choti) (light/lights/batti) (jalao/jala do/on karo/chalu karo)
> are the headlights on
are [the/my] (front lights/lights/headlights) on ; have i got my lights on ; [meri] (light/lights/headlight) (jal rahi/on/chalu) * (kya/na)
> is the car locked
(gaadi/car) lock (ki/kiya/hai) * (na/kya) * ; did i lock *
> set the headlights to auto
(headlight/headlights) auto (pe/par) (chhod do/chhodo/rakho/karo/kar do) *
> turn off the headlights
(headlight/headlights) ki zaroorat nahi * ; no need for headlights
> turn on automatic high beam
(adaptive/smart) high beam *
> start the light show
(lights/light) ka (kamaal/jaadu/show) dikhao ; show us what your lights can do
> stop the light show
* (show) (rok do/roko/khatam karo/band karo)
> turn on the cabin light
* lights on in here ; * andar ki (light/batti) (jalao/jala do)
> make the mood light brighter
* mood light * (kam dikh/nahi dikh) * (badhao/badha do/tez karo) ; * hardly see the mood light *
> dim the mood light
* mood light * (aankh*/chubh*) * (kam karo/kam kar do/dheemi karo)
> how big is the fuel tank
how many litres can i put in * ; (tanki/tank) mein (kul/total) kitna *
> petrol is {n} rupees a litre
petrol (went/gone/is) up to {n} * ; petrol {n} ka ho gaya *
> who is sitting in the car
how many (of us/people) * (in/car) * ; (gaadi/car) mein kitne (log/aadmi) *
> let fresh air in
bahar ki [taazi] hawa (andar/aane) *
> turn off recirculation
don't recirculate *
> turn on the left indicator
(i am/we are) turning left * ; * (left/baayin/baayan) mud (raha/rahe/rahi) * indicator *
> turn on the right indicator
(i am/we are) turning right * ; * (right/daayin/daayan) mud (raha/rahe/rahi) * indicator *
> #light.turn_signal.off
[the] (blinker/indicator) is still * ; (indicator/blinker) abhi bhi * band *
> turn on follow me home lights
give me * light until * ; * (darwaze/ghar) tak (light/lights/batti) (jalaye/jalti/on) *
> turn off follow me home lights
no need to light my way * ; follow me home (light/lights) ki zaroorat nahi * ; (turn/switch) [the] way home (light/lights) off
> increase the temperature by {n} degrees
add {n} degrees ; (temperature/taapmaan) mein {n} (degree/degrees) (jodo/jod do/badhao) *
> sync the temperature on both sides
dono (side/taraf) ek jaisa temperature * ; * same temperature * both *
> turn on recirculation
don't let [the] (smoke/dust/outside air) in ; bahar ki hawa (mat/na) aane do
> what is the temperature outside
how (cold/hot/warm) is it (out/outside) [there] ; bahar kitni (thand/garmi) hai [*] ; bahar ka (temperature/mausam) *
> I am feeling hot
it (is/'s) (boiling/roasting/baking/an oven) * ; (i'm/i am) (boiling/roasting/melting/burning up/sweating) * ; andar [bahut] garmi * (hai/rahi hai) ; bahut garmi lag rahi hai ; paseena aa raha hai ; (gaadi/car) (tandoor/bhatti/oven) *
> I am feeling cold
(i'm/i am) (freezing/shivering) * ; it (is/'s) freezing * ; andar [bahut] (thand/thanda/thandi) * (hai/rahi hai) ; (bahut/kaafi) thand (lag rahi/ho gayi) hai ; thand se * ; kaanp raha *
> what is the fan speed
(how fast/how high) is [the] (fan/blower) * ; what (speed/level) is [the] (fan/blower) * ; (fan/pankha/blower) ki speed (kya/kitni) hai ; (fan/pankha/blower) (kitne/kitni/kis) * (hai/chal raha hai) ; (fan/pankha/blower) [abhi] kis (speed/number) *
> who is sitting in the car
who (is/'s) in [the/my/this] car * ; (gaadi/car) mein kaun [kaun] * hai ; [abhi] (gaadi/car) mein kaun kaun * ; kaun kaun baitha *
> #body.sunroof.get
is [the] (roof/sunroof/sun roof) (open/closed/shut) ; did i (close/shut/leave) [the] (roof/sunroof) * ; (sunroof/chhat) (khula/khuli/band) hai (kya/na) ; kya (sunroof/chhat) * (khula/khuli/band) hai ; (sunroof/roof) (open/closed/shut) ; check [the] (roof/sunroof) ; (sunroof/chhat) check karo
> open the door
get [the] door ; (gate/darwaza) (kholo/khol do/khol dena/khol)
> turn off the child lock
child lock (kholo/khol do/khol dena/hatao/hata do/nikalo/nikal do/unlock karo) ; (unlock/release/remove) [the] child (lock/locks) ; no [more] child (lock/locks) ; bacchon wala lock (kholo/khol do/hatao/hata do/band karo)
> turn off walk away locking
don't lock when i (leave/walk away/go) ; [mere/hamare] (jaane/door jaane) (pe/par/ke baad) [apne aap] lock (mat/na) karo ; (mat/na) lock karo jab * ; stop locking when i *
> #body.hood.get
did i (close/shut/leave) [the] (bonnet/hood) * ; is [the] (bonnet/hood) (open/closed/shut) ; (bonnet/hood) (open/closed/shut) ; (bonnet/hood) (khula/khuli/band) hai (kya/na) ; check [the] (bonnet/hood) ; * if the (bonnet/hood) is (open/shut/closed) ; (bonnet/hood) check karo ; kya (bonnet/hood) * (khula/band) hai
> #body.frunk.get
did i (close/shut/leave) [the] (front boot/front trunk/frunk) * ; is [the] (front boot/front trunk/frunk) (open/closed/shut) ; (front boot/front trunk/frunk) (open/closed/shut) ; (front boot/front trunk/frunk/aage wali dikki/aage ki dikki) (khula/khuli/band) hai (kya/na) ; check [the] (front boot/front trunk/frunk) ; (front boot/front trunk/frunk/aage wali dikki/aage ki dikki) check karo
> #body.fuel_flap.get
did i (close/shut/leave) [the] ({P}) * ; is [the] ({P}) (open/closed/shut) ; ({P}) (open/closed/shut) ; ({P}) (khula/khuli/band) hai (kya/na) ; kya ({P}) * (khula/khuli/band) hai ; check [the] ({P}) ; ({P}) check karo
> #body.charge_flap.get
did i (close/shut/leave) [the] ({C}) * ; is [the] ({C}) (open/closed/shut) ; ({C}) (open/closed/shut) ; ({C}) (khula/khuli/band) hai (kya/na) ; kya ({C}) * (khula/khuli/band) hai ; check [the] ({C}) ; ({C}) check karo
> open the bonnet
hood (kholo/khol do/khol dena/open karo/khulwao) ; (bonnet/hood) (uthao/utha do)
> close the bonnet
hood (band karo/band kar do/band kar dena/close karo)
> open the glovebox
(dashboard/dash) (ka/wala) (dibba/box/khana) (kholo/khol do/khol dena/open karo) ; saamne wala dibba (kholo/khol do)
> close the glovebox
(dashboard/dash) (ka/wala) (dibba/box/khana) (band karo/band kar do/band kar dena/close karo) ; saamne wala dibba (band karo/band kar do)
> unfold the mirrors
(fold/open/swing) [the] [side] mirrors (out/back out/open) ; fold out [the] [side] mirrors ; mirrors out ; (side/) (mirror/mirrors/sheeshe) bahar (nikalo/karo/kar do/kholo)
> are the mirrors folded
(mirror/mirrors/side mirror/side mirrors) (mude/band/fold/khule/folded/mude hue) * (hai/hain) (kya/na) ; kya (mirror/mirrors/side mirror) * (mude/band/fold/khule/folded) * ; are [the/my] [side] mirrors (folded/in/out/open/closed)
> wipe the glass once
* (quick/single/one) wipe * ; wipe [the] (glass/windscreen/windshield) (once/one time/quickly) ; ek baar (sheesha/glass/wiper) (saaf karo/saaf kar do/chalao/chala do/ponchho/maaro) ; (wiper/sheesha) ek baar *
> turn on car wash mode
* (going/heading/off) (to/into/through) [the/a] car wash ; (get/prepare/make) [the/my] [car] (ready/car) for [the/a] (car wash/wash/washing) ; get ready for [the/a] (car wash/wash) ; (gaadi/car) (dhulwane/dhone/dhulane/dhulne/dhulvane) * ; (gaadi/car) dhul (rahi/rahe) * ; car wash ke liye (ready/taiyaar) * ; (gaadi/car) ko (wash/dhulai) ke liye * ; (gaadi/car) ki dhulai *
> turn off car wash mode
(exit/leave/end/stop/finish) [the] car wash [mode] ; [the] car wash is (done/over/finished) ; car wash (done/over/finished) ; (gaadi/car) dhul (gayi/chuki) * ; (dhulai/car wash) (ho gaya/ho gayi/khatam) *
> find my car
where (did i park/is my car/is the car/have i parked) * ; i can't find my car ; i (lost/forgot) * (car/parked) ; (gaadi/car) [kahin] (nahi mil rahi/nahi dikh rahi/nazar nahi aa rahi/dhundho/kahan hai/kahan khadi hai) * ; (gaadi/car) ki light (chamkao/jalao/blink karo) * (nahi mil rahi/mil nahi rahi/dhundh*/dikh*) ; * (gaadi/car) kahan (park ki/khadi ki) *
> turn off the {L}
no [more] {L=(parking lights/parking light/high beam/high beams/full beam/main beam/front fog lights/front fog light/front fogs/rear fog light/rear fog lights/rear fogs/hazard lights/hazards/mood light/mood lighting/ambient light/ambient lighting/mirror heating/recirculation/cabin light/headlights)} [please/now/needed]
> turn off the high beam
no [more] (full/main) (beam/beams) ; full beam (off/band) * 
> turn on automatic high beam
let [the] high (beam/beams) * (itself/themselves/automatically/own) ; high beam (apne aap/khud/automatic) * ; (automatic/auto) high (beam/beams) [please/on]
> turn off the hazard lights
(no more/stop [the]/enough) (flashers/flashing/blinkers) ; (charo/chaaro) (blinker/blinkers/indicator/batti) (band karo/band kar do/off karo) ; parking (wale/wali) * (blinker/blinkers/light) (band karo/band kar do/off karo)
> turn on the hazard lights
[parking wale] (charo/chaaro) (blinker/blinkers/indicator/indicators/batti) (chalu karo/chala do/on karo/jala do/jalao/chalao/chalu kar do)
> turn on the right indicator
(indicate/signal) right ; [turning] right (indicator/blinker/signal) * ; (right/daayin/daayan/daayi) * (indicator/blinker/signal) (on/chalu/do/chala/laga/jala/chalao/lagao) * ; (right/daayin/daayi) * mud * (indicator/blinker/signal) *
> turn on the left indicator
(indicate/signal) left ; [turning] left (indicator/blinker/signal) * ; (left/baayin/baayan/baayi) * (indicator/blinker/signal) (on/chalu/do/chala/laga/jala/chalao/lagao) * ; (left/baayin/baayi) * mud * (indicator/blinker/signal) *
> #light.turn_signal.off
switch off [the] signal ; (indicator/blinker/signal) (hatao/hata do) ; (indicator/indicators/blinker/turn signal/turn signals/signal) (off/band) [*] ; (cancel/stop/switch off/turn off/kill) [the/my] (indicator/indicators/blinker/turn signal/turn signals) ; * mud (gaye/gaya/gayi/liya) * (indicator/blinker/signal) * (band/off) * ; no [more] (indicator/blinker/turn signal) ; i've turned * (indicator/blinker/signal) off
> turn on follow me home lights
(keep/leave) [the] lights on (when/after/while) i (get out/leave/go/walk) * ; (way/follow me) home (light/lights) [on/please/lagao/laga do/on karo/chalu karo/chala do/chalao] ; light my way * ; (utarne/jaane/nikalne) ke baad * (light/lights/batti) * (jalti/jali/on/chalu) * ; * ghar (tak/jaane) * light *
> turn off follow me home lights
no lights (when/after) i (get out/leave/go) * ; (don't/do not) (keep/leave) [the] lights on (when/after) i * ; (way/follow me) home (light/lights) (off/band karo/band kar do/off karo/hatao/nahi chahiye) ; (utarne/jaane/nikalne) ke baad * (light/lights/batti) * (band/mat/off/nahi) *
> stop the light show
(enough/stop/end/no more) * show * ; [bas karo/bas] [light] show (band karo/band kar do/khatam karo/khatam kar do/roko/rok do/off karo/hatao) ; bas karo show *
> turn on the cabin light
* light on inside ; (put/turn/switch) * light on inside ; andar [ki/wali] (light/batti) (jalao/jala do/on karo/chalu karo/chala do) * ; * andar (ki/wali) (light/batti) (jalao/jala do/on karo) ; i can't (find/see) * light *
> set the ocean theme
(samundar/samandar/sagar/ocean/sea) (wali/wala/ki/theme/jaisi) (light/theme/mood) *
> set the sunset theme
(light/mood light) ki sunset theme * ; sunset (wali/wala/ki/theme) (light/theme/lagao/laga do/mood) * ; (dhalte suraj/shaam) (wali/ki/jaisi) light * ; (light/mood) * sunset *
> set the relaxing theme
(aaram/sukoon/relax/relaxing) (wali/wala/ki/theme) (light/theme/mood) * ; (something/a) (relaxing/calm) light *
> how healthy is the battery
is [my/the] battery (still) (good/healthy/okay/ok/fine/weak) ; (battery) (theek/sahi/acchi/kharab/kamzor/weak) * (hai/hui/gayi) [kya/na] ; battery ki (health/sehat/haalat) * ; battery (kamzor/kharab/purani) to nahi *
> how far can I drive
how long will (this/the) (petrol/fuel/tank/charge/battery) last ; [aur] kitne (kilometre/kilometer/km) [aur] (chalegi/jayegi/jaa sakte/chal sakti/chal sakte/nikalegi/chal jayegi) * ; [aur] kitna (door/dur) [aur] (jaa/ja) * ; [is/itne] (petrol/charge/battery/tel) mein kitna (chalegi/jayegi/door) * 
> what fuel does this car use
[isme/gaadi mein] (petrol) (daalun/dalu/daalu/dalwaun) ya (diesel/dizal/dijal) ; does it (take/need/use/run on) * ; (which/what) (octane/fuel/petrol) (does/should/do/is) * ; can i (fill/use) (e20/e10/diesel/premium) * ; (e20/e10/diesel/premium) (chalega/chalta hai/daal sakte hai/dal sakta hoon) * ; [isme/gaadi mein] petrol (daalun/dalu/dalwaun/hai) ya diesel * ; kaun sa (petrol/fuel/tel/indhan) (bharwaun/daalun/dalwaun/dalega/lagta hai/chalega/bharna hai/daalna hai) * ; isme (kaun sa/kya) (petrol/fuel/tel) *
> what is the mileage
[what is the] fuel (economy/consumption/average) [please/of this car] ; (1/ek) litre mein kitna * ; (average/mileage/maileg) (kya/kitna/kitni/batao) * ; kitna (average/mileage) *
> #ice.fuel_used.get
fuel used * ; how much (petrol/fuel) (did/have/has) * (trip/drive/journey/used/use/take/burn*) * ; (litres/liters) used * ; (is/iss) (trip/safar) mein kitna (petrol/tel/fuel) * ; [ab tak/aaj] [kitna/kitne] [litre] (kitna/petrol/tel/fuel) (jala/laga/kharch/use hua/jal gaya/piya) * ; ab tak kitna (petrol/tel/fuel/eendhan) * ; kitne litre (petrol/tel/fuel) (kharch/laga/jala/gaya) *
> petrol is {n} rupees a litre
[aaj] petrol {n} (ka/ke) * ; (set/make/change) [the] (petrol/fuel) (price/rate) [to/at] {n} [rupees] ; (petrol/tel) ka (rate/daam/bhav/price) [hai] {n} * ; [aaj] petrol {n} (rupees/rupaye/rupay) * ; (petrol/fuel) (price/rate) [is] {n} * ; (petrol/fuel) is [now] {n} *
> electricity is {n} rupees a unit
(set/make/change) [the] (electricity/power/unit/charging) (price/rate/cost) [to/at] {n} [rupees] ; bijli ka (rate/daam/bhav/price) [hai] {n} * ; (ek/1) unit {n} (rupees/rupaye/rupay) * ; [hamare/mere] [yahan] bijli {n} (rupees/rupaye) * ; (electricity/power) is {n} *
> find a petrol pump
where can i (fill up/refuel/get petrol/get fuel/tank up) * ; i need to (fill up/refuel) * ; (petrol/tel) (bharwana/dalwana/bharana) hai *
> what is the battery temperature
is [the] battery (overheating/too hot/hot/warm/cold) ; battery (garam/zyada garam/thandi) * (hai/rahi) * (kya/na) ; battery ka (temperature/taapmaan) (kitna/kya/batao/bata do/hai/check) * ; kya battery * garam *
> how fast is it charging
how many (kilowatts/kw) * (charg*/getting/coming/going/taking) * ; is it charging (fast/slow/quickly) ; (kitne/kitni) (kilowatt/kw/speed) * charg* * ; charging (kitni tez/ki speed/kitne kilowatt) * ; kitni tez charge *
> when will charging finish
(charge/full) hone mein (kitna/kitni) (time/samay/der) * ; how long (until/till/before) * (charged/full/done) ; how much longer * charg* ; when (is/will) it * (charged/full/done) ; (charge/full) hone mein kitn* * ; [aur] kitni der * charg* * ; kab tak charge * ; kitni der mein (full/charge) *
> start charging
charge [the/my] (car/battery) [now] ; (gaadi/car/battery) [ko] charge (karo/kar do/karna shuru karo) ; charge (karo/kar do)
> charge to 100 percent
charge [it/the car/the battery] (all the way/fully/completely/to full/to the top) * ; (full/complete) charge [please/karo/kar do/kar dena] ; * battery (completely/totally/fully) full * ; (poori/puri/full) (battery/gaadi) charge * ; (battery/gaadi) (poori/puri/full) charge * ; sau (percent/pratishat) * charge *
> start charging at {n} {b}
(schedule/plan/start) [the] charging (for/at) {n} {b=(am/pm)} ; charging (timer/ka timer) * raat {n} baje * {b=(ka/lagao/set/laga/karo/do)} *
> cancel the charging timer
no [more] (scheduled charging/charging timer/charging schedule) ; (charging/charge) (schedule/timer/ka time/ka timer/ka schedule) (cancel/hatao/hata do/band/off/khatam/delete) * ; (cancel/remove/delete/clear) * charging (time/timer/schedule)
> have the car ready by {n} {b}
(i'm/i am/we're/we are/i will be/i'll be) (leaving/going/heading out/off) [tomorrow/today] at {n} {b=(am/pm)} [tomorrow/today] ; [main/hum] (shaam/evening) {n} baje * {b=(nikal*/nikl*/jaun*/jaa*/ready/taiyaar)} * ; be ready by {n} [this/in the] {b=(evening/morning)} ; (i'm/we're) leaving at {n} in the {b=(morning/evening)}
> set the charging current to {n} ampere
(limit/set/keep) [the] (charging/charge) * {n} (amps/amp/ampere/amperes) ; * {n} (amps/amp/ampere/amperes) se (zyada/jyada/upar) (mat/na) * ; (only/just/don't) (draw/pull/use) * {n} (amps/amp/ampere/amperes) ; * {n} (amps/amp/ampere/amperes) (pe/par/se) (charge/charging/zyada/jyada) * ; charging (current/) * {n} (amps/amp/ampere/amperes) * ; (raise/lower/increase/reduce) [the] charging * {n} (amps/amp/ampere/amperes)
> set the charging current to 16 amps
(full/max/maximum/highest) charging current * ; charging current (full/max/maximum/highest/sabse zyada/poora) * ; (poore/full) current (pe/par/se) charge *
> set the charging current to 6 amps
(lowest/minimum/min) charging current * ; charging current (sabse kam/minimum/min/lowest) *
> turn on battery preconditioning
(warm/warm up/heat/preheat) [the/my] battery * ; battery (ko) (garam/warm) (karo/kar do/karna shuru karo) * ; * battery garam (karo/kar do) * ; battery (garam/warm) (karo/kar do) *
> turn off battery preconditioning
(no/no more/stop) (battery/) (warming/heating/preheating) [the] [battery] ; battery (garam/warm) (karna band/mat) * ; battery (warming/heating) (off/band/stop) *
> set energy recovery to low
({R}) [ko] (low/kam/halka/halki/weak/thoda kam/minimum) *
> set energy recovery to standard
({R}) [ko] (normal/standard/medium/beech) *
> turn on one pedal driving
({R}) [ko] (high/full/max/maximum/strong/zyada/tez) * ; * brake when i lift * ; * (slow down/brake) * lift my foot * ; (pair/paanv) (uthate/hatate/uthane/hatane) * (ruk*/brake/slow/dheem*) * ; (ek/one/1) pedal (se/wala/mode) *
> turn on the power outlet
(gaadi/car) (ka/wala) (socket/plug/power outlet) (chalu/on/chalao/chala do/lagao) * ; * (power outlet/socket) (chalao/chala do/chalu karo/on karo/chalu kar do) ; (turn/switch/put) on [the] socket ; i want to (plug in/charge) my laptop * ; laptop (charge karna/chalana) hai *
> turn off the power outlet
(turn/switch) off [the] (socket/plug) ; (gaadi/car) (ka/wala) (socket/plug/power outlet) (band/off) * ; (socket/power outlet) (band/off) *
> unlock the charging cable
let go of [the] [charging] cable ; * (take/pull/get) [the] [charging] cable out * ; (release/free/unlock) [the] [charging] (cable/plug/connector) ; [charging] cable (chhod do/chhodo/unlock karo/unlock kar do/khol do/kholo/azad karo) ; [charging] [ki/wali] cable (nikalni/nikalna/nikaalni/hatani) hai [unlock karo/kholo/khol do/chhodo/chhod do/unlock kar do] ; [charging] cable nikal*
> lock the charging cable
[charging] cable (lock karo/lock kar do/lock kar dena/pakad ke rakho/pakdo) ; * cable (na/mat/nahi) * (nikal*/khich*/churaye) * ; (nobody/no one) * cable *
> how much will charging cost
how much will i pay * charg* ; * (charging/charge) (kitne ki/kitne ka/ka kitna/ka kharcha/mein kitne paise/mein kitna paisa/mein kitna kharcha) * ; kitne (paise/rupaye) * charg* * ; charge (karne/hone) mein kitne (paise/rupaye) * ; what (does/will) (it/charging) cost * charge
> will the battery last until {x}
can i (make it/get) to {x} ; do i have enough (charge/battery/range) (to reach/for/to get to) {x} ; will (i/we) (make it to/reach) {x} ; {x} jaane ke liye (battery/charge) (kaafi/bas/enough) * ; kya bina charge kiye {x} (pahunch/ja/chale) * ; bina charge kiye {x} (pahunch/ja/chale) * ; (battery/charge) {x} tak (chalegi/pahuncha degi/kaafi) *
> find a charging station
(charger/charging station/charging point) (kahan/kidhar) [milega/hai] * ; where (is/can i find/'s) [the/a/the nearest] (charger/charging point) *
> what should the tyre pressure be
what (is/'s) [the] (right/correct/recommended/proper/ideal) * (tyre/tire/air) pressure * ; (right/correct/recommended/proper/ideal) * pressure * (tyre/tyres/tires) ; what should [the/my] (tyre/tire) pressure * ; how much air * (tyre/tyres/tires) ; (tyre/tyres) mein (kitni hawa/hawa kitni) (bharwa*/daal*/dalwa*/honi/bharu*/rakh*/chahiye/bharni) * ; (sahi/theek) (tyre pressure/hawa) (kya/kitni/kitna) * ; (tyre/tyres) * pressure (kitna/kitne) (rakh*/hona/chahiye) * ; (tyre/tyres) ka sahi *
> how fast am I going
(kitni/kitna) tez (chal/ja) (rahe/raha/rahi) (hain/hai/hoon) ; (hamari/meri/gaadi ki/abhi) speed (kya/kitni) hai ; kitni speed (pe/par/se/hai) *
> #status.odometer.get
how many (km/kilometres/kilometers/miles) * (clock/odometer/car/done/run) * ; * total (kitne/kitna/kitni) * chal* * ; (gaadi/car) total (kitni/kitna/kitne) * ; * (kitne/kitna) * total * chal* * ; [ab tak] total kitn* * ; (meter/odometer) (mein/me/ki/pe) * (kitne/kya/kitni/reading) * ; (gaadi/car) [ab tak] kitne (km/kilometre) (chali/chal chuki) * ; odometer *
> trip summary
(is/iss) (trip/safar) mein [hum] kitn* (chale/chala/chali/ghume) ; (safar/trip/drive) ka (hisaab/hisab/haal/byora) * ; (is/aaj) (trip/safar) mein kitna (chale/chala/chali) * ; (is/aaj) (trip/safar) (mein/ka) [kya] (hua/summary) *
> how long have I been driving
since when * driving ; how (many hours/much time/long) * (driven/driving/behind the wheel/on the road) * ; time since * (break/stop) ; kab se (chal/chala/drive) * ; (kitne/kitni) (ghante/der/time) (ho gaye/ho gayi/ho gaya/se) * (chala*/drive/chal) * ; (kitni der/kitne ghante) se * (chal*/drive) *
> when is the next service
when * (take/bring) (it/the car/my car) * (workshop/garage/service) * ; (service/servicing) mein (kitne/kitna) * (baaki/bacha/bache/rahe) * ; (service/servicing) kab (karwani/karani/karwana/karna/karni/hai/honi/hogi) * ; when (do/should) i * (workshop/garage/service) ; [gaadi ki/agli/next] (service/servicing) (kab/kitne) * ; (service/servicing) (mein/ke liye/ko) (kitne/kitna) (kilometre/km/din/time) * ; how long * (service) ; kab (service/servicing) *
> is everything okay with the car
(do/run/give it/make) * (full check/check up/checkup/health check) * ; * (full/complete/whole/health) check * car ; check (everything/the whole car/the car/my car) ; (poori/puri) (gaadi/car) (check/dekho/jaanch) * ; (gaadi/car) (theek/sahi) * hai (kya/na) ; (gaadi/car) mein (koi/sab) (problem/dikkat/gadbad/theek) *
> how is the 12 volt battery
* (starter/12 volt/12v/small) battery * ; (choti/chhoti/12 volt/12v/starter) (wali/) battery *
> open the car manual
(open/show) [me] [the] (user/owner's/owners/car/) (manual/handbook/guide) * ; (manual/handbook/user manual/car manual) (kholo/khol do/dikhao/open karo/dikha do) ; (gaadi/car) ki (kitaab/book/manual) (dikhao/kholo/khol do/dikha do)
> how do I change a flat tyre
(steps/how) [do i/to] * (change/replace/fix/swap) * (wheel/tyre/tire) ; (steps/how) * (puncture/flat) * ; * (tyre/tire) (puncture/punchar/flat) (ho gaya/hai/ho jaye) * ; (stepney/spare/spare tyre/spare wheel) kaise * ; (tyre/tire) kaise (badal*/change) * ; i (have/got) a (flat/puncture) *
> #status.battery_light.get
* (battery) (light/symbol/icon/sign/warning/lamp) * (on/mean*/is it/what/dash/icon/symbol/why) * ; * red battery * ; * (laal/red) battery * ; * battery (wali/ki/ka/waali) (laal/red) * ; * battery ka (laal/red) * ; what * battery (symbol/icon/sign/light) *
> how much luggage fits in the boot
will * (suitcase/suitcases/bags/luggage) fit * ; how (big/large) is [the] (boot/trunk) ; (boot/trunk) (space/size/capacity) * ; (boot/dikki/trunk) (space) (kitna/kitni) * ; (boot/dikki/trunk) (kitni/kitna) (badi/bada/badhi) * ; (boot/dikki/trunk) mein kitna (saamaan/samaan/luggage) * ; * (suitcase/suitcases/bag/bags) [*] (aa/fit/aayenge/samayenge) * (jayenge/jayega/honge/sakte/kya) *
> how do I charge at home
* (charge/charging/plug) * (at home/in my house/at my house/at my place) * ; home charging * ; ghar (pe/par/mein/ke) * (charge/charging) * (kya/tarika/tareeka/hoti/karun/karu/kaise/sakte/sakta/hogi/karein/kare) * ; ghar ke socket se *
> how do I refuel
(steps/how) * (refuel/fill up/fill petrol/fill the tank) * ; (tanki/petrol) kaise (bhar*/daal*/dal*) * ; (petrol/tanki) (bharne/dalne) ka (tarika/tareeka) *
> previous song
(pehle/pehla/pahle) wala (gaana/gana/song) * ; (pehle/pichhla/pichhle/pichla) (wala/wale/) (gaana/gana/song) (chalao/chala do/lagao/laga do/bajao/baja do) ; (go back to/play) the (last/previous) (song/track/one)
> shuffle the songs
(gaane/gane/songs) (mix/shuffle/random) (karke/kar ke/kar/) (chalao/bajao/lagao/chala do/karo/) ; * (random order/shuffle/mixed up) * ; random (play/gaane/gaana/songs/music/gana) * ; (gaane/songs) (mix/random/shuffle/mila) * ; mix (up the/karke) (songs/gaane) *
> repeat this song
(yahi/yehi/ye/yeh) (gaana/gana/song) baar baar * ; * (again and again/on repeat/on loop/over and over) ; keep (repeating/playing) this * ; (yahi/yehi/ye/yeh/is) (gaana/gana/song/gaane) * (baar baar/bar bar/repeat/loop/dobara dobara) * ; (baar baar/repeat) (yahi/yehi) *
> play {x}
mujhe {x} (sunna hai/sunao/suna do/sunni hai) ; put on {x=(tum hi ho)}
> play a podcast
put on a podcast ; (koi/ek) podcast (chalao/lagao/suna*/chala do/laga do) ; (i want to listen to/i feel like) a podcast
> play the album {x}
album {x} (please/chalao/lagao/bajao/chala do/laga do) ; {x} album (please/chalao/lagao/bajao/chala do/laga do/sunao) ; mujhe {x} album sunna hai ; put on [the] album {x}
> play the {x} playlist
[mujhe/meri/apni/the/i want the/put on the/my] {x} [wali/wala] (playlist/play list) (please/chalao/lagao/bajao/chala do/laga do/shuru karo/sunao/sunni hai) ; (i want/put on) [the/my] {x} playlist ; {x} [wali/wala] (playlist/list) (please/chalao/lagao/bajao/shuru karo/chala do/laga do)
> play {x} on YouTube
youtube (pe/par/se/mein) {x} (chalao/lagao/bajao/chala do/laga do/baja do/suna do/sunao) ; youtube (kholo/khol ke/khol kar/open karo) [aur] {x} (chalao/lagao/bajao/chala do/laga do/baja do) ; {x} youtube (pe/par/se) (chalao/lagao/bajao/chala do/laga do/baja do/suna do/sunao) ; youtube play {x}
> search YouTube for {x}
youtube (kholo/khol ke/khol kar/open karo) [aur] {x} (dhoondo/dhundho/dhoondho/dikhao/search karo/khojo/dekho) ; youtube (pe/par/mein) {x} (dhoondo/dhundho/dhoondho/dikhao/search karo/khojo) ; put {x} on from youtube ; (find/show/look up) [me] {x} on youtube ; youtube {x}
> set the volume to {n} percent
(volume/awaaz/awaz/sound) [ko] {n} [percent/pratishat] [pe/par] (karo/rakho/kar do/set karo/rakh do/le jao)
> set the screen brightness to {n} percent
(screen/display) [ki] (brightness/chamak/roshni) [ko] {n} [percent/pratishat] [pe/par] (karo/rakho/kar do/set karo/rakh do)
> make the screen brighter
[the] (screen/display) * (too/very/so) (dark/dim) ; (screen/display) (bahut/zyada/kaafi) (dark/dim/kaali/kali/dheemi/andheri) * ; * (screen/display) * nahi dikh * ; i can't see [the] (screen/display) * ; (screen/display) (ko/) (bright/tez/chamakdar) (karo/kar do) * 
> dim the screen
* (screen/display) * (hurts/hurting/blinding/glaring) * ; [the] (screen/display) * (too/very/so) bright * ; (screen/display) (bahut/zyada/kaafi/itni) (tez/bright/chamak*) * ; (aankhon/aankh/aankhen) * (chubh*/dard/screen) * ; * dim the (screen/display)
> open the FM radio
i want to (listen to/hear) [the/some] radio ; (radio/fm) sunna hai ; mujhe (radio/fm) sunna hai ; (radio/fm) (suna do/sunao/laga do/lagao)
> tune to {n} FM
put on {n} ; {n} (lagao/laga do/fm lagao/chalao/pe lagao/sunao) ; tune (in to/to/in) {n}
> play Radio Mirchi
* radio mirchi *
> when will we arrive
how much (longer/more time/further) * ; [aur] kitni der (hai/lagegi/baaki hai/bachi hai) * ; (are we/when) * (there yet/get there) ; kab (pahunchenge/pahuchenge/tak pahunchenge) * ; (kitna time/kitna samay) (baaki/bacha/aur lagega) * ; aur kitna (time/samay/door) *
> how far is {x}
how (many kilometres/many kilometers/many km/far) * (to/is) {x} ; how long * (to get to/to/take to/reach) {x=(_)} ; is {x} far * ; {x} [yahan/yahaan] [se] (kitni/kitna/kitne) (door/dur/km/kilometre/kilometer) * ; {x} jaane mein kitna * ; {x} ki (doori/duri) (batao/bata do/kitni hai/kya hai/kitni) * ; {x} kitni door * ; how long does it take to {x}
> find parking nearby
where can i (park/leave the car) * ; parking (kahan/kidhar) * ; [gaadi/car] kahan park *  ; (gaadi/car) (kahan/kidhar) (lagaun/khadi/park/lagau) * ; (find/need/looking for) * (parking/park) [spot/space/place] *
> find a service centre
take me to * service (station/center/centre) ; * service (center/centre/station) (kahan/batao/dhoondo/dhundho/dikhao/chalo/le chalo/kidhar/chahiye) * ; (where/find/nearest) * service (center/centre/station) * ; (mechanic/workshop/garage) (kahan/chahiye/batao/dhoondo/le chalo) *
> call {n}
(dial/milao) {n} ; {n} (milao/mila do/dial karo/lagao/pe call karo/par call karo/ko call karo/pe phone karo/par phone karo) ; [ye/yeh/is] number (milao/mila do/dial karo/lagao) {n} ; (dial/ring) {n}
> call back
jiska (call/phone) aaya tha * ; * jis* (call/phone) aaya tha * (call/phone) * ; (call/ring) * back ; (wapas/dobara) (call/phone) (karo/lagao/kar do) ; * (wapas/back) (call/phone) (karo/lagao/kar do)
> show recent calls
(kiska/kisne/kis ka) (call/phone) * ; kis* (call/phone) aaya * ; call (history/log/list/record) * ; (purane/pichhle/recent) (call/calls) * ; who (called/rang/phoned) * ; show * (call history/calls)
> reject the call
don't (answer/pick up/take) (it/that/the call/this) ; (mat/na) uthao ; (phone/call) (mat/na) uthao ; (call/phone) kaat do ; not now [hang up]
> hang up
(phone/call) (rakh do/rakho/rakh dena/kaato/kaat do/band karo/khatam karo) ; (baat/call) khatam * 
> read my messages
what did (they/he/she) (write/say/send/text) ; (read/show) * (message/messages/text/texts) * ; (kya/koi) (likha/message/msg) (hai/aaya hai) * ; (message/messages) (padho/padh do/suna do/sunao/padh ke sunao) *
> send a message to {x} saying {y}
{x} (ko) (bata do/bol do/bolo/batao/likho/likh do/keh do) ki {y} ; {x} ko message (karo/bhejo/kar do/bhej do) ki {y}
> send a WhatsApp to {x} saying {y}
{x} ko whatsapp (pe/par/) (bolo/bata do/batao/bol do/likho/likh do/karo/kar do/bhejo) [ki] {y} ; (whatsapp) {x} that {y}
> share my location with {x} || {x} को मेरी लोकेशन भेजो
(tell/let) {x} [see/know] where i am ; {x} (ke saath/ko) [meri] [live] (location/position) (share/bhej*/send) * ; meri location {x} (ko/ke saath) (bhej*/share/send) * ; (send/share) {x} my location ; {x} ko (batao/bata do) * (main kahan/kahan hoon) *
> emergency SOS
sos ; (es/s) o s ; sos (karo/lagao/call/chalu karo/dabao) ; (bachao/help me) * sos
> show my notes
* (my/the/meri/mere/apne/saare) (notes/note) (please/dikhao/padho/kholo/padh do/dikha do/batao/sunao/suna do) ; (show/open/see/read/let me see) [me] [my/the] notes ; what did i (note/write) * ; (maine/mene) kya (note/likha) * ; notes (kholo/dikhao/padho/dikha do/khol do)
> remind me in {n} minutes to {x}
{n} minutes from now [tell/remind] [me] to {x} ; mujhe {n} (minute/minutes) baad {x} (ko/ke liye) (bolna/bol dena/kehna/keh dena/batana/bata dena/yaad dilana/yaad dila dena) ; mujhe {n} (minute/minutes/min) (baad/mein) {x} (ko/ke liye) (bolna/batana/bol dena/bata dena/kehna/yaad dilana) ; {n} (minute/minutes/min) (baad/mein) mujhe {x} (ko/ke liye) (bolna/batana/bol dena/bata dena/kehna)
> wake me up at {n} am
[set/put/i need] [an] alarm [for/at] {n} [am/in the morning] ; * get up at {n} [am/in the morning] * ; [mujhe] [kal] subah {n} baje (ka/ke) alarm * ; [mujhe] [kal] subah {n} baje [alarm/mujhe] (jaga*/utha*/uthna*/lagao/laga do/set karo) * ; kal subah {n} baje alarm *
> wake me up in {n} minutes
[mujhe] {n} (minute/minutes/min) (baad/mein) [mujhe] (jaga*/utha*) * ; wake me * in {n} minutes
> wake me up in half an hour
[mujhe] aadhe (ghante/ghanta) (baad/mein) [mujhe] (jaga*/utha*) *
> open WhatsApp
show me whatsapp ; whatsapp (chalu karo/chalu kar do/kholna/chala do/shuru karo/lagao) ; whatsapp (kholo/khol do/khol dena/open karo/open kar do/dikhao/chalao)
> search the web for {x}
(web/internet/google) search (for) {x} ; (google/web search) {x} ; (google/search) karo {x} ; (look up/search) {x} (online/on the web/on the internet/on google)
> open settings
(setting/settings) (mein jao/mein chalo/kholo/khol do/dikhao/open karo) ; go to settings ; take me to settings
> wake me up in half an hour
(half hour/half an hour) (nap/sleep/rest) ; [a] nap for half an hour
> I am awake
(i have/i've/i) (woken up/woke up/got up/am up) * ; (main/mai) (uth/jaag) (gaya/gayi) * ; neend (khul/poori ho) * 
> open it a bit more
[a] (bit/little) (further/lower) [down] ; thoda aur (neeche/kholo/khol do/khulega)
> close it
ab (band/bandh) (karo/kar do/kar dena)
> let's go
chale* ; (chalo/chaliye) [ab] (chale*/chalte/nikalte/nikal*/nikla jaye/nikla jae) [hai/hain] ; chalte (hai/hain) [chalo] ; (hum/main/sab) (ready/taiyaar) (hai/hain/hoon) * chal* ; (i'm/we're/all) (ready/set) [let's/to] * go ; off we go
> we are leaving
[ok/okay/alright/bye/well] (goodbye/good bye/bye bye/see you later/see you) [gem/car/now] ; [bye/accha/theek hai/ok/chalo] [ab] (main/hum/) [ab] (chalta/chalti/chalte/nikalta/nikalte) (hoon/hai/hain) [bye] ; bye * (utar/ja/nikal) * ; * (hum/main) (utar/ja/nikal) rah* (hai/hain/hoon) * [bye]
> who am I
do you (know/recognise/recognize/remember) (who i am/me) ; (who's/who is) driving * ; tell me who i am ; [kya] (tum/aap) mujhe (jaant*/pehchaan*) * ; kaun (chala/drive kar) raha * ; (gaadi/car) kaun (chala/drive) * ; main kaun hoon * ; mera naam (kya/batao) *
> switch to {x}'s profile
{x} ki (setting/settings/profile) (karo/kar do/lagao/laga do/chalu karo)
> save my voice
(record/learn/save/remember/recognise/recognize) my voice * ; i want you to (know/learn/remember/recognise) my voice ; meri (awaaz/awaz/voice) (record/pehchan*/pahchan*/save/seekh*/yaad) * 
> what can you do
(main/hum) (tumse/aapse) kya [kya] (pooch/puch/pucch/bol/kar/keh) * ; what (can/should) i (ask/say/tell) * ; (tum/aap) kya kya * ; help * (say/ask) *
> say that again
[sorry] [i] (didn't/did not/couldn't) (hear/catch/get) (you/that/it) ; (phir se/dobara/fir se/ek baar aur) (bolo/batao/kaho/bol do/boliye) ; kya (kaha/bola) [tumne/aapne] ; (samajh/sunai) nahi (aaya/diya) * ; pardon [me]
> undo that
take that back ; (wapas/pehle jaisa) (karo/kar do) ; undo ; (ulta/vapas) kar do ; put it back [how it was]
> and the passenger one too
(passenger/passenger side/passenger wali/bagal wali) bhi (kholo/khol do/karo/kar do/open karo)
> turn off the AC in {n} minutes
let [the] ac run * {n} [more] minutes * off ; {n} (minute/minutes) (baad/mein) ac (band/off) * ; ac {n} (minute/minutes) (baad/mein) (band/off) *
> speak in English
* (english/angrezi) (mein/me) (do/bolo/baat karo/batao/jawab do/jawab) * ; (english/angrezi) (aati/bolte/bol sakti/samajhti) * ; (can/do) you (speak/know/understand) english
> speak in Hindi
* (hindi) (mein/me) (do/bolo/baat karo/batao/jawab do/jawab) * ; (hindi) (aati/bolte/bol sakti/samajhti) * ; (can/do) you (speak/know/understand) hindi
> #ui.voice.louder
[your/gem's] voice * (too low/too quiet/low/quiet) ; (speak/talk) (up/louder) * ; [thoda] (zor/jor) se bolo * ; (ooncha/uncha/oonchi) bolo * ; (tumhari/aapki/teri/gem ki) (awaaz/awaz) * (nahi aa rahi/kam hai/dheemi hai/badhao/tez karo) * ; i can (hardly/barely) hear you ; i can't hear you * ; (tez/zyada tez) awaaz mein bolo
> #ui.voice.quieter
(speak/talk) (quietly/softer/more quietly) * ; (tumhari/aapki/gem ki) (awaaz/awaz) * (kam karo/dheemi karo/zyada hai) ; [thoda] dheemi awaaz mein bolo ; you're too loud * ; [your/gem's] voice * too loud
> #ui.voice.slower
(speak/talk) (slower/slowly/more slowly/a bit slower) * ; (you/you're) * (speak/talk/talking/speaking) * (too/so) fast ; slow down when you * ; [thoda/please/zara] (dheere/dheeme/aaram se/dheere dheere/aaram aaram se) (bolo/boliye/baat karo/bola karo) * ; (tum/aap) [bahut/itna/itni] [zyada] tez (bolti/bolte/bol) * ; (bahut/itna) tez bol* * ; itni (tez/jaldi) mat bolo ; jaldi (mat/na) bolo ; (speak/talk) slow
> #ui.voice.faster
(speak/talk) (faster/quicker/more quickly/a bit faster) * ; (you/you're) * (speak/talk/talking/speaking) * (too/so) slow ; [thoda/please/zara] (jaldi/jaldi jaldi/tezi se) (bolo/boliye/baat karo/bola karo) * ; (tum/aap) [bahut/itna] (dheere/dheera) (bolti/bolte/bol) *
> #ui.voice.normal
(speak/talk) (normally/at normal speed/at a normal speed) * ; normal (speed/tareeke) (mein/se/pe) bolo *
> switch to offline mode
[go/stay/work/switch to/use/be] offline [mode/please/on] * ; (work/run/go) without [the] internet * ; offline (mode/) (lagao/laga do/ho jao/chalu karo/mein jao/pe jao/karo/kar do/pe chalo) * ; (bina/without) internet ke * (kaam/chalo/chal) *
> switch to hybrid mode
[switch/change/set/go] [gem] [to] hybrid [mode] [please/on] ; (gem ko/) hybrid (mode/) (lagao/laga do/mein jao/me jao/pe jao/karo/kar do/chalu karo/on karo/mein karo) * ; gem (ko) hybrid *
> switch to AI mode
[switch/change/set/go] [gem] [to] [full] (ai/a i) [mode] [please/on] ; [full/poora] (ai/a i) (mode/) (lagao/laga do/mein jao/me jao/pe jao/karo/kar do/chalu karo/on karo) * ; gem (ko) (ai/a i) *
> I want to sleep for {n} minutes
(i'll/i will/let me/i'm going to/i want to/i need to) (take/have) a {n} minute (nap/rest/sleep/break)
> how is the air quality
is [the] air (good/clean/okay/fresh/bad) * ; [andar/gaadi mein] [ki] hawa (kaisi/saaf/acchi/theek/gandi) * (hai) *
> keep the climate running
(leave/keep) [the] (climate/ac/climate control) (on/running) * ; (don't/do not) turn [the] (climate/ac) off * (leave/go/out/away/back) ; * (aata/aati/aate/jaa/ja/jata/jaata/bahar/baahar/nikal*/utar*) * (climate/ac) (band mat/off mat/mat band/band na) * ; * (climate/ac) (band mat/off mat/mat band) * (aata/aati/jaa/ja/bahar/baahar/utar*) * ; * (climate/ac) (chalu rakh*/chalta rehne/chalne) * ; * (climate/ac) (chalu/on) (rakhna/rehne dena/rakho/chhod*) *
> turn on the mirror heating
* mirror* * (bhaap/fog*/dhundh*/mist*/steam*) * ; * (fog*/mist*/steam*) * mirror* * ; (heat/warm/warm up) [the] [side] mirrors ; (mirror/mirrors/side mirror) (garam/heating/heat) (karo/on/chalao/chalu/kar do/chala do) *
> turn off the mirror heating
no [more] mirror heating ; (mirror/mirrors/side mirror) (ki/) heating (band/off) * ; stop heating [the] [side] mirrors
> flash the headlights
(light/lights/batti) (chamkao/chamka do/jhapkao/blink karo) ; flash [the/your/my] (lights/light/headlights/beams/high beam) ; [ek baar/do baar] (dipper/dippar/dipar) (do/maaro/maro/de do/dedo/mar do/maar do/chala do/chalao) ; (light/lights/headlight/headlights) (chamkao/chamka do/blink karo/flash karo) ; blink [the] (lights/headlights)
> make the door lights red
(only/just) [the] doors red * 
> how big is the battery
battery (kitne/kitni) (kwh/kilowatt hour/kilowatt/badi) * ; (how big/how large/what size) is [the] battery * ; battery (ki/) (size/capacity) * ; how many (kwh/kilowatt hours) * battery *
> which gear am I in
(park/p/drive/reverse/neutral) mein (hai/hain/hoon) (kya/na) ; kya (gaadi/) * (park/gear) mein hai ; (is it/am i/are we/is the car) in (park/drive/reverse/neutral) ; [gaadi/abhi] (kaun/kis) (sa/se/) gear * ; gear (batao/please) ; (current/tell me) gear ; (gear) (kaun sa/kya/kis) *
> is the parking brake on
(hand brake/handbrake/parking brake) (khicha/khincha/laga/on/lagi/chalu/khich) * (hai) * (kya/na) ; is [the] (hand brake/handbrake/parking brake) (on/up/engaged/pulled) ; (hand brake/handbrake/parking brake) (on/check) * 
> are the airbags okay
* (airbag/airbags) * (problem/fault/okay/ok/fine/working/theek/sahi/kharab/issue/warning) * ; (any/check) * (airbag/airbags) *
> turn off camp mode
(exit/leave/end/stop/no more/turn off/switch off) [the] (camp/camping) [mode] ; (camp/camping) mode (off/band/khatam/hatao) * ; * (done/finished) (sleeping/camping) *
> turn on camp mode
* sleeping in the car * ; * (raat/aaj) * (gaadi/car) mein (soyenge/soenge/sona/so/rahenge/rukenge/soyega/sounga) * ; camping [mode] (please/on/lagao/laga do/karo/chalu karo/) ; (camp/camping) mode * 
> night comfort mode
(set/get/make) * (cosy/cozy/comfortable/ready/up) for (the night/a night drive/night/night driving) ; night [comfort] (mode/drive) (lagao/laga do/on karo/chalu karo/on/please/karo/kar do) ; (raat/night) (wala/wali/ka/ki) (mode/drive/setting/light) (lagao/laga do/karo/on/ke liye) * ; (turn/switch/put) on night mode ; (get/make) * ready for (a night drive/night driving/the night) ; raat (ki/ke) * ke liye (ready/taiyaar) *
> prepare the car for entry
* (baith/aa) (rahe/rahi/raha) * (taiyaar/ready/taiyar/kholo/khol do) * ; * (coming to/getting in/get in) * (ready/car) * ; * get * ready * (get in/coming) ; welcome us [in] ; (hum/main/log) * (baith/aa) rah* (hai/hain/hoon) * (ready/taiyaar/khol*/taiyar) * ; * baithne ke liye * (ready/taiyaar) * 
> show the car
(screen/display) (pe/par) (gaadi/car) dikhao ; (gaadi/car) dikhao ; show me (the/my) car
> #ui.front
(show/let me see) [me] [the] [car] (front/front of car/front of my car/car from front) ; let me see (car/my car) from front ; (front view/view from front/view from the front) * ; (gaadi/car) ka (aage/saamne/front) (ka/wala/) (view/hissa) * ; (gaadi/car) ka agla hissa * ; aage se (gaadi/car) * ; (saamne/aage) (se) (gaadi/car) (dikhao/dikha do) ; (gaadi/car) (saamne/aage) se (dikhao/dikha do) ; (front/saamne ka/aage ka) view *
> #ui.rear
(show/let me see) [me] [the] [car] (back/rear/back of car/back of my car/rear of car/car from behind/car from back) ; let me see (car/my car) from (behind/back) ; (back view/rear view/view from behind/view from back) * ; (gaadi/car) ka (peeche/back/rear) (ka/wala/) (view/hissa) * ; (gaadi/car) ka (pichla/pichhla) hissa * ; (peeche) (se) (gaadi/car) (dikhao/dikha do) ; (gaadi/car) (peeche) se (dikhao/dikha do) ; (rear/back/peeche ka) view *
> stop speaking
bas [bas] [sun liya/samajh gaya/samajh gayi/theek hai/ho gaya] ; bas bas * ; [bas] bolna (band/bandh) * ; (chup/shant) (ho jao/raho/karo/) ; (be quiet/shut up/stop talking/enough talking/quiet/that's enough)
"""
    private val PARTS = mapOf("P" to "fuel flap/fuel lid/fuel cap/fuel door/petrol cap/petrol flap/petrol lid/petrol ka dhakkan/petrol tank ka dhakkan/tanki ka dhakkan/tank ka dhakkan/fuel ka dhakkan/fuel tank",
        "C" to "charge port/charging port/charge flap/charging flap/charging lid/charging ka dhakkan/charge ka dhakkan/charging wala dhakkan/charging door/charge door/charger ka dhakkan",
        "R" to "regen/energy recovery/regenerative braking/regeneration/recuperation")

    /** What belongs to the car is no place, song or person. */
    private val OURS = setOf("kab", "kitni", "kitne", "kitna", "chand", "chaand", "moon", "sun", "suraj", "tare", "stars", "whatsapp", "telegram", "sms", "cng", "सीएनजी", "bijli", "steering", "battery", "seat", "charge", "charging", "petrol", "diesel", "tank", "destination", "manzil", "light", "lights", "ac", "fan", "service", "window", "door", "mode", "temperature", "mirror", "wiper", "chalne", "मंज़िल").map(::sound).toSet()
    /** [needs]: words that have to be there, one out of each list. Few sentences have them, so hardly any pattern is ever made on the car. */
    private class Line(pattern: String, val needs: List<List<String>>, val names: List<String>, val say: String, val no: Boolean, val hindi: String?) {
        val rx by lazy(LazyThreadSafetyMode.PUBLICATION) { kotlin.text.Regex(pattern) }
        fun near(s: String) = needs.all { l -> l.any { it in s } }
    }
    private val lines: List<Line> by lazy {
        var say = ""; val out = ArrayList<Line>()
        for (l in LINES.trim().lines()) if (l.startsWith("> ")) say = l.drop(2).trim() else for (t in whole(l.replace("(is/'s)", "is").replace("is/can i find/'s)", "is/can i find)")).split(" ; ")) if (t.isNotBlank()) out += compile(t.trim(), say)
        out
    }
    /** "It's", "who's", "I'm": two words each. */
    private fun whole(t: String): String = t.replace('’', '\'').replace(IS, "$1 is").replace(Regex("\\b(i)'m\\b", RegexOption.IGNORE_CASE), "$1 am").replace(ASKING, "").replace(Regex("'re\\b"), " are").replace(Regex("'ve\\b"), " have").replace(Regex("'ll\\b"), " will")
    /** "Could you …" is how one asks, not what for. */
    private val ASKING = Regex("^\\s*(?:can|could|would|will) you (?:please |kindly |just )?(?=\\S+ \\S)(?!speak (?:hindi|english)\\b|talk in|understand|do\\b)", RegexOption.IGNORE_CASE)
    private val IS = Regex("\\b(it|who|what|where|how|that|there|here|when|she|he|everyone|everybody|nobody)'s\\b", RegexOption.IGNORE_CASE)
    private val NUMBER = "#?[0-9.]+"
    private fun lit(w: String): String = when { w == "_" -> "\\S+ "; w == "*" -> "(?:\\S+ ){0,8}"; w.endsWith("*") -> Regex.escape(sound(w.dropLast(1))) + "\\S* "; w.all(Char::isDigit) -> "#?$w "; else -> Regex.escape(sound(w)) + " " }
    private fun words(p: String): String = p.trim().split(' ').filter { it.isNotBlank() && it !in DROP }.joinToString("") { lit(it) }
    private fun compile(t0: String, say: String): Line {
        var t = t0; for ((k, v) in PARTS) t = t.replace("{$k}", v)
        val names = ArrayList<String>(); val sb = StringBuilder("^"); var i = 0
        val needs = ArrayList<List<String>>()
        /** The first word of [p] that has to be there as it is; null: none has to. */
        fun must(p: String): String? = p.trim().split(' ').firstOrNull { it.isNotBlank() && it !in DROP && it != "_" && it != "*" && it.none(Char::isDigit) }?.let { w -> if (w.endsWith("*")) " " + sound(w.dropLast(1)) else " " + sound(w) + " " }
        fun group(body: String) = "(?:" + body.split('/').joinToString("|") { words(it) } + ")"
        while (i < t.length) when (t[i]) {
            ' ' -> i++
            '(' -> { val e = t.indexOf(')', i); val b = t.substring(i + 1, e); sb.append(group(b)); b.split('/').map(::must).let { l -> if (l.none { it == null }) needs += l.filterNotNull() }; i = e + 1 }
            '[' -> { val e = t.indexOf(']', i); sb.append(group(t.substring(i + 1, e))).append('?'); i = e + 1 }
            '{' -> { val e = t.indexOf('}', i); val b = t.substring(i + 1, e); val n = b.substringBefore('='); names += n
                sb.append(when { '=' in b -> "(" + group(b.substringAfter('=').trim('(', ')')) + ")"; n == "n" -> "($NUMBER )"; n == "y" -> "((?:\\S+ )+?)"; else -> "((?:\\S+ ){1,4}?)" }); i = e + 1 }
            else -> { val e = t.indexOfAny(charArrayOf(' ', '(', '[', '{'), i).let { if (it < 0) t.length else it }; val w = t.substring(i, e); sb.append(words(w)); must(w)?.let { needs += listOf(it) }; i = e }
        }
        return Line(sb.append('$').toString(), needs, names, say.substringBefore(" || "), t.split(Regex("[^\\p{L}\\p{M}']+")).any { it.isNotBlank() && sound(it) in NO }, say.substringAfter(" || ", "").ifBlank { null })
    }
    /** Said out of politeness or habit; left out on both sides. */
    private val DROP = setOf("the", "a", "an", "please", "pls", "zara", "jara", "yaar", "bhai", "gem", "hey", "जेम", "ज़रा", "यार", "प्लीज़", "भाई").map { com.gemai.gemvoice.nlu.Text.fold(it) }.toSet()
    private fun sound(w: String): String = sounds[w] ?: worked(w).also { if (sounds.size < 8000) sounds[w] = it }
    private fun worked(w: String) = plainSound(w).let { POLITELY[it] ?: it }
    private fun plainSound(w: String) = if (w.any(Char::isDigit)) w else Words.key(w.replace("'", ""))

    /** Said while the call for help counts down: all of it means stop, whatever the order ("ruko, call mat karo", "main theek hoon, cancel karo"). */
    fun callsOff(text: String): Boolean {
        val k = Words.split(whole(com.gemai.gemvoice.nlu.Normalizer.stripWake(text))).map(::sound); if (k.isEmpty() || k.size > 12 || k.any { it !in CALM && it !in HALT }) return false
        return k.any { it in HALT } && !(k.any { it in NOT } && k.any { it in FINE })
    }
    private fun keys(s: String) = s.split(' ').map(::sound).toSet()
    private val FINE = keys("fine ok okay theek thik ठीक alright safe")
    private val NOT = keys("not nahi नहीं mat मत na")
    private val HALT = keys("cancel stop abort no nahi नहीं ruko रुको roko रोको ruk रुक band बंद radd रद्द mat मत mistake galti गलती wrong galat ग़लत rehne रहने kaato kaat false accident khatam khatm hatao don't not never") + FINE
    private val CALM = keys("i am im we are is it that this the a was were and just please sorry oh wait by from to all me my mind alarm call calling sos emergency help ambulance anyone now need do main mai hum ham hoon hun hai hain tha thi ho hi se mein ko ki ka ke gaya gayi jao karo kar do dena do please yaar bhai arre are oye gem sab everything everybody everyone koi baat kuch lag laga lagi dab daba diya haath हाथ abhi maine bilkul मैं हूँ हम है हैं था थी हो ही से में को की का के गया गई जाओ करो कर दो दे देना यार भाई अरे सब कोई बात कुछ लग दब दबा दिया अभी मैंने बिल्कुल कॉल")

    private val NO = setOf("band", "bandh", "off", "stop", "cancel", "exit", "end", "hatao", "hata", "khatam", "mat", "nahi", "nahin", "no", "not", "dont", "without", "बंद", "मत", "नहीं").map(::sound).toSet()
    private val LEFT_UNDONE = sound("karna") + " " + sound("rehne") + " "
    /** Around a name, but never part of it. */
    private val AROUND = setOf("for", "me", "on", "the", "my", "i", "want", "put", "start", "play", "show", "some", "whole", "karo", "kar", "pe", "par", "mein", "se", "yahan", "yahaan", "wala", "wali", "wale", "ko", "ki", "ka", "ke", "and", "a", "to", "go", "aur", "gaadi", "car", "we", "have", "do", "mujhe", "meri", "mera", "apni", "koi", "chalao", "lagao", "abhi", "ab", "dekho", "sunao", "dhoondo", "dikhao", "kholo", "khol", "open", "band", "close", "please", "now", "us", "it", "find", "search", "from", "here").map(::sound).toSet()

    /** The plain command for [text], or for what it ends with after a reason (see [Exact.wish]). */
    fun plain(text: String): String? = one(text) ?: Exact.wish(text)?.let(::one)?.takeIf { it != "stop speaking" }

    /** The plain command for [text] ("#intent" for one that has no words of its own), or null. */
    internal fun one(text: String): String? {
        val whole = whole(text); val asked = POLITE.containsMatchIn(whole)
        val both = Words.split(whole).zip(Words.split(whole, loans = false)).filter { it.first !in DROP }; val w = both.map { it.first }; if (w.isEmpty() || w.size > 20) return null
        val n = Words.numbers(w); val b = StringBuilder(); val at = ArrayList<Int>()
        for ((v, from) in n) { at += b.length; b.append(if (v != null) "#" + (if (v % 1f == 0f) v.toInt().toString() else v.toString()) else sound(w[from])).append(' ') }
        val s = b.toString(); val no = s.trim().split(' ').any { it in NO } || LEFT_UNDONE in s
        val near = " $s"
        next@ for (l in lines) {
            if (!l.near(near)) continue
            // A sentence with a "no" or an "off" in it is never the plain "on".
            if (no && !l.no) continue
            val m = l.rx.find(s) ?: continue; var r = if (l.hindi != null && w.any { com.gemai.gemvoice.nlu.Text.hasDevanagari(it) }) l.hindi else l.say
            // "Bonnet open please" asks for it; only "bonnet open?" asks how it is.
            if (asked && r.startsWith("#") && r.endsWith(".get")) continue
            // 100 and 112 are not for a phone book.
            if (r == "call {n}" && Regex("\\d{7}").find(s.replace(" ", "")) == null) continue
            for ((k, name) in l.names.withIndex()) { val g = m.groups[k + 1] ?: continue
                val first = at.indexOf(g.range.first); val last = at.indexOfLast { it <= g.range.last }
                var from = n[first].second; var to = if (last + 1 < n.size) n[last + 1].second else w.size
                if (name == "x" && (r.startsWith("will the battery") || r.startsWith("how far")) && '#' in g.value) continue@next
                if (name == "x") { while (from < to && sound(w[from]) in AROUND) from++; while (to > from && sound(w[to - 1]) in AROUND) to--; if (from == to || (from until to).any { sound(w[it]) in OURS }) continue@next }
                r = r.replace("{$name}", if (name == "n" || name == "b") half(g.value.trim().removePrefix("#"), name, s).let { v -> if (name == "n" && '.' in v && (" am" in l.say || "{b}" in l.say)) CLOCK.find(whole)?.value ?: v else v } else asWritten(both.subList(from, to).joinToString(" ") { it.second }, whole))
            }
            return r
        }
        return null
    }
    /** Names keep their capitals. */
    private fun asWritten(words: String, text: String): String = kotlin.text.Regex(words.split(' ').joinToString("\\W+") { Regex.escape(it) }, RegexOption.IGNORE_CASE).find(text)?.value ?: words
    private val CLOCK = Regex("\\d{1,2}[:.]\\d\\d")
    private val POLITE = Regex("\\b(?:please|pls)\\b|प्लीज", RegexOption.IGNORE_CASE)
    /** "Shaam" and "baje ka" have to say am or pm. */
    private fun half(v: String, name: String, s: String): String {
        if (name == "n" || v == "am" || v == "pm") return v
        fun said(vararg w: String) = w.any { " " + sound(it) + " " in " $s" } || w.any { sound(it) == v }
        if (said("shaam", "evening", "dopahar", "afternoon")) return "pm"; if (said("subah", "morning", "savere")) return "am"
        // At night: ten and eleven are the evening's, one to five the morning's.
        val n = Regex("#(\\d+)").find(s)?.groupValues?.get(1)?.toIntOrNull()
        return if (said("raat", "night", "tonight", "charging", "charge")) (if (n in 6..11) "pm" else "am") else "am"
    }
}
