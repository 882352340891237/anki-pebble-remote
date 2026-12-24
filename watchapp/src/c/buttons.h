// The buttons. Back is never sent to the phone: it goes one screen back.
#pragma once
#include "app.h"

void subscribe_buttons(void *context);
// The person is looking at the watch: a button's light may stay on for a while.
void allow_light(void);
