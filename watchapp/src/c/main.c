// Review Remote: use the watch like a Bluetooth game controller for AnkiDroid reviews.
//
// The watch only sends an input number (button, hold, tap, swipe, flick) to the phone. The Android
// helper app ("Review Remote helper", com.reviewremote.helper) turns it into a key press, and
// AnkiDroid decides what that key does. The helper sends back a short label for every input
// ("Again", "Good"...) and its status, which this app draws next to the buttons.
//
// Input numbers must match Inputs.java in the helper:
//   0 Up, 1 Select, 2 Down, 3 hold Up, 4 hold Select, 5 hold Down,
//   6 tap, 7 swipe left, 8 swipe right, 9 swipe up, 10 swipe down, 11 wrist flick, 12 double tap,
//   13/14 scroll up/down, 15 start a review, 16 ask for the deck list (13-16 aren't settings).
// Back is never sent: it leaves the app, so it can't be pressed by accident mid-review.

#include <pebble.h>

// Screenshot builds only: src/c/demo_shot.h (not shipped) fills in sample numbers.
#if defined(__has_include)
#if __has_include("demo_shot.h")
#include "demo_shot.h"
#endif
#endif

#define N_INPUTS 13
#define DOUBLE_TAP_MS 350
#define LABEL_LEN 13
#define FLASH_MS 260

enum { IN_UP, IN_SELECT, IN_DOWN, IN_HOLD_UP, IN_HOLD_SELECT, IN_HOLD_DOWN,
       IN_TAP, IN_SWIPE_LEFT, IN_SWIPE_RIGHT, IN_SWIPE_UP, IN_SWIPE_DOWN, IN_FLICK, IN_DOUBLE_TAP };

// Helper status codes (Injector.java / TapService.java), plus watch-side ones from 100.
enum { ST_READY = 0, ST_NO_SHIZUKU = 1, ST_NO_PERMISSION = 2, ST_CONNECTING = 3,
       ST_NOT_ANKIDROID = 4, ST_NOT_FOUND = 5, ST_TAP_OFF = 6, ST_POCKET = 7, ST_NO_UNDO = 8, ST_UNLOCK = 9, ST_NO_DECK = 10, ST_NONE_DUE = 11,
       ST_NO_ANSWER = 100, ST_WAITING = 101, ST_NO_HELPER = 102 };

// Defaults match Inputs.java in the helper (the user's choice, 22 Dec 2026).
static const char *DEFAULT_LABELS[N_INPUTS] = {
  "Good", "Again", "Undo", "Easy", "Hard", "",
  "", "Hard", "Easy", "Good", "Again", "", "Undo",
};

static Window *s_window;
static Layer *s_canvas;
static char s_labels[N_INPUTS][LABEL_LEN];
static int s_status = ST_WAITING;
static bool s_heard;               // true once any message came from the phone helper
// Buzz settings (bit mask, set in the phone helper): which successful presses buzz, and failures.
enum { VIBE_CLICK = 1, VIBE_HOLD = 2, VIBE_TOUCH = 4, VIBE_FAIL = 8 };
#define VIBES_DEFAULT (VIBE_HOLD | VIBE_TOUCH | VIBE_FAIL)
#define PERSIST_VIBES 100
static int s_vibes = VIBES_DEFAULT;

// Scrolling long cards (phone helper setting): hold a finger until it buzzes, then slide; or plain
// up/down swipes; or off (buttons can be set to Scroll up/down instead). Steps go to the phone as
// inputs 13 and 14, which aren't settings.
enum { SCROLL_OFF = 0, SCROLL_HOLD = 1, SCROLL_SWIPE = 2 };
#define IN_SCROLL_UP 13
#define IN_SCROLL_DOWN 14
#define SCROLL_HOLD_MS 450
#define SCROLL_STEP_PX 24
#define PERSIST_SCROLL 103
// Card glance ("Show card" action): the helper answers with the card's text, shown full screen
// until any press, a tap, or GLANCE_MS without touching it.
#define GLANCE_MS 10000
static bool s_glance;
static char s_card_tag[96], s_card_q[256], s_card_a[256];
static int s_glance_y, s_glance_max;
static AppTimer *s_glance_timer;

// Starting reviews from the watch. The helper says whether a review is open (REVIEW_OPEN) and
// which deck "Start" opens (DECK_NAME). With no review open the watch shows a start screen:
// Select starts that deck (input 15), Down asks for the deck list (input 16, answered with DECKS),
// and a deck from the list is started with START_DECK = its line number.
#define IN_START 15
#define IN_DECKS 16
#define START_DECK_BASE 1000       // send_now() turns 1000 + n into START_DECK = n
#define MAX_DECKS 48
static bool s_review_open = true;  // until the helper says otherwise (older helpers never do)
static char s_deck_name[48];
static char s_decks_buf[1024];
static char *s_deck_line[MAX_DECKS];
static uint8_t s_deck_depth[MAX_DECKS];
static int16_t s_deck_due[MAX_DECKS];  // cards left in the deck and its subdecks, -1 = not sent
static bool s_deck_grey[MAX_DECKS];  // "g" before the depth: can't start now (phone locked, not read aloud)
static bool s_deck_open[MAX_DECKS];  // the tree starts collapsed; Select opens a parent, again starts it
static int s_deck_count, s_deck_sel, s_deck_top;
static bool s_deck_list;           // the deck list is showing
static bool s_decks_asked;         // asked the phone for the deck list since the last review

// Review on the watch (DISP_CARDS): while a review is open the card is the screen, sent by the
// helper after every change. Back hides it until the remote is opened again; a tap shows it again.
static bool s_card_hidden;

// Keeping the card showing without DISP_CARDS: a hold on the screen (no slide) turns it on or off,
// and a review started from the watch starts with it on. The watch tells the helper with inputs
// 17 (on) and 18 (off) so it sends every card; the helper forgets it when the remote closes.
#define IN_FOLLOW_ON 17
#define IN_FOLLOW_OFF 18
static bool s_follow;
static bool s_follow_pending;      // turn it on once the review started from the watch opens
static bool s_follow_told;         // the helper has heard 17 since this launch (it forgets on open/close)
#define PERSIST_FOLLOW 108

static void send_input(int input);
static void buzz(int pulses);
// A short note after the toggle, so it's clear which way it went.
static const char *s_toast;
static AppTimer *s_toast_timer;
static void toast_end(void *d) { s_toast_timer = NULL; s_toast = NULL; layer_mark_dirty(s_canvas); }
static void follow_set(bool on) {
  s_follow = on;
  s_card_hidden = !on;
  s_follow_told = on;
  send_input(on ? IN_FOLLOW_ON : IN_FOLLOW_OFF);
  buzz(1);
  s_toast = on ? "Card stays on" : "Card stays off";
  if (s_toast_timer) app_timer_cancel(s_toast_timer);
  s_toast_timer = app_timer_register(1500, toast_end, NULL);
}

// Session kept across a quick close and reopen.
#define PERSIST_LEFT_AT 104
#define PERSIST_CARDS 105
#define PERSIST_SESSION_START 106
#define PERSIST_LAST_CARD 107
#define SESSION_KEEP_S (10 * 60)
static int s_scroll = SCROLL_HOLD;
#define PERSIST_VIBE_LEVEL 102
static int s_vibe_level = 1;       // 0 light, 1 medium, 2 strong (set in the helper)
// Display settings (bit mask, set in the helper). Default 0 saves battery: no backlight on presses,
// and the screen only redraws when something happens (no ticking seconds).
enum { DISP_LIGHT = 1, DISP_LIVE = 2, DISP_CARDS = 8,
       DISP_HOLD_KEEP = 16,    // a hold on the screen (no slide) keeps the card showing, or stops it
       DISP_START_KEEP = 32 }; // a review started from the watch starts with the card showing
// (Bit 4, the old "quiet screen", is no longer used.) Battery: PebbleOS lights the backlight on
// every button press and apps can't stop it. Unless "backlight on presses" (DISP_LIGHT) is on, the
// remote switches it off again as soon as the press is handled: light_enable(false) hands the light
// back to the system, which turns it off when no button is down, so a press only blinks it. The
// light is left alone while a card shows and for WAKE_MS after a tap on the screen (you're looking).
#define WAKE_MS 6000
static time_t s_looked_until;
#define PERSIST_DISPLAY 101
static int s_display = 0;
static int s_last_card = -1;       // seconds spent on the previous card, -1 = none yet

static void buzz(int pulses) {
  static const uint32_t ms[] = { 15, 30, 60 };
  uint32_t d = ms[s_vibe_level < 0 || s_vibe_level > 2 ? 1 : s_vibe_level];
  uint32_t seg[3] = { d, 90, d };
  VibePattern p = { .durations = seg, .num_segments = pulses > 1 ? 3 : 1 };
  vibes_enqueue_custom_pattern(p);
}

static int vibe_kind(int input) {
  if (input <= IN_DOWN) return VIBE_CLICK;
  if (input <= IN_HOLD_DOWN) return VIBE_HOLD;
  return VIBE_TOUCH;  // tap, swipes, double tap, wrist flick
}
static int s_flash = -1;           // input whose label is highlighted, or -1
static bool s_flash_fail;
static AppTimer *s_flash_timer;
static bool s_sending;
static int s_pending = -1;         // one input queued while a message is in flight
static int s_in_flight = -1;
static int s_last_sent = -1;       // the last input sent, to word its failure
static bool s_touch, s_flick;
static int s_cards;                // grades sent this session (best guess, see note_sent)
// What's left in the deck under review, as AnkiDroid shows it: new (blue), learning (red), to
// review (green). From the helper (COUNTS = "new,learning,review"); "" = unknown, shown as nothing.
static int s_left[3];
static bool s_left_known;
// Pace from the phone's own counts: each time the cards left go down, that's a card done (a card
// marked Again comes back and doesn't count, which is right for a time-to-go guess).
static int s_done;                 // cards left gone down by, this session
static int s_left_total = -1;      // last total seen, -1 = none yet this session
static time_t s_drop_at;           // when the total last went down (or was first seen)
static bool s_answer_shown;        // our guess at whether the phone shows the answer side
static time_t s_session_start, s_card_start;

// ------------------------------------------------------------------ labels and guesses

static bool label_is(const char *label, const char *word) {
  return strncmp(label, word, strlen(word)) == 0;
}

static bool is_grade(const char *l) {
  return label_is(l, "Again") || label_is(l, "Hard") || label_is(l, "Good") || label_is(l, "Easy");
}

// Keeps a rough card count and per-card timer. Like AnkiDroid's grade keys and the tap mode, a
// ---- Remembered pace, for an instant "min to go": seconds per card for the last few decks,
// plus one for all decks together (slot 0, key 0). Each is a running average that leans on recent
// cards; a card that took over 2 minutes counts as 2 minutes, so a pause doesn't skew it.
#define PERSIST_PACE 109
#define PACE_SLOTS 8
#define PACE_CAP_S 120
typedef struct { uint32_t key; uint16_t tenths; uint16_t n; } Pace;
static Pace s_pace[PACE_SLOTS];

static uint32_t deck_key(void) {
  uint32_t h = 5381;
  for (const char *p = s_card_tag; *p; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2) break;  // stop at " · question"
    h = h * 33 + (unsigned char)*p;
  }
  return h ? h : 1;  // 0 is the all-decks slot
}

static Pace *pace_slot(uint32_t key, bool make) {
  for (int i = 0; i < PACE_SLOTS; i++) if (s_pace[i].key == key && (s_pace[i].n || key == 0)) return &s_pace[i];
  if (!make) return NULL;
  int old = 1;  // reuse the least-used deck slot (slot 0 stays all decks)
  for (int i = 2; i < PACE_SLOTS; i++) if (s_pace[i].n < s_pace[old].n) old = i;
  s_pace[old] = (Pace){ .key = key, .tenths = 0, .n = 0 };
  return &s_pace[old];
}

static void pace_add(Pace *p, int secs) {
  if (secs > PACE_CAP_S) secs = PACE_CAP_S;
  if (secs < 1) secs = 1;
  int t = secs * 10, k = p->n < 10 ? p->n + 1 : 10;  // a plain average at first, then the last ~10 weigh most
  p->tenths = (uint16_t)((p->tenths * (k - 1) + t) / k);
  if (p->n < 60000) p->n++;
}

// Seconds per card to use for the estimate, or -1 if there's nothing to go on yet.
static int pace_secs(int session_secs) {
  Pace *d = s_card_tag[0] ? pace_slot(deck_key(), false) : NULL;
  if (d && d->n >= 3) return (d->tenths + 5) / 10;
  if (s_pace[0].n >= 3) return (s_pace[0].tenths + 5) / 10;
  if (s_done >= 3) return session_secs / s_done;
  return -1;
}

static void left_changed(int total) {
  time_t now = time(NULL);
  if (s_left_total < 0 || total > s_left_total + 5) {  // first count, or another deck: start timing here
    s_left_total = total; s_drop_at = now; return;
  }
  int d = s_left_total - total;
  s_left_total = total;
  if (d <= 0) return;  // same or one more (an undo, or a card due again)
  if (d > 5) { s_drop_at = now; return; }  // a jump: a bury, a deck change; not a pace sample
  int each = (int)(now - s_drop_at) / d;
  s_drop_at = now;
  s_done += d;
  s_pace[0].key = 0;
  for (int i = 0; i < d; i++) {
    pace_add(&s_pace[0], each);
    if (s_card_tag[0]) pace_add(pace_slot(deck_key(), true), each);
  }
  if (s_pace[0].n % 10 < (unsigned)d) persist_write_data(PERSIST_PACE, s_pace, sizeof(s_pace));  // not only at exit
}

// A rough time to go in minutes, from the cards left and the pace; -1 if there's nothing to go on.
static int minutes_to_go(void) {
  if (!s_left_known) return -1;
  int ss = (int)(time(NULL) - s_session_start);
  int pace = pace_secs(ss < 0 ? 0 : ss);
  if (pace <= 0) return -1;
  int m = ((s_left[0] + s_left[1] + s_left[2]) * pace + 59) / 60;
  return m > 999 ? 999 : m;
}

// grade pressed while the question shows first flips the card; the next grade answers it.
static void note_sent(int input) {
  const char *l = s_labels[input];
  bool graded = false;
  if (label_is(l, "Show card")) return;  // a glance at the card changes nothing on the phone
  if (label_is(l, "Show/Good")) {
    graded = s_answer_shown;
    s_answer_shown = !s_answer_shown;
  } else if (label_is(l, "Show")) {
    s_answer_shown = true;
  } else if (label_is(l, "Undo")) {
    if (s_cards > 0) s_cards--;
    s_answer_shown = true;  // undo brings back the last card with its answer showing
    s_card_start = time(NULL);
  } else if (is_grade(l)) {
    graded = s_answer_shown;
    s_answer_shown = !s_answer_shown;
  } else if (label_is(l, "Bury") || label_is(l, "Suspend")) {
    s_answer_shown = false;  // the card is skipped, not graded: the next one starts
    s_card_start = time(NULL);
  }
  if (graded) {
    s_cards++;
    s_last_card = (int)(time(NULL) - s_card_start);
    s_card_start = time(NULL);
  }
}

#ifdef PBL_COLOR
static GColor label_color(const char *l) {
  if (label_is(l, "Again")) return GColorSunsetOrange;
  if (label_is(l, "Hard")) return GColorChromeYellow;
  if (label_is(l, "Show/Good")) return GColorMintGreen;
  if (label_is(l, "Good")) return GColorGreen;
  if (label_is(l, "Easy")) return GColorPictonBlue;
  if (label_is(l, "Undo")) return GColorLightGray;
  return GColorWhite;
}
#endif

// ------------------------------------------------------------------ sending

// Redraws for feedback (flashes, status).
static void redraw(void) { layer_mark_dirty(s_canvas); }

static void light_off(void *d) { light_enable(false); }

static bool card_mode(void);
// Before handling a button press: switch off the light the press turned on (see DISP_LIGHT above).
static void dark_after_press(void) {
  if ((s_display & DISP_LIGHT) || s_glance || card_mode() || time(NULL) < s_looked_until) return;
  app_timer_register(60, light_off, NULL);   // a click (handled on release)
  app_timer_register(700, light_off, NULL);  // a hold, handled while the button is still down
}

static void flash_off(void *data) {
  s_flash_timer = NULL;
  s_flash = -1;
  redraw();
}

static void flash(int input, bool fail) {
  s_flash = input;
  s_flash_fail = fail;
  if (s_flash_timer) app_timer_cancel(s_flash_timer);
  s_flash_timer = app_timer_register(fail ? 3 * FLASH_MS : FLASH_MS, flash_off, NULL);
  redraw();
}

// A press that didn't reach the phone: say why, and drop it along with anything queued behind it.
// Never keep it for later, when it could grade the next card.
static void send_failed(int input) {
  s_sending = false;
  s_in_flight = s_pending = -1;
  if (input >= 0) {
    // The helper sends its reason right after; with no word from it ever, the Pebble app can't reach it.
    if (s_status == ST_READY || s_status == ST_WAITING || s_status == ST_NO_ANSWER)
      s_status = s_heard ? ST_NO_ANSWER : ST_NO_HELPER;
    if (input < N_INPUTS) flash(input, true);
    if (s_vibes & VIBE_FAIL) buzz(2);
  }
  redraw();
}

static void send_now(int input) {
  DictionaryIterator *it;
  if (app_message_outbox_begin(&it) != APP_MSG_OK) { send_failed(input); return; }
  if (input >= START_DECK_BASE) dict_write_int32(it, MESSAGE_KEY_START_DECK, input - START_DECK_BASE);
  else if (input >= 0) dict_write_int32(it, MESSAGE_KEY_INPUT, input);
  else dict_write_int32(it, MESSAGE_KEY_STATUS, 0);  // "hello": asks the phone for labels
  if (input >= 0) s_last_sent = input;
  if (app_message_outbox_send() != APP_MSG_OK) { send_failed(input); return; }
  s_sending = true;
  s_in_flight = input;
}

static void send_input(int input) {
  if (input < N_INPUTS) {  // scroll steps, start and deck requests don't flash or light up
    if (s_labels[input][0] == '\0') return;
    if (s_display & DISP_LIGHT) light_enable_interaction();
    flash(input, false);
  }
  if (s_sending) { s_pending = input; return; }  // newest press wins; keeps the phone in step
  send_now(input);
}

// What was just pressed, as a dot in the grade's colour (AnkiDroid does the same), shown in the
// card view's top line once the phone has the press, and taken away if the phone says it failed.
static int s_dot = -1;
static AppTimer *s_dot_timer;
static void dot_off(void *d) { s_dot_timer = NULL; s_dot = -1; layer_mark_dirty(s_canvas); }

static void outbox_sent(DictionaryIterator *it, void *ctx) {
  s_sending = false;
  if (s_in_flight >= 0 && s_in_flight < N_INPUTS && !label_is(s_labels[s_in_flight], "Show card")) {
    s_dot = s_in_flight;
    if (s_dot_timer) app_timer_cancel(s_dot_timer);
    s_dot_timer = app_timer_register(1500, dot_off, NULL);
  }
  if (s_in_flight >= 0) {
    if (s_in_flight < N_INPUTS) note_sent(s_in_flight);
    if (s_status >= ST_NOT_ANKIDROID) s_status = ST_READY;  // a press worked, so clear old problems
    if (s_in_flight < N_INPUTS && (s_vibes & vibe_kind(s_in_flight))) buzz(1);
  }
  s_in_flight = -1;
  if (s_pending >= 0) { int n = s_pending; s_pending = -1; send_now(n); }
  redraw();
}

static void outbox_failed(DictionaryIterator *it, AppMessageResult reason, void *ctx) { send_failed(s_in_flight); }

static void tick(struct tm *t, TimeUnits u);

static void glance_keep(void);
static void apply_inputs(void);

static bool deck_has_kids(int n);
static int deck_parent(int n);
static bool start_screen(void);

// Reads the deck list, one "depth\tname" per line, and shows it. A leading "*" marks the deck
// that Start would open (selected, with its parents opened); "g" marks a deck that can't start now.
static void show_decks(const char *text) {
  int star = -1;
  strncpy(s_decks_buf, text, sizeof(s_decks_buf) - 1);
  s_deck_count = 0;
  for (char *p = s_decks_buf; *p && s_deck_count < MAX_DECKS;) {
    char *nl = strchr(p, '\n');
    if (nl) *nl = '\0';
    if (*p == '*') { star = s_deck_count; p++; }
    char *tab = strchr(p, '\t');
    bool grey = *p == 'g';
    s_deck_grey[s_deck_count] = grey;
    s_deck_open[s_deck_count] = false;
    s_deck_depth[s_deck_count] = tab ? (uint8_t)atoi(grey ? p + 1 : p) : 0;
    s_deck_due[s_deck_count] = -1;
    char *tab2 = tab ? strchr(tab + 1, '\t') : NULL;  // optional third field: cards left
    if (tab2) { *tab2 = '\0'; s_deck_due[s_deck_count] = (int16_t)atoi(tab2 + 1); }
    s_deck_line[s_deck_count++] = tab ? tab + 1 : p;
    if (!nl) break;
    p = nl + 1;
  }
  s_deck_sel = s_deck_top = 0;
  if (star >= 0) {
    s_deck_sel = star;
    for (int p2 = deck_parent(star); p2 >= 0; p2 = deck_parent(p2)) s_deck_open[p2] = true;
  }
  s_deck_list = s_deck_count > 0;
}

static void inbox_received(DictionaryIterator *it, void *ctx) {
  s_heard = true;
  Tuple *q = dict_find(it, MESSAGE_KEY_CARD_Q);
  if (q && q->type == TUPLE_CSTRING) {
    Tuple *a = dict_find(it, MESSAGE_KEY_CARD_A), *g = dict_find(it, MESSAGE_KEY_CARD_TAG);
    strncpy(s_card_q, q->value->cstring, sizeof(s_card_q) - 1);
    s_card_a[0] = s_card_tag[0] = '\0';
    if (a && a->type == TUPLE_CSTRING) strncpy(s_card_a, a->value->cstring, sizeof(s_card_a) - 1);
    if (g && g->type == TUPLE_CSTRING) strncpy(s_card_tag, g->value->cstring, sizeof(s_card_tag) - 1);
    s_answer_shown = s_card_a[0] != '\0';  // the phone says which side shows: keeps the grade count right
    s_glance_y = 0;
    if (!s_deck_list && !(((s_display & DISP_CARDS) || s_follow) && s_review_open && !s_card_hidden)) {
      s_glance = true;  // card mode shows it anyway; otherwise it's a glance
      glance_keep();
    }
    if (s_display & DISP_LIGHT) light_enable_interaction();
    layer_mark_dirty(s_canvas);
  }
  Tuple *t = dict_find(it, MESSAGE_KEY_VIBES);
  if (t) { s_vibes = t->value->int32; persist_write_int(PERSIST_VIBES, s_vibes); }
  t = dict_find(it, MESSAGE_KEY_VIBE_LEVEL);
  if (t) { s_vibe_level = t->value->int32; persist_write_int(PERSIST_VIBE_LEVEL, s_vibe_level); }
  t = dict_find(it, MESSAGE_KEY_DISPLAY);
  if (t && t->value->int32 != s_display) {
    s_display = t->value->int32;
    persist_write_int(PERSIST_DISPLAY, s_display);
    tick_timer_service_subscribe((s_display & DISP_LIVE) ? SECOND_UNIT : MINUTE_UNIT, tick);
  }
  t = dict_find(it, MESSAGE_KEY_REVIEW_OPEN);
  if (t) {
    bool open = t->value->int32 != 0;
    if (open && !s_review_open) {
      s_deck_list = false;
      s_decks_asked = false;
      s_card_q[0] = '\0';
      if (s_follow_pending) { s_follow = true; s_card_hidden = false; s_follow_told = false; }
      s_follow_pending = false;
    }
    if (!open) s_follow = false;
    s_review_open = open;
    if (open && s_follow && !s_follow_told) { s_follow_told = true; send_input(IN_FOLLOW_ON); }
  }
  t = dict_find(it, MESSAGE_KEY_COUNTS);
  if (t && t->type == TUPLE_CSTRING) {
    const char *c = t->value->cstring;
    s_left_known = c[0] != '\0';
    for (int i = 0; i < 3 && s_left_known; i++) {
      s_left[i] = atoi(c);
      c = strchr(c, ',');
      if (!c && i < 2) s_left_known = false;
      if (c) c++;
    }
    if (s_left_known) left_changed(s_left[0] + s_left[1] + s_left[2]);
    redraw();
  }
  t = dict_find(it, MESSAGE_KEY_DECK_NAME);
  if (t && t->type == TUPLE_CSTRING) strncpy(s_deck_name, t->value->cstring, sizeof(s_deck_name) - 1);
  t = dict_find(it, MESSAGE_KEY_DECKS);
  if (t && t->type == TUPLE_CSTRING) {
    show_decks(t->value->cstring);
    layer_mark_dirty(s_canvas);
  }
  t = dict_find(it, MESSAGE_KEY_SCROLL);
  if (t) { s_scroll = t->value->int32; persist_write_int(PERSIST_SCROLL, s_scroll); }
  t = dict_find(it, MESSAGE_KEY_STATUS);
  if (t) {
    s_status = t->value->int32;
    if (s_status != ST_READY) s_dot = -1;  // the press didn't work: no dot
    if (s_status == ST_UNLOCK || s_status == ST_NO_DECK || s_status == ST_NONE_DUE) {
      s_follow_pending = false;
      if (!s_review_open && s_deck_count > 0) s_deck_list = true;  // a start that failed: back to the list
    }
  }
  for (int i = 0; i < N_INPUTS; i++) {
    t = dict_find(it, MESSAGE_KEY_LABEL0 + i);
    if (t && t->type == TUPLE_CSTRING) {
      strncpy(s_labels[i], t->value->cstring, LABEL_LEN - 1);
      s_labels[i][LABEL_LEN - 1] = '\0';
      persist_write_string(i, s_labels[i]);
    }
  }
  apply_inputs();  // a newly mapped tap, swipe or flick works straight away
  // No review open: the remote opens on the deck list (asked for once, and again after a review).
  if (start_screen() && !s_deck_list && !s_decks_asked) { s_decks_asked = true; send_input(IN_DECKS); }
  redraw();
}

// ------------------------------------------------------------------ inputs

static void glance_close(void) {
  if (!s_glance) return;
  s_glance = false;
  if (s_glance_timer) { app_timer_cancel(s_glance_timer); s_glance_timer = NULL; }
  layer_mark_dirty(s_canvas);
}
static void glance_timeout(void *data) { s_glance_timer = NULL; glance_close(); }
static void glance_keep(void) {
  if (s_glance_timer) app_timer_reschedule(s_glance_timer, GLANCE_MS);
  else s_glance_timer = app_timer_register(GLANCE_MS, glance_timeout, NULL);
}

static bool start_screen(void) { return s_heard && !s_review_open && !s_glance; }
static bool card_mode(void) {
  return ((s_display & DISP_CARDS) || s_follow) && s_review_open && !s_card_hidden && s_card_q[0] && !s_glance;
}

static bool deck_has_kids(int n) { return n + 1 < s_deck_count && s_deck_depth[n + 1] > s_deck_depth[n]; }

// A line shows when every deck above it in the tree is open.
static bool deck_shown(int n) {
  int d = s_deck_depth[n];
  for (int i = n - 1; i >= 0 && d > 0; i--) {
    if (s_deck_depth[i] < d) {
      if (!s_deck_open[i]) return false;
      d = s_deck_depth[i];
    }
  }
  return true;
}

static int deck_parent(int n) {
  for (int i = n - 1; i >= 0; i--) if (s_deck_depth[i] < s_deck_depth[n]) return i;
  return -1;
}

static void deck_move(int d) {
  int n = s_deck_sel;
  for (int i = 0; i < s_deck_count; i++) {
    n = (n + d + s_deck_count) % s_deck_count;
    if (deck_shown(n)) break;
  }
  s_deck_sel = n;
  if (s_status == ST_UNLOCK || s_status == ST_NO_DECK || s_status == ST_NONE_DUE) s_status = ST_READY;  // seen; moving on
  layer_mark_dirty(s_canvas);
}

// Select: a closed parent opens; anything else starts.
static void deck_select(void) {
  int n = s_deck_sel;
  if (deck_has_kids(n) && !s_deck_open[n]) { s_deck_open[n] = true; layer_mark_dirty(s_canvas); return; }
  s_deck_list = false;
  if ((s_display & DISP_START_KEEP)) s_follow_pending = true;
  send_input(START_DECK_BASE + n);
  layer_mark_dirty(s_canvas);
}

// Back: closes the open parent the selection is in, then the list.
static void deck_back(void) {
  int n = s_deck_sel;
  if (deck_has_kids(n) && s_deck_open[n]) { s_deck_open[n] = false; layer_mark_dirty(s_canvas); return; }
  int p = deck_parent(n);
  if (p >= 0) { s_deck_open[p] = false; s_deck_sel = p; layer_mark_dirty(s_canvas); return; }
  window_stack_pop(true);  // the list is the first screen: Back leaves, like any app
}

// A press while the card glance shows closes it and still does its job (grades as usual).
static void up_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (s_deck_list) { deck_move(-1); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_UP);
}
static void select_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (s_deck_list) { deck_select(); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_SELECT);
}
static void down_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (s_deck_list) { deck_move(1); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_DOWN);
}
// Back: a glance closes; the review (card or not) goes to the deck list, where the same deck
// carries on with the review; Back at the top of the list leaves.
static void back_click(ClickRecognizerRef r, void *c) {
  if (s_deck_list) deck_back();
  else if (s_glance) glance_close();
  else if (s_review_open && s_heard) {
    if (s_deck_count > 0) s_deck_list = true;  // the old list at once; the phone sends a fresh one
    send_input(IN_DECKS);
    layer_mark_dirty(s_canvas);
  }
  else window_stack_pop(true);
}
static void hold(int input) {
  dark_after_press();
  if (s_deck_list || start_screen()) return;
  glance_close(); send_input(input);
}
static void up_hold(ClickRecognizerRef r, void *c) { hold(IN_HOLD_UP); }
static void select_hold(ClickRecognizerRef r, void *c) { hold(IN_HOLD_SELECT); }
static void down_hold(ClickRecognizerRef r, void *c) { hold(IN_HOLD_DOWN); }

static void click_config(void *ctx) {
  window_single_click_subscribe(BUTTON_ID_UP, up_click);
  window_single_click_subscribe(BUTTON_ID_SELECT, select_click);
  window_single_click_subscribe(BUTTON_ID_DOWN, down_click);
  window_single_click_subscribe(BUTTON_ID_BACK, back_click);
  window_long_click_subscribe(BUTTON_ID_UP, 450, up_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_SELECT, 450, select_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_DOWN, 450, down_hold, NULL);
}

static uint32_t now_ms(void) {
  time_t sec; uint16_t ms;
  time_ms(&sec, &ms);
  return (uint32_t)sec * 1000 + ms;
}

static AppTimer *s_tap_timer;
static void single_tap_fire(void *data) { s_tap_timer = NULL; send_input(IN_TAP); }

// A tap waits briefly for a second tap only if both single and double tap do something.
static void on_tap(void) {
  static uint32_t last;
  s_looked_until = time(NULL) + WAKE_MS / 1000;  // a tap means they're looking: leave the light
  uint32_t t = now_ms();
  bool dbl = s_labels[IN_DOUBLE_TAP][0] != '\0', single = s_labels[IN_TAP][0] != '\0';
  if (dbl && last && t - last < DOUBLE_TAP_MS) {
    last = 0;
    if (s_tap_timer) { app_timer_cancel(s_tap_timer); s_tap_timer = NULL; }
    send_input(IN_DOUBLE_TAP);
    return;
  }
  last = t;
  if (!single) return;
  if (dbl) s_tap_timer = app_timer_register(DOUBLE_TAP_MS, single_tap_fire, NULL);
  else send_input(IN_TAP);
}

// Hold-to-scroll: the finger has stayed put long enough, so buzz and turn the slide into scrolling.
static AppTimer *s_hold_timer;
static bool s_scrolling;            // the hold has fired: a slide now scrolls, a lift toggles the card
static bool s_scrolled;            // ... and the finger has scrolled since
static bool hold_keeps(void) { return (s_display & DISP_HOLD_KEEP) && s_review_open; }
static void hold_fire(void *data) {
  s_hold_timer = NULL;
  s_scrolling = true;
  s_scrolled = false;
  buzz(1);  // always: it's the cue that the hold took
}

static void hold_cancel(void) {
  if (s_hold_timer) { app_timer_cancel(s_hold_timer); s_hold_timer = NULL; }
}

// Raw touch stream, same tap/swipe test as Last Light's companion app (works on Pebble Time 2).
// While the card shows: a slide scrolls it, a tap goes back to the remote.
static void glance_touch(const TouchEvent *e) {
  static int16_t gx0, gy0, glast;
  static bool gdown;
  static uint64_t gt0;
  if (e->type == TouchEvent_Touchdown) {
    gx0 = e->x; gy0 = e->y; glast = e->y; gdown = true;
    time_t sec; uint16_t ms; time_ms(&sec, &ms); gt0 = (uint64_t)sec * 1000 + ms;
    return;
  }
  if (!gdown) return;
  if (e->type == TouchEvent_PositionUpdate) {
    int y = s_glance_y - (e->y - glast);
    s_glance_y = y < 0 ? 0 : y > s_glance_max ? s_glance_max : y;
    glast = e->y;
    glance_keep();
    layer_mark_dirty(s_canvas);
    return;
  }
  if (e->type == TouchEvent_Liftoff) {
    gdown = false;
    if (abs(e->x - gx0) < 12 && abs(e->y - gy0) < 12) {
      time_t sec; uint16_t ms; time_ms(&sec, &ms);
      bool held = (uint64_t)sec * 1000 + ms - gt0 >= SCROLL_HOLD_MS;
      glance_close();
      if (held && hold_keeps()) { follow_set(true); layer_mark_dirty(s_canvas); }  // keep it showing
    }
  }
}

static void touch_handler(const TouchEvent *e, void *ctx) {
  static int16_t x0, y0, ylast;
  static bool down;
  if (s_glance) { hold_cancel(); glance_touch(e); down = false; return; }
  if (s_deck_list || start_screen()) return;  // these screens use the buttons only
  if (s_card_hidden && ((s_display & DISP_CARDS) || s_follow) && e->type == TouchEvent_Liftoff
      && abs(e->x - x0) < 12 && abs(e->y - y0) < 12) {
    s_card_hidden = false;  // a tap brings the card view back
    hold_cancel();
    down = false;
    layer_mark_dirty(s_canvas);
    return;
  }
  if (e->type == TouchEvent_Touchdown) {
    x0 = e->x; y0 = e->y; ylast = e->y; down = true; s_scrolling = false;
    hold_cancel();
    if (s_scroll == SCROLL_HOLD || hold_keeps()) s_hold_timer = app_timer_register(SCROLL_HOLD_MS, hold_fire, NULL);
    return;
  }
  if (e->type == TouchEvent_PositionUpdate && down) {
    if (s_scrolling) {
      // Finger up scrolls the card down (further), like dragging on the phone.
      int d = e->y - ylast;
      if (s_scroll == SCROLL_HOLD && abs(d) >= SCROLL_STEP_PX) {
        send_input(d < 0 ? IN_SCROLL_DOWN : IN_SCROLL_UP);
        ylast = e->y;
        s_scrolled = true;
      }
    } else if (s_hold_timer && (abs(e->x - x0) > 10 || abs(e->y - y0) > 10)) {
      hold_cancel();  // moved too soon: an ordinary swipe
    }
    return;
  }
  if (e->type != TouchEvent_Liftoff || !down) return;
  down = false;
  hold_cancel();
  if (s_scrolling) {  // a hold, not a tap: it scrolled, or (still) it keeps or stops the card
    s_scrolling = false;
    if (!s_scrolled && hold_keeps() && abs(e->x - x0) < 16 && abs(e->y - y0) < 16) {
      follow_set(!(s_follow && card_mode()));
      layer_mark_dirty(s_canvas);
    }
    return;
  }
  int dx = e->x - x0, dy = e->y - y0;
  if (abs(dx) < 12 && abs(dy) < 12) on_tap();
  else if (abs(dx) >= 30 && abs(dx) > abs(dy)) send_input(dx < 0 ? IN_SWIPE_LEFT : IN_SWIPE_RIGHT);
  else if (abs(dy) >= 30 && abs(dy) > abs(dx)) {
    if (s_scroll == SCROLL_SWIPE) send_input(dy < 0 ? IN_SCROLL_DOWN : IN_SCROLL_UP);
    else send_input(dy < 0 ? IN_SWIPE_UP : IN_SWIPE_DOWN);
  }
}

static void flick_handler(AccelAxisType axis, int32_t direction) { send_input(IN_FLICK); }

// Turns touch and flick on only when something is mapped to them.
static void apply_inputs(void) {
  bool want_touch = false;
  for (int i = IN_TAP; i <= IN_SWIPE_DOWN; i++) if (s_labels[i][0]) want_touch = true;
  if (s_labels[IN_DOUBLE_TAP][0] || s_scroll != SCROLL_OFF) want_touch = true;
  want_touch = want_touch && touch_service_is_enabled();
  bool want_flick = s_labels[IN_FLICK][0] != '\0';
  if (want_touch != s_touch) {
    if (want_touch) touch_service_subscribe(touch_handler, NULL); else touch_service_unsubscribe();
    s_touch = want_touch;
  }
  if (want_flick != s_flick) {
    if (want_flick) accel_tap_service_subscribe(flick_handler); else accel_tap_service_unsubscribe();
    s_flick = want_flick;
  }
}

// ------------------------------------------------------------------ drawing

static const char *status_text(void) {
  switch (s_status) {
    case ST_READY: return "Ready";
    case ST_NO_SHIZUKU: return "Start Shizuku on phone";
    case ST_NO_PERMISSION: return "Allow helper in Shizuku";
    case ST_CONNECTING: return "Phone starting up...";
    case ST_NOT_ANKIDROID: return "Open AnkiDroid reviews";
    case ST_NOT_FOUND:
      if (s_last_sent >= 0 && s_last_sent < N_INPUTS && label_is(s_labels[s_last_sent], "Show card"))
        return "No card to show. Check card access";
      return "Button not on screen";
    case ST_TAP_OFF: return "Turn on tap mode on phone";
    case ST_POCKET: return "Check pocket mode";
    case ST_UNLOCK: return "Unlock the phone to start";
    case ST_NO_DECK: return s_deck_count ? "Couldn't open that deck" : "Can't read your decks";
    case ST_NONE_DUE: return "No cards due";
    case ST_NO_UNDO: return "Nothing to undo";
    case ST_NO_ANSWER: return "Phone didn't take it";
    case ST_NO_HELPER: return "Can't reach phone helper";
    default: return "Waiting for phone...";
  }
}

static void draw_label(GContext *ctx, GRect box, const char *text, GFont font, GTextAlignment align,
                       bool hot, bool fail) {
  if (!text[0]) return;
#ifdef PBL_COLOR
  GColor c = label_color(text);
#else
  GColor c = GColorWhite;
#endif
  if (hot) {
    GSize sz = graphics_text_layout_get_content_size(text, font, box, GTextOverflowModeFill, align);
    int x = align == GTextAlignmentRight ? box.origin.x + box.size.w - sz.w - 4
          : align == GTextAlignmentCenter ? box.origin.x + (box.size.w - sz.w) / 2 - 4
          : box.origin.x - 4;
    GRect hl = GRect(x, box.origin.y + 3, sz.w + 8, sz.h + 4);
    graphics_context_set_fill_color(ctx, fail ? PBL_IF_COLOR_ELSE(GColorRed, GColorWhite) : c);
    graphics_fill_rect(ctx, hl, 4, GCornersAll);
    graphics_context_set_text_color(ctx, GColorBlack);
  } else {
    graphics_context_set_text_color(ctx, c);
  }
  graphics_draw_text(ctx, text, font, box, GTextOverflowModeFill, align, NULL);
}

static void draw_triangle(GContext *ctx, GPoint c, int dir) {
  // dir: 0 left, 1 right, 2 up, 3 down
  GPoint p[3];
  int s = 4;
  if (dir == 0) { p[0] = GPoint(c.x - s, c.y); p[1] = GPoint(c.x + s, c.y - s); p[2] = GPoint(c.x + s, c.y + s); }
  else if (dir == 1) { p[0] = GPoint(c.x + s, c.y); p[1] = GPoint(c.x - s, c.y - s); p[2] = GPoint(c.x - s, c.y + s); }
  else if (dir == 2) { p[0] = GPoint(c.x, c.y - s); p[1] = GPoint(c.x - s, c.y + s); p[2] = GPoint(c.x + s, c.y + s); }
  else { p[0] = GPoint(c.x, c.y + s); p[1] = GPoint(c.x - s, c.y - s); p[2] = GPoint(c.x + s, c.y - s); }
  GPathInfo info = { .num_points = 3, .points = p };
  GPath *path = gpath_create(&info);
  graphics_context_set_fill_color(ctx, GColorLightGray);
  gpath_draw_filled(ctx, path);
  gpath_destroy(path);
}

// The time without " AM" / " PM", so the digits stay big.
static const char *clock_text(void) {
  static char clock[8];
  clock_copy_time_string(clock, sizeof(clock));
  char *space = strchr(clock, ' ');
  if (space) *space = '\0';
  return clock;
}

// Big clock, top left, so the watch still tells the time while the remote is open.
static void draw_big_clock(GContext *ctx, int w, bool big) {
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(big ? FONT_KEY_LECO_42_NUMBERS : FONT_KEY_LECO_32_BOLD_NUMBERS),
                     GRect(4, big ? -8 : -6, w - 24, big ? 52 : 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
}

// What's wrong, along the bottom: red, or grey while just waiting for the phone's first answer.
// One line along the bottom, over the swipe legend, so nothing above it is covered.
static void draw_banner(GContext *ctx, int w, int h) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  const char *t = status_text();
  GSize ts = graphics_text_layout_get_content_size(t, f, GRect(0, 0, w - 24, 40), GTextOverflowModeTrailingEllipsis,
                                                   GTextAlignmentCenter);
  int pad = 8, bh = 22, bw = ts.w + 2 * pad;
  if (bw > w - 8) bw = w - 8;
  GRect r = GRect((w - bw) / 2, h - bh - 5, bw, bh);
  graphics_context_set_fill_color(ctx, (s_status == ST_WAITING || s_status == ST_NO_UNDO)
      ? PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite) : PBL_IF_COLOR_ELSE(GColorDarkCandyAppleRed, GColorWhite));
  graphics_fill_rect(ctx, r, bh / 2, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  // Gothic 14 bold sits 3 px low in its box: lift it so the gaps above and below match.
  graphics_draw_text(ctx, t, f, GRect(r.origin.x + pad, r.origin.y + 1, bw - 2 * pad, bh), GTextOverflowModeTrailingEllipsis,
                     GTextAlignmentCenter, NULL);
}

// Small clock and a grey note over a line, for the full-screen card and list screens.
static GSize text_size(const char *text, GFont font, int w);

// What's left, AnkiDroid style: "12 3 45" in blue, red and green, starting at x = left (or, with
// left < 0, ending at x = -left). Returns the width (0 if unknown, and then draws nothing).
static int draw_left_counts(GContext *ctx, int left, int y, GFont f, int gap) {
  if (!s_left_known) return 0;
#ifdef PBL_COLOR
  static const uint8_t ink[3] = { GColorPictonBlueARGB8, GColorSunsetOrangeARGB8, GColorGreenARGB8 };
#endif
  static char num[3][8];
  int tw[3], total = 2 * gap;
  for (int i = 0; i < 3; i++) {
    snprintf(num[i], sizeof(num[i]), "%d", s_left[i]);
    tw[i] = text_size(num[i], f, 200).w;
    total += tw[i];
  }
  int x = left >= 0 ? left : -left - total;
  for (int i = 0; i < 3; i++) {
    graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE((GColor){ .argb = ink[i] }, GColorWhite));
    graphics_draw_text(ctx, num[i], f, GRect(x, y, tw[i] + 4, 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    x += tw[i] + gap;
  }
  return total;
}

// The deck for the top line: the helper sends its full path ("Spanish::Vocab"), shown as
// "Spanish>Vocab". If it's too wide, the outermost parents go first, so the deck's own name
// always shows; then the count (if any) goes; the rest is cut with an ellipsis when drawn.
static void deck_heading(char *out, int size, const char *tag, int count, GFont f, int room) {
  static char path[96];
  int n = 0;
  for (const char *p = tag; *p && n < (int)sizeof(path) - 5; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2 && (unsigned char)p[2] == 0xB7) break;  // " · answer" is obvious here
    if (p[0] == ':' && p[1] == ':') { path[n++] = '>'; p++; }
    else path[n++] = *p;
  }
  path[n] = '\0';
  const char *from = path;
  for (int with_count = (count >= 0); with_count >= 0; with_count--) {
    from = path;
    for (;;) {
      if (with_count) snprintf(out, size, "%s%s%d", from, from[0] ? " \xc2\xb7 " : "", count);
      else snprintf(out, size, "%s", from);
      if (text_size(out, f, 1000).w <= room) return;
      const char *next = strchr(from, '>');  // drop the outermost parent
      if (!next) break;
      from = next + 1;
    }
  }
}

static void draw_header(GContext *ctx, int w, const char *tag) {
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), GRect(6, -2, 60, 22),
                     GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, tag, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(56, 1, w - 62, 18),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentRight, NULL);
  graphics_context_set_stroke_color(ctx, GColorDarkGray);
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));
}

static GSize text_size(const char *text, GFont font, int w);

#define HOW_ARROW 13  // width of the drawn arrow in a hint, with its gaps

// A hint such as "Tap>card   Hold>toggle card ", drawn with a small arrow for each ">", then an
// optional state word in its own colour. x is the left edge, or with x < 0 the hint is centred in w.
// Returns the width.
static int draw_how(GContext *ctx, int x, int y, int w, const char *how, GColor c,
                    const char *state, GColor state_c, bool state_bold) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14), fb = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  char part[48];
  int total = 0;
  for (int pass = 0; pass < 2; pass++) {
    int cx = pass ? (x >= 0 ? x : (w - total) / 2) : 0;
    const char *p = how;
    while (*p) {
      const char *gt = strchr(p, '>');
      int n = gt ? gt - p : (int)strlen(p);
      if (n > (int)sizeof(part) - 1) n = sizeof(part) - 1;
      memcpy(part, p, n); part[n] = '\0';
      int pw = text_size(part, f, 400).w;
      if (pass) {
        graphics_context_set_text_color(ctx, c);
        graphics_draw_text(ctx, part, f, GRect(cx, y, pw + 2, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
      }
      cx += pw;
      if (!gt) break;
      if (pass) {  // a small arrow pointing right, centred on the x-height
        int ay = y + 10, ax = cx + 3;
        graphics_context_set_stroke_color(ctx, c);
        graphics_draw_line(ctx, GPoint(ax, ay), GPoint(ax + 6, ay));
        graphics_draw_line(ctx, GPoint(ax + 6, ay), GPoint(ax + 3, ay - 3));
        graphics_draw_line(ctx, GPoint(ax + 6, ay), GPoint(ax + 3, ay + 3));
      }
      cx += HOW_ARROW;
      p = gt + 1;
    }
    if (state && state[0]) {
      GFont sf = state_bold ? fb : f;
      int sw = text_size(state, sf, 400).w;
      if (pass) {
        graphics_context_set_text_color(ctx, state_c);
        graphics_draw_text(ctx, state, sf, GRect(cx, y, sw + 2, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
      }
      cx += sw;
    }
    if (!pass) total = cx;
  }
  return total;
}

static void draw_footer(GContext *ctx, int w, int h, const char *how, GColor c) {
  graphics_context_set_stroke_color(ctx, GColorDarkGray);
  graphics_draw_line(ctx, GPoint(4, h - 20), GPoint(w - 5, h - 20));
  draw_how(ctx, -1, h - 19, w, how, c, NULL, c, false);
}

static GSize text_size(const char *text, GFont font, int w) {
  if (!text[0]) return GSize(0, 0);
  return graphics_text_layout_get_content_size(text, font, GRect(0, 0, w, 2000), GTextOverflowModeWordWrap, GTextAlignmentLeft);
}

// True if the text only uses Latin-1 letters (é, ñ, ü...). Bitham, the biggest font, has no
// others (no macrons, for example), so such cards start at Gothic.
static bool latin1_only(const char *t) {
  for (const unsigned char *p = (const unsigned char *)t; *p; p++) {
    if (*p >= 0xC4 && *p < 0xF8) return false;  // UTF-8 lead byte above U+00FF
  }
  return true;
}

static void draw_button_marks(GContext *ctx, int w, int h, bool card_sides);

// Card text sizes, biggest first: the question bold, the answer the same size in its own colour.
// Bitham only has Latin-1 letters, so other cards start at Gothic 28.
// Bitham 30 has no light weight, so at that size both are bold (the answer still in green).
#define CARD_TIERS 5
#define CARD_BITHAM 2  // tiers below this use Bitham
static const char *const CARD_Q_FONTS[CARD_TIERS] = { FONT_KEY_BITHAM_42_BOLD, FONT_KEY_BITHAM_30_BLACK,
                                                      FONT_KEY_GOTHIC_28_BOLD, FONT_KEY_GOTHIC_24_BOLD, FONT_KEY_GOTHIC_18_BOLD };
static const char *const CARD_A_FONTS[CARD_TIERS] = { FONT_KEY_BITHAM_42_LIGHT, FONT_KEY_BITHAM_30_BLACK,
                                                      FONT_KEY_GOTHIC_28, FONT_KEY_GOTHIC_24, FONT_KEY_GOTHIC_18 };

// True if every word fits on a line at this size (no word gets broken in the middle).
static bool words_fit(const char *t, GFont f, int w) {
  char word[48];
  while (*t) {
    while (*t == ' ' || *t == '\n') t++;
    int n = 0;
    while (t[n] && t[n] != ' ' && t[n] != '\n') n++;
    if (!n) break;
    int m = n < (int)sizeof(word) - 1 ? n : (int)sizeof(word) - 1;
    memcpy(word, t, m); word[m] = '\0';
    if (text_size(word, f, 2000).w > w) return false;
    t += n;
  }
  return true;
}

// Bitham 42's p, g and y hang below the height the SDK measures: room for them.
static int card_tail(int tier) { return tier == 0 ? 8 : tier == 1 ? 4 : 0; }

// Picks the biggest tier (from first to last) at which question and answer fit in view;
// returns the last one if none does. Fills the fonts and sizes.
static int card_fit(int first, int last, int tw, int view, GFont *fq, GFont *fa, GSize *qs, GSize *as, int *total) {
  if (first < CARD_BITHAM && !(latin1_only(s_card_q) && latin1_only(s_card_a))) first = CARD_BITHAM;
  // Short cards: the biggest Bitham size at which question and answer each stay on one
  // line, so "el paraguas" isn't split over two lines just to be big.
  for (int j = first; j <= last && j < CARD_BITHAM; j++) {
    GFont q = fonts_get_system_font(CARD_Q_FONTS[j]), a = fonts_get_system_font(CARD_A_FONTS[j]);
    if (strchr(s_card_q, '\n') || strchr(s_card_a, '\n')) break;
    if (text_size(s_card_q, q, 2000).w > tw || text_size(s_card_a, a, 2000).w > tw) continue;
    GSize sq = text_size(s_card_q, q, tw), sa = text_size(s_card_a, a, tw);
    sq.h += card_tail(j);
    int t = sq.h + 6 + (s_card_a[0] ? 8 + sa.h + 6 + card_tail(j) : 0);
    if (t > view) continue;
    *fq = q; *fa = a; *qs = sq; *as = sa; *total = t;
    return j;
  }
  int i = first;
  for (; i <= last; i++) {
    *fq = fonts_get_system_font(CARD_Q_FONTS[i]);
    *fa = fonts_get_system_font(CARD_A_FONTS[i]);
    if (i < last && !(words_fit(s_card_q, *fq, tw) && words_fit(s_card_a, *fa, tw))) continue;
    *qs = text_size(s_card_q, *fq, tw);
    *as = text_size(s_card_a, *fa, tw);
    qs->h += card_tail(i);
    *total = qs->h + 6 + (s_card_a[0] ? 8 + as->h + 6 + card_tail(i) : 0);
    if (*total <= view || i == last) break;
  }
  return i;
}

// The card glance, full screen: small clock and deck, question, answer, and how to get back.
static void draw_glance(GContext *ctx, int w, int h) {
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);

  // Card text first (it scrolls under the header and footer), then the header and footer on top.
  int top = 24, foot = 20, tw = w - 14, view = h - top - foot;
  // Short cards get big text: take the biggest size at which the whole card fits without
  // scrolling. Long cards fall back to the smallest, Gothic 24, and scroll.
  GFont f_q = NULL, f_a = NULL;
  GSize qs = GSize(0, 0), as = GSize(0, 0);
  int total = 0;
  card_fit(0, CARD_TIERS - 2, tw, view, &f_q, &f_a, &qs, &as, &total);  // smallest Gothic 24; longer cards scroll
  s_glance_max = total > view ? total - view : 0;
  if (s_glance_y > s_glance_max) s_glance_y = s_glance_max;
  int y = top - s_glance_y;
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, s_card_q, f_q, GRect(6, y, tw, qs.h + 6), GTextOverflowModeWordWrap,
                     GTextAlignmentLeft, NULL);
  if (s_card_a[0]) {
    y += qs.h + 8;
    graphics_context_set_stroke_color(ctx, GColorDarkGray);
    graphics_draw_line(ctx, GPoint(4, y), GPoint(w - 5, y));
    graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite));
    graphics_draw_text(ctx, s_card_a, f_a, GRect(6, y + 2, tw, as.h + 6), GTextOverflowModeWordWrap,
                       GTextAlignmentLeft, NULL);
  }

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, top - 1), 0, GCornerNone);
  graphics_fill_rect(ctx, GRect(0, h - foot, w, foot), 0, GCornerNone);
  static char deck[96], tag[112];
  strncpy(deck, s_card_tag, sizeof(deck) - 1);
  char *dot = strstr(deck, " \xc2\xb7 ");  // the helper adds " · question" / " · answer": obvious here
  if (dot) *dot = '\0';
  GFont f14 = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  int cw = s_review_open ? draw_left_counts(ctx, -(w - 6), 1, fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD), 4) : 0;
  deck_heading(tag, sizeof(tag), deck, -1, f14, w - 62 - (cw ? cw + 6 : 0));
  draw_header(ctx, w - (cw ? cw + 6 : 0), tag);
  graphics_context_set_stroke_color(ctx, GColorDarkGray);
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));
  if (s_review_open) draw_button_marks(ctx, w, h, true);
  bool keep = s_touch && (s_display & DISP_HOLD_KEEP) && s_review_open;
  const char *how = !s_touch ? ""
                  : s_glance_max > 0 ? (keep ? "Slide>more   Hold>toggle card off" : "Slide>more   Tap>back")
                  : keep ? "Tap>back   Hold>toggle card off"
                  : "Tap>back";
  draw_footer(ctx, w, h, how, GColorWhite);
}

// No review open and no deck list yet (asking the phone, starting a deck, or nothing due):
// big clock and what's happening. Any button asks for the deck list again.
static void draw_start(GContext *ctx, int w, int h, bool big) {
  draw_big_clock(ctx, w, big);
  if (s_status == ST_NONE_DUE) {  // not a problem: say so plainly, in the middle
    GFont fb = fonts_get_system_font(big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD);
    graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite));
    graphics_draw_text(ctx, "All reviews done", fb, GRect(6, big ? h / 2 - 18 : 38, w - 12, 70),
                       GTextOverflowModeWordWrap, GTextAlignmentCenter, NULL);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "Nothing is due in any deck", fonts_get_system_font(FONT_KEY_GOTHIC_14),
                       GRect(6, big ? h / 2 + 18 : 66, w - 12, 34), GTextOverflowModeWordWrap, GTextAlignmentCenter, NULL);
    // This session, as AnkiDroid sums up a day: cards, minutes, time per card.
    int ss = (int)(time(NULL) - s_session_start);
    if (s_cards > 0 && ss > 0) {
      static char line1[32], line2[32];
      int mins = (ss + 30) / 60;
      snprintf(line1, sizeof(line1), "%d card%s in %d min", s_cards, s_cards == 1 ? "" : "s", mins);
      snprintf(line2, sizeof(line2), "%d s per card", ss / s_cards);
      int y = h - (big ? 64 : 54);
      graphics_context_set_text_color(ctx, GColorWhite);
      graphics_draw_text(ctx, "This session", fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(6, y, w - 12, 18),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
      graphics_draw_text(ctx, line1, fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), GRect(6, y + 14, w - 12, 22),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
      graphics_context_set_text_color(ctx, GColorLightGray);
      graphics_draw_text(ctx, line2, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(6, y + 34, w - 12, 18),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
    }
    return;
  }
  GFont f_small = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  int y = big ? 52 : 40;
  bool blocked = s_status == ST_UNLOCK || s_status == ST_NONE_DUE || s_status == ST_NO_DECK || s_status == ST_TAP_OFF
              || s_status == ST_NO_HELPER || s_status == ST_NO_ANSWER;
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, blocked ? "No review open" : s_decks_asked && !s_deck_count ? "Getting your decks..." : "Opening...",
                     f_small, GRect(6, y, w - 12, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  if (s_deck_name[0] && !blocked) {  // the deck being opened
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, s_deck_name, fonts_get_system_font(big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD),
                       GRect(6, y + 14, w - 12, big ? 64 : 56), GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft, NULL);
  }
}

// Deck list, a collapsed tree: Up/Down choose, Select opens a parent (and starts it once open)
// or starts a deck, Back closes the open parent. Grey decks can't start now (phone locked and the
// deck isn't read aloud); grey parents still open.
static bool all_grey(void) {
  for (int i = 0; i < s_deck_count; i++) if (!s_deck_grey[i]) return false;
  return s_deck_count > 0;
}

static bool deck_pill(void) {
  return s_status == ST_UNLOCK || s_status == ST_NO_DECK || s_status == ST_NONE_DUE || s_status == ST_NO_HELPER
      || s_status == ST_NO_ANSWER || s_status == ST_TAP_OFF;
}

static void draw_decks(GContext *ctx, int w, int h) {
  draw_header(ctx, w, "Choose a deck");
  int row = 30, rows = (h - 24 - 20) / row;
  int vis[MAX_DECKS], nv = 0, sel = 0;
  for (int n = 0; n < s_deck_count; n++) {
    if (!deck_shown(n)) continue;
    if (n == s_deck_sel) sel = nv;
    vis[nv++] = n;
  }
  if (sel < s_deck_top) s_deck_top = sel;
  if (sel >= s_deck_top + rows) s_deck_top = sel - rows + 1;
  if (s_deck_top > nv - rows) s_deck_top = nv - rows > 0 ? nv - rows : 0;
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_24_BOLD);
  for (int i = 0; i < rows && s_deck_top + i < nv; i++) {
    int n = vis[s_deck_top + i], y = 24 + i * row;
    bool on = n == s_deck_sel;
    if (on) {
      graphics_context_set_fill_color(ctx, s_deck_grey[n] ? PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)
                                                          : PBL_IF_COLOR_ELSE(GColorCobaltBlue, GColorWhite));
      graphics_fill_rect(ctx, GRect(2, y + 1, w - 4, row - 2), 4, GCornersAll);
    }
    int x = 6 + 12 * (s_deck_depth[n] > 4 ? 4 : s_deck_depth[n]);
    GColor ink = on ? PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack) : GColorWhite;
    if (s_deck_grey[n]) ink = on ? PBL_IF_COLOR_ELSE(GColorLightGray, GColorDarkGray) : GColorDarkGray;
    if (deck_has_kids(n)) {  // > closed, v open
      int cy = y + row / 2;
      graphics_context_set_stroke_color(ctx, ink);
      graphics_context_set_stroke_width(ctx, 2);
      if (s_deck_open[n]) {
        graphics_draw_line(ctx, GPoint(x, cy - 2), GPoint(x + 4, cy + 2));
        graphics_draw_line(ctx, GPoint(x + 4, cy + 2), GPoint(x + 8, cy - 2));
      } else {
        graphics_draw_line(ctx, GPoint(x + 2, cy - 4), GPoint(x + 6, cy));
        graphics_draw_line(ctx, GPoint(x + 6, cy), GPoint(x + 2, cy + 4));
      }
      graphics_context_set_stroke_width(ctx, 1);
    }
    x += 12;
    int right = w - 6;
    if (s_deck_due[n] >= 0) {  // cards left, on the right
      static char due[8];
      snprintf(due, sizeof(due), "%d", s_deck_due[n]);
      GFont fd = fonts_get_system_font(FONT_KEY_GOTHIC_18);
      int dw = text_size(due, fd, 100).w;
      graphics_context_set_text_color(ctx, on ? ink : s_deck_grey[n] ? GColorDarkGray : GColorLightGray);
      graphics_draw_text(ctx, due, fd, GRect(w - 8 - dw - 2, y + 3, dw + 4, row), GTextOverflowModeFill,
                         GTextAlignmentRight, NULL);
      right = w - 8 - dw - 8;
    }
    graphics_context_set_text_color(ctx, ink);
    graphics_draw_text(ctx, s_deck_line[n], f, GRect(x, y - 2, right - x, row), GTextOverflowModeTrailingEllipsis,
                       GTextAlignmentLeft, NULL);
  }
  int n = s_deck_sel;
  const char *how = all_grey() ? "Phone locked: unlock it to start"
                  : (deck_has_kids(n) && !s_deck_open[n]) ? "Select>open"
                  : s_deck_grey[n] ? "Unlock the phone to start this"
                  : "Select>start";
  if (!deck_pill()) draw_footer(ctx, w, h, how, GColorLightGray);
}

// Where the Up, Select and Down buttons are, as heights on the screen.
static int button_y(int i, int h) { static const int pc[3] = { 26, 50, 73 }; return h * pc[i] / 100; }

// A thin upright U-turn arrow for Undo, pressed against the screen's right edge and centred on
// y, 1 px lines in white: shaped like an "n", the tail rises on the right, bends over, and the left
// leg comes down to an arrowhead (pointing back) that ends below where the tail starts.
static void draw_undo_mark(GContext *ctx, int w, int y) {
  int l = w - 5, r = w - 2, top = y - 7;  // the two sides sit close; the tail stops well above the head
  graphics_context_set_stroke_color(ctx, GColorWhite);
  graphics_draw_line(ctx, GPoint(l + 1, top), GPoint(r - 1, top));     // the bend
  graphics_draw_line(ctx, GPoint(r, top + 1), GPoint(r, y + 3));        // tail, ends a little above the head
  graphics_draw_line(ctx, GPoint(l, top + 1), GPoint(l, y + 8));        // leg down to the head
  graphics_draw_line(ctx, GPoint(l, y + 8), GPoint(l - 2, y + 6));      // arrow head
  graphics_draw_line(ctx, GPoint(l, y + 8), GPoint(l + 2, y + 6));
}

// What each button does while the card shows: a thin coloured line on the edge beside it
// (green Good, red Again, blue Easy, yellow Hard, white Show answer), or a U-turn for Undo.
static void draw_button_marks(GContext *ctx, int w, int h, bool card_sides) {
  for (int i = 0; i < 3; i++) {
    const char *l = s_labels[i];
    if (!l[0]) continue;
    int y = button_y(i, h);
    if (label_is(l, "Undo")) { draw_undo_mark(ctx, w, y); continue; }
    bool show = card_sides && !s_card_a[0] && is_grade(l);  // question side: any grade shows the answer
    GColor c = show ? GColorWhite : PBL_IF_COLOR_ELSE(label_color(l), GColorWhite);
#ifdef PBL_COLOR
    if (!show && gcolor_equal(c, GColorWhite)) c = GColorDarkGray;  // other actions: quiet grey
#endif
    graphics_context_set_fill_color(ctx, s_flash == i ? GColorWhite : c);
    graphics_fill_rect(ctx, GRect(w - 4, y - 13, 4, 26), 2, GCornersLeft);
  }
}

// The bottom line in card view: "Hold: card on" (on in green) while the card stays showing, or
// "Hold: toggle card off".
// The card view's bottom line: the time to go on the left (where you look during a review) and
// "Hold -> toggle card on/off" on the right, whichever of them there is.
static void draw_card_footer(GContext *ctx, int w, int h) {
  bool hold = s_touch && (s_display & DISP_HOLD_KEEP);
  int m = minutes_to_go();
  if (!hold && m < 0) return;
  graphics_context_set_stroke_color(ctx, GColorDarkGray);
  graphics_draw_line(ctx, GPoint(4, h - 20), GPoint(w - 5, h - 20));
  int hw = 0;
  const char *st = s_follow ? "on" : "off";
  GColor sc = s_follow ? PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite) : GColorLightGray;
  if (hold) hw = draw_how(ctx, 0, -1000, w, "Hold>toggle card ", GColorLightGray, st, sc, s_follow);  // measure
  if (m >= 0) {
    static char t[20];
    GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
    snprintf(t, sizeof(t), "%d min to go", m);
    int tw = text_size(t, f, 200).w;
    if (hold && 6 + tw + 10 + hw > w - 6) { snprintf(t, sizeof(t), "%d min", m); tw = text_size(t, f, 200).w; }
    if (!hold || 6 + tw + 10 + hw <= w - 6) {
      graphics_context_set_text_color(ctx, GColorWhite);
      graphics_draw_text(ctx, t, f, GRect(6, h - 19, tw + 4, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
      if (hold) { draw_how(ctx, w - 6 - hw, h - 19, w, "Hold>toggle card ", GColorLightGray, st, sc, s_follow); return; }
      return;
    }
  }
  draw_how(ctx, -1, h - 19, w, "Hold>toggle card ", GColorLightGray, st, sc, s_follow);
}

// The dot for the last press, just right of the small clock.
static void draw_dot(GContext *ctx) {
  if (s_dot < 0 || !s_labels[s_dot][0]) return;
  const char *l = s_labels[s_dot];
  (void)l;  // black-and-white watches: no colour to look up
  GColor c = PBL_IF_COLOR_ELSE(label_color(l), GColorWhite);
#ifdef PBL_COLOR
  if (label_is(l, "Undo") || gcolor_equal(c, GColorWhite)) c = GColorLightGray;
#endif
  int x = 6 + text_size(clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), 80).w + 9;
  graphics_context_set_fill_color(ctx, c);
  graphics_fill_circle(ctx, GPoint(x, 11), 5);
}

// Review on the watch: the card fills the screen, what the buttons do as marks on the right edge.
static void draw_card_mode(GContext *ctx, int w, int h) {
  static char tag[112];
  GFont f14 = fonts_get_system_font(FONT_KEY_GOTHIC_14), f14b = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  int cw = draw_left_counts(ctx, -(w - 6), 1, f14b, 4);
  deck_heading(tag, sizeof(tag), s_card_tag, -1, f14, w - 62 - (cw ? cw + 6 : 0));
  draw_header(ctx, w - (cw ? cw + 6 : 0), tag);
  graphics_context_set_stroke_color(ctx, GColorDarkGray);
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));
  draw_button_marks(ctx, w, h, true);
  draw_dot(ctx);
  int tw = w - 14;
  int top = 24, view = h - top - 22;
  GFont fq = NULL, fa = NULL;
  GSize qs = GSize(0, 0), as = GSize(0, 0);
  int total = 0;
  card_fit(0, CARD_TIERS - 1, tw, view, &fq, &fa, &qs, &as, &total);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, s_card_q, fq, GRect(6, top, tw, view), GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft, NULL);
  if (s_card_a[0]) {
    int y = top + qs.h + 7;  // clear of the tails of g, p and y
    if (y < top + view - 20) {
      graphics_context_set_stroke_color(ctx, GColorDarkGray);
      graphics_draw_line(ctx, GPoint(4, y), GPoint(tw + 6, y));
      graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite));
      graphics_draw_text(ctx, s_card_a, fa, GRect(6, y + 2, tw, top + view - y - 2), GTextOverflowModeTrailingEllipsis,
                         GTextAlignmentLeft, NULL);
    }
  }
  draw_card_footer(ctx, w, h);
}

// Which touch input shows the card, for the hint on the main screen (buttons and swipes already
// show their label), or NULL.
static const char *glance_hint(void) {
  if (((s_display & DISP_CARDS) || s_follow) && s_card_hidden && s_review_open && s_touch) return "Tap>card";
  if (label_is(s_labels[IN_TAP], "Show card")) return "Tap>card";
  if (label_is(s_labels[IN_DOUBLE_TAP], "Show card")) return "Double tap>card";
  if (label_is(s_labels[IN_FLICK], "Show card")) return "Flick>card";
  return NULL;
}

static void canvas_draw(Layer *layer, GContext *ctx, int w, int h);

// The note after the keep-showing toggle, over whatever screen is up.
static void draw_toast(GContext *ctx, int w, int h) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD);
  int bw = w - 40, bh = 28, x = 20, y = h / 2 - bh / 2;
  graphics_context_set_fill_color(ctx, PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite));
  graphics_fill_rect(ctx, GRect(x, y, bw, bh), 6, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  graphics_draw_text(ctx, s_toast, f, GRect(x + 4, y + 2, bw - 8, bh),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentCenter, NULL);
}

static void canvas_update(Layer *layer, GContext *ctx) {
  GRect b = layer_get_bounds(layer);
  canvas_draw(layer, ctx, b.size.w, b.size.h);
  if (s_toast) draw_toast(ctx, b.size.w, b.size.h);
}

static void canvas_draw(Layer *layer, GContext *ctx, int w, int h) {
  if (s_glance) { draw_glance(ctx, w, h); return; }
  bool big = w >= 180;
  if (s_deck_list) {
    draw_decks(ctx, w, h);
    if (deck_pill()) draw_banner(ctx, w, h);
    return;
  }
  if (start_screen()) {
    draw_start(ctx, w, h, big);
    if (s_status == ST_UNLOCK || s_status == ST_NO_DECK || s_status == ST_TAP_OFF
        || s_status == ST_NO_HELPER || s_status == ST_NO_ANSWER) {
      draw_banner(ctx, w, h);
    }
    return;
  }
  bool ok = s_status == ST_READY || s_status == ST_NO_UNDO;  // nothing to undo isn't a fault
  if (card_mode()) {
    draw_card_mode(ctx, w, h);
    if ((!ok && s_status != ST_WAITING) || s_status == ST_NO_UNDO) draw_banner(ctx, w, h);  // a press that failed must not go unseen
    return;
  }
  GFont f_click = fonts_get_system_font(big ? FONT_KEY_GOTHIC_24_BOLD : FONT_KEY_GOTHIC_18_BOLD);
  GFont f_hold = fonts_get_system_font(big ? FONT_KEY_GOTHIC_18 : FONT_KEY_GOTHIC_14);
  GFont f_small = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  GFont f_time = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);

  draw_big_clock(ctx, w, big);

  // Status: a green dot top right when all is well. A problem also gets a banner along the
  // bottom (drawn last, over the swipe legend), so its text never runs into the labels.
  graphics_context_set_fill_color(ctx, ok ? PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite)
                                          : PBL_IF_COLOR_ELSE(GColorRed, GColorWhite));
  graphics_fill_circle(ctx, GPoint(w - 8, 8), 4);
  const char *hint = glance_hint();
  if (hint) {  // how to see the card, under the status dot, right-aligned
    int hw = draw_how(ctx, 0, -1000, w, hint, GColorLightGray, NULL, GColorLightGray, false);  // measure (off screen)
    draw_how(ctx, w - 6 - hw, 12, w, hint, GColorLightGray, NULL, GColorLightGray, false);
  }

  // Button labels: click label above, "hold" label below, lined up with the three buttons.
  int ys[3] = { h * 26 / 100, h * 50 / 100, h * 73 / 100 };
  int col = w * (big ? 54 : 62) / 100;  // right column for labels
  for (int i = 0; i < 3; i++) {
    int ch = big ? 28 : 22;
    GRect click_box = GRect(w - col - 10, ys[i] - ch + 4, col, ch + 4);
    draw_label(ctx, click_box, s_labels[i], f_click, GTextAlignmentRight, s_flash == i, s_flash_fail);
    if (s_labels[3 + i][0]) {
      static char hold[LABEL_LEN + 6];
      snprintf(hold, sizeof(hold), "hold %s", s_labels[3 + i]);
      GRect hold_box = GRect(w - col - 10, ys[i] + 3, col, big ? 22 : 18);
      if (s_flash == 3 + i) {
        draw_label(ctx, hold_box, s_labels[3 + i], f_hold, GTextAlignmentRight, true, s_flash_fail);
      } else {
        graphics_context_set_text_color(ctx, GColorLightGray);
        graphics_draw_text(ctx, hold, f_hold, hold_box, GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentRight, NULL);
      }
    }
  }

  draw_button_marks(ctx, w, h, false);

  // On the left: cards left, time spent this session, and a guess at the time to go (cards left
  // at this session's pace, once a few cards are done; learning cards come back, so it's rough).
  int lw = w / 2 - 8;  // room for "cards left" even on small screens; the right labels start further in
  static char sess_t[12], togo_t[12];
  time_t now = time(NULL);
  int ss = (int)(now - s_session_start);
  if (ss < 0) ss = 0;
  bool live = s_display & DISP_LIVE;
  if (live) snprintf(sess_t, sizeof(sess_t), "%d:%02d", ss / 60 % 1000, ss % 60);
  else snprintf(sess_t, sizeof(sess_t), "%d", ss / 60);
  int m = minutes_to_go();
  bool guess = m >= 0;
  if (guess) snprintf(togo_t, sizeof(togo_t), "%d", m);
  int y = h * 22 / 100;
  // What's left in the deck, AnkiDroid's colours; nothing if the phone hasn't said.
  if (s_left_known) {
    GFont f_left = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);
    draw_left_counts(ctx, 6, y + (big ? 6 : 4), f_left, big ? 10 : 7);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "cards left", f_small, GRect(7, y + (big ? 30 : 22), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  }
  y = h * 50 / 100 + (big ? 8 : 4);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, sess_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, live ? "spent" : "min spent", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  if (guess) {
    y += big ? 42 : 36;
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, togo_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "min to go", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  }

  // Swipe legend along the bottom (touch watches only); a status pill takes its place.
  if (s_touch && ok && s_status != ST_NO_UNDO) {
    int lh = 18, ly = h - lh - 2, cw = w / 4;
    static const int order[4] = { IN_SWIPE_LEFT, IN_SWIPE_RIGHT, IN_SWIPE_UP, IN_SWIPE_DOWN };
    graphics_context_set_stroke_color(ctx, GColorDarkGray);
    graphics_draw_line(ctx, GPoint(4, ly - 2), GPoint(w - 5, ly - 2));
    for (int i = 0; i < 4; i++) {
      int in = order[i];
      draw_triangle(ctx, GPoint(i * cw + 7, ly + 8), i);
      if (s_flash == in) {
        draw_label(ctx, GRect(i * cw + 13, ly - 2, cw - 13, lh), s_labels[in], f_small,
                   GTextAlignmentLeft, true, s_flash_fail);
      } else {
#ifdef PBL_COLOR
        graphics_context_set_text_color(ctx, label_color(s_labels[in]));
#else
        graphics_context_set_text_color(ctx, GColorWhite);
#endif
        const char *txt = s_labels[in][0] ? s_labels[in] : "-";
        if (s_scroll == SCROLL_SWIPE && (in == IN_SWIPE_UP || in == IN_SWIPE_DOWN)) txt = "Scroll";
        graphics_draw_text(ctx, txt, f_small,
                           GRect(i * cw + 13, ly - 2, cw - 13, lh), GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentLeft, NULL);
      }
    }
  }
  if (!ok || s_status == ST_NO_UNDO) draw_banner(ctx, w, h);
}

static void tick(struct tm *t, TimeUnits u) {
  apply_inputs();  // touch may have been switched on or off in the watch's settings
  layer_mark_dirty(s_canvas);
}

// ------------------------------------------------------------------ app

static void window_load(Window *w) {
  Layer *root = window_get_root_layer(w);
  s_canvas = layer_create(layer_get_bounds(root));
  layer_set_update_proc(s_canvas, canvas_update);
  layer_add_child(root, s_canvas);
}

static void window_unload(Window *w) {
  layer_destroy(s_canvas);
}

#ifdef DEMO_SIMCOUNTS
// Emulator test only: the cards left fall by one every 2 s, as if the phone sent COUNTS after
// each grade, so "min to go" can be seen to appear after 3 cards.
static int s_sim = 0;
static void sim_counts(void *d) {
  s_left[0] = 12 - s_sim; s_left[1] = 3; s_left[2] = 45; s_left_known = true;
  left_changed(s_left[0] + s_left[1] + s_left[2]);
  s_sim++;
  layer_mark_dirty(s_canvas);
  if (s_sim < 8) app_timer_register(2000, sim_counts, NULL);
}
#endif

static void init(void) {
  for (int i = 0; i < N_INPUTS; i++) {
    if (persist_exists(i)) persist_read_string(i, s_labels[i], LABEL_LEN);
    else strncpy(s_labels[i], DEFAULT_LABELS[i], LABEL_LEN - 1);
  }
  if (persist_exists(PERSIST_VIBES)) s_vibes = persist_read_int(PERSIST_VIBES);
  if (persist_exists(PERSIST_SCROLL)) s_scroll = persist_read_int(PERSIST_SCROLL);
  if (persist_exists(PERSIST_VIBE_LEVEL)) s_vibe_level = persist_read_int(PERSIST_VIBE_LEVEL);
  if (persist_exists(PERSIST_DISPLAY)) s_display = persist_read_int(PERSIST_DISPLAY);
  s_session_start = s_card_start = time(NULL);
  // The phone may close and reopen the remote (AnkiDroid left the screen for a moment): carry on
  // the same session if it was left less than 10 minutes ago.
  if (persist_exists(PERSIST_LEFT_AT) && time(NULL) - persist_read_int(PERSIST_LEFT_AT) < SESSION_KEEP_S) {
    s_cards = persist_read_int(PERSIST_CARDS);
    s_session_start = persist_read_int(PERSIST_SESSION_START);
    s_last_card = persist_read_int(PERSIST_LAST_CARD);
    s_follow = persist_exists(PERSIST_FOLLOW) && persist_read_bool(PERSIST_FOLLOW);
  }
  if (persist_exists(PERSIST_PACE)) persist_read_data(PERSIST_PACE, s_pace, sizeof(s_pace));

  s_window = window_create();
  window_set_background_color(s_window, GColorBlack);
  window_set_click_config_provider(s_window, click_config);
  window_set_window_handlers(s_window, (WindowHandlers) { .load = window_load, .unload = window_unload });
  window_stack_push(s_window, true);

  app_message_register_inbox_received(inbox_received);
  app_message_register_outbox_sent(outbox_sent);
  app_message_register_outbox_failed(outbox_failed);
  app_message_open(1024, 64);  // room for a card glance

  apply_inputs();
  tick_timer_service_subscribe((s_display & DISP_LIVE) ? SECOND_UNIT : MINUTE_UNIT, tick);
  send_now(-1);  // hello: the helper answers with its status and labels
  // Opened by the phone because a review started in AnkiDroid: buzz so you know it's ready.
  // A full short pulse, whatever the buzz strength, so it's noticed while running.
  if (launch_reason() == APP_LAUNCH_PHONE) vibes_short_pulse();
#ifdef DEMO_SHOT
  s_status = DEMO_STATUS; s_cards = 23; s_session_start = time(NULL) - 1260; s_card_start = time(NULL) - 7; s_last_card = 9;
  if (DEMO_FLASH >= 0) { s_flash = DEMO_FLASH; s_flash_fail = false; }
#ifdef DEMO_FAIL
  s_flash_fail = true;
#endif
#ifdef DEMO_HIDDEN
  s_card_hidden = true;
#endif
#ifdef DEMO_TAP
  strncpy(s_labels[IN_TAP], DEMO_TAP, LABEL_LEN - 1);
  apply_inputs();
#endif
#ifdef DEMO_START
  s_heard = true; s_review_open = false; strncpy(s_deck_name, DEMO_START, sizeof(s_deck_name) - 1);
  s_decks_asked = true;
#endif
#ifdef DEMO_DECKS
  s_heard = true; s_review_open = false; s_decks_asked = true;
  show_decks(DEMO_DECKS);
#ifdef DEMO_OPEN
  s_deck_open[DEMO_OPEN] = true;
#endif
#ifdef DEMO_SEL
  s_deck_sel = DEMO_SEL;
#endif
#endif
#ifdef DEMO_REVIEW
  s_heard = true; s_review_open = true; s_deck_list = false;  // a review running, decks known
#endif
#ifdef DEMO_DOT
  s_dot = DEMO_DOT;
#endif
#ifdef DEMO_SIMCOUNTS
  sim_counts(NULL);
#endif
  s_display |= DISP_HOLD_KEEP | DISP_START_KEEP;
#ifdef DEMO_FOLLOW
  s_follow = true; s_heard = true;
#else
  s_follow = false;
#endif
#ifdef DEMO_COUNTS
  s_left_known = true; s_left[0] = 12; s_left[1] = 3; s_left[2] = 45;
#endif
#ifdef DEMO_TOAST
  s_toast = DEMO_TOAST;
#endif
#ifdef DEMO_CARDMODE
  s_display |= DISP_CARDS; s_heard = true;
#endif
#ifdef DEMO_CARD_Q
  strncpy(s_card_q, DEMO_CARD_Q, sizeof(s_card_q) - 1);
  strncpy(s_card_a, DEMO_CARD_A, sizeof(s_card_a) - 1);
  strncpy(s_card_tag, DEMO_CARD_TAG, sizeof(s_card_tag) - 1);
#if !defined(DEMO_CARDMODE) && !defined(DEMO_FOLLOW)
  s_glance = true;
#endif
#ifdef DEMO_GLANCE_Y
  s_glance_y = DEMO_GLANCE_Y;
#endif
#endif
#endif
}

static void deinit(void) {
  persist_write_int(PERSIST_LEFT_AT, (int32_t)time(NULL));
  persist_write_int(PERSIST_CARDS, s_cards);
  persist_write_int(PERSIST_SESSION_START, (int32_t)s_session_start);
  persist_write_int(PERSIST_LAST_CARD, s_last_card);
  persist_write_bool(PERSIST_FOLLOW, s_follow);
  persist_write_data(PERSIST_PACE, s_pace, sizeof(s_pace));
  tick_timer_service_unsubscribe();
  if (s_touch) touch_service_unsubscribe();
  if (s_flick) accel_tap_service_unsubscribe();
  window_destroy(s_window);
}

int main(void) {
  init();
  app_event_loop();
  deinit();
}
