// The two ways a card shows (see card.h). Both set how far it can scroll.
#pragma once
#include "app.h"

void draw_glance(GContext *ctx, int w, int h);
void draw_card_view(GContext *ctx, int w, int h, bool footer);
