#include "buttons.h"
#include "card.h"
#include "decks.h"
#include "feedback.h"
#include "send.h"

#define HOLD_MS 450
#define LOOKING_S 6
// When to switch the light off again: after a click, which is handled on release, and after a hold, which is
// handled while the button is still down.
#define DARK_AFTER_CLICK_MS 60
#define DARK_AFTER_HOLD_MS 700

static time_t s_looking_until;

void allow_light(void) { s_looking_until = time(NULL) + LOOKING_S; }

static void light_off(void *data) { light_enable(false); }

// PebbleOS lights the screen on every button press, and apps can't stop it. Unless "Light up with each press"
// is on, the app switches it off again straight after, so that it only blinks: light_enable(false) hands the
// light back to the system, which turns it off once no button is down. While a card shows, or after a tap on
// the screen, you're looking: it stays.
static void dark_after_press(void) {
  if ((app.display & DISPLAY_LIGHT) || card.glance || card_view_shows() || time(NULL) < s_looking_until) return;
  app_timer_register(DARK_AFTER_CLICK_MS, light_off, NULL);
  app_timer_register(DARK_AFTER_HOLD_MS, light_off, NULL);
}

// A press during a review. While a glance shows it closes that, and still does its job.
static void review_press(int input) {
  close_glance();
  send_input(input);
}

static void click(int input) {
  dark_after_press();
  if (deck_list.showing) {
    if (input == INPUT_SELECT) decks_select();
    else decks_move(input == INPUT_UP ? -1 : 1);
  } else if (no_review()) {
    send_input(INPUT_DECK_LIST);
  } else {
    review_press(input);
  }
}

static void hold(int input) {
  dark_after_press();
  if (deck_list.showing && input == INPUT_HOLD_SELECT) {  // reading aloud off or on; the phone answers with the new state
    buzz(1);
    send_input(INPUT_VOICE);
  } else if (!deck_list.showing && !no_review()) {
    review_press(input);
  }
}

static void up_click(ClickRecognizerRef recognizer, void *context) { click(INPUT_UP); }
static void select_click(ClickRecognizerRef recognizer, void *context) { click(INPUT_SELECT); }
static void down_click(ClickRecognizerRef recognizer, void *context) { click(INPUT_DOWN); }
static void up_hold(ClickRecognizerRef recognizer, void *context) { hold(INPUT_HOLD_UP); }
static void select_hold(ClickRecognizerRef recognizer, void *context) { hold(INPUT_HOLD_SELECT); }
static void down_hold(ClickRecognizerRef recognizer, void *context) { hold(INPUT_HOLD_DOWN); }

// A glance closes; a review goes to the deck list, where the same deck carries on with it; Back at the top of
// the list leaves.
static void back_click(ClickRecognizerRef recognizer, void *context) {
  if (deck_list.showing) {
    decks_back();
  } else if (card.glance) {
    close_glance();
  } else if (app.review_open && app.heard) {
    if (deck_list.count > 0) deck_list.showing = true;  // the old list at once; the phone sends a fresh one
    send_input(INPUT_DECK_LIST);
    redraw();
  } else {
    window_stack_pop(true);
  }
}

void subscribe_buttons(void *context) {
  window_single_click_subscribe(BUTTON_ID_UP, up_click);
  window_single_click_subscribe(BUTTON_ID_SELECT, select_click);
  window_single_click_subscribe(BUTTON_ID_DOWN, down_click);
  window_single_click_subscribe(BUTTON_ID_BACK, back_click);
  window_long_click_subscribe(BUTTON_ID_UP, HOLD_MS, up_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_SELECT, HOLD_MS, select_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_DOWN, HOLD_MS, down_hold, NULL);
}
