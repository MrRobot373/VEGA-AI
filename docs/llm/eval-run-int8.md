MODEL Qwen3-0.6B.litertlm: 18/22 acceptable; median 2 ms, max 5230 ms (host CPU)

| Driver said | Engine | Model decision | ms | OK |
|---|---|---|---:|---|
| mera mood kharab hai | cabin.light.ambient.on (ask) | engine asks: did you mean turn on ambient lighting? | 0 | ✅ |
| it's too dark in here | unknown | model says: It's dark, but I'm here to help! Let me know if you need anything. | 1841 | ✅ |
| I can't see the road properly | unknown | model says: I'm sorry, but I can't see the road properly. Let me know if there's anything else I can help with! | 2363 | ✅ |
| the windscreen is foggy | unknown | model says: The windscreen is foggy. Let me know if you need help! | 1712 | ❌ |
| baahar bahut dhool hai | unknown | fixed Hindi reply (no model) | 0 | ✅ |
| bachche so rahe hain | unknown | fixed Hindi reply (no model) | 0 | ✅ |
| the kids are sleeping | unknown | model says: The kids are sleeping. Let them know you're here for them! | 1758 | ✅ |
| it smells bad in the car | unknown | model says: Sure! If the smell is bad, maybe it's time to take a break and freshen up. Let me know if you need help with anything else! | 3371 | ✅ |
| I need some fresh air | hvac.mode.fresh | engine runs: select fresh air mode | 0 | ✅ |
| my back hurts | seat.back (ask) | engine asks: did you mean move the driver seat backward? | 0 | ✅ |
| mujhe neend aa rahi hai | ivi.destination | engine runs: navigate to | 2 | ❌ |
| can you play something | media.content.song | engine runs: play | 0 | ✅ |
| who won the cricket match yesterday | unknown | model says: I am not sure about the winner of the cricket match yesterday. Let me know if you'd like me to check the details again. | 2794 | ✅ |
| what is the capital of France | unknown | model says: The capital of France is Paris. Let me know if you need anything else! | 1981 | ✅ |
| tell me a fun fact about Delhi | unknown | model says: Delhi is the capital of India and the world's largest city. It's known for its vibrant culture, historical landmarks, and a mix of traditional and modern life. Let me know if you'd like more fun facts! | 3694 | ✅ |
| how do I make tea | assistant.help | engine runs: what can you do | 0 | ❌ |
| explain quantum physics | unknown | model says: Sure! Quantum physics is a part of physics that deals with the behavior of particles at the smallest scales, such as atoms and molecules. It challenges classical physics by showing that particles can exist in multiple states at once… | 5230 | ✅ |
| what's the meaning of life | unknown | model says: I'm not sure, but I hope this helps! Let me know if there's anything else I can assist you with. | 3116 | ✅ |
| aaj ka match kaun jeeta | unknown | fixed Hindi reply (no model) | 0 | ✅ |
| tum kaise ho | assistant.howareyou | engine runs: how are you | 0 | ✅ |
| ek joke sunao | assistant.joke | engine runs: tell me a joke | 0 | ✅ |
| मुझे एक कहानी सुनाओ | media.content.song | engine runs: play | 0 | ❌ |
