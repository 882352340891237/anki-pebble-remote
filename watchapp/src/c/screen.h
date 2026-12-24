// Picks the screen to draw. Everything is drawn afresh each time; redraw() asks for it.
#pragma once
#include "app.h"

void draw_screen(Layer *layer, GContext *ctx);
