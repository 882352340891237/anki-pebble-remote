// What a test can do to the fake watch: press, touch, wait, and answer as the phone would.
#pragma once
#include "pebble.h"

void watch_main(void);                // the app's own main()
void run_scenario(void);              // the test's side of app_event_loop()

void wait_ms(int ms);                 // moves the clock, and runs the timers that are due
void minute_passes(void);
void press(ButtonId button);
void hold(ButtonId button);
void touch(TouchEventType type, int x, int y);
void tap(int x, int y);
void swipe(int from_x, int from_y, int to_x, int to_y);
void flick(void);

void phone_answers(bool yes, int after_ms);  // whether messages get through, and how fast
void phone_int(uint32_t key, int32_t value); // adds to the next message ...
void phone_text(uint32_t key, const char *value);
void phone_bytes(uint32_t key, const uint8_t *data, int length);
void phone_sends(void);                      // ... and delivers it

void note(const char *format, ...) __attribute__((format(printf, 1, 2)));
void show_screen(const char *name);   // writes down everything the app draws
