// What more than one screen draws. w and h are the size of the screen.
#pragma once
#include "app.h"

#define LINE_COLOR PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)  // dark grey lines are invisible in black and white
#define ANSWER_COLOR PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite)
#define TOP_LINE_Y 22
#define FOOTER_HEIGHT 20

// 200 px wide and up, as against 144.
static inline bool is_big(int w) { return w >= 180; }

// Where the Up, Select and Down buttons (0 to 2) are, as heights on the screen.
int button_y(int button, int h);
// The colours of AnkiDroid's own buttons.
GColor label_color(const char *label);

GSize text_size(const char *text, GFont font, int width);
int text_width(const char *text, GFont font);

typedef struct { const char *full, *brief; } Wording;  // brief: for screens where the full text doesn't fit
const char *wording_that_fits(Wording wording, GFont font, int width);

void draw_across(GContext *ctx, int w, int y);  // a line

// The time without " AM" / " PM", so the digits stay big.
const char *clock_text(void);
// Big clock, top left, so the watch still tells the time while the app is open.
void draw_big_clock(GContext *ctx, int w);
// Small clock and a grey note over a line, for the card and the deck list.
void draw_header(GContext *ctx, int w, const char *note);

typedef enum { ARROW_LEFT, ARROW_RIGHT, ARROW_UP, ARROW_DOWN } ArrowDirection;
void draw_arrow(GContext *ctx, GPoint center, ArrowDirection direction);
// A small speaker, 11 x 9: with sound waves while reading aloud is on, crossed out when it is off.
void draw_speaker(GContext *ctx, int x, int y);

// The cards left, AnkiDroid style: "12 3 45" in blue, red and green.
int cards_left_width(GFont font, int gap);
void draw_cards_left(GContext *ctx, int x, int y, GFont font, int gap);

// A hint such as "Tap>card", with a small arrow for each ">", and then perhaps a state word in green.
typedef struct { const char *text, *state; } Hint;
int hint_width(Hint hint);
void draw_hint(GContext *ctx, int x, int y, Hint hint);
void draw_hint_centered(GContext *ctx, int w, int y, Hint hint);
// A hint over the bottom line.
void draw_footer(GContext *ctx, int w, int h, const char *text);

// What each button does, as a mark on the edge beside it: a line in the colour of its label (white: shows the
// answer), or a U-turn for Undo.
void draw_button_marks(GContext *ctx, int w, int h, bool question_shows);
