// Sample screens for pictures and emulator tests. It does nothing in normal builds. To use it, make
// src/c/demo_shot.h (never commit it) with DEMO_STATUS (a STATUS_ number), DEMO_FLASH (an input number, or -1)
// and any of the switches below, for example:
//   #define DEMO_STATUS 0
//   #define DEMO_FLASH -1
//   #define DEMO_COUNTS
//   #define DEMO_DECKS "0\tSpanish\t45\n1\tVocab\t12\n"
// The build doesn't notice a changed demo_shot.h by itself: run `pebble clean` first.
#include "demo.h"
#include "card.h"
#include "decks.h"
#include "feedback.h"
#include "pace.h"
#include "touch.h"

#if defined(__has_include)
#if __has_include("demo_shot.h")
#include "demo_shot.h"
#define DEMO
#endif
#endif

#ifdef DEMO_SIMCOUNTS
// The cards left fall by one every 2 s, as if the phone sent COUNTS after each grade.
static void demo_count(void *d) {
  static int n;
  app.cards_left[0] = 12 - n; app.cards_left[1] = 3; app.cards_left[2] = 45; app.cards_left_known = true;
  pace_cards_left(app.cards_left[0] + app.cards_left[1] + app.cards_left[2]);
  redraw();
  if (++n < 8) app_timer_register(2000, demo_count, NULL);
}
#endif

void show_demo(void) {
#ifdef DEMO
  app.status = DEMO_STATUS;
  feedback.lit_input = DEMO_FLASH;
  app.cards_graded = 23;
  app.session_start = time(NULL) - 21 * 60;
  app.display |= DISPLAY_HOLD_FOR_CARD | DISPLAY_CARD_AFTER_START;
  card.kept = false;
#ifdef DEMO_FAIL        // the flashing label failed
  feedback.lit_as_failed = true;
#endif
#ifdef DEMO_COUNTS      // cards left
  app.cards_left_known = true; app.cards_left[0] = 12; app.cards_left[1] = 3; app.cards_left[2] = 45;
#endif
#ifdef DEMO_PACE        // seconds per card, for "min to go"
  pace_pretend(DEMO_PACE);
#endif
#ifdef DEMO_SIMCOUNTS   // ... going down
  demo_count(NULL);
#endif
#ifdef DEMO_TAP         // what a single tap does, such as "Show card"
  strncpy(app.labels[INPUT_TAP], DEMO_TAP, LABEL_SIZE - 1);
  update_touch_and_flick();
#endif
#ifdef DEMO_START       // no review and no deck list yet: the deck being opened, or ""
  app.heard = true; app.review_open = false; deck_list.asked = true;
  strncpy(deck_list.opening, DEMO_START, sizeof(deck_list.opening) - 1);
#endif
#ifdef DEMO_DECKS       // the deck list, as the helper sends it
  app.heard = true; app.review_open = false; deck_list.asked = true;
  decks_receive(DEMO_DECKS);
#ifdef DEMO_OPEN        // ... with this line opened
  deck_list.decks[DEMO_OPEN].open = true;
#endif
#ifdef DEMO_SEL         // ... and this one selected
  deck_list.selected = DEMO_SEL;
#endif
#endif
#ifdef DEMO_REVIEW      // a review is open, with the decks known
  app.heard = true; app.review_open = true; deck_list.showing = false;
#endif
#ifdef DEMO_CARD_Q      // the card (with DEMO_CARD_A and DEMO_CARD_TAG): a glance, or else...
  strncpy(card.question, DEMO_CARD_Q, sizeof(card.question) - 1);
  strncpy(card.answer, DEMO_CARD_A, sizeof(card.answer) - 1);
  strncpy(card.deck, DEMO_CARD_TAG, sizeof(card.deck) - 1);
  card.glance = true;
#endif
#ifdef DEMO_GLANCE_Y    // the glance scrolled down
  card.glance_scroll.y = DEMO_GLANCE_Y;
#endif
#ifdef DEMO_CARDMODE    // ... always shown, by the setting
  app.display |= DISPLAY_CARDS; app.heard = true; card.glance = false;
#endif
#ifdef DEMO_FOLLOW      // ... kept showing
  card.kept = true; app.heard = true; card.glance = false;
#endif
#ifdef DEMO_HIDDEN      // ... hidden again
  card.hidden = true;
#endif
#ifdef DEMO_DOT         // the last press
  feedback.dot_input = DEMO_DOT;
#endif
#ifdef DEMO_TOAST
  feedback.note = DEMO_TOAST;
#endif
#ifdef DEMO_TEXT        // the smallest card text, 0-2
  app.display |= DEMO_TEXT << DISPLAY_TEXT_SIZE_SHIFT;
#endif
#ifdef DEMO_MUTED        // reading aloud is off
  app.display |= DISPLAY_MUTED;
#endif
#ifdef DEMO_AUTOSCROLL   // "Scroll long cards by themselves" on
  app.display |= DISPLAY_AUTOSCROLL;
  autoscroll_start();
#endif
#endif
}
