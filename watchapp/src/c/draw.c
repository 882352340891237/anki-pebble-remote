#include "draw.h"
#include "feedback.h"

int button_y(int button, int h) {
  static const int percent[3] = { 26, 50, 73 };
  return h * percent[button] / 100;
}

GColor label_color(const char *label) {
#ifdef PBL_COLOR
  if (label_starts_with(label, "Again")) return GColorSunsetOrange;
  if (label_starts_with(label, "Hard")) return GColorChromeYellow;
  if (label_starts_with(label, "Good")) return GColorGreen;
  if (label_starts_with(label, "Easy")) return GColorPictonBlue;
  if (label_starts_with(label, "Undo")) return GColorLightGray;
#endif
  return GColorWhite;
}

// ---- Text

GSize text_size(const char *text, GFont font, int width) {
  if (!text[0]) return GSize(0, 0);
  return graphics_text_layout_get_content_size(text, font, GRect(0, 0, width, 2000), GTextOverflowModeWordWrap,
                                               GTextAlignmentLeft);
}

int text_width(const char *text, GFont font) { return text_size(text, font, 2000).w; }

const char *wording_that_fits(Wording wording, GFont font, int width) {
  return text_width(wording.full, font) <= width ? wording.full : wording.brief;
}

// ---- The top of the screen

void draw_across(GContext *ctx, int w, int y) {
  graphics_context_set_stroke_color(ctx, LINE_COLOR);
  graphics_draw_line(ctx, GPoint(4, y), GPoint(w - 5, y));
}

const char *clock_text(void) {
  static char clock[8];
  clock_copy_time_string(clock, sizeof(clock));
  char *space = strchr(clock, ' ');
  if (space) *space = '\0';
  return clock;
}

void draw_big_clock(GContext *ctx, int w) {
  bool big = is_big(w);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(big ? FONT_KEY_LECO_42_NUMBERS : FONT_KEY_LECO_32_BOLD_NUMBERS),
                     GRect(4, big ? -8 : -6, w - 24, big ? 52 : 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
}

void draw_header(GContext *ctx, int w, const char *note) {
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), GRect(6, -2, 60, 22),
                     GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, note, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(56, 1, w - 62, 18),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentRight, NULL);
  draw_across(ctx, w, TOP_LINE_Y);
}

// ---- Small pictures

void draw_arrow(GContext *ctx, GPoint center, ArrowDirection direction) {
  static const GPoint shapes[][3] = {
    [ARROW_LEFT] = { { -4, 0 }, { 4, -4 }, { 4, 4 } },
    [ARROW_RIGHT] = { { 4, 0 }, { -4, -4 }, { -4, 4 } },
    [ARROW_UP] = { { 0, -4 }, { -4, 4 }, { 4, 4 } },
    [ARROW_DOWN] = { { 0, 4 }, { -4, -4 }, { 4, -4 } },
  };
  GPoint points[3];
  for (int i = 0; i < 3; i++) points[i] = GPoint(center.x + shapes[direction][i].x, center.y + shapes[direction][i].y);
  GPathInfo info = { .num_points = 3, .points = points };
  GPath *path = gpath_create(&info);
  graphics_context_set_fill_color(ctx, GColorLightGray);
  gpath_draw_filled(ctx, path);
  gpath_destroy(path);
}

void draw_speaker(GContext *ctx, int x, int y) {
  bool muted = app.display & DISPLAY_MUTED;
  GColor color = muted ? GColorLightGray : GColorWhite;
  graphics_context_set_fill_color(ctx, color);
  graphics_context_set_stroke_color(ctx, color);
  graphics_fill_rect(ctx, GRect(x, y + 3, 2, 3), 0, GCornerNone);
  for (int i = 0; i < 4; i++) graphics_draw_line(ctx, GPoint(x + 2 + i, y + 3 - i), GPoint(x + 2 + i, y + 5 + i));
  if (muted) {
    graphics_context_set_stroke_color(ctx, PBL_IF_COLOR_ELSE(GColorRed, GColorWhite));
    graphics_draw_line(ctx, GPoint(x + 7, y + 2), GPoint(x + 10, y + 6));
    graphics_draw_line(ctx, GPoint(x + 10, y + 2), GPoint(x + 7, y + 6));
  } else {
    graphics_draw_line(ctx, GPoint(x + 7, y + 3), GPoint(x + 7, y + 5));
    graphics_draw_line(ctx, GPoint(x + 9, y + 1), GPoint(x + 9, y + 7));
  }
}

// ---- Cards left

static int number_width(int number, GFont font, char *text, size_t size) {
  snprintf(text, size, "%d", number);
  return text_width(text, font);
}

int cards_left_width(GFont font, int gap) {
  char text[12];
  int width = 2 * gap;
  for (int i = 0; i < 3; i++) width += number_width(app.cards_left[i], font, text, sizeof(text));
  return width;
}

void draw_cards_left(GContext *ctx, int x, int y, GFont font, int gap) {
  const GColor colors[3] = { PBL_IF_COLOR_ELSE(GColorPictonBlue, GColorWhite),
                             PBL_IF_COLOR_ELSE(GColorSunsetOrange, GColorWhite),
                             PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite) };
  for (int i = 0; i < 3; i++) {
    char text[12];
    int width = number_width(app.cards_left[i], font, text, sizeof(text));
    graphics_context_set_text_color(ctx, colors[i]);
    graphics_draw_text(ctx, text, font, GRect(x, y, width + 4, 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    x += width + gap;
  }
}

// ---- Hints

#define HINT_ARROW_WIDTH 13  // with its gaps
#define MEASURE NULL         // instead of ctx

static int hint_part(GContext *ctx, int x, int y, const char *text, GFont font, GColor color) {
  int width = text_width(text, font);
  if (ctx) {
    graphics_context_set_text_color(ctx, color);
    graphics_draw_text(ctx, text, font, GRect(x, y, width + 2, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  }
  return width;
}

static void hint_arrow(GContext *ctx, int x, int y) {
  GPoint tip = GPoint(x + 9, y + 10);  // centred on the height of the small letters
  graphics_context_set_stroke_color(ctx, GColorLightGray);
  graphics_draw_line(ctx, GPoint(tip.x - 6, tip.y), tip);
  graphics_draw_line(ctx, tip, GPoint(tip.x - 3, tip.y - 3));
  graphics_draw_line(ctx, tip, GPoint(tip.x - 3, tip.y + 3));
}

// Draws the hint, or only measures it. Returns the width.
static int lay_out_hint(GContext *ctx, int x, int y, Hint hint) {
  GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  int start = x;
  const char *rest = hint.text;
  while (*rest) {
    char part[48];
    size_t length = strcspn(rest, ">");
    size_t copied = length < sizeof(part) ? length : sizeof(part) - 1;
    memcpy(part, rest, copied);
    part[copied] = '\0';
    x += hint_part(ctx, x, y, part, font, GColorLightGray);
    rest += length;
    if (*rest) {
      if (ctx) hint_arrow(ctx, x, y);
      x += HINT_ARROW_WIDTH;
      rest++;
    }
  }
  if (hint.state) {
    x += hint_part(ctx, x, y, hint.state, fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD),
                   PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite));
  }
  return x - start;
}

int hint_width(Hint hint) { return lay_out_hint(MEASURE, 0, 0, hint); }
void draw_hint(GContext *ctx, int x, int y, Hint hint) { lay_out_hint(ctx, x, y, hint); }
void draw_hint_centered(GContext *ctx, int w, int y, Hint hint) { draw_hint(ctx, (w - hint_width(hint)) / 2, y, hint); }

void draw_footer(GContext *ctx, int w, int h, const char *text) {
  if (!text[0]) return;
  draw_across(ctx, w, h - FOOTER_HEIGHT);
  draw_hint_centered(ctx, w, h - FOOTER_HEIGHT + 1, (Hint) { text, NULL });
}

// ---- Button marks

// A thin upright U-turn arrow, pressed against the screen's right edge and centred on y: shaped like an "n", the
// tail rises on the right, bends over, and the left leg comes down to an arrowhead (pointing back) that ends below
// where the tail starts.
static void draw_undo_mark(GContext *ctx, int w, int y) {
  int left = w - 5, right = w - 2, top = y - 7;  // the two sides sit close; the tail stops well above the head
  graphics_context_set_stroke_color(ctx, GColorWhite);
  graphics_draw_line(ctx, GPoint(left + 1, top), GPoint(right - 1, top));   // the bend
  graphics_draw_line(ctx, GPoint(right, top + 1), GPoint(right, y + 3));    // the tail
  graphics_draw_line(ctx, GPoint(left, top + 1), GPoint(left, y + 8));      // the leg
  graphics_draw_line(ctx, GPoint(left, y + 8), GPoint(left - 2, y + 6));    // the head
  graphics_draw_line(ctx, GPoint(left, y + 8), GPoint(left + 2, y + 6));
}

void draw_button_marks(GContext *ctx, int w, int h, bool question_shows) {
  for (int button = 0; button < 3; button++) {
    const char *label = app.labels[INPUT_UP + button];
    if (!label[0]) continue;
    int y = button_y(button, h);
    if (label_starts_with(label, "Undo")) { draw_undo_mark(ctx, w, y); continue; }
    bool shows_answer = question_shows && is_grade(label);
    GColor color = shows_answer ? GColorWhite : label_color(label);
#ifdef PBL_COLOR
    if (!shows_answer && gcolor_equal(color, GColorWhite)) color = GColorDarkGray;  // other actions: quiet
#endif
    if (feedback.lit_input == INPUT_UP + button) color = GColorWhite;
    graphics_context_set_fill_color(ctx, color);
    graphics_fill_rect(ctx, GRect(w - 4, y - 13, 4, 26), 2, GCornersLeft);
  }
}
