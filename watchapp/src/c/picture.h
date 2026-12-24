// Cards in letters that the watch's fonts don't have (Japanese, Russian, Arabic...). The phone draws those as a black
// and white picture, made for the room there is, and sends it in parts. WatchCardText.java on the phone has the format.
#pragma once
#include "app.h"

void picture_receive(const uint8_t *part, int length);
void picture_clear(void);
bool picture_exists(void);
void picture_draw(GContext *ctx, int x, int y);
