#include "decks.h"
#include "card.h"
#include "send.h"

#define NONE -1

DeckList deck_list;

static char s_text[DECK_TEXT_SIZE];  // the names in the list point into it
static bool s_touched;               // the selection isn't the one the list came with

bool deck_has_subdecks(int line) {
  return line + 1 < deck_list.count && deck_list.decks[line + 1].depth > deck_list.decks[line].depth;
}

static int parent_of(int line) {
  for (int i = line - 1; i >= 0; i--) if (deck_list.decks[i].depth < deck_list.decks[line].depth) return i;
  return NONE;
}

bool deck_is_visible(int line) {
  for (int i = parent_of(line); i != NONE; i = parent_of(i)) if (!deck_list.decks[i].open) return false;
  return true;
}

// Reads one line, and cuts it up. True if this is the deck to select.
static bool read_deck(char *line, Deck *deck) {
  bool selected = *line == '*';
  if (selected) line++;
  bool grey = *line == 'g';
  if (grey) line++;
  *deck = (Deck) { .name = line, .due = -1, .grey = grey };
  char *name = strchr(line, '\t');
  if (!name) return selected;
  deck->depth = atoi(line);
  deck->name = ++name;
  char *due = strchr(name, '\t');
  if (due) {
    *due = '\0';
    deck->due = atoi(due + 1);
  }
  return selected;
}

static int find_deck(const char *name, int likely_line) {
  size_t length = DECK_NAME_SIZE - 1;
  if (likely_line < deck_list.count && strncmp(deck_list.decks[likely_line].name, name, length) == 0) return likely_line;
  for (int i = 0; i < deck_list.count; i++) if (strncmp(deck_list.decks[i].name, name, length) == 0) return i;
  return NONE;
}

// During a review the old list shows until this one comes: then a selection made in it stays, and if a
// deck was picked from it already, the list doesn't come back.
void decks_receive(const char *text) {
  char chosen[DECK_NAME_SIZE] = "";
  bool chosen_open = false;
  int chosen_line = deck_list.selected;
  if (deck_list.showing && s_touched && chosen_line < deck_list.count) {
    strncpy(chosen, deck_list.decks[chosen_line].name, sizeof(chosen) - 1);
    chosen_open = deck_list.decks[chosen_line].open;
  }

  strncpy(s_text, text, sizeof(s_text) - 1);
  int selected = NONE;
  deck_list.count = 0;
  for (char *line = s_text; line && *line && deck_list.count < MAX_DECKS;) {
    char *end = strchr(line, '\n');
    if (end) *end = '\0';
    if (read_deck(line, &deck_list.decks[deck_list.count])) selected = deck_list.count;
    deck_list.count++;
    line = end ? end + 1 : NULL;
  }

  int same = chosen[0] ? find_deck(chosen, chosen_line) : NONE;
  if (same != NONE) {
    selected = same;
    deck_list.decks[same].open = chosen_open;
  }
  s_touched = false;
  deck_list.top = 0;
  deck_list.selected = selected == NONE ? 0 : selected;
  for (int i = parent_of(deck_list.selected); i != NONE; i = parent_of(i)) deck_list.decks[i].open = true;
  deck_list.showing = deck_list.count > 0 && !deck_list.opening[0];
}

void decks_ask_if_needed(void) {
  if (!no_review() || deck_list.showing || deck_list.asked) return;
  deck_list.asked = true;
  send_input(INPUT_DECK_LIST);
}

void decks_review_started(void) {
  deck_list.showing = false;
  deck_list.asked = false;
}

void deck_not_opened(void) {
  card.keep_once_open = false;
  deck_list.opening[0] = '\0';
  if (!app.review_open && deck_list.count > 0) deck_list.showing = true;
}

void decks_move(int step) {
  int line = deck_list.selected;
  for (int i = 0; i < deck_list.count; i++) {
    line = (line + step + deck_list.count) % deck_list.count;
    if (deck_is_visible(line)) break;
  }
  deck_list.selected = line;
  s_touched = true;
  // Why the last deck didn't start has been seen by now.
  if (app.status == STATUS_LOCKED || app.status == STATUS_NO_DECK || app.status == STATUS_NOTHING_DUE) app.status = STATUS_READY;
  redraw();
}

// A closed parent opens; anything else starts.
void decks_select(void) {
  int line = deck_list.selected;
  Deck *deck = &deck_list.decks[line];
  if (deck_has_subdecks(line) && !deck->open) {
    deck->open = s_touched = true;
  } else {
    deck_list.showing = s_touched = false;
    strncpy(deck_list.opening, deck->name, sizeof(deck_list.opening) - 1);
    if (app.display & DISPLAY_CARD_AFTER_START) card.keep_once_open = true;
    send_input(INPUT_START_DECK + line);
  }
  redraw();
}

// Closes the open parent the selection is in, then leaves: the list is the first screen.
void decks_back(void) {
  int line = deck_list.selected;
  if (!(deck_has_subdecks(line) && deck_list.decks[line].open)) line = parent_of(line);
  s_touched = true;
  if (line == NONE) { window_stack_pop(true); return; }
  deck_list.decks[line].open = false;
  deck_list.selected = line;
  redraw();
}
