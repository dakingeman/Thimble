# Thimble design guide

The app's rulebook (round 210). The numbers live in one file, `app/src/main/java/io/github/dakingeman/browserlab/Design.kt`;
colours live in `Look` (`MenuLook.kt`). The start page is a web page, so it carries the same values as named
variables at the top of `app/src/main/assets/start.html`. The brand itself (logo, wordmark, colours, fonts) is in the
brand kit's `BRAND.md`.

## The grid: parts

Built like the logo. The logo counts in parts (1 part = 5 units; the line is 5 parts, every gap 4). The app counts in
parts too:

- **1 part = 4 dp.** Every size, gap and corner is a whole number of parts.
- A few lines are not whole parts, on purpose: the ring (3 dp; 2 dp around things smaller than a 36 dp tile), a hairline (1 dp) and the quiet edge of a floating surface (1.5 dp).
- Sizes that come out of centring (an icon of 20 in a box of 48 sits 14 from the top) are fine. Type them as the sum, never as 14.

## Gaps and paddings

| Name | dp | Parts | Use |
|---|---|---|---|
| XS | 4 | 1 | inside a chip, between a title and its second line |
| S | 8 | 2 | an icon and its word |
| M | 12 | 3 | between cards or rows, a heading and its group |
| L | 16 | 4 | padding inside a card, the logo and the search |
| XL | 24 | 6 | padding inside a panel, the page's side padding |
| XXL | 32 | 8 | between groups, the top of a page |
| HUGE | 48 | 12 | big breaks |

Small gaps inside a group, big gaps between groups. When in doubt, add room between groups, not inside them.

## Corners

| Name | dp | Use |
|---|---|---|
| ICON | 4 | small icons (16 and 20 dp) |
| S | 8 | small parts, badges |
| M | 12 | rows, tiles |
| L | 16 | cards |
| XL | 24 | panels, sheets |
| pill | half the height | the search box, chips, the tab pill |

**A shape inside another:** inner corner = outer corner − the gap between them (`Design.Corner.inner`), so both curves
share one centre. The logo does the same thing.

## Sizes

Icon 16 · 20 · 24. Tile 36. Control 48 (the search box, buttons). Row 56. Logo on the start page 56. A card on the start
page is 64 high and at least 208 wide.

## Text

| Name | Size on line height | Use |
|---|---|---|
| CAPTION | 12 on 16 | the smallest allowed (the rule: never under 12) |
| BODY | 14 on 20 | supporting words, headings of groups (in the strong weight) |
| TITLE | 16 on 24 | things you act on, the search box |
| HEADING | 20 on 28 | section titles |
| DISPLAY | 24 on 32 | page titles |

Two weights: 400 and 600. Words need 4.5 : 1 against what is behind them, also when dimmed (`ReadabilityTest`).
Typeface: Geist for everything except the wordmark (brand kit); built into the app in stage 2.

## Movement

| Name | ms | Use |
|---|---|---|
| FAST | 100 | feedback, anything leaving |
| STANDARD | 180 | most moves |
| SLOW | 260 | big arrivals |

Three curves: **ARRIVE** (0.05, 0.7, 0.1, 1) slows into place · **LEAVE** (0.3, 0, 0.8, 0.15) speeds away ·
**MOVE** (0.2, 0, 0, 1) for things that travel (the highlight, the pill). A press shows its result in the first frame.
The logo's own animation and the protection lines keep their own timings (brand kit).

## Dimming and veils

Resting (the half of a screen you are not in): 0.70. Off (can't be used now): 0.38, and only for things with no words to
read. White veils over a surface: 8 % (an edge), 12 % (lifted), 20 % (pressed).

## Colour

Unchanged from the brand kit. Base #16171B · Panel #1E2024 · Surface #272A2F · Raised #32353C · Text #EFF0F2 ·
Muted #AAAEB6 · Pine #1F9E86 (one highlight; Pine text #3DB89F) · Dusk #8B78E6 (private). Use the names in `Look`;
never type a colour in by hand.

## Keeping a colour's essence (the rule for anything made readable on a dark ground)

When a colour that isn't Thimble's own has to be made readable (a site's icon, a site's colours on a dark page):

- **Hue stays.** Its place on the colour wheel does not move (check: within 3°).
- **Strength stays.** Its saturation does not move (check: within 0.05).
- **Only lightness moves, and only as far as needed** to reach 3 : 1 against the surface (4.5 : 1 for words). One step
  less and it would not read (check).
- Inside one picture the order from dark to light is kept, so what was the darker part stays the darker part.

Built for site icons in `IconCare.lift` (lab 323, `IconCareTest.darkColoursAreLiftedAndKeepTheirEssence`). Dark pages
have followed the same idea since R145 (`assets/labext/content.js`: "the same hue, as colourful as it can stay"); they get
the same measured check when their turn comes.

## Pictures from outside (site icons)

Thimble doesn't choose them, so it measures them (`IconCare`). Enough of an icon must stand out from a card: 3 : 1 against
Surface, for at least 6 % of its box or 25 % of its painted part.

| The icon | What Thimble does |
|---|---|
| Reads already | shows it untouched |
| Too dark | first looks for a better version (the site's dark-mode icon, its home-screen icon, its manifest icons); one that reads as it is beats a sharper one that doesn't (`IconCare.score`) |
| Still too dark, one dark colour on a see-through ground | the same shape in Text colour |
| Still too dark, anything else | lifts its colours by the essence rule above; in a picture with no see-through parts the darkest tone stays where it is and the lightest rises just far enough, so a sign on a dark tile shows |
| Still not readable (rare) | its own colours on a light plate |

The start page gets its icons from the app (`ico-<site>.png` from the local server), never straight from the site.

## "You are here": three signs, three meanings

| Sign | Means | Where |
|---|---|---|
| Ring (3 dp, Pine; Dusk in private) | what the next press acts on | everywhere |
| Dot | the tab that is on screen | tab cards, the tab pill |
| Stripe | the list row whose page shows, while you are in the other half | Settings, Downloads (Emre, R210: "A still works best for those kind of menu lists") |

## How it is kept honest

- `tools/design_audit.py` counts what is still typed in by hand. Baseline at lab 318: 19 corner roundings, 8 text
  sizes, 12 timings, 25 hand colours. `DesignAuditTest` fails when a count goes up; lower its limits as screens move over.
- `StartPageRulebookTest`: the start page has no number of its own below its named values, and each value is a whole
  number of parts (or on the type scale).
- `StartSkeletonRenderTest`: the loading outline sits where the start page's parts will be, with and without the
  "Kept out so far" line.
- `ReadabilityTest`: dimmed words stay at 4.5 : 1.

## Moving a screen onto the rulebook (stage 2)

1. Photograph it on the Odin and measure it (`r210/measure.js` and `redline.js` do this for the start page).
2. Replace each number with its name from `Design`; where a number is off the grid, take the nearest step that keeps
   the look, and write down what changed.
3. Build, run every check, photograph it again on the Odin, and show before and after.

Done: the start page (lab 320); the tab pill (lab 324: icon corner 8, ring 11 = 8 + 3, picked-up tile 12 = 8 + 4, title 16, note paddings 24 and 12; its ring is `Size.RING_S` 2, its rim `Size.EDGE` 1.5 in `Veil.RIM`; its timings still to do). The Y menu, first slice (lab 325): tab cards, their ring and the new-tab card at corner 16, the tab picture at 13 (16 − 3), icons 24, chip paddings 16 and 8; lab 326: the close mark is a 16 mark in a 36 tile and the name stops 8 before it (10 + 16 + 8 from the card's edge), tick box margins 8; lab 327 (R218): the menu's frame has one inset all round, 16 (`MENU_INSET`; the lift room under the last row of cards is taken back like at the sides), the room for the tab rows is `MENU_FIXED` = 160, worked out from named parts with 32 of page kept in sight (`PAGE_PEEK`), small chips put their 16 icon in the pill's round end (12 all round) with 16 after the words, the section count is a 24 pill 8 from its chip's end (12 = 20 − 8), card icons 16, Page tools label 14, the Page tools thimble 24; `MenuRulebookTest` guards it. Lab 328 (R219): Settings has no hand-typed sizes left: header 48 with the page name at 24 and a 24 gear, section title 20, section rows 48 with the icon 16 in and 12 before the name, the chosen section in `Look.RING` on `Look.LIT` (like every chosen thing), the stripe 4 × 24 at 4 in, the page 24 from the sides and 16 from the top (first section and first setting both 80 down), setting cards at corner 16 and at least 64 high (a 40 control with 12 above and below), 8 apart, hints and notes at 14 on a 20 line, the speed control's bars 8 × 20 with room for both arrows inside it, colour dots 24 on 36 with the chosen ring sharing the pill end's centre (3 all round), the page colour named `Look.BASE`; `SettingsRulebookTest` guards it, including that the speed control stays beside its words and its hint stays on one line. Lab 329 (R220): History and Downloads share Settings' frame (24 sides, 16 top, a 48 header with the name at 24 and a 24 icon); the picking bar is a pill of its own height (48 in the pages, 40 in the menu) with `Look.RING` and its buttons pills 4 inside it (`PICK_IN`); list sheets have padding 4 and corner 16 with rows at corner 12 (`ROW_CORNER`), 2 apart (`ROW_GAP`); words above a list start 16 in (`LIST_IN`, where the rows' contents start); rows are 56 (History, Recently closed) and 64 (Downloads: a 48 tile with 8 above and below), titles 16 and lines 14, a 56 time column (`TIME_W`); the Downloads filters look and sit like Settings' sections (48 high, 240 wide, ring 3 on `Look.LIT`, stripe 4 × 24); `ListsRulebookTest` guards it. Lab 330 (R222): Settings has seven sections (Backup joined), so they touch (`SECTION_GAP` 0; only the chosen one has a fill, so no gap is seen) and end 416 down, above the button strip at 437; two new row kinds: ACTION (a pill 40 high with the A badge 8 in and the verb, `Look.RAISED` resting, Pine when lit) and CHIPS (chips 24 high, pill, a 16 tick in Pine or cross in Muted 4 in, words 12, 4 apart, under the row's words). Lab 331 (R223): long Settings sections are split into groups of rows, each under a small heading (14 at weight 600 in `Look.TEXT`, 16 in like the rows' words, sentence case, 8 above its first row, 24 above the heading: `GROUP_GAP` 16 plus the row's own 8; no heading gap over the first group); LT and RT jump from group to group and come round at the ends; the D-pad comes round at the ends of both the section list and the rows on a fresh press, and stops at the end while held; on a button row the strip names the button's verb. Lab 332 (R224): notes, the hold-A menus (the link menu too) and the button hints are on the rulebook. A note is a floating card at corner 24 with 16 inside (`NOTE_CORNER`), so its 40 tile (`NOTE_TILE`) has corner 8; title 16 bold over 14, 4 apart, 12 after the tile; its buttons are Settings' button pills (40 high, words 14 bold, 8 before and 16 after); the time line is 4 high, 16 in from the sides and 12 above the foot; the rim is `Size.EDGE` in `Veil.RIM`, the ring while answering `Size.RING_S`. A menu frame is corner 16 with 4 inside (`POP_IN`), rows 48 at corner 12, 2 apart, icons 20, words 16, 12 after the icon; the top line 36 high in 12; it is 240 to 320 wide; a menu taller than its room is centred so nothing is cut off. The link check card is corner 12 with 12 inside, an 8 dot 8 before the words, the reason 14 on a 20 line, chips the same as Backup's (24 high, pill, 16 mark, words 12). The strip is 40 high (a 24 badge with 8 above and below; was 42), its words 14, 8 from a badge, 24 between hints, 24 from the sides. The every-button sheet: corner 16 with the quiet rim, 24 in at the sides and 16 top and foot, columns 32 apart, title 20 strong in a 32 line, 16 round the line under it, column names 12 strong, words 16 over 12, rows 48 (two lines) or 40, never under 36, at most 840 wide; `NotesRulebookTest` guards it. Lab 333 (R225): what you see on a page is on the rulebook. The pointer and the frame keep their tuned lines, named in `SteerOverlay` (outside line 1.5 at 2 out, inner 0.8, ring 2.5, dots 2/3 and 3.5/5.5); the scroll bar is 4 wide (6 during a jump), 8 from the ends and the edge, at least 48 long; its notes and the hint over a lit control are floating pills (40 and 36 high, words 14, the rim); "Still loading" is a 48 pill with a 32 mark, 16 bold and 14; the lab's Tune panel uses Settings' rows. Quick search is a 64 pill with the chosen ring (3, was 2), its words 20, its two choices floating pills a control high with 16 words and a 20 icon, the key cap 24 high at corner 4. The find bar is a 56 pill with the ring, words 16 and buttons 14. The part bar (fix a part, snip) is the note card's twin; its looks are 36 pills 4 inside a 44 pill, the chosen one with the ring. The whole app now uses the five text sizes (12, 14, 16, 20, 24) and no others, and no hand-typed corners; `PageRulebookTest` guards it, and `tools/rulebook_scan.py` lists anything hand-typed left, by function. Lab 334 (R226): the rest is on the rulebook too: the tab pill (its 2 of room round the pill named `TabPill.ROOM`, 16 and 24 in from there), the menu (address words 16 in, chips and section pills 40, the tab cards' picture inside the ring, the cue arrows in the close mark's 36 tile), Downloads' screenshot badge (a 20 dot with a 12 camera), the hold rings (3 wide), the loading outline's light, and every colour now has a name in `Look`. Every animation uses the three lengths: FAST 100 for fades, panels you open and things leaving; STANDARD 180 for things that move or slide in; SLOW 260 for the long fades; arriving slows into place (`Motion.ARRIVE`), leaving speeds away (`Motion.LEAVE`). The design audit is at 0 hand-typed corners, text sizes, timings and colours, and fails if one comes back. What `rulebook_scan.py` still lists is steering behaviour (how far the pointer looks, snaps or hops), not sizes you see. Still hand-typed in the menu: the address words' inset 20 and the shared pick bar (with History and Downloads). Site icons go through `IconCare` since lab 321 (R211, smarter in lab 322, R212); `IconCareTest`. Next: the tab pill, the Y menu, then Settings, Downloads and History, then notes, the
link menu and prompts, then the pointer and hints.
- R228 (lab 335): the "Already open" and "Opened in <app>" notes follow the notes rule: a title of a few words, one short line under it (the tab's title or the site), one Select action. The app note shows the app's own icon in the tile (like a downloaded app, R166) and waits until Thimble is in front again.
- R230 (lab 336): search suggestions sit where quick search's two choices were, in the hold-A menus' sheet (corner 16, 4 inside, the quiet rim), rows a control high (48) at corner 12, 2 apart; a 20 icon (the site's own, or the search mark), 12 to the title (16, weight 600 for pages, 400 for searches; at most 55 % of the bar), the site or "Go to tab" (Pine) 8 after it at 14. The picked row has the chosen look (Look.LIT with the 3 ring) and an Enter cap; before anything is picked, the first row says {RS} Pick. As many rows as fit above the keyboard, 4 at most (3 on the Odin with Inlay up). While they show, the two choices make room and the bar shows Enter and its job at the end (14, Look.MUTED).
- R231 (lab 338): reader view (assets/reader.html) uses Look's colours and the rulebook's text sizes: top bar 56 with a 24 site tile (corner 6), site 14 Muted, time left and pages 14 Muted at the right; a 2 progress line 24 in from the sides in Surface with Pine; title 24 bold, byline 14 Muted. Two columns: 48 from the sides, 96 apart with a hairline, 72 from the top, text 14–22 (default 16) on a 1.6 line. One column: 560 wide, text 16–28 (default 20). Links Pine text; the sentence being read is lit in Look.LIT. In the address, a "Reader" chip (book 16, word 12) like Translate's; Pine while reading. Suggestions: picking moved from the right stick to pressing it (R231); the first row says "Press {RS} to pick", the picked row "{A} Open".
- R232 (lab 339): the same suggestions list in three places: above quick search (rising with the keyboard), under the start page's box (its left edge and width, 8 below it), and under the menu's address (its left edge and width, 8 below it, over the tab cards). Rows fit whatever width they get: the title takes at most half the list, the site a fifth, so the hint at the end always shows. The list closes with the keyboard, the menu, or a new page.
- R234 (lab 340): tidy tabs. Resting is the third section chip after Tabs (shown while it holds any): the moon (16) in the round end like Private's ghost (12 in), name and count as the other chips; LT/RT go Private · Tabs · Resting. Its cards are your tab cards (same size, picture and icon), with "Resting since 16 Nov" (12, Muted) under the title and no close mark or +. The "N tabs went to Resting · Untouched for 2 weeks · Undo" note shows once, the next time the menu opens, above the menu (Select undoes). A kept tab carries a 12 pin (Muted) after its site name, like the translated mark. "Keep this tab" sits after Move in the hold-A menu.
- R237 (lab 341): your own groups. Every section chip has its 16 icon in the round end now (Tabs: layers), 12 in; groups sit between Tabs and Resting with their own icon (GroupIcons, Lucide, line 2.25), and a 40 round + chip ends the row. When the row doesn't fit beside History, Downloads and Settings, the section names step aside (the one on show keeps its name), then those three lose their names; Look → Tab sections: Icons only does it always. New group and Change icon open where the tabs were (like Page tools): ready names as 40-high pills (16 icon, 14 name, 12 in, 16 out, 8 apart, two rows); icons as 40 tiles (24 icon, corner 12, 8 apart) under 12 Muted kind names, three rows, the kinds 24 apart. Notes about groups sit above the open menu (MENU_NOTES).
- R238: D-pad UP from the top row of tab cards goes to what sits right above the card on the shared line; a section chip there snaps to the section you're in. New menu rows are counted against the screen height before they're added.
- R239 (lab 343): the section line is its own gliding row (like the tab row) inside the menu's second line; History, Downloads and Settings sit outside it and can never be pushed off. Automatic: buttons' names go first, then sections' names (the one on show keeps its name), then the row glides to the section on show. Look → Tab sections: Automatic / Icons only / Names always. Every row is checked at its fullest (8 groups), not only with a few.
- R241 (lab 344): Page tools' This site card (globe icon) says what the site keeps ("Dark · 115 % · Desktop") and opens the site's own row: Colours, Page size (LT/RT, live; A back to normal), Desktop site, Reset this site (dimmed when nothing changed). B goes back to Page tools. Sizes 70–130 %; Settings → Page size is every other site's size. A desktop site sets its own width, so Page size dims while it's on.
- R243 (lab 345): select and copy uses Fix a part's bar (same card, same LB/RB boxes): a copy tile, the picked words in quotes (26 characters, then "…") over how much ("3 words", "Sentence · 44 words"), {X} More, {A} Copy (Pine), {B} Cancel. More swaps the buttons for four choice pills (Copy, Search for it, Translate, Share), the chosen one in the Pine ring. The hint strip only adds the D-pad (Fine-tune): nothing shows twice.
- R244 (labs 346–353, launch audit): what a page asks is drawn Thimble's way. A question (alert, confirm, "leave this page?") is a menu in the middle of the screen: the site's name (caption, muted) over the words (title), then the answers as lines; B always backs out. A drop-down is the same menu, 360 to 520 wide: a tick on the chosen one, group names as captions, switched-off choices in the words' column in Faint; a list taller than the screen scrolls inside the menu, 16 clear all round. A date or time is that menu with one line per part (order as the device writes dates): LEFT/RIGHT turn the part, LB/RB turn it further (7 days, 3 months, 10 years, 6 hours, 10 minutes), A moves to the next line, Done is Pine; the whole date in words above. A typed answer (prompt, sign-in) uses the quick box with the question in a pill above it. Files use Android's picker.
- R244: a page that can't be reached gets Thimble's own page (error.html): icon in an 84 round, why in one headline and one sentence, the site's name in a chip, Try again (Pine, ink words) and Go back. A site whose certificate fails puts Go back first. Text on Pine is ink (#111216, 5.6 to 1), never white (3.3 to 1): Settings' chosen option and buttons follow this now.
- R244: layouts ask Screen.w/h for the window, never the display. Width classes: under 520 dp the menu's address gets its own line above the buttons and Settings shows its sections as icons (52 column, 12 sides); under 700 the sections' column is 184; from 700 it is 240. A control wider than its column is cut to the column and slides to the chosen option. No menu is wider than the window less 16 each side.
- R247 (lab 355, R246-S1 to S3): hold A on a picture or a video with no link around it opens its own menu, 300 to 400 wide. On top a card (Surface, corner 12, 12 inside): a 48 tile (the picture itself, cropped, fading in in 100 ms; a film for videos) then the kind in bold with what you'd get ("Picture · 2400 × 1600", "Video · 1080p · 2:14", "Video · can't be saved" in Muted) and one caption line under it ("The biggest this site has · JPEG", "MP4 · 48 MB", "This site sends it in small pieces"). Save is the first line; then Open in a new tab, Copy … link, Share …. A video sent in pieces has no Save line, only Copy link to this page and Share this page. A picture inside a link keeps the link menu, with Save picture taking the best version.
- R247 (R246-E2, E3): the "didn't open" page has chips between the site chip and the sentence (32 high, pill, Card ground, 16 mark: a Pine tick for what works, a muted cross for what doesn't, words 15). One extra side button when the connection is the cause: Wi-Fi settings (or Network settings in aeroplane mode), between Try again and Go back. The sentence is balanced over its lines (no single word alone on the last line).
- R250: This site has two rows of three: Colours, Page size, Desktop site / Reset this site, Forget this site, Back. Forget this site (bin icon) asks once with a question note (Forget / Keep it), because it can't be undone; in private tabs it is dimmed ("Private tabs forget by themselves").
- R260 (lab 362, R260-1 D): what a site may use. Location, the camera and the microphone are asked with the page's own question look (R244) in the middle, only right after a press on the page: the site (caption, muted), the question (title, strong), one short line (body, muted), then Allow this time, Always on this site (not in private tabs), Not now; B is Not now. Notifications, and anything asked without a press, wait in This site: one quiet note ("Wants your location", "site · answer in This site") and the This site card says what it wants; opening This site asks. Three Not nows and the site stops asking. Answers live in `Perms`; Reset this site and Forget this site clear them; the This site card lists what is allowed or blocked. Notifications only come while the site's tab is open (no push service).
