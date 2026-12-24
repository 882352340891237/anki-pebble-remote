// How long the cards left will take. The pace comes from the phone's own counts: each time the cards left go down,
// that's a card done. (A card marked Again comes back and doesn't count, which is right here.)
#pragma once
#include "app.h"

void pace_load(void);
void pace_save(void);
// The phone sent new counts.
void pace_cards_left(int total);
// The next count may be the first of another deck: not a drop in the last one's.
void pace_other_deck(void);
// Rounded up, or -1 if there is nothing to go on yet.
int minutes_to_go(void);
// For the sample screens.
void pace_pretend(int seconds_per_card);
