#include "draw_remote.h"
#include "card.h"
#include "draw.h"
#include "draw_status.h"
#include "feedback.h"
#include "pace.h"

// ---- Labels

static GFont click_font(int w) { return fonts_get_system_font(is_big(w) ? FONT_KEY_GOTHIC_24_BOLD : FONT_KEY_GOTHIC_18_BOLD); }
static GFont hold_font(int w) { return fonts_get_system_font(is_big(w) ? FONT_KEY_GOTHIC_18 : FONT_KEY_GOTHIC_14); }

typedef char HoldLabel[LABEL_SIZE + 5];
static void hold_label(HoldLabel text, int button) {
  snprintf(text, sizeof(HoldLabel), "hold %.*s", LABEL_SIZE - 1, app.labels[INPUT_HOLD_UP + button]);
}

// Black on the label's colour, or on red when the press failed.
static void draw_lit_label(GContext *ctx, GRect box, const char *text, GFont font, GTextAlignment alignment) {
  if (!text[0]) return;
  GSize size = graphics_text_layout_get_content_size(text, font, box, GTextOverflowModeFill, alignment);
  int x = box.origin.x + (alignment == GTextAlignmentRight ? box.size.w - size.w : 0) - 4;
  graphics_context_set_fill_color(ctx, feedback.lit_as_failed ? PBL_IF_COLOR_ELSE(GColorRed, GColorWhite) : label_color(text));
  graphics_fill_rect(ctx, GRect(x, box.origin.y + 3, size.w + 8, size.h + 4), 4, GCornersAll);
  graphics_context_set_text_color(ctx, GColorBlack);
  graphics_draw_text(ctx, text, font, box, GTextOverflowModeFill, alignment, NULL);
}

static void draw_label(GContext *ctx, GRect box, const char *text, GFont font, GTextAlignment alignment, GColor color,
                       GTextOverflowMode overflow) {
  if (!text[0]) return;
  graphics_context_set_text_color(ctx, color);
  graphics_draw_text(ctx, text, font, box, overflow, alignment, NULL);
}

// Lined up with the three buttons: what a click does above, and what a hold does below.
static void draw_button_labels(GContext *ctx, int w, int h) {
  bool big = is_big(w);
  int width = w * (big ? 54 : 62) / 100, x = w - width - 10, click_height = big ? 28 : 22;
  for (int button = 0; button < 3; button++) {
    int y = button_y(button, h);
    const char *click = app.labels[INPUT_UP + button], *hold = app.labels[INPUT_HOLD_UP + button];
    GRect click_box = GRect(x, y - click_height + 4, width, click_height + 4), hold_box = GRect(x, y + 3, width, big ? 22 : 18);
    if (feedback.lit_input == INPUT_UP + button) draw_lit_label(ctx, click_box, click, click_font(w), GTextAlignmentRight);
    else draw_label(ctx, click_box, click, click_font(w), GTextAlignmentRight, label_color(click), GTextOverflowModeFill);
    if (!hold[0]) continue;
    if (feedback.lit_input == INPUT_HOLD_UP + button) {
      draw_lit_label(ctx, hold_box, hold, hold_font(w), GTextAlignmentRight);
    } else {
      HoldLabel text;
      hold_label(text, button);
      draw_label(ctx, hold_box, text, hold_font(w), GTextAlignmentRight, GColorLightGray, GTextOverflowModeTrailingEllipsis);
    }
  }
}

// Along the bottom, on watches with touch and if swipes do anything.
static void draw_swipe_labels(GContext *ctx, int w, int h) {
  bool scrolls = app.scroll_mode == SCROLL_SWIPE, any = scrolls;
  for (int input = INPUT_SWIPE_LEFT; input <= INPUT_SWIPE_DOWN; input++) if (app.labels[input][0]) any = true;
  if (!app.touch_on || !any) return;
  const int height = 18;
  int y = h - height - 2, width = w / 4;
  GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  draw_across(ctx, w, y - 2);
  for (int i = 0; i < 4; i++) {
    int input = INPUT_SWIPE_LEFT + i;
    GRect box = GRect(i * width + 13, y - 2, width - 13, height);
    draw_arrow(ctx, GPoint(i * width + 7, y + 8), ARROW_LEFT + i);  // both go left, right, up, down
    const char *text = app.labels[input];
    if (feedback.lit_input == input) { draw_lit_label(ctx, box, text, font, GTextAlignmentLeft); continue; }
    if (scrolls && (input == INPUT_SWIPE_UP || input == INPUT_SWIPE_DOWN)) text = "Scroll";
    draw_label(ctx, box, text[0] ? text : "-", font, GTextAlignmentLeft, label_color(app.labels[input]),
               GTextOverflowModeTrailingEllipsis);
  }
}

// ---- The top right corner

// How to see the card, if touch or a flick shows it (buttons and swipes already show their label), or NULL.
static const char *card_hint(void) {
  bool put_away = ((app.display & DISPLAY_CARDS) || card.kept) && card.hidden && app.review_open && app.touch_on;
  if (put_away || shows_card(app.labels[INPUT_TAP])) return "Tap>card";
  if (shows_card(app.labels[INPUT_DOUBLE_TAP])) return "2 taps>card";
  if (shows_card(app.labels[INPUT_FLICK])) return "Flick>card";
  return NULL;
}

// Green when all is well, grey while waiting for the phone. What is wrong is in the banner.
static void draw_status_dot(GContext *ctx, int w) {
  GColor color = app.status == STATUS_WAITING ? PBL_IF_COLOR_ELSE(GColorLightGray, GColorWhite)
               : is_fault() ? PBL_IF_COLOR_ELSE(GColorRed, GColorWhite) : PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite);
  graphics_context_set_fill_color(ctx, color);
  graphics_fill_circle(ctx, GPoint(w - 8, 8), 4);
}

static void draw_card_hint(GContext *ctx, int w, int h) {
  Hint hint = { card_hint(), NULL };
  if (!hint.text) return;
  // Small screens have no room for it beside the clock: at the bottom then, unless something else is there.
  if (is_big(w)) draw_hint(ctx, w - 6 - hint_width(hint), 12, hint);
  else if (app.status == STATUS_READY && !app.touch_on) draw_hint_centered(ctx, w, h - FOOTER_HEIGHT + 1, hint);
}

// ---- The left side

static void draw_number(GContext *ctx, int w, int y, const char *number, const char *unit) {
  bool big = is_big(w);
  int width = w / 2 - 8;  // room for "cards left" even on small screens; the labels on the right start further in
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, number, fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD),
                     GRect(6, y, width, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, unit, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(7, y + (big ? 20 : 18), width, 16),
                     GTextOverflowModeFill, GTextAlignmentLeft, NULL);
}

static void draw_cards_left_block(GContext *ctx, int w, int h) {
  if (!app.cards_left_known) return;
  bool big = is_big(w);
  // Thousands of cards need smaller numbers to stay clear of the first button's labels.
  HoldLabel hold;
  hold_label(hold, 0);
  int click_width = text_width(app.labels[INPUT_UP], click_font(w));
  int hold_width = app.labels[INPUT_HOLD_UP][0] ? text_width(hold, hold_font(w)) : 0;
  int room = w - 10 - (click_width > hold_width ? click_width : hold_width) - 6 - 4;
  GFont font = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);
  int gap = big ? 10 : 7, down = big ? 6 : 4;
  if (big && cards_left_width(font, gap) > room) {
    font = fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD);
    gap = 7;
  }
  if (cards_left_width(font, gap) > room) {
    font = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
    gap = 4;
    down += 3;
  }
  int y = h * 22 / 100;
  draw_cards_left(ctx, 6, y + down, font, gap);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, "cards left", fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(7, y + (big ? 30 : 22), w / 2 - 8, 16),
                     GTextOverflowModeFill, GTextAlignmentLeft, NULL);
}

static void draw_times(GContext *ctx, int w, int h) {
  bool big = is_big(w), with_seconds = app.display & DISPLAY_SECONDS;
  int seconds = (int)(time(NULL) - app.session_start), y = h * 50 / 100 + (big ? 5 : 4);
  if (seconds < 0) seconds = 0;
  char spent[24], to_go[12];
  if (with_seconds) snprintf(spent, sizeof(spent), "%d:%02d", seconds / 60 % 1000, seconds % 60);
  else snprintf(spent, sizeof(spent), "%d", seconds / 60);
  draw_number(ctx, w, y, spent, with_seconds ? "spent" : "min spent");
  int minutes = minutes_to_go();
  if (minutes < 0 || !(big || app.status == STATUS_READY)) return;  // on small screens the banner takes its place
  snprintf(to_go, sizeof(to_go), "%d", minutes);
  draw_number(ctx, w, y + (big ? 42 : 36), to_go, "min to go");
}

void draw_remote(GContext *ctx, int w, int h) {
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);
  draw_big_clock(ctx, w);
  draw_status_dot(ctx, w);
  draw_speaker(ctx, w - 30, 4);
  draw_card_hint(ctx, w, h);
  draw_button_labels(ctx, w, h);
  draw_button_marks(ctx, w, h, false);
  draw_cards_left_block(ctx, w, h);
  draw_times(ctx, w, h);
  if (app.status == STATUS_READY) draw_swipe_labels(ctx, w, h);  // otherwise the banner is there
}
