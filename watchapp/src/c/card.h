// The card on the watch. It shows in two ways: as a glance (the "Show card" action), over everything until a press,
// a tap or a while without touching it; or as the card view, which stays for the whole review.
#pragma once
#include "app.h"

typedef struct { int y, max; } Scroll;  // how far a card is scrolled down, and can be (set by draw_card.c)

typedef struct {
  char deck[96];                    // its full path and which side it is: "Spanish::Vocab · answer"
  char question[CARD_TEXT_SIZE];
  char answer[CARD_TEXT_SIZE];      // "" while it isn't showing on the phone
  bool glance;
  bool kept;                        // the card view is on for this review, whatever the setting
  bool keep_once_open;              // ... and will be once the picked deck opens
  bool hidden;                      // the card view is put away; a tap brings it back
  Scroll glance_scroll, view_scroll;
} Card;
extern Card card;

// A new card, or another side of it. answer and deck may be NULL.
void show_card(const char *question, const char *answer, const char *deck);
// The card view is wanted, by the setting or for this review.
bool card_view_on(void);
// The card fills the screen, and isn't just a glance.
bool card_view_shows(void);
// Switches the card view on or off for this review.
void keep_card(bool on);
// Forgets the last card. True if the card view was switched on for the review that starts.
bool card_review_started(void);

void close_glance(void);
void extend_glance(void);

Scroll *card_scroll_state(void);
void card_scroll(int pixels);
void autoscroll_start(void);
void autoscroll_stop(void);
