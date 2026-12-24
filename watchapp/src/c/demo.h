// Sample screens for pictures and emulator tests, included once by main.c before init(). It does
// nothing in normal builds. To use it, make src/c/demo_shot.h (never commit it) with DEMO_STATUS (an
// ST_ number), DEMO_FLASH (an input number, or -1) and any of the switches below, for example:
//   #define DEMO_STATUS 0
//   #define DEMO_FLASH -1
//   #define DEMO_COUNTS
//   #define DEMO_DECKS "0\tSpanish\t45\n1\tVocab\t12\n"
// The build doesn't notice a changed demo_shot.h by itself: run `pebble clean` first.
#pragma once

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
  app.left[0] = 12 - n; app.left[1] = 3; app.left[2] = 45; app.left_known = true;
  left_changed(app.left[0] + app.left[1] + app.left[2]);
  redraw();
  if (++n < 8) app_timer_register(2000, demo_count, NULL);
}
#endif

static void demo(void) {
#ifdef DEMO
  app.status = DEMO_STATUS;
  app.flash = DEMO_FLASH;
  app.cards = 23;
  app.session_start = time(NULL) - 21 * 60;
  app.display |= DISP_HOLD_KEEP | DISP_START_KEEP;
  app.follow = false;
#ifdef DEMO_FAIL        // the flashing label failed
  app.flash_fail = true;
#endif
#ifdef DEMO_COUNTS      // cards left
  app.left_known = true; app.left[0] = 12; app.left[1] = 3; app.left[2] = 45;
#endif
#ifdef DEMO_PACE        // seconds per card, for "min to go"
  app.pace[0] = (Pace){ .key = 0, .tenths = DEMO_PACE * 10, .n = 9 };
#endif
#ifdef DEMO_SIMCOUNTS   // ... going down
  demo_count(NULL);
#endif
#ifdef DEMO_TAP         // what a single tap does, such as "Show card"
  strncpy(app.labels[IN_TAP], DEMO_TAP, LABEL_LEN - 1);
  apply_inputs();
#endif
#ifdef DEMO_START       // no review and no deck list yet: the deck being opened, or ""
  app.heard = true; app.review_open = false; app.decks_asked = true;
  strncpy(app.opening, DEMO_START, sizeof(app.opening) - 1);
#endif
#ifdef DEMO_DECKS       // the deck list, as the helper sends it
  app.heard = true; app.review_open = false; app.decks_asked = true;
  show_decks(DEMO_DECKS);
#ifdef DEMO_OPEN        // ... with this line opened
  app.decks[DEMO_OPEN].open = true;
#endif
#ifdef DEMO_SEL         // ... and this one selected
  app.deck_sel = DEMO_SEL;
#endif
#endif
#ifdef DEMO_REVIEW      // a review is open, with the decks known
  app.heard = true; app.review_open = true; app.deck_list = false;
#endif
#ifdef DEMO_CARD_Q      // the card (with DEMO_CARD_A and DEMO_CARD_TAG): a glance, or else...
  strncpy(app.card_q, DEMO_CARD_Q, sizeof(app.card_q) - 1);
  strncpy(app.card_a, DEMO_CARD_A, sizeof(app.card_a) - 1);
  strncpy(app.card_tag, DEMO_CARD_TAG, sizeof(app.card_tag) - 1);
  app.glance = true;
#endif
#ifdef DEMO_GLANCE_Y    // the glance scrolled down
  app.glance_y = DEMO_GLANCE_Y;
#endif
#ifdef DEMO_CARDMODE    // ... always shown, by the setting
  app.display |= DISP_CARDS; app.heard = true; app.glance = false;
#endif
#ifdef DEMO_FOLLOW      // ... kept showing
  app.follow = true; app.heard = true; app.glance = false;
#endif
#ifdef DEMO_HIDDEN      // ... hidden again
  app.card_hidden = true;
#endif
#ifdef DEMO_DOT         // the last press
  app.dot = DEMO_DOT;
#endif
#ifdef DEMO_TOAST
  app.toast = DEMO_TOAST;
#endif
#ifdef DEMO_TEXT        // the smallest card text, 0-2
  app.display |= DEMO_TEXT << 7;
#endif
#ifdef DEMO_MUTED        // reading aloud is off
  app.display |= DISP_MUTED;
#endif
#ifdef DEMO_AUTOSCROLL   // "Scroll long cards by themselves" on
  app.display |= DISP_AUTOSCROLL;
  autoscroll_start();
#endif
#endif
}
