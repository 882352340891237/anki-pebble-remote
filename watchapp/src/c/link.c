// Messages to and from the phone helper.
#include "app.h"

static bool s_follow_told;         // what the helper last heard (it starts at off whenever the remote opens)

uint32_t now_ms(void) {
  time_t sec; uint16_t ms;
  time_ms(&sec, &ms);
  return (uint32_t)sec * 1000 + ms;
}

void buzz(int pulses) {
  static const uint32_t ms[] = { 15, 30, 60 };
  uint32_t d = ms[app.vibe_level < 0 || app.vibe_level > 2 ? 1 : app.vibe_level];
  uint32_t seg[3] = { d, 90, d };
  VibePattern p = { .durations = seg, .num_segments = pulses > 1 ? 3 : 1 };
  vibes_enqueue_custom_pattern(p);
}

static int vibe_kind(int input) {
  if (input <= IN_DOWN) return VIBE_CLICK;
  if (input <= IN_HOLD_DOWN) return VIBE_HOLD;
  return VIBE_TOUCH;  // tap, swipes, double tap, wrist flick
}

#define FLASH_MS 260
static AppTimer *s_flash_timer;
static bool s_sending;
// Presses made while a message is in flight wait here, and go out in order: a grade must not be replaced by
// the press after it. A press that has waited too long is dropped, with all presses behind it, as you
// may have pressed again because nothing happened.
#define QUEUE_LEN 4
#define LATE_MS 1500
static struct { int input; uint32_t at; } s_queue[QUEUE_LEN];
static int s_queued;
static int s_in_flight = -1;
static bool s_answer_shown;        // our guess at whether the phone shows the answer side

// Keeps a rough count of the cards graded. As in AnkiDroid, a grade pressed while the question shows
// only flips the card; the next one grades it.
static void note_sent(int input) {
  const char *l = app.labels[input];
  if (label_is(l, "Show card")) return;  // a glance at the card changes nothing on the phone
  if (label_is(l, "Show")) {
    s_answer_shown = true;
  } else if (label_is(l, "Undo")) {
    if (app.cards > 0) app.cards--;
    s_answer_shown = true;  // undo brings back the last card with its answer showing
  } else if (is_grade(l)) {
    if (s_answer_shown) app.cards++;
    s_answer_shown = !s_answer_shown;
  } else if (label_is(l, "Bury") || label_is(l, "Suspend")) {
    s_answer_shown = false;  // the card is skipped, not graded: the next one starts
  }
}

static void flash_off(void *data) {
  s_flash_timer = NULL;
  app.flash = -1;
  redraw();
}

void flash(int input, bool fail) {
  app.flash = input;
  app.flash_fail = fail;
  if (s_flash_timer) app_timer_cancel(s_flash_timer);
  s_flash_timer = app_timer_register(fail ? 3 * FLASH_MS : FLASH_MS, flash_off, NULL);
  redraw();
}

// The picked deck didn't open: back to the list.
static void start_failed(void) {
  app.follow_pending = false;
  app.opening[0] = '\0';
  if (!app.review_open && app.deck_count > 0) app.deck_list = true;
}

// A press that didn't reach the phone: say why, and drop it along with anything queued behind it.
// Never keep it for later, when it could grade the next card.
static void send_failed(int input) {
  s_sending = false;
  s_in_flight = -1;
  bool start = input >= START_DECK_BASE;
  for (int i = 0; i < s_queued; i++) if (s_queue[i].input >= START_DECK_BASE) start = true;
  s_queued = 0;
  if (input >= 0) {
    // The helper sends its reason right after; with no word from it ever, the Pebble app can't reach it.
    if (app.status == ST_READY || app.status == ST_WAITING || app.status == ST_NO_ANSWER)
      app.status = app.heard ? ST_NO_ANSWER : ST_NO_HELPER;
    if (input < N_INPUTS) flash(input, true);
    if (app.vibes & VIBE_FAIL) buzz(2);
  }
  if (start) start_failed();
  redraw();
}

void send_now(int input) {
  DictionaryIterator *it;
  if (app_message_outbox_begin(&it) != APP_MSG_OK) { send_failed(input); return; }
  if (input >= START_DECK_BASE) {
    dict_write_int32(it, MESSAGE_KEY_START_DECK, input - START_DECK_BASE);
    // Its name too: the phone may have sent a newer list, in which this line is another deck.
    if (app.opening[0]) dict_write_cstring(it, MESSAGE_KEY_DECKS, app.opening);
  } else if (input >= 0) dict_write_int32(it, MESSAGE_KEY_INPUT, input);
  else {  // "hello": asks the phone for labels, and tells it how much room a card has (see picture.c)
    GSize s = layer_get_bounds(window_get_root_layer(window_stack_get_top_window())).size;
    dict_write_int32(it, MESSAGE_KEY_STATUS, (s.w - CARD_EDGES) * 1000 + s.h - CARD_TOP - 2 - CARD_BOTTOM);
  }
  if (input >= 0) app.last_sent = input;
  if (app_message_outbox_send() != APP_MSG_OK) { send_failed(input); return; }
  s_sending = true;
  s_in_flight = input;
}

static bool is_press(int input) { return input <= IN_SCROLL_DOWN; }

// A press that can't go to the phone, though the ones before it can.
static void press_refused(int input) {
  if (input < N_INPUTS) flash(input, true);
  if (app.vibes & VIBE_FAIL) buzz(2);
}

static void queue(int input) {
  if (input == IN_SCROLL_UP || input == IN_SCROLL_DOWN) {
    if (s_queued > 0) return;  // a slide makes many: no need to catch up
  } else if (input == IN_DECKS) {
    for (int i = 0; i < s_queued; i++) if (s_queue[i].input == IN_DECKS) return;
  }
  if (s_queued == QUEUE_LEN) {
    if (input >= START_DECK_BASE) start_failed();
    press_refused(input);
    return;
  }
  s_queue[s_queued].input = input;
  s_queue[s_queued++].at = now_ms();
}

// Sends what is waiting. False if there was nothing.
static bool send_next(void) {
  int late = -1;
  while (s_queued > 0) {
    int input = s_queue[0].input;
    bool old = now_ms() - s_queue[0].at > LATE_MS;
    s_queued--;
    for (int i = 0; i < s_queued; i++) s_queue[i] = s_queue[i + 1];
    if (is_press(input) && (old || late >= 0)) { late = input; continue; }
    if (late >= 0) press_refused(late);
    send_now(input);
    return true;
  }
  if (late >= 0) press_refused(late);
  return false;
}

void send_input(int input) {
  if (input < N_INPUTS) {  // scroll steps, start and deck requests don't flash or light up
    if (app.labels[input][0] == '\0') return;
    if (app.display & DISP_LIGHT) light_enable_interaction();
    flash(input, false);
  }
  if (s_sending) { queue(input); return; }
  send_now(input);
}

// Tells the helper whether to send every card, once nothing else is on its way. This doesn't go in the
// queue: only the latest choice matters.
void follow_sync(void) {
  if (app.heard && app.review_open && !s_sending && app.follow != s_follow_told) send_now(app.follow ? IN_FOLLOW_ON : IN_FOLLOW_OFF);
}

// The dot for the last press, in the grade's colour (AnkiDroid does the same). It shows once the phone has
// the press, and goes if the phone says it failed.
static AppTimer *s_dot_timer;
static void dot_off(void *d) { s_dot_timer = NULL; app.dot = -1; redraw(); }

void outbox_sent(DictionaryIterator *it, void *ctx) {
  s_sending = false;
  if (s_in_flight >= 0 && s_in_flight < N_INPUTS && !label_is(app.labels[s_in_flight], "Show card")) {
    app.dot = s_in_flight;
    if (s_dot_timer) app_timer_cancel(s_dot_timer);
    s_dot_timer = app_timer_register(1500, dot_off, NULL);
  }
  if (s_in_flight >= 0) {
    if (s_in_flight < N_INPUTS) note_sent(s_in_flight);
    if (s_in_flight == IN_FOLLOW_ON || s_in_flight == IN_FOLLOW_OFF) s_follow_told = s_in_flight == IN_FOLLOW_ON;
    else if (app.status >= ST_NOT_ANKIDROID) app.status = ST_READY;  // a press worked, so clear old problems
    if (s_in_flight < N_INPUTS && (app.vibes & vibe_kind(s_in_flight))) buzz(1);
  }
  s_in_flight = -1;
  if (!send_next()) follow_sync();
  redraw();
}

void outbox_failed(DictionaryIterator *it, AppMessageResult reason, void *ctx) { send_failed(s_in_flight); }

void inbox_received(DictionaryIterator *it, void *ctx) {
  app.heard = true;
  // All the settings come when the helper greets the remote. It may have been restarted, or the Pebble app
  // connected again: then it no longer knows that the card stays on, and the watch would keep an old card.
  if (dict_find(it, MESSAGE_KEY_VIBES) && s_follow_told == app.follow) s_follow_told = false;
  Tuple *q = dict_find(it, MESSAGE_KEY_CARD_Q);
  if (q && q->type == TUPLE_CSTRING) {
    Tuple *a = dict_find(it, MESSAGE_KEY_CARD_A), *g = dict_find(it, MESSAGE_KEY_CARD_TAG);
    strncpy(app.card_q, q->value->cstring, sizeof(app.card_q) - 1);
    app.card_a[0] = app.card_tag[0] = '\0';
    picture_clear();
    if (a && a->type == TUPLE_CSTRING) strncpy(app.card_a, a->value->cstring, sizeof(app.card_a) - 1);
    if (g && g->type == TUPLE_CSTRING) strncpy(app.card_tag, g->value->cstring, sizeof(app.card_tag) - 1);
    s_answer_shown = app.card_a[0] != '\0';  // the phone says which side shows: keeps the grade count right
    app.glance_y = app.card_y = 0;
    autoscroll_start();
    if (!app.deck_list && !app.opening[0] && !(((app.display & DISP_CARDS) || app.follow) && app.review_open && !app.card_hidden)) {
      app.glance = true;  // card mode shows it anyway; otherwise it's a glance
      glance_keep();
    }
    if (app.display & DISP_LIGHT) light_enable_interaction();
    redraw();
  }
  Tuple *p = dict_find(it, MESSAGE_KEY_CARD_PICTURE);  // comes with the card, and in the messages after it
  if (p && p->type == TUPLE_BYTE_ARRAY) { picture_part(p->value->data, p->length); redraw(); }
  Tuple *t = dict_find(it, MESSAGE_KEY_VIBES);
  if (t) { app.vibes = t->value->int32; persist_write_int(PERSIST_VIBES, app.vibes); }
  t = dict_find(it, MESSAGE_KEY_VIBE_LEVEL);
  if (t) { app.vibe_level = t->value->int32; persist_write_int(PERSIST_VIBE_LEVEL, app.vibe_level); }
  t = dict_find(it, MESSAGE_KEY_DISPLAY);
  if (t && t->value->int32 != app.display) {
    if ((t->value->int32 ^ app.display) & DISP_MUTED) show_toast((t->value->int32 & DISP_MUTED) ? "Voice off" : "Voice on");
    app.display = t->value->int32;
    persist_write_int(PERSIST_DISPLAY, app.display);
    tick_timer_service_subscribe((app.display & DISP_LIVE) ? SECOND_UNIT : MINUTE_UNIT, tick);
  }
  t = dict_find(it, MESSAGE_KEY_REVIEW_OPEN);
  if (t) {
    bool open = t->value->int32 != 0;
    // A deck picked during a review starts afresh too: then its counts aren't known yet. (With
    // counts, it was the open deck and the review just carries on.)
    Tuple *c = dict_find(it, MESSAGE_KEY_COUNTS);
    bool other_deck = app.opening[0] && c && c->type == TUPLE_CSTRING && c->length <= 1;
    if (open && (!app.review_open || other_deck)) {
      app.deck_list = false;
      app.decks_asked = false;
      app.card_q[0] = '\0';
      picture_clear();
      if (app.follow_pending) {
        app.follow = true;
        app.card_hidden = false;
        s_follow_told = false;  // say it again: the helper answers with the card that is up
      }
    }
    if (open) {
      app.follow_pending = false;
      app.opening[0] = '\0';
    }
    if (!open) app.follow = false;
    app.review_open = open;
    follow_sync();
  }
  t = dict_find(it, MESSAGE_KEY_COUNTS);
  if (t && t->type == TUPLE_CSTRING) {
    const char *c = t->value->cstring;
    app.left_known = c[0] != '\0';
    for (int i = 0; i < 3 && app.left_known; i++) {
      app.left[i] = atoi(c);
      c = strchr(c, ',');
      if (!c && i < 2) app.left_known = false;
      if (c) c++;
    }
    if (app.left_known) left_changed(app.left[0] + app.left[1] + app.left[2]);
    else pace_reset();
    redraw();
  }
  t = dict_find(it, MESSAGE_KEY_DECKS);
  if (t && t->type == TUPLE_CSTRING) {
    show_decks(t->value->cstring);
    redraw();
  }
  t = dict_find(it, MESSAGE_KEY_SCROLL);
  if (t) { app.scroll = t->value->int32; persist_write_int(PERSIST_SCROLL, app.scroll); }
  t = dict_find(it, MESSAGE_KEY_STATUS);
  if (t) {
    app.status = t->value->int32;
    if (app.status != ST_READY) app.dot = -1;  // the press didn't work: no dot
    if (app.opening[0] && app.status != ST_READY) start_failed();
  }
  for (int i = 0; i < N_INPUTS; i++) {
    t = dict_find(it, MESSAGE_KEY_LABEL0 + i);
    if (t && t->type == TUPLE_CSTRING) {
      strncpy(app.labels[i], t->value->cstring, LABEL_LEN - 1);
      app.labels[i][LABEL_LEN - 1] = '\0';
      persist_write_string(i, app.labels[i]);
    }
  }
  apply_inputs();  // a newly mapped tap, swipe or flick works straight away
  // No review open: the remote opens on the deck list (asked for once, and again after a review).
  if (start_screen() && !app.deck_list && !app.decks_asked) { app.decks_asked = true; send_input(IN_DECKS); }
  redraw();
}
