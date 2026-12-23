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
  s_left[0] = 12 - n; s_left[1] = 3; s_left[2] = 45; s_left_known = true;
  left_changed(s_left[0] + s_left[1] + s_left[2]);
  redraw();
  if (++n < 8) app_timer_register(2000, demo_count, NULL);
}
#endif

static void demo(void) {
#ifdef DEMO
  s_status = DEMO_STATUS;
  s_flash = DEMO_FLASH;
  s_cards = 23;
  s_session_start = time(NULL) - 21 * 60;
  s_display |= DISP_HOLD_KEEP | DISP_START_KEEP;
  s_follow = false;
#ifdef DEMO_FAIL        // the flashing label failed
  s_flash_fail = true;
#endif
#ifdef DEMO_COUNTS      // cards left
  s_left_known = true; s_left[0] = 12; s_left[1] = 3; s_left[2] = 45;
#endif
#ifdef DEMO_PACE        // seconds per card, for "min to go"
  s_pace[0] = (Pace){ .key = 0, .tenths = DEMO_PACE * 10, .n = 9 };
#endif
#ifdef DEMO_SIMCOUNTS   // ... going down
  demo_count(NULL);
#endif
#ifdef DEMO_TAP         // what a single tap does, such as "Show card"
  strncpy(s_labels[IN_TAP], DEMO_TAP, LABEL_LEN - 1);
  apply_inputs();
#endif
#ifdef DEMO_START       // no review and no deck list yet: the deck being opened, or ""
  s_heard = true; s_review_open = false; s_decks_asked = true;
  strncpy(s_opening, DEMO_START, sizeof(s_opening) - 1);
#endif
#ifdef DEMO_DECKS       // the deck list, as the helper sends it
  s_heard = true; s_review_open = false; s_decks_asked = true;
  show_decks(DEMO_DECKS);
#ifdef DEMO_OPEN        // ... with this line opened
  s_deck_open[DEMO_OPEN] = true;
#endif
#ifdef DEMO_SEL         // ... and this one selected
  s_deck_sel = DEMO_SEL;
#endif
#endif
#ifdef DEMO_REVIEW      // a review is open, with the decks known
  s_heard = true; s_review_open = true; s_deck_list = false;
#endif
#ifdef DEMO_CARD_Q      // the card (with DEMO_CARD_A and DEMO_CARD_TAG): a glance, or else...
  strncpy(s_card_q, DEMO_CARD_Q, sizeof(s_card_q) - 1);
  strncpy(s_card_a, DEMO_CARD_A, sizeof(s_card_a) - 1);
  strncpy(s_card_tag, DEMO_CARD_TAG, sizeof(s_card_tag) - 1);
  s_glance = true;
#endif
#ifdef DEMO_GLANCE_Y    // the glance scrolled down
  s_glance_y = DEMO_GLANCE_Y;
#endif
#ifdef DEMO_CARDMODE    // ... always shown, by the setting
  s_display |= DISP_CARDS; s_heard = true; s_glance = false;
#endif
#ifdef DEMO_FOLLOW      // ... kept showing
  s_follow = true; s_heard = true; s_glance = false;
#endif
#ifdef DEMO_HIDDEN      // ... hidden again
  s_card_hidden = true;
#endif
#ifdef DEMO_DOT         // the last press
  s_dot = DEMO_DOT;
#endif
#ifdef DEMO_TOAST
  s_toast = DEMO_TOAST;
#endif
#endif
}
