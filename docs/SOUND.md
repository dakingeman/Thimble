# Thimble's sounds

One set, chosen by Emre in R301 ("B is the best i think"): **Glass, small steps**. A little feedback, nothing more.

| Cue | When | Note (D major pentatonic, pure) | Loudness (small-speaker meter) |
|---|---|---|---|
| move | a D-pad step lands in the menu, Settings or a list | D5, four takes in turn | −27 |
| back | B | E5 | −21 |
| tab | LB/RB on the page | F#5 | −20.5 |
| choose | A | A5 | −19.5 |
| menu_close | the menu closes | F#5 → E5, slow | −19 |
| menu_open | the menu opens | F#5 → A5, slow | −18 |
| ask | a note that needs an answer (not Undo) | B5 | −18 |
| fail | a page didn't open | F#5 → E5 | −17.5 |
| done | a download or backup finished | B5 → D6 | −17 |

Rules: no sound for the pointer touching links or for scrolling; Move never more often than every 90 ms; ±5% loudness per play, never pitch; "Like Android" follows Touch sounds; silent on silent or vibrate; Settings › Controls › Feedback: Sounds (Like Android / On / Off) and Sound volume (1–5, 3 = 6 dB under full).

Made by `thimble_sounds.py` (Browser Lab\sound, built on Inlay's tools/sounds.py and soundcheck.py, read only). Every file passes: full strength within 3 ms, one hit, sharpness ≤ 1.75 acum (1.04–1.37), loudness ± 0.5 dB, order held on headphones, handheld and phone speakers, clean endings, in key.
