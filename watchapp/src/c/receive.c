#include "receive.h"
#include "card.h"
#include "decks.h"
#include "feedback.h"
#include "pace.h"
#include "picture.h"
#include "send.h"
#include "touch.h"

static const char *find_text(DictionaryIterator *message, uint32_t key) {
  Tuple *part = dict_find(message, key);
  return part && part->type == TUPLE_CSTRING ? part->value->cstring : NULL;
}

static bool find_int(DictionaryIterator *message, uint32_t key, int *value) {
  Tuple *part = dict_find(message, key);
  if (part) *value = part->value->int32;
  return part != NULL;
}

static void receive_card(DictionaryIterator *message) {
  const char *question = find_text(message, MESSAGE_KEY_CARD_Q);
  if (question) {
    show_card(question, find_text(message, MESSAGE_KEY_CARD_A), find_text(message, MESSAGE_KEY_CARD_TAG));
    answer_side_shows(card.answer[0] != '\0');
    if (app.display & DISPLAY_LIGHT) light_enable_interaction();
  }
  Tuple *picture = dict_find(message, MESSAGE_KEY_CARD_PICTURE);  // comes with the card, and in the messages after it
  if (picture && picture->type == TUPLE_BYTE_ARRAY) picture_receive(picture->value->data, picture->length);
}

static void receive_settings(DictionaryIterator *message) {
  int value;
  if (find_int(message, MESSAGE_KEY_VIBES, &value)) save_setting(KEEP_BUZZES, &app.buzzes, value);
  if (find_int(message, MESSAGE_KEY_VIBE_LEVEL, &value)) save_setting(KEEP_BUZZ_STRENGTH, &app.buzz_strength, value);
  if (find_int(message, MESSAGE_KEY_DISPLAY, &value) && value != app.display) {
    if ((value ^ app.display) & DISPLAY_MUTED) show_note((value & DISPLAY_MUTED) ? "Voice off" : "Voice on");
    save_setting(KEEP_DISPLAY, &app.display, value);
    start_clock();
  }
  if (find_int(message, MESSAGE_KEY_SCROLL, &value)) save_setting(KEEP_SCROLL_MODE, &app.scroll_mode, value);
  for (int i = 0; i < LABEL_COUNT; i++) {
    const char *label = find_text(message, MESSAGE_KEY_LABEL0 + i);
    if (!label) continue;
    strncpy(app.labels[i], label, LABEL_SIZE - 1);
    persist_write_string(i, app.labels[i]);
  }
}

static void receive_review_open(DictionaryIterator *message) {
  int open;
  if (!find_int(message, MESSAGE_KEY_REVIEW_OPEN, &open)) return;
  // A deck picked during a review starts afresh too: then its counts aren't known yet. (With
  // counts, it was the open deck and the review just carries on.)
  const char *counts = find_text(message, MESSAGE_KEY_COUNTS);
  bool other_deck = deck_list.opening[0] && counts && !counts[0];
  if (open) {
    if (!app.review_open || other_deck) {
      decks_review_started();
      if (card_review_started()) card_kept_untold();  // say it again: the phone answers with the card that is up
    }
    deck_list.opening[0] = '\0';
    card.keep_once_open = false;
  } else {
    card.kept = false;
  }
  app.review_open = open;
  send_card_kept();
}

// "12,3,45", or "" when the phone doesn't know.
static void receive_cards_left(DictionaryIterator *message) {
  const char *counts = find_text(message, MESSAGE_KEY_COUNTS);
  if (!counts) return;
  app.cards_left_known = counts[0] != '\0';
  for (int i = 0; i < 3 && app.cards_left_known; i++) {
    app.cards_left[i] = atoi(counts);
    counts = strchr(counts, ',');
    if (counts) counts++;
    else if (i < 2) app.cards_left_known = false;
  }
  if (app.cards_left_known) pace_cards_left(app.cards_left[0] + app.cards_left[1] + app.cards_left[2]);
  else pace_other_deck();
}

static void receive_status(DictionaryIterator *message) {
  if (!find_int(message, MESSAGE_KEY_STATUS, &app.status) || app.status == STATUS_READY) return;
  feedback.dot_input = -1;  // the press didn't work
  if (deck_list.opening[0]) deck_not_opened();
}

void on_message(DictionaryIterator *message, void *context) {
  app.heard = true;
  // All the settings come when the phone answers a hello. It may have been restarted, or the Pebble app
  // connected again: then it no longer knows that the card stays on, and the watch would keep an old card.
  if (dict_find(message, MESSAGE_KEY_VIBES) && phone_knows_card_kept()) card_kept_untold();
  // The order matters: a review that opens clears the card, also one that came in the same message.
  receive_card(message);
  receive_settings(message);
  receive_review_open(message);
  receive_cards_left(message);
  const char *decks = find_text(message, MESSAGE_KEY_DECKS);
  if (decks) decks_receive(decks);
  receive_status(message);
  update_touch_and_flick();  // a newly mapped tap, swipe or flick works straight away
  decks_ask_if_needed();
  redraw();
}
