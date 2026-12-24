// What went wrong, in words.
#pragma once
#include "app.h"

// Something the person has to deal with, as against waiting or a harmless "nothing to undo".
bool is_fault(void);
// Stops a review from being started: shown on the deck list and the screen before it.
bool is_start_problem(void);
// On one line along the bottom, in place of what is there otherwise.
void draw_banner(GContext *ctx, int w, int h);
