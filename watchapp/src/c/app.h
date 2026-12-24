// What the watch app and the phone app agree on (numbers, sizes), and the state that several files need.
// Everything else belongs to one file, and its header says how to use it:
//
//   main.c          start and end, and what is kept on the watch
//   send.c          presses on their way to the phone, in order
//   receive.c       what the phone sends
//   buttons.c       the buttons
//   touch.c         taps, swipes, holds on the screen, and the wrist flick
//   card.c          the card: when it shows, and how it scrolls
//   decks.c         the deck list
//   pace.c          how long the cards left will take
//   feedback.c      buzzes, labels that light up, the dot for the last press, short notes
//   screen.c        picks the screen to draw
//   draw_card.c, draw_decks.c, draw_remote.c, draw_status.c   draw one part each, with the helpers in draw.c
//   picture.c       cards in letters the watch doesn't have, drawn by the phone
//   demo.c          sample screens for pictures; empty in normal builds
#pragma once
#include <pebble.h>

// ---- Agreed with the phone app. The two are updated separately, so a number never changes its meaning.

// Inputs, as in WatchInputs.java. The first 13 do what is set for them on the phone. There is no room for a 14th of those:
// their labels take the message keys 10 to 22 and the places 0 to 12 on the watch, and the next input numbers are taken.
enum {
  INPUT_UP, INPUT_SELECT, INPUT_DOWN, INPUT_HOLD_UP, INPUT_HOLD_SELECT, INPUT_HOLD_DOWN,
  INPUT_TAP, INPUT_SWIPE_LEFT, INPUT_SWIPE_RIGHT, INPUT_SWIPE_UP, INPUT_SWIPE_DOWN, INPUT_FLICK, INPUT_DOUBLE_TAP,
  LABEL_COUNT,
  INPUT_SCROLL_UP = 13, INPUT_SCROLL_DOWN = 14,  // scroll the card on the phone
  // 15 was used by old versions
  INPUT_DECK_LIST = 16,                          // send the deck list
  INPUT_KEEP_CARD = 17, INPUT_DROP_CARD = 18,    // send every card from now on, or stop
  INPUT_VOICE = 19,                              // reading aloud off or on
  // On the watch only. 1000 + n starts line n of the deck list, which goes out as START_DECK = n.
  INPUT_START_DECK = 1000,
};

// How a press went, as in Status.java. From 100: found out by the watch itself.
enum {
  STATUS_READY = 0,
  STATUS_NOT_ANKIDROID = 4,
  STATUS_BUTTON_NOT_FOUND = 5,
  STATUS_NO_ACCESS = 6,
  STATUS_NOT_BY_EAR = 7,
  STATUS_NOTHING_TO_UNDO = 8,
  STATUS_LOCKED = 9,
  STATUS_NO_DECK = 10,
  STATUS_NOTHING_DUE = 11,
  STATUS_NO_ANSWER = 100,
  STATUS_WAITING = 101,
  STATUS_NO_PHONE_APP = 102,
};

// Settings made on the phone, as in Settings.java. BUZZ_ and DISPLAY_ are bits.
enum { BUZZ_PRESS = 1, BUZZ_HOLD = 2, BUZZ_TOUCH = 4, BUZZ_FAIL = 8 };
enum { SCROLL_OFF = 0, SCROLL_HOLD = 1, SCROLL_SWIPE = 2 };  // long cards: hold and slide, or swipe
enum {
  DISPLAY_LIGHT = 1,              // light up with each press
  DISPLAY_SECONDS = 2,            // the session time ticks; otherwise the screen only changes when something happens
  // 4 was used by old versions
  DISPLAY_CARDS = 8,              // always show the card
  DISPLAY_HOLD_FOR_CARD = 16,     // a hold on the screen (no slide) keeps the card showing, or stops it
  DISPLAY_CARD_AFTER_START = 32,  // a review started from the watch starts with the card showing
  DISPLAY_AUTOSCROLL = 64,        // a long card scrolls by itself (sliding always scrolls it)
  DISPLAY_TEXT_SIZE = 128 | 256,  // the smallest card text: 0, 1 or 2
  DISPLAY_MUTED = 512,            // not a setting: reading aloud is off
};
#define DISPLAY_TEXT_SIZE_SHIFT 7

#define LABEL_SIZE 13         // with the end mark
#define CARD_TEXT_SIZE 1024   // one side of a card; the phone sends up to 1000 bytes
#define DECK_TEXT_SIZE 1024   // the whole deck list; the phone sends up to 900 bytes
#define MAX_DECKS 48
// A whole card (two sides and its deck) comes in one message.
#define INBOX_SIZE 2300
#define OUTBOX_SIZE 128

// The room for a card on the screen. The phone is told of it, and draws pictures to fit (see picture.c).
#define CARD_EDGES 16   // left margin, and room on the right for the button marks
#define CARD_TOP 24     // where a card starts, below the header
#define CARD_BOTTOM 22  // room for the footer

// ---- State

typedef struct {
  int status;           // STATUS_...
  bool heard;           // any message has come since the app opened
  bool review_open;     // true until the phone says otherwise

  // Settings, made on the phone and kept on the watch
  char labels[LABEL_COUNT][LABEL_SIZE];  // what each input does ("Good"), "" = nothing
  int buzzes, buzz_strength;             // BUZZ_ bits; 0 light, 1 medium, 2 strong
  int scroll_mode, display;              // SCROLL_..., DISPLAY_ bits

  int cards_left[3];    // as AnkiDroid shows them: new (blue), learning (red), review (green)
  bool cards_left_known;
  int cards_graded;     // this session, as far as the watch can tell (see count_grade in send.c)
  time_t session_start;

  bool touch_on;        // the watch has a touch screen, and it is switched on
} App;
extern App app;

// main.c
void redraw(void);
uint32_t now_ms(void);
void save_setting(uint32_t key, int *setting, int value);
void start_clock(void);
// The labels are what the phone calls an action, and the only thing the watch knows about it.
bool label_starts_with(const char *label, const char *word);
bool is_grade(const char *label);
bool shows_card(const char *label);
// No review to show: none is open, or another deck is being opened (a press must not reach the old one).
bool no_review(void);

// Where things are kept on the watch. 0 to 12 are the labels; 107 was used up to 0.20.0. Never reuse a number:
// an update finds what the version before it kept.
enum {
  KEEP_BUZZES = 100, KEEP_DISPLAY = 101, KEEP_BUZZ_STRENGTH = 102, KEEP_SCROLL_MODE = 103,
  KEEP_CLOSED_AT = 104, KEEP_CARDS_GRADED = 105, KEEP_SESSION_START = 106, KEEP_CARD_KEPT = 108, KEEP_PACE = 109,
};
