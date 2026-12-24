#include "draw_decks.h"
#include "decks.h"
#include "draw.h"
#include "draw_status.h"

#define ROW_HEIGHT 30
#define LIST_TOP 24
#define INDENT 12
#define DEEPEST_INDENT 4  // levels; deeper ones line up with this one
#define SPEAKER_ROOM 16
#define GREY_DECK PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)

// ---- The list

// ">" for a closed deck, "v" for an open one.
static void draw_fold_mark(GContext *ctx, int x, int y, bool open, GColor color) {
  graphics_context_set_stroke_color(ctx, color);
  graphics_context_set_stroke_width(ctx, 2);
  if (open) {
    graphics_draw_line(ctx, GPoint(x, y - 2), GPoint(x + 4, y + 2));
    graphics_draw_line(ctx, GPoint(x + 4, y + 2), GPoint(x + 8, y - 2));
  } else {
    graphics_draw_line(ctx, GPoint(x + 2, y - 4), GPoint(x + 6, y));
    graphics_draw_line(ctx, GPoint(x + 6, y), GPoint(x + 2, y + 4));
  }
  graphics_context_set_stroke_width(ctx, 1);
}

static void draw_deck(GContext *ctx, int w, int y, int line) {
  const Deck *deck = &deck_list.decks[line];
  bool selected = line == deck_list.selected;
  GColor color = deck->grey ? GREY_DECK : GColorWhite;
  if (selected) {
    color = PBL_IF_COLOR_ELSE(deck->grey ? GColorLightGray : GColorWhite, GColorBlack);
    graphics_context_set_fill_color(ctx, PBL_IF_COLOR_ELSE(deck->grey ? GColorDarkGray : GColorCobaltBlue, GColorWhite));
    graphics_fill_rect(ctx, GRect(2, y + 1, w - 4, ROW_HEIGHT - 2), 4, GCornersAll);
  }

  int x = 6 + INDENT * (deck->depth > DEEPEST_INDENT ? DEEPEST_INDENT : deck->depth), right = w - 6;
  if (deck_has_subdecks(line)) draw_fold_mark(ctx, x, y + ROW_HEIGHT / 2, deck->open, color);
  x += INDENT;
  if (deck->due >= 0) {
    char due[12];
    snprintf(due, sizeof(due), "%d", deck->due);
    GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_18);
    int width = text_width(due, font);
    graphics_context_set_text_color(ctx, selected || deck->grey ? color : GColorLightGray);
    graphics_draw_text(ctx, due, font, GRect(w - 8 - width - 2, y + 3, width + 4, ROW_HEIGHT), GTextOverflowModeFill,
                       GTextAlignmentRight, NULL);
    right = w - 8 - width - 8;
  }
  // Black and white watches have no grey that shows: thinner letters there.
  bool thin = PBL_IF_COLOR_ELSE(false, deck->grey);
  graphics_context_set_text_color(ctx, color);
  graphics_draw_text(ctx, deck->name, fonts_get_system_font(thin ? FONT_KEY_GOTHIC_24 : FONT_KEY_GOTHIC_24_BOLD),
                     GRect(x, y - 2, right - x, ROW_HEIGHT), GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft, NULL);
}

static bool all_grey(void) {
  for (int i = 0; i < deck_list.count; i++) if (!deck_list.decks[i].grey) return false;
  return deck_list.count > 0;
}

static void draw_decks_footer(GContext *ctx, int w, int h) {
  const Deck *deck = &deck_list.decks[deck_list.selected];
  bool locked = all_grey(), opens = !locked && deck_has_subdecks(deck_list.selected) && !deck->open;
  if (deck->grey && !opens) {
    Wording wording = { locked ? "Phone locked: unlock it to start" : "Unlock the phone to start this", "Unlock the phone" };
    draw_footer(ctx, w, h, wording_that_fits(wording, fonts_get_system_font(FONT_KEY_GOTHIC_14), w - 8));
    return;
  }
  const char *select = opens ? "Select>open" : "Select>start";
  char with_voice[48];  // where there is room, also how to turn reading aloud off or on
  snprintf(with_voice, sizeof(with_voice), "%s   Hold>voice %s", select, (app.display & DISPLAY_MUTED) ? "on" : "off");
  draw_footer(ctx, w, h, is_big(w) && !deck->grey ? with_voice : select);
}

// Keeps the selection in view, and no empty lines at the end.
static void scroll_list(int selected_row, int row_count, int rows_in_view) {
  int top = deck_list.top;
  if (selected_row < top) top = selected_row;
  if (selected_row >= top + rows_in_view) top = selected_row - rows_in_view + 1;
  if (top > row_count - rows_in_view) top = row_count > rows_in_view ? row_count - rows_in_view : 0;
  deck_list.top = top;
}

void draw_decks(GContext *ctx, int w, int h) {
  draw_header(ctx, w - SPEAKER_ROOM, is_big(w) ? "Choose a deck" : "Decks");
  draw_speaker(ctx, w - SPEAKER_ROOM - 1, 6);
  draw_across(ctx, w, TOP_LINE_Y);  // on, under the speaker

  int lines[MAX_DECKS], row_count = 0, selected_row = 0;
  for (int line = 0; line < deck_list.count; line++) {
    if (!deck_is_visible(line)) continue;
    if (line == deck_list.selected) selected_row = row_count;
    lines[row_count++] = line;
  }
  int bottom = is_start_problem() ? 28 : FOOTER_HEIGHT;  // the banner needs more room than the hint
  int rows_in_view = (h - LIST_TOP - bottom) / ROW_HEIGHT;
  scroll_list(selected_row, row_count, rows_in_view);
  for (int row = 0; row < rows_in_view && deck_list.top + row < row_count; row++)
    draw_deck(ctx, w, LIST_TOP + row * ROW_HEIGHT, lines[deck_list.top + row]);
  if (!is_start_problem()) draw_decks_footer(ctx, w, h);
}

// ---- No list, no review

static void draw_centered(GContext *ctx, int w, int y, int height, const char *text, const char *font, GColor color) {
  graphics_context_set_text_color(ctx, color);
  graphics_draw_text(ctx, text, fonts_get_system_font(font), GRect(6, y, w - 12, height), GTextOverflowModeWordWrap,
                     GTextAlignmentCenter, NULL);
}

// Not a problem: says so plainly, in the middle, with this session as AnkiDroid sums up a day.
static void draw_all_done(GContext *ctx, int w, int h) {
  bool big = is_big(w);
  draw_centered(ctx, w, big ? h / 2 - 18 : 38, 70, "All reviews done",
                big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD, PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite));
  draw_centered(ctx, w, big ? h / 2 + 18 : 66, 34, "Nothing is due in any deck", FONT_KEY_GOTHIC_14, GColorLightGray);
  int seconds = (int)(time(NULL) - app.session_start);
  if (app.cards_graded <= 0 || seconds <= 0) return;
  char total[40], each[32];
  int minutes = seconds < 90 ? 1 : (seconds + 30) / 60;
  snprintf(total, sizeof(total), "%d card%s in %d min", app.cards_graded, app.cards_graded == 1 ? "" : "s", minutes);
  snprintf(each, sizeof(each), "%d s per card", seconds / app.cards_graded);
  int y = h - (big ? 64 : 54);
  draw_centered(ctx, w, y, 18, "This session", FONT_KEY_GOTHIC_14, GColorWhite);
  draw_centered(ctx, w, y + 14, 22, total, FONT_KEY_GOTHIC_18_BOLD, GColorWhite);
  draw_centered(ctx, w, y + 34, 18, each, FONT_KEY_GOTHIC_14, GColorLightGray);
}

void draw_no_review(GContext *ctx, int w, int h) {
  bool big = is_big(w);
  draw_big_clock(ctx, w);
  if (app.status == STATUS_NOTHING_DUE) { draw_all_done(ctx, w, h); return; }
  int y = big ? 52 : 40;
  const char *what = is_start_problem() ? "No review open" : deck_list.opening[0] ? "Opening..." : "Getting your decks...";
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, what, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(6, y, w - 12, 18), GTextOverflowModeFill,
                     GTextAlignmentLeft, NULL);
  if (!deck_list.opening[0] || is_start_problem()) return;
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, deck_list.opening, fonts_get_system_font(big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD),
                     GRect(6, y + 14, w - 12, big ? 64 : 56), GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft, NULL);
}
