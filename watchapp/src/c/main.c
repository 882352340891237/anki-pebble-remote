// Hands-free Review: grades AnkiDroid reviews on the phone from the watch.
//
// The watch only sends an input number (button, hold, tap, swipe, flick). The Android helper
// (com.reviewremote.helper) looks up what that input does and presses AnkiDroid's own button. It sends
// back a label for every input ("Again", "Good"...), its status, the cards left and the decks.
#include "app.h"

// Defaults match WatchInputs.java on the phone.
static const char *DEFAULT_LABELS[N_INPUTS] = {
  "Good", "Again", "Undo", "Easy", "Hard", "Voice",
  "", "Hard", "Easy", "Good", "Again", "", "Undo",
};

static Window *s_window;
static Layer *s_canvas;
#define SESSION_KEEP_S (10 * 60)

App app = {
  .status = ST_WAITING, .review_open = true,
  .vibes = VIBE_HOLD | VIBE_TOUCH | VIBE_FAIL, .vibe_level = 1, .scroll = SCROLL_HOLD,
  .flash = -1, .dot = -1, .last_sent = -1,
};

void redraw(void) { layer_mark_dirty(s_canvas); }

bool label_is(const char *label, const char *word) {
  return strncmp(label, word, strlen(word)) == 0;
}

bool is_grade(const char *l) {
  return label_is(l, "Again") || label_is(l, "Hard") || label_is(l, "Good") || label_is(l, "Easy");
}

// No review to show: none is open, or another deck is being opened (a press must not reach the old one).
bool start_screen(void) { return app.heard && (!app.review_open || app.opening[0]) && !app.glance; }

// The card fills the screen, and isn't just a glance.
bool card_mode(void) {
  return ((app.display & DISP_CARDS) || app.follow) && !app.card_hidden && app.card_q[0] && !app.glance
      && app.review_open && !app.opening[0];
}

void tick(struct tm *t, TimeUnits u) {
  apply_inputs();  // touch may have been switched on or off in the watch's settings
  redraw();
}

static void window_load(Window *w) {
  Layer *root = window_get_root_layer(w);
  s_canvas = layer_create(layer_get_bounds(root));
  layer_set_update_proc(s_canvas, canvas_update);
  layer_add_child(root, s_canvas);
}

static void window_unload(Window *w) {
  layer_destroy(s_canvas);
}

#include "demo.h"

static void init(void) {
  for (int i = 0; i < N_INPUTS; i++) {
    if (persist_exists(i)) persist_read_string(i, app.labels[i], LABEL_LEN);
    else strncpy(app.labels[i], DEFAULT_LABELS[i], LABEL_LEN - 1);
  }
  if (persist_exists(PERSIST_VIBES)) app.vibes = persist_read_int(PERSIST_VIBES);
  if (persist_exists(PERSIST_SCROLL)) app.scroll = persist_read_int(PERSIST_SCROLL);
  if (persist_exists(PERSIST_VIBE_LEVEL)) app.vibe_level = persist_read_int(PERSIST_VIBE_LEVEL);
  if (persist_exists(PERSIST_DISPLAY)) app.display = persist_read_int(PERSIST_DISPLAY);
  app.session_start = time(NULL);
  // The phone may close and reopen the remote (AnkiDroid left the screen for a moment): carry on
  // the same session if it was left less than 10 minutes ago.
  if (persist_exists(PERSIST_LEFT_AT) && time(NULL) - persist_read_int(PERSIST_LEFT_AT) < SESSION_KEEP_S) {
    app.cards = persist_read_int(PERSIST_CARDS);
    // The break itself doesn't count as time spent.
    app.session_start = persist_read_int(PERSIST_SESSION_START) + (time(NULL) - persist_read_int(PERSIST_LEFT_AT));
    app.follow = persist_exists(PERSIST_FOLLOW) && persist_read_bool(PERSIST_FOLLOW);
  }
  if (persist_exists(PERSIST_PACE)) persist_read_data(PERSIST_PACE, app.pace, sizeof(app.pace));

  s_window = window_create();
  window_set_background_color(s_window, GColorBlack);
  window_set_click_config_provider(s_window, click_config);
  window_set_window_handlers(s_window, (WindowHandlers) { .load = window_load, .unload = window_unload });
  window_stack_push(s_window, true);

  app_message_register_inbox_received(inbox_received);
  app_message_register_outbox_sent(outbox_sent);
  app_message_register_outbox_failed(outbox_failed);
  app_message_open(2300, 128);  // room for a whole card (two sides of up to 1000 bytes) and its deck

  apply_inputs();
  tick_timer_service_subscribe((app.display & DISP_LIVE) ? SECOND_UNIT : MINUTE_UNIT, tick);
  send_now(-1);  // hello: the helper answers with its status and labels
  // Opened by the phone because a review started in AnkiDroid: buzz so you know it's ready.
  // A full short pulse, whatever the buzz strength, so it's noticed while running.
  if (launch_reason() == APP_LAUNCH_PHONE) vibes_short_pulse();
  demo();
}

static void deinit(void) {
  persist_write_int(PERSIST_LEFT_AT, (int32_t)time(NULL));
  persist_write_int(PERSIST_CARDS, app.cards);
  persist_write_int(PERSIST_SESSION_START, (int32_t)app.session_start);
  persist_write_bool(PERSIST_FOLLOW, app.follow);
  persist_write_data(PERSIST_PACE, app.pace, sizeof(app.pace));
  tick_timer_service_unsubscribe();
  inputs_off();
  picture_clear();
  window_destroy(s_window);
}

int main(void) {
  init();
  app_event_loop();
  deinit();
}
