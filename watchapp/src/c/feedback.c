#include "feedback.h"

#define LIT_MS 260
#define LIT_FAILED_MS (3 * LIT_MS)
#define DOT_MS 1500
#define NOTE_MS 1500

Feedback feedback = { .lit_input = -1, .dot_input = -1 };

static AppTimer *s_lit_timer, *s_dot_timer, *s_note_timer;

void buzz(int pulses) {
  static const uint32_t strengths_ms[] = { 15, 30, 60 };
  uint32_t ms = strengths_ms[app.buzz_strength < 0 || app.buzz_strength > 2 ? 1 : app.buzz_strength];
  uint32_t on_off_on[3] = { ms, 90, ms };
  VibePattern pattern = { .durations = on_off_on, .num_segments = pulses > 1 ? 3 : 1 };
  vibes_enqueue_custom_pattern(pattern);
}

static void restart(AppTimer **timer, uint32_t ms, AppTimerCallback callback) {
  if (*timer) app_timer_cancel(*timer);
  *timer = app_timer_register(ms, callback, NULL);
}

static void lit_end(void *data) {
  s_lit_timer = NULL;
  feedback.lit_input = -1;
  redraw();
}

void light_up(int input, bool failed) {
  feedback.lit_input = input;
  feedback.lit_as_failed = failed;
  restart(&s_lit_timer, failed ? LIT_FAILED_MS : LIT_MS, lit_end);
  redraw();
}

void show_failed(int input) {
  if (input < LABEL_COUNT) light_up(input, true);
  if (app.buzzes & BUZZ_FAIL) buzz(2);
}

static void dot_end(void *data) {
  s_dot_timer = NULL;
  feedback.dot_input = -1;
  redraw();
}

void show_dot(int input) {
  feedback.dot_input = input;
  restart(&s_dot_timer, DOT_MS, dot_end);
}

static void note_end(void *data) {
  s_note_timer = NULL;
  feedback.note = NULL;
  redraw();
}

void show_note(const char *text) {
  feedback.note = text;
  restart(&s_note_timer, NOTE_MS, note_end);
  redraw();
}
