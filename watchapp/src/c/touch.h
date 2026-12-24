// Taps, swipes and holds on the screen, and the wrist flick.
#pragma once
#include "app.h"

// Listens to what the watch has, and to the wrist flick only when it does something.
void update_touch_and_flick(void);
void stop_touch_and_flick(void);
