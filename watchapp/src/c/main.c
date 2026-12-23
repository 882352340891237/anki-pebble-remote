// Review Remote: use the watch like a Bluetooth game controller for AnkiDroid reviews.
//
// The watch only sends an input number (button, hold, tap, swipe, flick) to the phone. The Android
// helper app ("Review Remote helper", com.reviewremote.helper) turns it into a key press, and
// AnkiDroid decides what that key does. The helper sends back a short label for every input
// ("Again", "Good"...) and its status, which this app draws next to the buttons.
//
// Input numbers must match Inputs.java in the helper:
//   0 Up, 1 Select, 2 Down, 3 hold Up, 4 hold Select, 5 hold Down,
//   6 tap, 7 swipe left, 8 swipe right, 9 swipe up, 10 swipe down, 11 wrist flick, 12 double tap.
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

// Helper status codes (Injector.java), plus watch-side ones from 100.
// Helper status codes (Injector.java / TapService.java), plus watch-side ones from 100.
enum { ST_READY = 0, ST_NO_SHIZUKU = 1, ST_NO_PERMISSION = 2, ST_CONNECTING = 3,
       ST_NOT_ANKIDROID = 4, ST_NOT_FOUND = 5, ST_TAP_OFF = 6,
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
static int s_flash = -1;           // input whose label is highlighted, or -1
static bool s_flash_fail;
static AppTimer *s_flash_timer;
static bool s_sending;
static int s_pending = -1;         // one input queued while a message is in flight
static int s_in_flight = -1;
static bool s_touch, s_flick;
static int s_cards;                // grades sent this session (best guess, see note_sent)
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
// grade pressed while the question shows first flips the card; the next grade answers it.
static void note_sent(int input) {
  const char *l = s_labels[input];
  bool graded = false;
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
  }
  if (graded) {
    s_cards++;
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

static void flash_off(void *data) {
  s_flash_timer = NULL;
  s_flash = -1;
  layer_mark_dirty(s_canvas);
}

static void flash(int input, bool fail) {
  s_flash = input;
  s_flash_fail = fail;
  if (s_flash_timer) app_timer_cancel(s_flash_timer);
  s_flash_timer = app_timer_register(fail ? 3 * FLASH_MS : FLASH_MS, flash_off, NULL);
  layer_mark_dirty(s_canvas);
}

static void send_now(int input) {
  DictionaryIterator *it;
  if (app_message_outbox_begin(&it) != APP_MSG_OK) { s_pending = input; return; }
  if (input >= 0) dict_write_int32(it, MESSAGE_KEY_INPUT, input);
  else dict_write_int32(it, MESSAGE_KEY_STATUS, 0);  // "hello": asks the phone for labels
  if (app_message_outbox_send() == APP_MSG_OK) {
    s_sending = true;
    s_in_flight = input;
  }
}

static void send_input(int input) {
  if (input < 0 || input >= N_INPUTS || s_labels[input][0] == '\0') return;
  light_enable_interaction();
  flash(input, false);
  if (s_sending) { s_pending = input; return; }  // newest press wins; keeps the phone in step
  send_now(input);
}

static void outbox_sent(DictionaryIterator *it, void *ctx) {
  s_sending = false;
  if (s_in_flight >= 0) {
    note_sent(s_in_flight);
    if (s_status >= ST_NOT_ANKIDROID) s_status = ST_READY;  // a press worked, so clear old problems
    static const uint32_t tick[] = { 25 };
    VibePattern p = { .durations = tick, .num_segments = 1 };
    vibes_enqueue_custom_pattern(p);
  }
  s_in_flight = -1;
  if (s_pending >= 0) { int n = s_pending; s_pending = -1; send_now(n); }
  layer_mark_dirty(s_canvas);
}

static void outbox_failed(DictionaryIterator *it, AppMessageResult reason, void *ctx) {
  s_sending = false;
  if (s_in_flight >= 0) {
    // The helper sends its reason right after; with no word from it ever, the Pebble app can't reach it.
    if (s_status == ST_READY || s_status == ST_WAITING || s_status == ST_NO_ANSWER)
      s_status = s_heard ? ST_NO_ANSWER : ST_NO_HELPER;
    flash(s_in_flight, true);
    vibes_double_pulse();
  }
  s_in_flight = -1;
  s_pending = -1;
  layer_mark_dirty(s_canvas);
}

static void inbox_received(DictionaryIterator *it, void *ctx) {
  s_heard = true;
  Tuple *t = dict_find(it, MESSAGE_KEY_STATUS);
  if (t) s_status = t->value->int32;
  for (int i = 0; i < N_INPUTS; i++) {
    t = dict_find(it, MESSAGE_KEY_LABEL0 + i);
    if (t && t->type == TUPLE_CSTRING) {
      strncpy(s_labels[i], t->value->cstring, LABEL_LEN - 1);
      s_labels[i][LABEL_LEN - 1] = '\0';
      persist_write_string(i, s_labels[i]);
    }
  }
  layer_mark_dirty(s_canvas);
}

// ------------------------------------------------------------------ inputs

static void up_click(ClickRecognizerRef r, void *c) { send_input(IN_UP); }
static void select_click(ClickRecognizerRef r, void *c) { send_input(IN_SELECT); }
static void down_click(ClickRecognizerRef r, void *c) { send_input(IN_DOWN); }
static void up_hold(ClickRecognizerRef r, void *c) { send_input(IN_HOLD_UP); }
static void select_hold(ClickRecognizerRef r, void *c) { send_input(IN_HOLD_SELECT); }
static void down_hold(ClickRecognizerRef r, void *c) { send_input(IN_HOLD_DOWN); }

static void click_config(void *ctx) {
  window_single_click_subscribe(BUTTON_ID_UP, up_click);
  window_single_click_subscribe(BUTTON_ID_SELECT, select_click);
  window_single_click_subscribe(BUTTON_ID_DOWN, down_click);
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

// Raw touch stream, same tap/swipe test as Last Light's companion app (works on Pebble Time 2).
static void touch_handler(const TouchEvent *e, void *ctx) {
  static int16_t x0, y0;
  static bool down;
  if (e->type == TouchEvent_Touchdown) { x0 = e->x; y0 = e->y; down = true; return; }
  if (e->type != TouchEvent_Liftoff || !down) return;
  down = false;
  int dx = e->x - x0, dy = e->y - y0;
  if (abs(dx) < 12 && abs(dy) < 12) on_tap();
  else if (abs(dx) >= 30 && abs(dx) > abs(dy)) send_input(dx < 0 ? IN_SWIPE_LEFT : IN_SWIPE_RIGHT);
  else if (abs(dy) >= 30 && abs(dy) > abs(dx)) send_input(dy < 0 ? IN_SWIPE_UP : IN_SWIPE_DOWN);
}

static void flick_handler(AccelAxisType axis, int32_t direction) { send_input(IN_FLICK); }

// Turns touch and flick on only when something is mapped to them.
static void apply_inputs(void) {
  bool want_touch = false;
  for (int i = IN_TAP; i <= IN_SWIPE_DOWN; i++) if (s_labels[i][0]) want_touch = true;
  if (s_labels[IN_DOUBLE_TAP][0]) want_touch = true;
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
    case ST_NOT_FOUND: return "Button not on screen";
    case ST_TAP_OFF: return "Turn on tap mode on phone";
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

static void canvas_update(Layer *layer, GContext *ctx) {
  GRect b = layer_get_bounds(layer);
  int w = b.size.w, h = b.size.h;
  bool big = w >= 180;
  GFont f_click = fonts_get_system_font(big ? FONT_KEY_GOTHIC_24_BOLD : FONT_KEY_GOTHIC_18_BOLD);
  GFont f_hold = fonts_get_system_font(big ? FONT_KEY_GOTHIC_18 : FONT_KEY_GOTHIC_14);
  GFont f_small = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  GFont f_count = fonts_get_system_font(big ? FONT_KEY_LECO_38_BOLD_NUMBERS : FONT_KEY_LECO_28_LIGHT_NUMBERS);
  GFont f_time = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, b, 0, GCornerNone);

  // Status line.
  bool ok = s_status == ST_READY;
  graphics_context_set_fill_color(ctx, ok ? PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite)
                                          : PBL_IF_COLOR_ELSE(GColorRed, GColorWhite));
  graphics_fill_circle(ctx, GPoint(8, 11), 3);
  graphics_context_set_text_color(ctx, ok ? GColorLightGray : GColorWhite);
  graphics_draw_text(ctx, status_text(), f_small, GRect(15, 1, w - 17, 18), GTextOverflowModeTrailingEllipsis,
                     GTextAlignmentLeft, NULL);

  // Button labels: click label above, "hold" label below, lined up with the three buttons.
  int ys[3] = { h * 26 / 100, h * 50 / 100, h * 73 / 100 };
  int col = w * (big ? 54 : 62) / 100;  // right column for labels
  for (int i = 0; i < 3; i++) {
    int ch = big ? 28 : 22;
    GRect click_box = GRect(w - col - 4, ys[i] - ch + 4, col, ch + 4);
    draw_label(ctx, click_box, s_labels[i], f_click, GTextAlignmentRight, s_flash == i, s_flash_fail);
    if (s_labels[3 + i][0]) {
      static char hold[LABEL_LEN + 6];
      snprintf(hold, sizeof(hold), "hold %s", s_labels[3 + i]);
      GRect hold_box = GRect(w - col - 4, ys[i] + 3, col, big ? 22 : 18);
      if (s_flash == 3 + i) {
        draw_label(ctx, hold_box, s_labels[3 + i], f_hold, GTextAlignmentRight, true, s_flash_fail);
      } else {
        graphics_context_set_text_color(ctx, GColorLightGray);
        graphics_draw_text(ctx, hold, f_hold, hold_box, GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentRight, NULL);
      }
    }
  }

  // Session numbers on the left: cards graded, time on this card, session time.
  int lw = w - col - 8;
  static char count[8], card_t[12], sess_t[12];
  time_t now = time(NULL);
  int cs = (int)(now - s_card_start), ss = (int)(now - s_session_start);
  snprintf(count, sizeof(count), "%d", s_cards);
  snprintf(card_t, sizeof(card_t), "%d:%02d", cs / 60 % 100, cs % 60);
  snprintf(sess_t, sizeof(sess_t), "%d:%02d", ss / 60 % 1000, ss % 60);
  int y = h * 22 / 100;
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, count, f_count, GRect(6, y, lw, 44), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, "cards", f_small, GRect(7, y + (big ? 40 : 30), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  y = h * 50 / 100 + (big ? 8 : 4);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, card_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, "this card", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  y += big ? 42 : 36;
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, sess_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, "session", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);

  // Swipe legend along the bottom (touch watches only).
  if (s_touch) {
    int lh = 18, ly = h - lh - 2, cw = w / 4;
    static const int order[4] = { IN_SWIPE_LEFT, IN_SWIPE_RIGHT, IN_SWIPE_UP, IN_SWIPE_DOWN };
    graphics_context_set_stroke_color(ctx, GColorDarkGray);
    graphics_draw_line(ctx, GPoint(4, ly - 2), GPoint(w - 5, ly - 2));
    for (int i = 0; i < 4; i++) {
      int in = order[i];
      draw_triangle(ctx, GPoint(i * cw + 7, ly + 10), i);
      if (s_flash == in) {
        draw_label(ctx, GRect(i * cw + 13, ly - 2, cw - 13, lh), s_labels[in], f_small,
                   GTextAlignmentLeft, true, s_flash_fail);
      } else {
#ifdef PBL_COLOR
        graphics_context_set_text_color(ctx, label_color(s_labels[in]));
#else
        graphics_context_set_text_color(ctx, GColorWhite);
#endif
        graphics_draw_text(ctx, s_labels[in][0] ? s_labels[in] : "-", f_small,
                           GRect(i * cw + 13, ly - 2, cw - 13, lh), GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentLeft, NULL);
      }
    }
  }
}

static void tick(struct tm *t, TimeUnits u) {
  apply_inputs();  // labels may have changed; cheap when nothing changed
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

static void init(void) {
  for (int i = 0; i < N_INPUTS; i++) {
    if (persist_exists(i)) persist_read_string(i, s_labels[i], LABEL_LEN);
    else strncpy(s_labels[i], DEFAULT_LABELS[i], LABEL_LEN - 1);
  }
  s_session_start = s_card_start = time(NULL);

  s_window = window_create();
  window_set_background_color(s_window, GColorBlack);
  window_set_click_config_provider(s_window, click_config);
  window_set_window_handlers(s_window, (WindowHandlers) { .load = window_load, .unload = window_unload });
  window_stack_push(s_window, true);

  app_message_register_inbox_received(inbox_received);
  app_message_register_outbox_sent(outbox_sent);
  app_message_register_outbox_failed(outbox_failed);
  app_message_open(512, 64);

  apply_inputs();
  tick_timer_service_subscribe(SECOND_UNIT, tick);
  send_now(-1);  // hello: the helper answers with its status and labels
#ifdef DEMO_SHOT
  s_status = DEMO_STATUS; s_cards = 23; s_session_start -= 521; s_card_start -= 7;
  if (DEMO_FLASH >= 0) { s_flash = DEMO_FLASH; s_flash_fail = false; }
#endif
}

static void deinit(void) {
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
