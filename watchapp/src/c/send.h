// Presses on their way to the phone. A press must never grade the wrong card, so they go out one at a time and in
// order, and one that is late or fails is dropped, never kept for later.
#pragma once
#include "app.h"

// Asks the phone for the settings, labels and state.
void send_hello(void);
// An INPUT_... number, or INPUT_START_DECK + a line of the deck list.
void send_input(int input);
// Tells the phone whether to send every card, if it doesn't know yet.
void send_card_kept(void);
// The phone has forgotten whether to send every card (it was restarted), or must be told again.
void card_kept_untold(void);
bool phone_knows_card_kept(void);
// The phone said which side of the card shows.
void answer_side_shows(bool answer);
bool last_press_was_show_card(void);

void on_sent(DictionaryIterator *message, void *context);
void on_send_failed(DictionaryIterator *message, AppMessageResult reason, void *context);
