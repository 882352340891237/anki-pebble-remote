// Buttons, touch and wrist flick. Back is never sent to the phone: it goes one screen back.
#include "app.h"

#define DOUBLE_TAP_MS 350
#define SCROLL_HOLD_MS 450
#define SCROLL_STEP_PX 24

// Card glance ("Show card" action): the helper answers with the card's text, shown full screen
// until any press, a tap, or GLANCE_MS without touching it.
#define GLANCE_MS 10000

static AppTimer *s_glance_timer;

// A short note after the switch, so it's clear which way it went.
static AppTimer *s_toast_timer;
static void toast_end(void *d) { s_toast_timer = NULL; app.toast = NULL; redraw(); }

// A short note over the screen for a moment.
void show_toast(const char *text) {
  app.toast = text;
  if (s_toast_timer) app_timer_cancel(s_toast_timer);
  s_toast_timer = app_timer_register(1500, toast_end, NULL);
  redraw();
}

// Switches the card view on or off.
static void follow_set(bool on) {
  app.follow = on;
  app.card_hidden = !on;
  follow_sync();
  buzz(1);
  show_toast(on ? "Card stays on" : "Card stays off");
}

// PebbleOS lights the screen on every button press, and apps can't stop it. Unless "backlight on
// presses" (DISP_LIGHT) is on, the remote switches it off again straight after, so that it only
// blinks: light_enable(false) hands the light back to the system, which turns it off once no button
// is down. While a card shows, and for WAKE_MS after a tap on the screen, you're looking: it stays.
#define WAKE_MS 6000

static time_t s_looked_until;
static void light_off(void *d) { light_enable(false); }

// Before handling a button press: switch off the light the press turned on.
static void dark_after_press(void) {
  if ((app.display & DISP_LIGHT) || app.glance || card_mode() || time(NULL) < s_looked_until) return;
  app_timer_register(60, light_off, NULL);   // a click (handled on release)
  app_timer_register(700, light_off, NULL);  // a hold, handled while the button is still down
}

static void glance_close(void) {
  if (!app.glance) return;
  app.glance = false;
  if (s_glance_timer) { app_timer_cancel(s_glance_timer); s_glance_timer = NULL; }
  redraw();
}

static void glance_timeout(void *data) { s_glance_timer = NULL; glance_close(); }

void glance_keep(void) {
  if (s_glance_timer) app_timer_reschedule(s_glance_timer, GLANCE_MS);
  else s_glance_timer = app_timer_register(GLANCE_MS, glance_timeout, NULL);
}

// A press while the card glance shows closes it and still does its job (grades as usual).
static void up_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (app.deck_list) { deck_move(-1); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_UP);
}

static void select_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (app.deck_list) { deck_select(); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_SELECT);
}

static void down_click(ClickRecognizerRef r, void *c) {
  dark_after_press();
  if (app.deck_list) { deck_move(1); return; }
  if (start_screen()) { send_input(IN_DECKS); return; }
  glance_close(); send_input(IN_DOWN);
}

// Back: a glance closes; the review (card or not) goes to the deck list, where the same deck
// carries on with the review; Back at the top of the list leaves.
static void back_click(ClickRecognizerRef r, void *c) {
  if (app.deck_list) deck_back();
  else if (app.glance) glance_close();
  else if (app.review_open && app.heard) {
    if (app.deck_count > 0) app.deck_list = true;  // the old list at once; the phone sends a fresh one
    send_input(IN_DECKS);
    redraw();
  }
  else window_stack_pop(true);
}

static void hold(int input) {
  dark_after_press();
  if (app.deck_list || start_screen()) return;
  glance_close(); send_input(input);
}

static void up_hold(ClickRecognizerRef r, void *c) { hold(IN_HOLD_UP); }
// On the deck list, holding Select turns reading aloud off or on (the phone answers with the new state).
static void select_hold(ClickRecognizerRef r, void *c) {
  if (app.deck_list) { dark_after_press(); buzz(1); send_input(IN_VOICE); return; }
  hold(IN_HOLD_SELECT);
}
static void down_hold(ClickRecognizerRef r, void *c) { hold(IN_HOLD_DOWN); }

void click_config(void *ctx) {
  window_single_click_subscribe(BUTTON_ID_UP, up_click);
  window_single_click_subscribe(BUTTON_ID_SELECT, select_click);
  window_single_click_subscribe(BUTTON_ID_DOWN, down_click);
  window_single_click_subscribe(BUTTON_ID_BACK, back_click);
  window_long_click_subscribe(BUTTON_ID_UP, 450, up_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_SELECT, 450, select_hold, NULL);
  window_long_click_subscribe(BUTTON_ID_DOWN, 450, down_hold, NULL);
}

static AppTimer *s_tap_timer;
static void single_tap_fire(void *data) { s_tap_timer = NULL; send_input(IN_TAP); }

// A tap waits briefly for a second tap only if both single and double tap do something.
static void on_tap(void) {
  static uint32_t last;
  s_looked_until = time(NULL) + WAKE_MS / 1000;  // a tap means they're looking: leave the light
  uint32_t t = now_ms();
  bool dbl = app.labels[IN_DOUBLE_TAP][0] != '\0', single = app.labels[IN_TAP][0] != '\0';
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
static bool s_scrolling;           // the hold has fired: a slide now scrolls, a lift toggles the card
static bool s_scrolled;            // ... and the finger has scrolled since
static bool hold_keeps(void) { return (app.display & DISP_HOLD_KEEP) && app.review_open; }

static void hold_fire(void *data) {
  s_hold_timer = NULL;
  s_scrolling = true;
  s_scrolled = false;
  buzz(1);  // always: it's the cue that the hold took
}

// Scrolls the card that shows (glance or card view) by d pixels, within its length.
static void card_scroll(int d) {
  int *y = app.glance ? &app.glance_y : &app.card_y, max = app.glance ? app.glance_max : app.card_max;
  int v = *y + d;
  *y = v < 0 ? 0 : v > max ? max : v;
  redraw();
}

// "Scroll long cards by themselves" (DISP_AUTOSCROLL, off unless switched on): after a pause, a line
// every AUTO_MS until the end. Sliding by hand stops it until the next card.
#define AUTO_WAIT_MS 4000
#define AUTO_MS 2000
#define AUTO_PX 24
static AppTimer *s_auto_timer;
static void auto_stop(void) { if (s_auto_timer) { app_timer_cancel(s_auto_timer); s_auto_timer = NULL; } }
static void auto_step(void *d) {
  s_auto_timer = NULL;
  bool on = app.glance || card_mode();
  int y = app.glance ? app.glance_y : app.card_y, max = app.glance ? app.glance_max : app.card_max;
  if (!on || y >= max) return;
  card_scroll(AUTO_PX);
  if (app.glance) glance_keep();  // still reading: don't close it under them
  s_auto_timer = app_timer_register(AUTO_MS, auto_step, NULL);
}
void autoscroll_start(void) {
  auto_stop();
  if (app.display & DISP_AUTOSCROLL) s_auto_timer = app_timer_register(AUTO_WAIT_MS, auto_step, NULL);
}

static void hold_cancel(void) {
  if (s_hold_timer) { app_timer_cancel(s_hold_timer); s_hold_timer = NULL; }
}

// While the card shows: a slide scrolls it, a tap goes back to the remote.
static void glance_touch(const TouchEvent *e) {
  static int16_t gx0, gy0, glast;
  static bool gdown;
  static uint32_t gt0;
  if (e->type == TouchEvent_Touchdown) {
    gx0 = e->x; gy0 = e->y; glast = e->y; gdown = true; gt0 = now_ms();
    return;
  }
  if (!gdown) return;
  if (e->type == TouchEvent_PositionUpdate) {
    if (e->y != glast) auto_stop();
    card_scroll(-(e->y - glast));
    glast = e->y;
    glance_keep();
    return;
  }
  if (e->type == TouchEvent_Liftoff) {
    gdown = false;
    if (abs(e->x - gx0) < 12 && abs(e->y - gy0) < 12) {
      bool held = now_ms() - gt0 >= SCROLL_HOLD_MS;
      glance_close();
      if (held && hold_keeps()) { follow_set(true); redraw(); }  // keep it showing
    }
  }
}

// The top right corner of the remote screen, where the speaker is: big enough to hit while walking.
static bool voice_spot(int x, int y) { return x >= PBL_DISPLAY_WIDTH - 50 && y < 32; }

static void touch_handler(const TouchEvent *e, void *ctx) {
  static int16_t x0, y0, ylast;
  static bool down;
  if (app.glance) { hold_cancel(); glance_touch(e); down = false; return; }
  if (app.deck_list || start_screen()) return;  // these screens use the buttons only
  if (app.card_hidden && ((app.display & DISP_CARDS) || app.follow) && e->type == TouchEvent_Liftoff
      && abs(e->x - x0) < 12 && abs(e->y - y0) < 12) {
    app.card_hidden = false;  // a tap brings the card view back
    hold_cancel();
    down = false;
    redraw();
    return;
  }
  if (e->type == TouchEvent_Touchdown) {
    x0 = e->x; y0 = e->y; ylast = e->y; down = true; s_scrolling = false;
    hold_cancel();
    bool long_card = card_mode() && app.card_max > 0;  // a slide after the hold scrolls it, whatever the setting
    if (app.scroll == SCROLL_HOLD || hold_keeps() || long_card) s_hold_timer = app_timer_register(SCROLL_HOLD_MS, hold_fire, NULL);
    return;
  }
  if (e->type == TouchEvent_PositionUpdate && down) {
    if (s_scrolling) {
      // Finger up scrolls the card down (further), like dragging on the phone.
      int d = e->y - ylast;
      if (card_mode() && app.card_max > 0) {  // the card is on the watch: scroll it there, never the phone
        if (d) { auto_stop(); card_scroll(-d); ylast = e->y; s_scrolled = true; }
      } else if (app.scroll == SCROLL_HOLD && abs(d) >= SCROLL_STEP_PX) {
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
      follow_set(!card_mode());
      redraw();
    }
    return;
  }
  int dx = e->x - x0, dy = e->y - y0;
  if (abs(dx) < 12 && abs(dy) < 12 && !card_mode() && voice_spot(x0, y0)) {
    send_input(IN_VOICE);  // the speaker by the clock: reading aloud off or on, never a grade
    return;
  }
  if (abs(dx) < 12 && abs(dy) < 12) on_tap();
  else if (abs(dx) >= 30 && abs(dx) > abs(dy)) send_input(dx < 0 ? IN_SWIPE_LEFT : IN_SWIPE_RIGHT);
  else if (abs(dy) >= 30 && abs(dy) > abs(dx)) {
    if (app.scroll == SCROLL_SWIPE && card_mode() && app.card_max > 0) {
      auto_stop();
      card_scroll(dy < 0 ? 80 : -80);  // a page, less a line or two
    } else if (app.scroll == SCROLL_SWIPE) send_input(dy < 0 ? IN_SCROLL_DOWN : IN_SCROLL_UP);
    else send_input(dy < 0 ? IN_SWIPE_UP : IN_SWIPE_DOWN);
  }
}

static void flick_handler(AccelAxisType axis, int32_t direction) {
  if (!app.deck_list && !start_screen()) send_input(IN_FLICK);  // those screens use the buttons only
}

static bool s_flick;  // listening for wrist flicks

// Turns touch on where the watch has it, and the wrist flick only when it does something.
void apply_inputs(void) {
  // Touch is always wanted where there is any: at least a tap on the speaker turns reading aloud off or on.
  bool want_touch = touch_service_is_enabled();
  bool want_flick = app.labels[IN_FLICK][0] != '\0';
  if (want_touch != app.touch) {
    if (want_touch) touch_service_subscribe(touch_handler, NULL); else touch_service_unsubscribe();
    app.touch = want_touch;
  }
  if (want_flick != s_flick) {
    if (want_flick) accel_tap_service_subscribe(flick_handler); else accel_tap_service_unsubscribe();
    s_flick = want_flick;
  }
}

void inputs_off(void) {
  if (app.touch) touch_service_unsubscribe();
  if (s_flick) accel_tap_service_unsubscribe();
}
