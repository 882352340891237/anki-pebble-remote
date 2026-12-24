// Hands-free Review: grades AnkiDroid reviews on the phone from the watch.
//
// The watch only sends the number of an input (button, hold, tap, swipe, flick). The phone app looks up what
// that input does and does it in AnkiDroid. It sends back a label for every input ("Again", "Good"...), how the
// press went, the card, the cards left and the decks. So a new action needs no new version of the watch app.
#include "app.h"
#include "buttons.h"
#include "card.h"
#include "decks.h"
#include "demo.h"
#include "pace.h"
#include "picture.h"
#include "receive.h"
#include "screen.h"
#include "send.h"
#include "touch.h"

// Until the phone has sent its own. The same as in WatchInputs.java.
static const char *const default_labels[LABEL_COUNT] = {
  "Good", "Again", "Undo", "Easy", "Hard", "Voice",
  "", "Hard", "Easy", "Good", "Again", "", "Undo",
};

// The phone may close and reopen the app (AnkiDroid left the screen for a moment): the same session carries on.
#define SESSION_BREAK_S (10 * 60)

App app = {
  .status = STATUS_WAITING,
  .review_open = true,
  .buzzes = BUZZ_HOLD | BUZZ_TOUCH | BUZZ_FAIL,
  .buzz_strength = 1,
  .scroll_mode = SCROLL_HOLD,
};

static Window *s_window;
static Layer *s_canvas;

void redraw(void) { layer_mark_dirty(s_canvas); }

uint32_t now_ms(void) {
  time_t seconds;
  uint16_t ms;
  time_ms(&seconds, &ms);
  return (uint32_t)seconds * 1000 + ms;
}

bool label_starts_with(const char *label, const char *word) { return strncmp(label, word, strlen(word)) == 0; }

bool is_grade(const char *label) {
  return label_starts_with(label, "Again") || label_starts_with(label, "Hard")
      || label_starts_with(label, "Good") || label_starts_with(label, "Easy");
}

bool shows_card(const char *label) { return label_starts_with(label, "Show card"); }

bool no_review(void) { return app.heard && (!app.review_open || deck_list.opening[0]) && !card.glance; }

static void on_tick(struct tm *time, TimeUnits units) {
  update_touch_and_flick();  // touch may have been switched on or off in the watch's settings
  redraw();
}

void start_clock(void) {
  tick_timer_service_subscribe((app.display & DISPLAY_SECONDS) ? SECOND_UNIT : MINUTE_UNIT, on_tick);
}

void save_setting(uint32_t key, int *setting, int value) {
  *setting = value;
  persist_write_int(key, value);
}

static void load_setting(uint32_t key, int *setting) {
  if (persist_exists(key)) *setting = persist_read_int(key);
}

static void load_kept(void) {
  for (int i = 0; i < LABEL_COUNT; i++) {
    if (persist_exists(i)) persist_read_string(i, app.labels[i], LABEL_SIZE);
    else strncpy(app.labels[i], default_labels[i], LABEL_SIZE - 1);
  }
  load_setting(KEEP_BUZZES, &app.buzzes);
  load_setting(KEEP_SCROLL_MODE, &app.scroll_mode);
  load_setting(KEEP_BUZZ_STRENGTH, &app.buzz_strength);
  load_setting(KEEP_DISPLAY, &app.display);
  pace_load();

  time_t now = time(NULL);
  app.session_start = now;
  if (!persist_exists(KEEP_CLOSED_AT)) return;
  time_t closed_for = now - persist_read_int(KEEP_CLOSED_AT);
  if (closed_for >= SESSION_BREAK_S) return;
  app.cards_graded = persist_read_int(KEEP_CARDS_GRADED);
  app.session_start = persist_read_int(KEEP_SESSION_START) + closed_for;  // the break itself isn't time spent
  card.kept = persist_exists(KEEP_CARD_KEPT) && persist_read_bool(KEEP_CARD_KEPT);
}

static void save_kept(void) {
  persist_write_int(KEEP_CLOSED_AT, (int32_t)time(NULL));
  persist_write_int(KEEP_CARDS_GRADED, app.cards_graded);
  persist_write_int(KEEP_SESSION_START, (int32_t)app.session_start);
  persist_write_bool(KEEP_CARD_KEPT, card.kept);
  pace_save();
}

static void window_load(Window *window) {
  Layer *root = window_get_root_layer(window);
  s_canvas = layer_create(layer_get_bounds(root));
  layer_set_update_proc(s_canvas, draw_screen);
  layer_add_child(root, s_canvas);
}

static void window_unload(Window *window) { layer_destroy(s_canvas); }

static void init(void) {
  load_kept();

  s_window = window_create();
  window_set_background_color(s_window, GColorBlack);
  window_set_click_config_provider(s_window, subscribe_buttons);
  window_set_window_handlers(s_window, (WindowHandlers) { .load = window_load, .unload = window_unload });
  window_stack_push(s_window, true);

  app_message_register_inbox_received(on_message);
  app_message_register_outbox_sent(on_sent);
  app_message_register_outbox_failed(on_send_failed);
  app_message_open(INBOX_SIZE, OUTBOX_SIZE);

  update_touch_and_flick();
  start_clock();
  send_hello();
  // Opened by the phone because a review started in AnkiDroid: buzz so you know it's ready.
  // A full short pulse, whatever the buzz strength, so it's noticed while running.
  if (launch_reason() == APP_LAUNCH_PHONE) vibes_short_pulse();
  show_demo();
}

static void deinit(void) {
  save_kept();
  tick_timer_service_unsubscribe();
  stop_touch_and_flick();
  picture_clear();
  window_destroy(s_window);
}

int main(void) {
  init();
  app_event_loop();
  deinit();
}
