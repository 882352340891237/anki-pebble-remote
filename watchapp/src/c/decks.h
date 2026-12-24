// The deck list, a tree that starts closed. If no review is open the watch asks for the list, and starts a deck by
// its line number and name.
#pragma once
#include "app.h"

#define DECK_NAME_SIZE 48

typedef struct {
  const char *name;
  uint8_t depth;  // 0 = top level
  int due;        // cards left in the deck and its subdecks, -1 = not sent
  bool grey;      // can't start now: the phone is locked, and it isn't read aloud
  bool open;      // its subdecks show
} Deck;

typedef struct {
  Deck decks[MAX_DECKS];
  int count, selected;
  int top;                       // the first line in view (kept by draw_decks.c)
  bool showing;
  bool asked;                    // for the list, since the last review
  char opening[DECK_NAME_SIZE];  // the picked deck, until it is open or has failed
} DeckList;
extern DeckList deck_list;

// The list from the phone, one "depth\tname\tcards left" per line. A leading "*" marks the deck to select first,
// "g" a grey one.
void decks_receive(const char *text);
// With no review open the app shows the deck list: asks for it once, and again after a review.
void decks_ask_if_needed(void);
void decks_review_started(void);
// The picked deck didn't open: back to the list.
void deck_not_opened(void);

bool deck_has_subdecks(int line);
// A line shows when every deck above it in the tree is open.
bool deck_is_visible(int line);

void decks_move(int step);
void decks_select(void);
void decks_back(void);
