// What the files of the watch app share: the state in `app`, and each file's functions.
//
//   main.c   the app itself: settings kept on the watch, start and end
//   link.c   messages to and from the phone helper
//   input.c  buttons, touch and wrist flick
//   decks.c  the deck list
//   pace.c   how long the cards left will take
//   draw.c   everything on the screen
//   picture.c  cards in letters the watch doesn't have, drawn by the phone
#pragma once
#include <pebble.h>

// Inputs, numbered as in WatchInputs.java on the phone. The first 13 can be set to an action there.
enum { IN_UP, IN_SELECT, IN_DOWN, IN_HOLD_UP, IN_HOLD_SELECT, IN_HOLD_DOWN,
       IN_TAP, IN_SWIPE_LEFT, IN_SWIPE_RIGHT, IN_SWIPE_UP, IN_SWIPE_DOWN, IN_FLICK, IN_DOUBLE_TAP,
       N_INPUTS,
       IN_SCROLL_UP = 13, IN_SCROLL_DOWN = 14,  // scroll the card on the phone
       IN_DECKS = 16,                           // send the deck list
       IN_FOLLOW_ON = 17, IN_FOLLOW_OFF = 18,   // send every card from now on, or stop
       IN_VOICE = 19,                           // reading aloud off or on (Hold Select on the deck list)
       START_DECK_BASE = 1000 };                // 1000 + n: start line n of the deck list (START_DECK = n)

// Helper status codes (Remote, TapService and Start in the helper), plus watch-side ones from 100.
enum { ST_READY = 0, ST_NOT_ANKIDROID = 4, ST_NOT_FOUND = 5, ST_TAP_OFF = 6, ST_LOCKED = 7,
       ST_NO_UNDO = 8, ST_UNLOCK = 9, ST_NO_DECK = 10, ST_NONE_DUE = 11,
       ST_NO_ANSWER = 100, ST_WAITING = 101, ST_NO_HELPER = 102 };

// Settings, made in the helper and remembered here. All but the scrolling and strength are bit masks.
enum { VIBE_CLICK = 1, VIBE_HOLD = 2, VIBE_TOUCH = 4, VIBE_FAIL = 8 };  // which presses buzz, and failures
enum { SCROLL_OFF = 0, SCROLL_HOLD = 1, SCROLL_SWIPE = 2 };             // long cards: hold and slide, or swipe
enum { DISP_LIGHT = 1,         // backlight on presses (see dark_after_press)
       DISP_LIVE = 2,          // seconds tick; otherwise the screen only changes when something happens
       DISP_CARDS = 8,         // always show the card (4 was used by old versions)
       DISP_HOLD_KEEP = 16,    // a hold on the screen (no slide) keeps the card showing, or stops it
       DISP_START_KEEP = 32,   // a review started from the watch starts with the card showing
       DISP_AUTOSCROLL = 64,   // a long card scrolls by itself, slowly (sliding always scrolls it)
       DISP_TEXT = 128 | 256,  // the smallest card text, 0-2 (see card_min_tier)
       DISP_MUTED = 512 };     // not a setting: the helper says reading aloud is off

// Kept on the watch. 0 to 12 are the input labels; 107 was used up to 0.20.0.
enum { PERSIST_VIBES = 100, PERSIST_DISPLAY = 101, PERSIST_VIBE_LEVEL = 102, PERSIST_SCROLL = 103,
       PERSIST_LEFT_AT = 104, PERSIST_CARDS = 105, PERSIST_SESSION_START = 106, PERSIST_FOLLOW = 108,
       PERSIST_PACE = 109 };

#define LABEL_LEN 13
#define MAX_DECKS 48
#define PACE_SLOTS 8

typedef struct {
  const char *name;
  uint8_t depth;  // 0 = top level
  int due;        // cards left in the deck and its subdecks, -1 = not sent
  bool grey;      // can't start now (phone locked, and it isn't read aloud)
  bool open;      // its subdecks show
} Deck;

typedef struct { uint32_t key; uint16_t tenths; uint16_t n; } Pace;  // deck, seconds per card x 10, cards seen

typedef struct {
  // ---- From the helper
  int status;
  bool heard;           // any message has come since the app opened
  bool review_open;     // true until the helper says otherwise
  char labels[N_INPUTS][LABEL_LEN];  // what each input does ("Good"), "" = nothing
  int vibes, vibe_level;             // level: 0 light, 1 medium, 2 strong
  int scroll, display;
  int left[3];          // cards left as AnkiDroid shows them: new (blue), learning (red), review (green)
  bool left_known;

  // ---- The card. A glance ("Show card") lasts until a press. The card view stays: with DISP_CARDS, or
  // with `follow`, which a hold switches and a review started from the watch can start with.
  char card_tag[96], card_q[1024], card_a[1024];  // deck, question, answer ("" while it isn't showing)
  int picture_h;        // the card is a picture of this height (see picture.c), or 0: it is text
  bool glance;
  int glance_y, glance_max;                     // how far it is scrolled, and can be
  int card_y, card_max;                         // the same for the card view
  bool follow;
  bool follow_pending;  // switch it on once the picked deck opens
  bool card_hidden;     // the card view is put away; a tap brings it back

  // ---- The deck list, a tree that starts closed
  Deck decks[MAX_DECKS];
  int deck_count, deck_sel, deck_top;  // deck_top: first line in view
  bool deck_list;       // it is showing
  bool decks_asked;     // asked for since the last review
  char opening[48];     // the picked deck, until it is open or has failed

  // ---- For a moment
  int flash;            // the input whose label lights up, or -1
  bool flash_fail;
  int dot;              // the last press, shown as a dot in the card view, or -1
  const char *toast;
  int last_sent;        // the last input sent, to word its failure

  // ---- This session, and the pace remembered for "min to go"
  int cards;            // graded, as far as the watch can tell (see note_sent)
  time_t session_start;
  Pace pace[PACE_SLOTS];

  bool touch;           // the touch screen is in use
} App;
extern App app;

// main.c
void redraw(void);
bool label_is(const char *label, const char *word);
bool is_grade(const char *l);
bool start_screen(void);
bool card_mode(void);
void tick(struct tm *t, TimeUnits u);
// link.c
void buzz(int pulses);
uint32_t now_ms(void);
void flash(int input, bool fail);
void send_now(int input);
void send_input(int input);
void follow_sync(void);
void show_toast(const char *text);
void outbox_sent(DictionaryIterator *it, void *ctx);
void outbox_failed(DictionaryIterator *it, AppMessageResult reason, void *ctx);
void inbox_received(DictionaryIterator *it, void *ctx);
// input.c
void glance_keep(void);
void autoscroll_start(void);
void click_config(void *ctx);
void apply_inputs(void);
void inputs_off(void);
// decks.c
void show_decks(const char *text);
bool deck_has_kids(int n);
bool deck_shown(int n);
void deck_move(int d);
void deck_select(void);
void deck_back(void);
// pace.c
void left_changed(int total);
void pace_reset(void);
int minutes_to_go(void);  // -1 = nothing to go on yet
// draw.c
#define CARD_EDGES 16   // left margin, and room on the right for the button marks
#define CARD_TOP 24     // where a card starts, below the header
#define CARD_BOTTOM 22  // room for the footer
#define LINE_COLOR PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)  // dark grey lines are invisible in black and white
void canvas_update(Layer *layer, GContext *ctx);
// picture.c
void picture_part(const uint8_t *d, int n);
void picture_clear(void);
void picture_draw(GContext *ctx, int x, int y);
