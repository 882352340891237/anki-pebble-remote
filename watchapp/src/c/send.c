#include "send.h"
#include "card.h"
#include "decks.h"
#include "feedback.h"

// Presses made while a message is in flight wait here, and go out in order: a grade must not be replaced by
// the press after it. A press that has waited too long is dropped, with all presses behind it, as you
// may have pressed again because nothing happened.
#define QUEUE_SIZE 4
#define LATE_MS 1500
#define HELLO -1

static struct { int input; uint32_t at; } s_queue[QUEUE_SIZE];
static int s_queued;
static bool s_sending;
static int s_in_flight = HELLO;
static int s_last_input = HELLO;
static bool s_told_kept;     // what the phone last heard (it starts at off whenever the app opens)
static bool s_answer_shown;  // our guess at whether the phone shows the answer side

bool phone_knows_card_kept(void) { return s_told_kept == card.kept; }
void card_kept_untold(void) { s_told_kept = false; }
void answer_side_shows(bool answer) { s_answer_shown = answer; }

bool last_press_was_show_card(void) {
  return s_last_input >= 0 && s_last_input < LABEL_COUNT && shows_card(app.labels[s_last_input]);
}

// Keeps a rough count of the cards graded. As in AnkiDroid, a grade pressed while the question shows
// only flips the card; the next one grades it.
static void count_grade(int input) {
  const char *label = app.labels[input];
  if (shows_card(label)) return;  // a glance at the card changes nothing on the phone
  if (label_starts_with(label, "Show")) {
    s_answer_shown = true;
  } else if (label_starts_with(label, "Undo")) {
    if (app.cards_graded > 0) app.cards_graded--;
    s_answer_shown = true;  // undo brings back the last card with its answer showing
  } else if (is_grade(label)) {
    if (s_answer_shown) app.cards_graded++;
    s_answer_shown = !s_answer_shown;
  } else if (label_starts_with(label, "Bury") || label_starts_with(label, "Suspend")) {
    s_answer_shown = false;  // the card is skipped, not graded: the next one starts
  }
}

// A press that didn't reach the phone: say why, and drop it along with anything queued behind it.
// Never keep it for later, when it could grade the next card.
static void send_failed(int input) {
  s_sending = false;
  s_in_flight = HELLO;
  bool deck_start_lost = input >= INPUT_START_DECK;
  for (int i = 0; i < s_queued; i++) if (s_queue[i].input >= INPUT_START_DECK) deck_start_lost = true;
  s_queued = 0;
  if (input != HELLO) {
    // The phone sends its reason right after; with no word from it ever, the Pebble app can't reach it.
    if (app.status == STATUS_READY || app.status == STATUS_WAITING || app.status == STATUS_NO_ANSWER)
      app.status = app.heard ? STATUS_NO_ANSWER : STATUS_NO_PHONE_APP;
    show_failed(input);
  }
  if (deck_start_lost) deck_not_opened();
  redraw();
}

static void write_input(DictionaryIterator *message, int input) {
  if (input >= INPUT_START_DECK) {
    dict_write_int32(message, MESSAGE_KEY_START_DECK, input - INPUT_START_DECK);
    // Its name too: the phone may have sent a newer list, in which this line is another deck.
    if (deck_list.opening[0]) dict_write_cstring(message, MESSAGE_KEY_DECKS, deck_list.opening);
  } else if (input != HELLO) {
    dict_write_int32(message, MESSAGE_KEY_INPUT, input);
  } else {  // any STATUS from the watch is the hello; the number says how much room a card has, as 1000 x width + height
    GSize screen = layer_get_bounds(window_get_root_layer(window_stack_get_top_window())).size;
    dict_write_int32(message, MESSAGE_KEY_STATUS,
                     (screen.w - CARD_EDGES) * 1000 + screen.h - CARD_TOP - 2 - CARD_BOTTOM);
  }
}

static void send_now(int input) {
  DictionaryIterator *message;
  if (app_message_outbox_begin(&message) != APP_MSG_OK) { send_failed(input); return; }
  write_input(message, input);
  if (input != HELLO) s_last_input = input;
  if (app_message_outbox_send() != APP_MSG_OK) { send_failed(input); return; }
  s_sending = true;
  s_in_flight = input;
}

void send_hello(void) { send_now(HELLO); }

static bool is_queued(int input) {
  for (int i = 0; i < s_queued; i++) if (s_queue[i].input == input) return true;
  return false;
}

static void queue(int input) {
  bool scroll = input == INPUT_SCROLL_UP || input == INPUT_SCROLL_DOWN;
  if (scroll && s_queued > 0) return;  // a slide makes many: no need to catch up
  if (input == INPUT_DECK_LIST && is_queued(input)) return;
  if (s_queued == QUEUE_SIZE) {
    if (input >= INPUT_START_DECK) deck_not_opened();
    show_failed(input);
    return;
  }
  s_queue[s_queued].input = input;
  s_queue[s_queued++].at = now_ms();
}

// Sends the first press waiting that isn't late. False if there was none.
static bool send_next(void) {
  int dropped = -1;
  bool sent = false;
  while (s_queued > 0 && !sent) {
    int input = s_queue[0].input;
    bool late = now_ms() - s_queue[0].at > LATE_MS;
    s_queued--;
    for (int i = 0; i < s_queued; i++) s_queue[i] = s_queue[i + 1];
    // Asking for the decks or starting one is as good later.
    if (input <= INPUT_SCROLL_DOWN && (late || dropped >= 0)) { dropped = input; continue; }
    if (dropped >= 0) show_failed(dropped);
    send_now(input);
    sent = true;
  }
  if (dropped >= 0 && !sent) show_failed(dropped);
  return sent;
}

void send_input(int input) {
  if (input < LABEL_COUNT) {  // scroll steps, start and deck requests don't light up
    if (app.labels[input][0] == '\0') return;
    if (app.display & DISPLAY_LIGHT) light_enable_interaction();
    light_up(input, false);
  }
  if (s_sending) queue(input);
  else send_now(input);
}

// This doesn't go in the queue: only the latest choice matters.
void send_card_kept(void) {
  if (app.heard && app.review_open && !s_sending && !phone_knows_card_kept())
    send_now(card.kept ? INPUT_KEEP_CARD : INPUT_DROP_CARD);
}

static int buzz_kind(int input) {
  if (input <= INPUT_DOWN) return BUZZ_PRESS;
  if (input <= INPUT_HOLD_DOWN) return BUZZ_HOLD;
  return BUZZ_TOUCH;  // tap, swipes, double tap, wrist flick
}

void on_sent(DictionaryIterator *message, void *context) {
  int input = s_in_flight;
  s_sending = false;
  s_in_flight = HELLO;
  if (input == INPUT_KEEP_CARD || input == INPUT_DROP_CARD) s_told_kept = input == INPUT_KEEP_CARD;
  // A press worked, so an old problem is over. (Whether this one did comes in a message of its own.)
  else if (input != HELLO && app.status >= STATUS_NOT_ANKIDROID) app.status = STATUS_READY;
  if (input != HELLO && input < LABEL_COUNT) {
    if (!shows_card(app.labels[input])) show_dot(input);
    count_grade(input);
    if (app.buzzes & buzz_kind(input)) buzz(1);
  }
  if (!send_next()) send_card_kept();
  redraw();
}

void on_send_failed(DictionaryIterator *message, AppMessageResult reason, void *context) { send_failed(s_in_flight); }
