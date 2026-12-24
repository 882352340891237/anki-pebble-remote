// What the watch gives back for a press: a buzz, the label lighting up, a dot in the card view, a short note.
#pragma once
#include "app.h"

typedef struct {
  int lit_input;       // the input whose label is lit up, or -1
  bool lit_as_failed;
  int dot_input;       // the last press, shown as a dot in the card view, or -1
  const char *note;    // over the screen, or NULL
} Feedback;
extern Feedback feedback;

void buzz(int pulses);
void light_up(int input, bool failed);
// The press didn't go through: the label in red, and two buzzes.
void show_failed(int input);
void show_dot(int input);
void show_note(const char *text);
