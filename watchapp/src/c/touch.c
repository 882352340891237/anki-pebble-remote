#include "touch.h"
#include "buttons.h"
#include "card.h"
#include "decks.h"
#include "feedback.h"
#include "send.h"

#define DOUBLE_TAP_MS 350
#define HOLD_MS 450
// How far a finger may move, in pixels, for a tap; for a hold, before and after it took; and at least, for a swipe.
#define TAP_SLOP 12
#define HOLD_SLOP 11
#define STILL_SLOP 16
#define SWIPE_LEAST 30
#define SCROLL_STEP_PX 24  // a slide this long is one scroll step on the phone
#define PAGE_PX 80         // a swipe that scrolls: a page, less a line or two
// The top right corner of the remote screen, where the speaker is: big enough to hit while walking.
#define SPEAKER_WIDTH 50
#define SPEAKER_HEIGHT 32

static struct {
  GPoint start;
  int last_y;
  uint32_t start_ms;
  bool down;
  bool held;      // long enough: a slide now scrolls, and lifting the finger keeps or stops the card
  bool scrolled;  // ... and it has scrolled since
} s_finger;
static AppTimer *s_tap_timer, *s_hold_timer;
static bool s_flick_on;

static bool moved_less(const TouchEvent *event, int slop) {
  return abs(event->x - s_finger.start.x) < slop && abs(event->y - s_finger.start.y) < slop;
}

static void single_tap(void *data) {
  s_tap_timer = NULL;
  send_input(INPUT_TAP);
}

// A tap waits briefly for a second tap only if both single and double tap do something.
static void on_tap(void) {
  static uint32_t last_tap;
  allow_light();
  uint32_t now = now_ms();
  bool has_double = app.labels[INPUT_DOUBLE_TAP][0] != '\0', has_single = app.labels[INPUT_TAP][0] != '\0';
  if (has_double && last_tap && now - last_tap < DOUBLE_TAP_MS) {
    last_tap = 0;
    if (s_tap_timer) app_timer_cancel(s_tap_timer);
    s_tap_timer = NULL;
    send_input(INPUT_DOUBLE_TAP);
    return;
  }
  last_tap = now;
  if (!has_single) return;
  if (has_double) s_tap_timer = app_timer_register(DOUBLE_TAP_MS, single_tap, NULL);
  else send_input(INPUT_TAP);
}

// ---- Holding a finger on the screen

static bool hold_keeps_card(void) { return (app.display & DISPLAY_HOLD_FOR_CARD) && app.review_open; }

static void hold_took(void *data) {
  s_hold_timer = NULL;
  s_finger.held = true;
  s_finger.scrolled = false;
  buzz(1);  // whatever the settings: it's the cue that the hold took
}

static void hold_cancel(void) {
  if (s_hold_timer) app_timer_cancel(s_hold_timer);
  s_hold_timer = NULL;
}

static bool long_card_shows(void) { return card_view_shows() && card.view_scroll.max > 0; }

// Finger up scrolls the card down (further), like dragging on the phone.
static void slide_after_hold(int y) {
  int moved = y - s_finger.last_y;
  if (long_card_shows()) {  // the card is on the watch: scroll it there, never the phone
    if (!moved) return;
    autoscroll_stop();
    card_scroll(-moved);
  } else if (app.scroll_mode == SCROLL_HOLD && abs(moved) >= SCROLL_STEP_PX) {
    send_input(moved < 0 ? INPUT_SCROLL_DOWN : INPUT_SCROLL_UP);
  } else {
    return;
  }
  s_finger.last_y = y;
  s_finger.scrolled = true;
}

// ---- The finger on each kind of screen

// While a glance shows: a slide scrolls it, a tap closes it, a hold closes it and keeps the card showing.
static void touch_glance(const TouchEvent *event) {
  if (event->type == TouchEvent_Touchdown) return;
  if (event->type == TouchEvent_PositionUpdate) {
    if (event->y != s_finger.last_y) autoscroll_stop();
    card_scroll(-(event->y - s_finger.last_y));
    s_finger.last_y = event->y;
    extend_glance();
  } else if (moved_less(event, TAP_SLOP)) {
    close_glance();
    if (now_ms() - s_finger.start_ms >= HOLD_MS && hold_keeps_card()) keep_card(true);
  }
}

static void swipe(int dx, int dy) {
  if (abs(dx) >= SWIPE_LEAST && abs(dx) > abs(dy)) {
    send_input(dx < 0 ? INPUT_SWIPE_LEFT : INPUT_SWIPE_RIGHT);
  } else if (abs(dy) >= SWIPE_LEAST && abs(dy) > abs(dx)) {
    if (app.scroll_mode != SCROLL_SWIPE) {
      send_input(dy < 0 ? INPUT_SWIPE_UP : INPUT_SWIPE_DOWN);
    } else if (long_card_shows()) {
      autoscroll_stop();
      card_scroll(dy < 0 ? PAGE_PX : -PAGE_PX);
    } else {
      send_input(dy < 0 ? INPUT_SCROLL_DOWN : INPUT_SCROLL_UP);
    }
  }
}

static void lift(const TouchEvent *event) {
  if (s_finger.held) {
    if (!s_finger.scrolled && hold_keeps_card() && moved_less(event, STILL_SLOP)) keep_card(!card_view_shows());
  } else if (!moved_less(event, TAP_SLOP)) {
    swipe(event->x - s_finger.start.x, event->y - s_finger.start.y);
  } else if (!card_view_shows() && s_finger.start.x >= PBL_DISPLAY_WIDTH - SPEAKER_WIDTH && s_finger.start.y < SPEAKER_HEIGHT) {
    send_input(INPUT_VOICE);  // the speaker by the clock: reading aloud off or on, never a grade
  } else {
    on_tap();
  }
}

static void touch_review(const TouchEvent *event) {
  if (event->type == TouchEvent_Touchdown) {
    // On a long card a slide after a hold scrolls, whatever the setting.
    if (app.scroll_mode == SCROLL_HOLD || hold_keeps_card() || long_card_shows())
      s_hold_timer = app_timer_register(HOLD_MS, hold_took, NULL);
  } else if (event->type == TouchEvent_PositionUpdate) {
    if (s_finger.held) slide_after_hold(event->y);
    else if (!moved_less(event, HOLD_SLOP)) hold_cancel();  // moved too soon: an ordinary swipe
  } else {
    lift(event);
  }
}

// Not used where the SDK leaves touch out, as the watch has no touch screen.
__attribute__((unused)) static void on_touch(const TouchEvent *event, void *context) {
  static bool on_glance;  // the finger came down on a glance, so it has nothing to do with what is under it
  if (event->type == TouchEvent_Touchdown) {
    hold_cancel();
    s_finger.start = GPoint(event->x, event->y);
    s_finger.last_y = event->y;
    s_finger.start_ms = now_ms();
    s_finger.held = false;
    s_finger.down = true;
    on_glance = card.glance;
  }
  // The deck list uses the buttons only. And a finger that is down while the screen changes does nothing when it lifts.
  if (card.glance != on_glance || (!card.glance && (deck_list.showing || no_review()))) {
    hold_cancel();
    s_finger.down = false;
  }
  if (!s_finger.down) return;
  if (event->type == TouchEvent_Liftoff) {
    hold_cancel();
    s_finger.down = false;
  }

  if (card.glance) {
    touch_glance(event);
  } else if (card.hidden && ((app.display & DISPLAY_CARDS) || card.kept) && event->type == TouchEvent_Liftoff
             && moved_less(event, TAP_SLOP)) {
    card.hidden = false;  // a tap brings the card view back
    redraw();
  } else {
    touch_review(event);
  }
}

static void on_flick(AccelAxisType axis, int32_t direction) {
  if (!deck_list.showing && !no_review()) send_input(INPUT_FLICK);
}

void update_touch_and_flick(void) {
  // Touch is always wanted where there is any: at least a tap on the speaker turns reading aloud off or on.
  bool touch_wanted = touch_service_is_enabled();
  bool flick_wanted = app.labels[INPUT_FLICK][0] != '\0';
  if (touch_wanted != app.touch_on) {
    // (void): without a touch screen the SDK leaves only a 0 of these.
    if (touch_wanted) (void)touch_service_subscribe(on_touch, NULL);
    else (void)touch_service_unsubscribe();
    app.touch_on = touch_wanted;
  }
  if (flick_wanted != s_flick_on) {
    if (flick_wanted) accel_tap_service_subscribe(on_flick);
    else accel_tap_service_unsubscribe();
    s_flick_on = flick_wanted;
  }
}

void stop_touch_and_flick(void) {
  if (app.touch_on) (void)touch_service_unsubscribe();
  if (s_flick_on) accel_tap_service_unsubscribe();
}
