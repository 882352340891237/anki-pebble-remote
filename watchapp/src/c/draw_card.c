#include "draw_card.h"
#include "card.h"
#include "draw.h"
#include "feedback.h"
#include "pace.h"
#include "picture.h"

#define CARD_X 6

// ---- Text sizes

// Biggest first: the question bold, the answer the same size in its own colour.
// Bitham 30 has no light weight, so at that size both are bold.
typedef struct {
  const char *question_font, *answer_font;
  int tail;  // Bitham's p, g and y hang below the height the SDK measures: room for them
} TextSize;
static const TextSize text_sizes[] = {
  { FONT_KEY_BITHAM_42_BOLD, FONT_KEY_BITHAM_42_LIGHT, 8 },
  { FONT_KEY_BITHAM_30_BLACK, FONT_KEY_BITHAM_30_BLACK, 4 },
  { FONT_KEY_GOTHIC_28_BOLD, FONT_KEY_GOTHIC_28, 0 },
  { FONT_KEY_GOTHIC_24_BOLD, FONT_KEY_GOTHIC_24, 0 },
  { FONT_KEY_GOTHIC_18_BOLD, FONT_KEY_GOTHIC_18, 0 },
};
#define BIGGEST_GOTHIC 2  // positions in text_sizes
#define GOTHIC_24 3
#define SMALLEST 4

// The smallest text a card may get, from the setting: Gothic 18 (the default), 24 or 28.
static int smallest_text(void) { return SMALLEST - ((app.display & DISPLAY_TEXT_SIZE) >> DISPLAY_TEXT_SIZE_SHIFT); }

// True if Bitham, the biggest font, has every letter. Beyond plain ASCII it only has some: no ê, ã, ß or Ü,
// for example, which come out tiny. Found by drawing U+00A0 to U+00FF in all three Bitham sizes used here.
static bool bitham_has(const char *text) {
  static const char extra_letters[] = "¡¢£©«®°»¿ÁÃÇÉÍÑÓÚàáäåçèéìíñòóöùúüý";  // two bytes each
  for (const char *p = text; *p; p++) {
    if (!(*p & 0x80)) continue;
    const char *letter = extra_letters;
    while (*letter && !(letter[0] == p[0] && letter[1] == p[1])) letter += 2;
    if (!*letter) return false;
    p++;
  }
  return true;
}

// True if no word gets broken in the middle at this size.
static bool words_fit(const char *text, GFont font, int width) {
  while (*text) {
    text += strspn(text, " \n");
    size_t length = strcspn(text, " \n");
    if (!length) break;
    char word[48];
    size_t copied = length < sizeof(word) ? length : sizeof(word) - 1;
    memcpy(word, text, copied);
    word[copied] = '\0';
    if (text_width(word, font) > width) return false;
    text += length;
  }
  return true;
}

static bool on_one_line(const char *text, GFont font, int width) {
  return !strchr(text, '\n') && text_width(text, font) <= width;
}

typedef struct {
  GFont question_font, answer_font;
  int question_height, answer_height, height;
} CardLayout;

static CardLayout lay_out(int size, int width) {
  CardLayout layout = {
    .question_font = fonts_get_system_font(text_sizes[size].question_font),
    .answer_font = fonts_get_system_font(text_sizes[size].answer_font),
  };
  int tail = text_sizes[size].tail;
  layout.question_height = text_size(card.question, layout.question_font, width).h + tail;
  layout.answer_height = text_size(card.answer, layout.answer_font, width).h;
  layout.height = layout.question_height + 6 + (card.answer[0] ? 8 + layout.answer_height + 6 + tail : 0);
  return layout;
}

// The biggest size, down to the smallest allowed, at which question and answer fit in the room there is. If none
// does, the smallest, and the card scrolls.
static CardLayout choose_layout(int smallest, int width, int room) {
  int biggest = bitham_has(card.question) && bitham_has(card.answer) ? 0 : BIGGEST_GOTHIC;
  // First with each side on one line in Bitham, so that a short card isn't split over two lines just to be big.
  for (int size = biggest; size < BIGGEST_GOTHIC; size++) {
    CardLayout layout = lay_out(size, width);
    if (layout.height <= room && on_one_line(card.question, layout.question_font, width)
        && on_one_line(card.answer, layout.answer_font, width)) return layout;
  }
  for (int size = biggest; size < smallest; size++) {
    CardLayout layout = lay_out(size, width);
    if (layout.height <= room && words_fit(card.question, layout.question_font, width)
        && words_fit(card.answer, layout.answer_font, width)) return layout;
  }
  return lay_out(smallest, width);
}

// ---- Parts of both

static void draw_side(GContext *ctx, const char *text, GFont font, GColor color, int y, int width, int height) {
  graphics_context_set_text_color(ctx, color);
  graphics_draw_text(ctx, text, font, GRect(CARD_X, y, width, height + 6), GTextOverflowModeWordWrap,
                     GTextAlignmentLeft, NULL);
}

// The text goes under the header and footer when it scrolls, so they are drawn after it.
static void draw_card_text(GContext *ctx, int w, int h, int footer, int smallest, int gap, Scroll *scroll) {
  int width = w - CARD_EDGES, room = h - CARD_TOP - footer;
  CardLayout layout = choose_layout(smallest, width, room);
  scroll->max = layout.height > room ? layout.height - room : 0;
  if (scroll->y > scroll->max) scroll->y = scroll->max;

  int y = CARD_TOP - scroll->y;
  draw_side(ctx, card.question, layout.question_font, GColorWhite, y, width, layout.question_height);
  if (card.answer[0]) {
    y += layout.question_height + gap;
    graphics_context_set_stroke_color(ctx, LINE_COLOR);
    graphics_draw_line(ctx, GPoint(4, y), GPoint(width + CARD_X, y));
    draw_side(ctx, card.answer, layout.answer_font, ANSWER_COLOR, y + 2, width, layout.answer_height);
  }
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, CARD_TOP - 1), 0, GCornerNone);
  graphics_fill_rect(ctx, GRect(0, h - footer, w, footer), 0, GCornerNone);
}

static void draw_card_picture(GContext *ctx, Scroll *scroll) {
  scroll->y = scroll->max = 0;  // it is made to fit
  picture_draw(ctx, CARD_X, CARD_TOP + 2);
}

// The deck for the top line: "Spanish::Vocab · answer" becomes "Spanish>Vocab". If it's too wide, the outermost
// parents go first, so the deck's own name always shows.
static const char *deck_heading(GFont font, int room) {
  static char path[sizeof(card.deck)];
  int length = 0;
  for (const char *p = card.deck; *p; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2 && (unsigned char)p[2] == 0xB7) break;  // " · "
    if (p[0] == ':' && p[1] == ':') {
      path[length++] = '>';
      p++;
    } else {
      path[length++] = *p;
    }
  }
  path[length] = '\0';
  const char *heading = path, *parent_end;
  while (text_width(heading, font) > room && (parent_end = strchr(heading, '>'))) heading = parent_end + 1;
  return heading;
}

// The clock, the deck and the cards left.
static void draw_card_header(GContext *ctx, int w, bool with_cards_left) {
  int left_width = 0;
  if (with_cards_left && app.cards_left_known) {
    GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
    int gap = 4;
    left_width = cards_left_width(font, gap) + 6;
    draw_cards_left(ctx, w - left_width, 1, font, gap);
  }
  draw_header(ctx, w - left_width, deck_heading(fonts_get_system_font(FONT_KEY_GOTHIC_14), w - 62 - left_width));
  draw_across(ctx, w, TOP_LINE_Y);  // on, under the counts
}

// ---- The glance

static const char *glance_hint(void) {
  bool hold = (app.display & DISPLAY_HOLD_FOR_CARD) && app.review_open;
  if (card.glance_scroll.max > 0) return hold ? "Slide>more   Hold>toggle card off" : "Slide>more   Tap>back";
  return hold ? "Tap>back   Hold>toggle card off" : "Tap>back";
}

void draw_glance(GContext *ctx, int w, int h) {
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);
  int smallest = smallest_text() < GOTHIC_24 ? smallest_text() : GOTHIC_24;  // read in passing: never the smallest
  int footer = app.touch_on ? FOOTER_HEIGHT : 0;  // the hints are all about touch
  if (picture_exists()) draw_card_picture(ctx, &card.glance_scroll);
  else draw_card_text(ctx, w, h, footer, smallest, 8, &card.glance_scroll);
  draw_card_header(ctx, w, app.review_open);
  if (app.review_open) draw_button_marks(ctx, w, h, !card.answer[0]);
  if (app.touch_on) draw_footer(ctx, w, h, glance_hint());
}

// ---- The card view

// The time to go on the left (where you look during a review) and how to switch the card off on the right,
// whichever of them there is.
static void draw_card_footer(GContext *ctx, int w, int h) {
  bool hold = app.touch_on && (app.display & DISPLAY_HOLD_FOR_CARD);
  Hint hint = { "Hold>toggle card ", "on" };
  int minutes = minutes_to_go(), y = h - FOOTER_HEIGHT + 1;
  if (!hold && minutes < 0) return;
  draw_across(ctx, w, h - FOOTER_HEIGHT);

  bool time_shows = false;
  if (minutes >= 0) {
    char full[24], brief[16];
    snprintf(full, sizeof(full), "%d min to go", minutes);
    snprintf(brief, sizeof(brief), "%d min", minutes);
    GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
    int room = hold ? w - 22 - hint_width(hint) : w - 12;
    const char *text = wording_that_fits((Wording) { full, brief }, font, room);
    int width = text_width(text, font);
    time_shows = width <= room;
    if (time_shows) {
      graphics_context_set_text_color(ctx, GColorWhite);
      graphics_draw_text(ctx, text, font, GRect(CARD_X, y, width + 4, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    }
  }
  if (!hold) return;
  if (time_shows) draw_hint(ctx, w - 6 - hint_width(hint), y, hint);
  else draw_hint_centered(ctx, w, y, hint);
}

// The last press in the grade's colour, just right of the clock. (AnkiDroid shows a dot too.)
static void draw_press_dot(GContext *ctx) {
  if (feedback.dot_input < 0 || !app.labels[feedback.dot_input][0]) return;
  GColor color = label_color(app.labels[feedback.dot_input]);
  if (gcolor_equal(color, GColorWhite)) color = PBL_IF_COLOR_ELSE(GColorLightGray, GColorWhite);
  int clock_width = text_width(clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD));
  graphics_context_set_fill_color(ctx, color);
  graphics_fill_circle(ctx, GPoint(6 + clock_width + 9, 11), 5);
}

// More text above or below: a small arrow on the line under the header or over the footer.
static void draw_more_arrow(GContext *ctx, int w, int line_y, ArrowDirection direction) {
  int x = (w - CARD_EDGES) / 2 + CARD_X;
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(x - 8, line_y - 4, 16, 9), 0, GCornerNone);
  draw_arrow(ctx, GPoint(x, line_y), direction);
}

void draw_card_view(GContext *ctx, int w, int h, bool footer) {
  Scroll *scroll = &card.view_scroll;
  if (picture_exists()) draw_card_picture(ctx, scroll);
  else draw_card_text(ctx, w, h, CARD_BOTTOM, smallest_text(), 7, scroll);
  draw_card_header(ctx, w, true);
  draw_button_marks(ctx, w, h, !card.answer[0]);
  draw_press_dot(ctx);
  if (footer) draw_card_footer(ctx, w, h);
  if (scroll->y > 0) draw_more_arrow(ctx, w, CARD_TOP - 2, ARROW_UP);
  if (scroll->y < scroll->max) draw_more_arrow(ctx, w, h - CARD_BOTTOM + 2, ARROW_DOWN);
}
